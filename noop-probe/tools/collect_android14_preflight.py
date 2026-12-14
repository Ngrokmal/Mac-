#!/usr/bin/env python3
"""Collect a sanitized, read-only Android 14 Wi-Fi capability preflight report.

This is a HOST-SIDE collector. It talks to an already connected device through ``adb`` and
writes only a sanitized JSON/Markdown report locally. It deliberately does not inspect the
repository's ``javalib.zip`` or any JAR/Dex content; the static JAR audit is a separate tool.

Read-only boundary
------------------
The command set is limited to observation commands such as getprop, dumpsys, guarded pm list,
stat, sha256sum, service/lshal listing, sysfs reads, and process listing. OEM-optional commands
such as cmd wifi status, iw, hwservicemanager, and repeated settings/package-path probes are not
invoked in the Android 14/XOS 14.5-safe plan. It never calls adb root, adb install/push/pull,
setprop, settings put, ip link, iw scan/connect/disconnect, DHCP control, reboot, or a hook target.
``su -c`` is used only for fixed read commands when root is available, so protected metadata can
be observed without changing it.

Privacy boundary
----------------
The collector may receive raw device output in memory because Android tools expose it in their
normal output. It never prints or stores that raw output. SSIDs, BSSIDs, MAC addresses, hostnames,
serials, fingerprints, credentials, profile values, and private-key material are either omitted,
represented by a digest, or reduced to a boolean/count. A fixed device JAR may be hashed for
identity correlation, but its bytes are never parsed or emitted. The report is intentionally unable to
prove driver acceptance, DHCP option-12 transmission, or router receipt; those require a later
controlled behavioral test and router-side evidence.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import re
import subprocess
import sys
from dataclasses import dataclass
from datetime import datetime, timezone
from pathlib import Path
from typing import Iterable


TOOL_VERSION = "1.1-android14-xos145-safe-preflight"
MAC_RE = re.compile(r"^(?:[0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}$")
HEX_SHA256_RE = re.compile(r"^[0-9a-fA-F]{64}$")
SAFE_NAME_RE = re.compile(r"^[A-Za-z0-9_.@/+:-]{1,160}$")
SAFE_INTERFACE_RE = re.compile(r"^[A-Za-z0-9_.-]{1,15}$")

# Only these build properties can be emitted with their values. Broad getprop output is never
# included in a report because it commonly contains fingerprints, serials, or OEM identifiers.
EXACT_PROPERTY_KEYS = {
    "ro.build.version.release",
    "ro.build.version.sdk",
    "ro.build.version.security_patch",
    "ro.build.id",
    "ro.build.display.id",
    "ro.build.version.xos",
    "ro.build.version.transsion",
    "ro.transsion.version",
    "ro.product.brand",
    "ro.product.manufacturer",
    "ro.product.model",
    "ro.product.device",
    "ro.product.first_api_level",
    "ro.vendor.api_level",
    "ro.vendor.build.version.sdk",
    "ro.vndk.version",
    "ro.hardware",
    "ro.boot.hardware",
    "ro.board.platform",
    "ro.debuggable",
    "ro.boot.verifiedbootstate",
    "ro.boot.flash.locked",
    "ro.apex.updatable",
}

# These are reported as key names and presence only, never with values.
SENSITIVE_OR_VARIABLE_PROPERTY_RE = re.compile(
    r"^(?:dhcp\.|net\.hostname$|net\.wifi\.|vendor\.(?:wifi|wlan)\.|"
    r"init\.svc\.(?:wpa_supplicant|vendor\.wpa_supplicant|hostapd)|"
    r"persist\.(?:wifi|vendor\.wifi|vendor\.wlan)\.)",
    re.IGNORECASE,
)

WIFI_RELEVANT_HAL_RE = re.compile(
    r"android\.hardware\.(?:wifi(?:\.supplicant|\.hostapd)?)(?:[A-Za-z0-9_./@:-]*)",
    re.IGNORECASE,
)
WIFI_TOKEN_RE = re.compile(
    r"[A-Za-z0-9_.:/@+-]*(?:wifi|supplicant|hostapd)[A-Za-z0-9_.:/@+-]*",
    re.IGNORECASE,
)


@dataclass
class CommandResult:
    label: str
    returncode: int | None
    stdout: str
    transport_error: str | None = None
    used_root: bool = False

    @property
    def ok(self) -> bool:
        return self.transport_error is None and self.returncode == 0


class ReadOnlyAdb:
    """Small adb runner that never exposes raw command output to stdout/stderr."""

    def __init__(self, adb: str, serial: str | None, timeout: float) -> None:
        self.adb = adb
        self.serial = serial
        self.timeout = timeout
        self.results: list[CommandResult] = []

    def _base(self) -> list[str]:
        args = [self.adb]
        if self.serial:
            args.extend(["-s", self.serial])
        return args

    def raw(self, label: str, args: list[str], *, timeout: float | None = None) -> CommandResult:
        """Run a fixed adb client command and retain output only in memory."""
        try:
            completed = subprocess.run(
                self._base() + args,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=timeout or self.timeout,
                check=False,
            )
            result = CommandResult(label, completed.returncode, completed.stdout)
        except (OSError, subprocess.TimeoutExpired) as exc:
            # Do not put the exception text in the report: adb errors can echo serials/paths.
            result = CommandResult(label, None, "", transport_error=type(exc).__name__)
        self.results.append(result)
        return result

    def shell(self, label: str, command: str, *, root: bool = False) -> CommandResult:
        """Run one fixed shell command. The command itself is never printed."""
        if root:
            args = ["shell", "su", "-c", command]
        else:
            args = ["shell", command]
        try:
            completed = subprocess.run(
                self._base() + args,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=self.timeout,
                check=False,
            )
            result = CommandResult(label, completed.returncode, completed.stdout, used_root=root)
        except (OSError, subprocess.TimeoutExpired) as exc:
            result = CommandResult(
                label,
                None,
                "",
                transport_error=type(exc).__name__,
                used_root=root,
            )
        self.results.append(result)
        return result


class ReadOnlyTermux:
    """Termux backend: run fixed observations locally, using su only when requested."""

    def __init__(self, timeout: float) -> None:
        self.timeout = timeout
        self.results: list[CommandResult] = []

    def shell(
        self,
        label: str,
        command: str,
        *,
        root: bool = False,
    ) -> CommandResult:
        termux_command = (
            "PATH=/system/bin:/system/xbin:/vendor/bin:/product/bin:$PATH; "
            + command
        )
        args = (
            ["su", "-c", termux_command]
            if root
            else ["sh", "-c", termux_command]
        )

        try:
            completed = subprocess.run(
                args,
                stdout=subprocess.PIPE,
                stderr=subprocess.PIPE,
                text=True,
                encoding="utf-8",
                errors="replace",
                timeout=self.timeout,
                check=False,
            )
            result = CommandResult(
                label,
                completed.returncode,
                completed.stdout,
                used_root=root,
            )
        except (OSError, subprocess.TimeoutExpired) as exc:
            result = CommandResult(
                label,
                None,
                "",
                transport_error=type(exc).__name__,
                used_root=root,
            )

        self.results.append(result)
        return result


def digest(value: str) -> str | None:
    value = value.strip()
    if not value:
        return None
    return hashlib.sha256(value.encode("utf-8", errors="replace")).hexdigest()


def short_digest(value: str) -> str | None:
    full = digest(value)
    return full[:16] if full else None


def clean_scalar(value: str, limit: int = 160) -> str:
    value = re.sub(r"[\x00-\x1f\x7f]", " ", value).strip()
    return value[:limit]


def safe_name(value: str) -> str | None:
    value = clean_scalar(value)
    return value if SAFE_NAME_RE.fullmatch(value) else None


def parse_key_value_lines(text: str) -> dict[str, str]:
    result: dict[str, str] = {}
    for line in text.splitlines():
        if "=" not in line:
            continue
        key, value = line.split("=", 1)
        key = clean_scalar(key)
        value = clean_scalar(value)
        if key:
            result[key] = value
    return result


def parse_getprop(text: str) -> tuple[dict[str, str], list[str]]:
    values: dict[str, str] = {}
    presence_only: set[str] = set()
    for line in text.splitlines():
        match = re.fullmatch(r"\[([^]]+)\]: \[([^]]*)\]", line.strip())
        if not match:
            continue
        key, value = match.groups()
        if key in EXACT_PROPERTY_KEYS:
            # These values are restricted to safe scalar properties above. A defensive check
            # still prevents a malformed OEM property from leaking a MAC/fingerprint.
            if MAC_RE.fullmatch(value.strip()):
                values[key] = "REDACTED_MAC"
            else:
                values[key] = clean_scalar(value)
        elif SENSITIVE_OR_VARIABLE_PROPERTY_RE.search(key):
            presence_only.add(clean_scalar(key))
    return dict(sorted(values.items())), sorted(presence_only)


def classify_platform_properties(properties: dict[str, str]) -> dict[str, object]:
    android14 = (
        properties.get("ro.build.version.release") == "14"
        and properties.get("ro.build.version.sdk") == "34"
    )
    xos_values = [
        value
        for key, value in properties.items()
        if re.search(r"xos|transsion|display\.id", key, re.IGNORECASE)
    ]
    xos_text = " ".join(xos_values)
    xos145 = bool(re.search(r"xos[^0-9]*14[.]5|14[.]5", xos_text, re.IGNORECASE))
    return {
        "expected_profile": "Android 14 / XOS 14.5",
        "android14": "CONFIRMED" if android14 else "NOT_CONFIRMED",
        "xos14_5": "EXPLICITLY_IDENTIFIED" if xos145 else "NOT_EXPLICITLY_IDENTIFIED",
        "xos_identifying_property_values_emitted": bool(xos_values),
    }


def parse_candidate_packages(text: str) -> dict[str, bool]:
    candidates = {
        "com.android.networkstack",
        "com.android.networkstack.inprocess",
        "com.android.networkstack.tethering",
        "com.google.android.networkstack",
        "com.google.android.networkstack.inprocess",
        "dev.arena.wifinoop",
    }
    present: set[str] = set()
    for line in text.splitlines():
        match = re.fullmatch(r"package:([^\s]+)", line.strip())
        if match and match.group(1) in candidates:
            present.add(match.group(1))
    return {candidate: candidate in present for candidate in sorted(candidates)}


def derive_wifi_settings(text: str) -> dict[str, str]:
    lower = text.lower()
    if re.search(r"wifi\s+is\s+enabled|wi-fi\s+is\s+enabled", lower):
        wifi_on = "1"
    elif re.search(r"wifi\s+is\s+disabled|wi-fi\s+is\s+disabled", lower):
        wifi_on = "0"
    else:
        wifi_on = "UNAVAILABLE_FROM_DUMPSYS"
    return {
        "wifi_on": wifi_on,
        "wifi_scan_always_enabled": "NOT_QUERIED",
        "connected_mac_randomization": (
            "FIELD_OBSERVED_ONLY"
            if re.search(r"randomiz(?:ed|ation)|mRandomizedMacAddress", text, re.IGNORECASE)
            else "NOT_OBSERVED"
        ),
    }


def classify_hal_surfaces(text: str) -> dict[str, str]:
    aidl = bool(re.search(
        r"android[.]hardware[.]wifi(?:[.]supplicant|[.]hostapd)?[.][A-Za-z0-9]+/default",
        text,
        re.IGNORECASE,
    ))
    hidl = bool(re.search(
        r"android[.]hardware[.]wifi(?:[.]supplicant)?@[0-9]+[.][0-9]+::",
        text,
        re.IGNORECASE,
    ))
    return {
        "android14_aidl_surface": "OBSERVED" if aidl else "NOT_CONFIRMED",
        "legacy_hidl_surface": "OBSERVED" if hidl else "NOT_OBSERVED",
    }


def parse_uid(text: str) -> int | None:
    match = re.search(r"\buid=(\d+)", text)
    return int(match.group(1)) if match else None


def status_of(result: CommandResult) -> str:
    if result.transport_error:
        return "transport_error"
    if result.returncode == 0:
        return "ok"
    return "command_failed"


def output_present(result: CommandResult) -> bool:
    return result.ok and bool(result.stdout.strip())


def redact_package_path(path: str) -> str:
    """Keep only a stable path class; omit install-session tokens and private path details."""
    path = clean_scalar(path)
    if "/apex/com.android.wifi" in path:
        return "/apex/com.android.wifi/<redacted>"
    if "/data/app/" in path:
        return "/data/app/<redacted>"
    if "/data/apex/" in path:
        return "/data/apex/<redacted>"
    if path.startswith("/system/") or path.startswith("/system_ext/") or path.startswith("/product/"):
        return "/" + path.split("/", 2)[1] + "/<redacted>"
    return "PATH_PRESENT_REDACTED"


def parse_package_paths(text: str) -> list[str]:
    paths: list[str] = []
    for line in text.splitlines():
        line = line.strip()
        if not line.startswith("package:"):
            continue
        path = line[len("package:"):].strip()
        if path and re.fullmatch(r"[A-Za-z0-9_./@+:-]+", path):
            paths.append(path)
    return sorted(set(paths))


def parse_package_metadata(text: str) -> dict[str, str | int | None]:
    result: dict[str, str | int | None] = {}
    patterns: list[tuple[str, str, type]] = [
        ("version_code", r"\bversionCode=(\d+)", int),
        ("version_name", r"\bversionName=([^\s]+)", str),
        ("code_path", r"\bcodePath=([^\s]+)", str),
        ("resource_path", r"\bresourcePath=([^\s]+)", str),
    ]
    for name, pattern, converter in patterns:
        match = re.search(pattern, text)
        if not match:
            continue
        value = match.group(1)
        if converter is int:
            result[name] = int(value)
        elif SAFE_NAME_RE.fullmatch(value):
            result[name] = redact_package_path(value) if name in {"code_path", "resource_path"} else value
    return result


def parse_wifi_jar_metadata(text: str) -> list[dict[str, object]]:
    entries: list[dict[str, object]] = []
    known_paths = {
        "/apex/com.android.wifi/javalib/service-wifi.jar",
        "/apex/com.android.wifi/javalib/framework-wifi.jar",
    }
    for line in text.splitlines():
        parts = line.strip().split("|", 2)
        if len(parts) != 3:
            continue
        path, size_text, sha = parts
        if path not in known_paths or not size_text.isdigit() or not HEX_SHA256_RE.fullmatch(sha):
            continue
        entries.append({
            "path": path,
            "size_bytes": int(size_text),
            "sha256": sha.lower(),
            "content_inspected": False,
        })
    return entries


def parse_system_server_map(text: str) -> str:
    marker = text.strip().upper()
    if marker in {"YES", "NO", "UNKNOWN_NO_PID", "UNKNOWN_PERMISSION"}:
        return marker
    return "UNKNOWN"


def parse_vintf(text: str) -> dict[str, object]:
    names: set[str] = set()
    versions: set[str] = set()
    manifest_files: set[str] = set()
    for line in text.splitlines():
        for match in WIFI_RELEVANT_HAL_RE.findall(line):
            names.add(match.lower())
        file_match = re.search(r"(/(?:vendor|odm|system|system_ext)/etc/vintf/manifest[^\s|]*)", line)
        if file_match:
            manifest_files.add(file_match.group(1).split("/")[-1])
        for version in re.findall(r"\b(?:[0-9]+\.)+[0-9]+\b", line):
            versions.add(version)
    return {
        "manifest_files_observed": sorted(manifest_files),
        "relevant_hal_tokens": sorted(names)[:40],
        "versions_observed": sorted(versions)[:40],
    }


def parse_relevant_service_tokens(text: str) -> list[str]:
    tokens: set[str] = set()
    for line in text.splitlines():
        if not re.search(r"wifi|supplicant|hostapd", line, re.IGNORECASE):
            continue
        for token in WIFI_TOKEN_RE.findall(line):
            token = token.strip("./:-")
            if token and len(token) <= 120 and not token.isdigit():
                tokens.add(token)
    return sorted(tokens)[:60]


def parse_interface_rows(text: str) -> list[dict[str, object]]:
    rows: list[dict[str, object]] = []
    for line in text.splitlines():
        fields = line.strip().split("|", 5)
        if len(fields) != 6:
            continue
        name, operstate, carrier, mtu, address, driver = fields
        if not SAFE_INTERFACE_RE.fullmatch(name):
            continue
        if not re.fullmatch(r"(?:[0-9]+|unknown|)", carrier):
            carrier = "unknown"
        if not re.fullmatch(r"(?:[0-9]+|unknown|)", mtu):
            mtu = "unknown"
        if not re.fullmatch(r"[A-Za-z0-9_.-]{0,80}", driver):
            driver = "unknown"
        address = address.strip()
        if MAC_RE.fullmatch(address):
            address_summary: object = {
                "sha256": hashlib.sha256(address.lower().encode()).hexdigest(),
                "redacted": True,
            }
        elif address:
            address_summary = {"present": True, "redacted": True}
        else:
            address_summary = {"present": False, "redacted": True}
        rows.append({
            "name": name,
            "operstate": clean_scalar(operstate) or "unknown",
            "carrier": carrier or "unknown",
            "mtu": mtu,
            "driver": driver or "unknown",
            "address": address_summary,
        })
    return sorted(rows, key=lambda item: str(item["name"]))


def parse_iw_interfaces(text: str) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    current: dict[str, str] | None = None
    for line in text.splitlines():
        match = re.match(r"\s*Interface\s+([A-Za-z0-9_.-]{1,15})", line)
        if match:
            if current:
                rows.append(current)
            current = {"name": match.group(1)}
            continue
        match = re.match(r"\s*type\s+([A-Za-z0-9_.-]+)", line)
        if match and current is not None:
            current["type"] = match.group(1)
    if current:
        rows.append(current)
    return rows


def parse_ethtool(text: str) -> list[dict[str, str]]:
    rows: list[dict[str, str]] = []
    current: dict[str, str] | None = None
    for line in text.splitlines():
        if line.startswith("IF="):
            if current:
                rows.append(current)
            name = line[3:].strip()
            current = {"name": name} if SAFE_INTERFACE_RE.fullmatch(name) else None
            continue
        if current is None or ":" not in line:
            continue
        key, value = line.split(":", 1)
        key = key.strip().lower().replace("-", "_")
        value = clean_scalar(value)
        if key in {"driver", "version", "firmware_version"} and SAFE_NAME_RE.fullmatch(value):
            current[key] = value
    if current:
        rows.append(current)
    return rows


def parse_process_names(text: str) -> list[str]:
    patterns = [
        (r"wpa_supplicant", "wpa_supplicant"),
        (r"hostapd", "hostapd"),
        (r"(?:^|\s)netd(?:\s|$)", "netd"),
        (r"networkstack|network_stack|NetworkStack", "networkstack"),
        (r"dhcp", "dhcp"),
        (r"lspd", "lspd"),
        (r"zygisk", "zygisk"),
        (r"magiskd", "magiskd"),
    ]
    found: set[str] = set()
    for pattern, name in patterns:
        if re.search(pattern, text, re.IGNORECASE | re.MULTILINE):
            found.add(name)
    return sorted(found)


def parse_fixed_file_metadata(text: str) -> list[dict[str, object]]:
    allowed = {
        "/data/misc/apexdata/com.android.wifi/WifiConfigStore.xml",
        "/data/misc/wifi/WifiConfigStore.xml",
        "/data/misc/wifi/WifiConfigStore.xml.bak",
    }
    rows: list[dict[str, object]] = []
    for line in text.splitlines():
        parts = line.strip().split("|", 2)
        if len(parts) != 3:
            continue
        path, size_text, sha = parts
        if path not in allowed or not size_text.isdigit() or not HEX_SHA256_RE.fullmatch(sha):
            continue
        rows.append({
            "path": path,
            "size_bytes": int(size_text),
            "sha256": sha.lower(),
            "content_read": False,
        })
    return rows


def count_signals(text: str) -> dict[str, int]:
    if not text:
        return {}
    return {
        "ssid_field_occurrences": len(re.findall(r"\b(?:SSID|mSsid)\b", text, re.IGNORECASE)),
        "bssid_field_occurrences": len(re.findall(r"\b(?:BSSID|mBssid)\b", text, re.IGNORECASE)),
        "randomized_mac_field_occurrences": len(re.findall(
            r"randomiz(?:ed|ation)|mRandomizedMacAddress", text, re.IGNORECASE)),
        "pre_shared_key_field_occurrences": len(re.findall(
            r"preSharedKey|PreSharedKey|psk", text, re.IGNORECASE)),
        "dhcp_field_occurrences": len(re.findall(r"\bdhcp\b|DhcpResults|DhcpClient", text, re.IGNORECASE)),
        "hostname_field_occurrences": len(re.findall(r"hostname|host_name|option\s*12|option12", text, re.IGNORECASE)),
        "link_properties_occurrences": len(re.findall(r"LinkProperties|mLinkProperties", text)),
    }


def parse_settings(texts: dict[str, CommandResult]) -> dict[str, str]:
    values: dict[str, str] = {}
    for name, result in texts.items():
        if not result.ok:
            values[name] = "UNAVAILABLE"
            continue

        value = clean_scalar(result.stdout)
        if not value:
            values[name] = "EMPTY"
            continue

        if value in {"0", "1", "true", "false", "null", "-1", "unknown"}:
            values[name] = value
        else:
            values[name] = "PRESENT_REDACTED"
    return values


def parse_runtime_logs(paths: Iterable[Path]) -> dict[str, object]:
    chunks: list[str] = []
    used: list[str] = []
    for path in paths:
        try:
            chunks.append(path.read_text(encoding="utf-8", errors="replace"))
            used.append(path.name)
        except OSError:
            continue
    text = "\n".join(chunks)
    if not text:
        return {
            "status": "NOT_PROVIDED",
            "files": used,
            "system_scope_observed": "UNKNOWN",
            "module_loaded": "UNKNOWN",
            "exact_wifi_target_observed": "UNKNOWN",
        }

    loaded = re.search(
        r"\[dev\.arena\.wifinoop,WifiNoOpProbe\]\s+module_loaded\s+"
        r"process=system\s+isSystemServer=true\s+runtimeApi=(\d+)", text)
    file_matches = re.findall(
        r"handoff_observation remote_files status=([a-z_]+)(?: count=(\d+))?", text)
    pref_matches = re.findall(
        r"handoff_observation remote_preferences status=([a-z_]+)\s+"
        r"group=dev\.arena\.wifinoop\.identity\.v1 key_count=(\d+)", text)
    resolution = re.search(
        r"method_resolution class=com\.android\.server\.wifi\.WifiConfigManager\s+"
        r"method=getRandomizedMacAndUpdateIfNeeded.*?loaderPath=([^\s]+).*?exact=(true|false)", text)
    module_error = bool(re.search(
        r"\[dev\.arena\.wifinoop,WifiNoOpProbe\].*"
        r"(?:Exception|NoSuchMethod|VerifyError|failed|denied|unsupported)",
        text,
        re.IGNORECASE,
    ))
    fatal = bool(re.search(r"FATAL EXCEPTION|system_server.*(?:crash|died)", text, re.IGNORECASE))

    return {
        "status": "PARSED",
        "files": used,
        "system_scope_observed": "YES" if loaded else "NO",
        "module_loaded": "YES" if loaded else "NO",
        "runtime_api": int(loaded.group(1)) if loaded else None,
        "remote_files": [
            {"status": status, "count": int(count) if count else None}
            for status, count in file_matches
        ],
        "remote_preferences": [
            {"status": status, "key_count": int(count)}
            for status, count in pref_matches
        ],
        "exact_wifi_target_observed": "YES" if resolution and resolution.group(2) == "true" else "NO",
        "target_loader_path_basename": Path(resolution.group(1)).name if resolution else None,
        "module_tagged_error": module_error,
        "fatal_or_system_server_death": fatal,
        "raw_log_emitted": False,
    }


def make_command_statuses(runner: ReadOnlyAdb) -> list[dict[str, object]]:
    return [
        {
            "label": item.label,
            "status": status_of(item),
            "returncode": item.returncode,
            "used_root": item.used_root,
            "output_bytes_in_memory": len(item.stdout.encode("utf-8", errors="replace")),
        }
        for item in runner.results
    ]


def choose_root_shell(runner: ReadOnlyAdb, label: str, command: str, root_available: bool) -> CommandResult:
    # If root is not available, a public read is still useful and keeps the report honest about
    # what could or could not be observed.
    return runner.shell(label, command, root=root_available)


def framework_status(
    package_paths: list[str],
    jar_metadata: list[dict[str, object]],
    package_dump: CommandResult,
    map_status: str,
) -> str:
    has_service_jar = any(
        item.get("path") == "/apex/com.android.wifi/javalib/service-wifi.jar"
        for item in jar_metadata
    )
    has_apex_path = any("com.android.wifi" in path for path in package_paths)
    if has_service_jar and (has_apex_path or map_status == "YES"):
        return "READY"
    if not package_dump.ok and not package_paths and not jar_metadata:
        return "UNKNOWN"
    if package_paths and not has_service_jar and map_status not in {"UNKNOWN", "UNKNOWN_PERMISSION"}:
        return "UNKNOWN"
    if package_dump.ok and not package_paths and not jar_metadata:
        return "MISSING"
    return "UNKNOWN"


def hal_status(
    service_tokens: list[str],
    hw_tokens: list[str],
    vintf: dict[str, object],
    source_results: Iterable[CommandResult],
) -> str:
    relevant = bool(service_tokens or hw_tokens or vintf.get("relevant_hal_tokens"))
    if relevant:
        return "YES"
    usable_source = any(result.ok for result in source_results)
    return "NO" if usable_source else "UNKNOWN"


def collect(args: argparse.Namespace) -> dict[str, object]:
    if args.termux:
        runner = ReadOnlyTermux(args.timeout)
        state = CommandResult("termux_state", 0, "ready")
        serial_result = CommandResult("termux_local_identity", 0, "")
    else:
        runner = ReadOnlyAdb(args.adb, args.serial, args.timeout)
        state = runner.raw("adb_state", ["get-state"])
        serial_result = runner.raw("adb_serial", ["get-serialno"])
        if not state.ok:
            raise RuntimeError("adb device state is not ready")

    public_id = runner.shell("public_id", "id")
    root_id = runner.shell("root_id_probe", "id", root=True)
    root_uid = parse_uid(root_id.stdout) if root_id.ok else None
    root_available = root_uid == 0

    if args.termux and not root_available and not args.allow_unrooted:
        raise RuntimeError("Termux su root access is unavailable")

    props_result = runner.shell("build_properties", "getprop", root=False)
    props, presence_only_properties = parse_getprop(props_result.stdout)
    platform_profile = classify_platform_properties(props)

    # Android 14 Mainline Wi-Fi is identified from the fixed APEX path/hash and the
    # system_server map. Package-manager path commands are OEM-dependent and are not
    # needed for this preflight, so they are deliberately not invoked.
    wifi_package_path_result = CommandResult("wifi_package_path_not_needed", 0, "")
    wifi_package_dump = CommandResult("wifi_package_dump_not_needed", 0, "")
    wifi_jar_metadata_result = choose_root_shell(
        runner,
        "wifi_jar_metadata",
        "for p in /apex/com.android.wifi/javalib/service-wifi.jar /apex/com.android.wifi/javalib/framework-wifi.jar; do "
        "if [ -f \"$p\" ]; then s=$(stat -c '%s' \"$p\" 2>/dev/null); h=$(sha256sum \"$p\" 2>/dev/null | cut -d ' ' -f1); "
        "case \"$h\" in [0-9a-fA-F][0-9a-fA-F]*) echo \"$p|$s|$h\";; esac; fi; done",
        root_available,
    )
    system_server_map_result = choose_root_shell(
        runner,
        "system_server_wifi_map",
        "p=$(pidof system_server 2>/dev/null | cut -d ' ' -f1); "
        "if [ -z \"$p\" ]; then echo UNKNOWN_NO_PID; "
        "elif grep -qE 'com[.]android[.]wifi|service-wifi[.]jar' /proc/$p/maps 2>/dev/null; then echo YES; "
        "else rc=$?; if [ $rc -eq 1 ]; then echo NO; else echo UNKNOWN_PERMISSION; fi; fi",
        root_available,
    )

    service_list_result = choose_root_shell(
        runner,
        "binder_service_list",
        "service list 2>/dev/null || true",
        root_available,
    )
    # hwservicemanager is not a stable shell command on this XOS build. lshal and
    # service-list evidence are sufficient; do not invoke an optional command.
    hw_manager_result = CommandResult("hwservicemanager_list_not_needed", 0, "")
    lshal_result = choose_root_shell(
        runner,
        "lshal_neat",
        "lshal --neat 2>/dev/null || true",
        root_available,
    )
    vintf_result = choose_root_shell(
        runner,
        "vintf_wifi_entries",
        "for f in /vendor/etc/vintf/manifest*.xml /odm/etc/vintf/manifest*.xml "
        "/system/etc/vintf/manifest*.xml /system_ext/etc/vintf/manifest*.xml; do "
        "[ -f \"$f\" ] || continue; echo FILE=$f; "
        "grep -iE 'android[.]hardware[.](wifi|supplicant|hostapd)|<version>|<fqname>' \"$f\" 2>/dev/null; "
        "done || true",
        root_available,
    )
    wifi_props_result = choose_root_shell(
        runner,
        "wifi_driver_properties",
        "getprop | grep -iE '^\\[(?:vendor[.]?(?:wifi|wlan)|persist[.]vendor[.](?:wifi|wlan)|wlan[.]))' || true",
        root_available,
    )

    interfaces_result = choose_root_shell(
        runner,
        "wifi_interface_sysfs",
        "for d in /sys/class/net/*; do n=${d##*/}; case \"$n\" in wlan*|wifi*|p2p*|ap*|eth*) "
        "s=$(cat \"$d/operstate\" 2>/dev/null); c=$(cat \"$d/carrier\" 2>/dev/null); "
        "m=$(cat \"$d/mtu\" 2>/dev/null); a=$(cat \"$d/address\" 2>/dev/null); "
        "r=$(readlink -f \"$d/device/driver\" 2>/dev/null); echo \"$n|$s|$c|$m|$a|${r##*/}\";; esac; done",
        root_available,
    )
    # XOS 14.5 does not expose a guaranteed iw binary. Sysfs and ethtool metadata
    # are used instead; no optional iw command is invoked.
    iw_result = CommandResult("iw_device_interfaces_not_needed", 0, "")
    ethtool_result = choose_root_shell(
        runner,
        "ethtool_driver_info",
        "for d in /sys/class/net/wlan* /sys/class/net/wifi*; do [ -d \"$d\" ] || continue; "
        "n=${d##*/}; echo IF=$n; ethtool -i \"$n\" 2>/dev/null || true; done",
        root_available,
    )
    # dumpsys wifi is the stable read-only status source. Do not call cmd wifi
    # status because OEM WifiShellCommand variants may reject it.
    wifi_status_result = CommandResult("wifi_cmd_status_not_needed", 0, "")
    wifi_dump_result = choose_root_shell(
        runner,
        "wifi_service_dump",
        "dumpsys wifi 2>/dev/null || true",
        root_available,
    )

    # Settings shell access is OEM/permission dependent. Derive only safe state
    # signals from the already captured dumpsys wifi output; no settings command is run.
    settings_results: dict[str, CommandResult] = {}

    connectivity_dump_result = choose_root_shell(
        runner,
        "connectivity_dump",
        "dumpsys connectivity 2>/dev/null || true",
        root_available,
    )
    # Package variants differ across AOSP, XOS and Google NetworkStack builds.
    # One guarded package-list read is more portable than repeated pm path calls.
    package_list_result = choose_root_shell(
        runner,
        "candidate_package_list",
        "pm list packages 2>/dev/null || true",
        root_available,
    )
    candidate_packages = parse_candidate_packages(package_list_result.stdout)
    networkstack_paths: dict[str, list[str]] = {
        package: []
        for package, present in candidate_packages.items()
        if "networkstack" in package
    }
    networkstack_dumps: dict[str, dict[str, str | int | None]] = {
        package: {}
        for package in networkstack_paths
    }

    dhcp_properties = sorted(
        key for key in presence_only_properties if re.search(r"dhcp|hostname", key, re.IGNORECASE)
    )
    processes_result = choose_root_shell(
        runner,
        "relevant_processes",
        "ps -A 2>/dev/null || true",
        root_available,
    )

    fixed_files_result = choose_root_shell(
        runner,
        "wifi_config_store_metadata",
        "for p in /data/misc/apexdata/com.android.wifi/WifiConfigStore.xml "
        "/data/misc/wifi/WifiConfigStore.xml /data/misc/wifi/WifiConfigStore.xml.bak; do "
        "if [ -f \"$p\" ]; then s=$(stat -c '%s' \"$p\" 2>/dev/null); "
        "h=$(sha256sum \"$p\" 2>/dev/null | cut -d ' ' -f1); "
        "case \"$h\" in [0-9a-fA-F]*) echo \"$p|$s|$h\";; esac; fi; done",
        root_available,
    )

    runtime_log_result = parse_runtime_logs(args.runtime_log or [])

    package_paths = parse_package_paths(wifi_package_path_result.stdout)
    jar_metadata = parse_wifi_jar_metadata(wifi_jar_metadata_result.stdout)
    map_status = parse_system_server_map(system_server_map_result.stdout)
    service_tokens = parse_relevant_service_tokens(service_list_result.stdout)
    hw_tokens = parse_relevant_service_tokens(lshal_result.stdout)
    vintf = parse_vintf(vintf_result.stdout)
    interface_rows = parse_interface_rows(interfaces_result.stdout)
    iw_interfaces = []
    ethtool = parse_ethtool(ethtool_result.stdout)
    wifi_dump_signals = count_signals(wifi_dump_result.stdout)
    connectivity_signals = count_signals(connectivity_dump_result.stdout)
    settings = derive_wifi_settings(wifi_dump_result.stdout)
    process_names = parse_process_names(processes_result.stdout)
    fixed_file_metadata = parse_fixed_file_metadata(fixed_files_result.stdout)

    hal_sources = (service_list_result, hw_manager_result, lshal_result, vintf_result)
    hal_classification = hal_status(service_tokens, hw_tokens, vintf, hal_sources)
    framework_classification = framework_status(
        package_paths, jar_metadata, wifi_package_dump, map_status)

    package_presence = {
        package: candidate_packages.get(package, False)
        for package in networkstack_paths
    }
    dhcp_text = connectivity_dump_result.stdout + "\n" + wifi_dump_result.stdout
    dhcp_path_signals = {
        "networkstack_package_present": any(package_presence.values()),
        "networkstack_process_observed": "networkstack" in process_names,
        "dhcp_text_observed": bool(re.search(r"\bdhcp\b|DhcpResults|DhcpClient", dhcp_text, re.IGNORECASE)),
        "hostname_field_observed": bool(re.search(r"hostname|host_name", dhcp_text, re.IGNORECASE))
        or bool(dhcp_properties),
        "option_12_text_observed": bool(re.search(r"option\s*12|option12", dhcp_text, re.IGNORECASE)),
        "outbound_packet_capture_performed": False,
    }

    report: dict[str, object] = {
        "schema": "android14-wifi-read-only-preflight/v2",
        "tool_version": TOOL_VERSION,
        "collected_at_utc": datetime.now(timezone.utc).isoformat(),
        "device_identity": {
            "collection_backend": "TERMUX_LOCAL_ROOT" if args.termux else "ADB",
            "adb_serial_sha256": (
                None if args.termux else digest(serial_result.stdout)
            ),
            "raw_serial_emitted": False,
        },
        "read_only_boundary": {
            "device_write_commands_issued": [],
            "network_mutation_commands_issued": [],
            "install_reboot_reconnect_dhcp_mutation_performed": False,
            "javalib_jar_or_dex_content_inspected": False,
            "raw_identity_or_profile_values_emitted": False,
            "local_report_write_only": True,
        },
        "adb_access": {
            "state": "READY" if state.ok else "NOT_READY",
            "public_uid": parse_uid(public_id.stdout),
            "root_read_access": "AVAILABLE" if root_available else "UNAVAILABLE_OR_DENIED",
            "selinux_enforcement": clean_scalar(
                choose_root_shell(
                    runner,
                    "selinux_mode",
                    "getenforce 2>/dev/null || true",
                    root_available,
                ).stdout
            ) or "UNKNOWN",
        },
        "runtime_properties": props,
        "platform_profile": platform_profile,
        "presence_only_properties": presence_only_properties,
        "framework": {
            "classification": framework_classification,
            "package_paths": [redact_package_path(path) for path in package_paths],
            "package_metadata": parse_package_metadata(wifi_package_dump.stdout),
            "device_jar_metadata": jar_metadata,
            "service_wifi_jar_content_inspected": False,
            "system_server_map_evidence": map_status,
            "classloader_evidence_from_runtime_log": runtime_log_result.get("target_loader_path_basename"),
        },
        "wifi_hal": {
            "classification": hal_classification,
            "binder_relevant_tokens": service_tokens,
            "hwservicemanager_relevant_tokens": hw_tokens,
            "surface_style": classify_hal_surfaces(
                service_list_result.stdout
                + "\n"
                + lshal_result.stdout
                + "\n"
                + vintf_result.stdout
            ),
            "vintf": vintf,
            "driver_property_keys_only": sorted(
                key for key in parse_getprop(wifi_props_result.stdout)[1]
                if re.search(r"wifi|wlan|driver", key, re.IGNORECASE)
            ),
        },
        "interfaces": {
            "rows": interface_rows,
            "iw_interfaces": iw_interfaces,
            "ethtool_driver_metadata": ethtool,
            "raw_mac_values_emitted": False,
            "custom_mac_acceptance": "UNKNOWN_UNTESTED",
            "driver_custom_mac": "UNKNOWN_UNTESTED",
        },
        "wifi_framework": {
            "cmd_status_observed": output_present(wifi_status_result),
            "dump_available": output_present(wifi_dump_result),
            "dump_signal_counts_only": wifi_dump_signals,
            "settings_read_only": settings,
            "saved_mapping_artifacts": fixed_file_metadata,
            "stored_randomized_mapping_values_emitted": False,
            "mapping_overwrite_by_this_script": False,
            "mapping_consistency": "NOT_TESTED",
            "unmatched_network_passthrough": "NOT_TESTED",
        },
        "dhcp_and_hostname": {
            "candidate_package_presence": candidate_packages,
            "networkstack_packages": {
                package: {
                    "present": package_presence[package],
                    "paths": [redact_package_path(path) for path in networkstack_paths[package]],
                    "metadata": networkstack_dumps[package],
                }
                for package in networkstack_paths
            },
            "relevant_processes": process_names,
            "property_keys_only": dhcp_properties,
            "connectivity_signal_counts_only": connectivity_signals,
            "path_signals": dhcp_path_signals,
            "dhcp_option_12_path": "UNVERIFIED",
            "custom_hostname_transmission": "NOT_TESTED",
            "router_receipt": "NOT_TESTED",
        },
        "lsposed_runtime": {
            "target_module_package": "dev.arena.wifinoop",
            "target_module_package_present": candidate_packages.get(
                "dev.arena.wifinoop",
                False,
            ),
            "relevant_processes": process_names,
            "runtime_log_evidence": runtime_log_result,
            "scope_from_runtime_log": runtime_log_result.get("system_scope_observed", "UNKNOWN"),
        },
        "classification": {
            "FRAMEWORK_PATH": framework_classification,
            "WIFI_HAL_PRESENT": hal_classification,
            "DRIVER_CUSTOM_MAC": "UNKNOWN_UNTESTED",
            "DHCP_OPTION_12_PATH": "UNVERIFIED",
            "ROUTER_RECEIPT": "NOT_TESTED",
            "SYSTEM_BASELINE_MUTATED": "NO_BY_THIS_SCRIPT",
            "MODULE_DISABLE_RESTORE": "NOT_TESTED",
        },
        "command_statuses": make_command_statuses(runner),
    }
    return report


def markdown(report: dict[str, object]) -> str:
    classification = report.get("classification", {})
    framework = report.get("framework", {})
    hal = report.get("wifi_hal", {})
    dhcp = report.get("dhcp_and_hostname", {})
    access = report.get("adb_access", {})
    lines = [
        "# Android 14 Wi-Fi read-only capability preflight",
        "",
        f"- Schema: `{report.get('schema')}`",
        f"- Collected: `{report.get('collected_at_utc')}`",
        (
            "- Collection backend: `"
            f"{report.get('device_identity', {}).get('collection_backend')}`"
        ),
        (
            "- ADB serial digest: `"
            f"{report.get('device_identity', {}).get('adb_serial_sha256') or 'not applicable'}`"
        ),
        "",
        "## Required classification",
        "",
    ]
    for key in (
        "FRAMEWORK_PATH",
        "WIFI_HAL_PRESENT",
        "DRIVER_CUSTOM_MAC",
        "DHCP_OPTION_12_PATH",
        "ROUTER_RECEIPT",
        "SYSTEM_BASELINE_MUTATED",
        "MODULE_DISABLE_RESTORE",
    ):
        lines.append(f"- `{key}`: **{classification.get(key, 'UNKNOWN')}**")
    lines.extend([
        "",
        "## Read-only boundary",
        "",
        "- Device write commands: `[]`",
        "- Network mutation/reconnect/DHCP mutation: `false`",
        "- JAR/Dex content inspected by this collector: `false`",
        "- Raw identity/profile values emitted: `false`",
        "",
        "## Framework and HAL evidence",
        "",
        f"- Platform profile: `{report.get('platform_profile', {}).get('expected_profile')}`",
        f"- Android 14 check: `{report.get('platform_profile', {}).get('android14')}`",
        f"- XOS 14.5 check: `{report.get('platform_profile', {}).get('xos14_5')}`",
        f"- Framework path: `{framework.get('classification')}`",
        f"- Device service JAR metadata entries: `{len(framework.get('device_jar_metadata', []))}` (hash only)",
        f"- system_server map evidence: `{framework.get('system_server_map_evidence')}`",
        f"- Wi-Fi HAL: `{hal.get('classification')}`",
        f"- VINTF relevant HAL tokens: `{len(hal.get('vintf', {}).get('relevant_hal_tokens', []))}`",
        "",
        "## DHCP/hostname boundary",
        "",
        f"- DHCP path classification: `{dhcp.get('dhcp_option_12_path')}`",
        f"- Hostname transmission: `{dhcp.get('custom_hostname_transmission')}`",
        f"- Router receipt: `{dhcp.get('router_receipt')}`",
        "- A static/read-only preflight cannot prove an outbound DHCP option or router receipt.",
        "",
        "## Runtime and privacy notes",
        "",
        f"- Root read access: `{access.get('root_read_access')}`",
        "- MAC/SSID/BSSID/profile values are omitted or digested.",
        "- Existing runtime logs can be summarized with `--runtime-log`; raw lines are never copied.",
        "",
    ])
    return "\n".join(lines)


def write_download_bundle(
    report: dict[str, object],
    downloads_dir: Path,
    basename: str | None = None,
) -> tuple[Path, Path]:
    """Write the sanitized JSON report and the same JSON as a .txt file locally.

    This writes only to the local output directory. It never uses adb push and never writes
    to protected device/system state; in Termux mode the local output directory may be the
    user-visible shared Download folder.
    """
    downloads_dir = downloads_dir.expanduser()
    downloads_dir.mkdir(parents=True, exist_ok=True)

    if basename is None:
        basename = "android14_preflight_" + datetime.now(
            timezone.utc
        ).strftime("%Y%m%d_%H%M%S")

    if not re.fullmatch(r"[A-Za-z0-9_.-]{1,100}", basename):
        raise ValueError("basename must contain only letters, numbers, dot, underscore, or hyphen")

    json_text = json.dumps(
        report,
        indent=2,
        sort_keys=True,
    ) + "\n"

    json_path = downloads_dir / f"{basename}.json"
    txt_path = downloads_dir / f"{basename}.txt"

    json_path.write_text(json_text, encoding="utf-8")
    txt_path.write_text(json_text, encoding="utf-8")
    return json_path, txt_path


def default_download_dir(termux: bool) -> Path:
    if not termux:
        return Path.home() / "Downloads"

    candidates = (
        Path.home() / "storage" / "downloads",
        Path("/sdcard/Download"),
        Path("/storage/emulated/0/Download"),
    )

    for candidate in candidates:
        if candidate.is_dir():
            return candidate

    raise RuntimeError(
        "Termux shared storage is not available; run termux-setup-storage once"
    )


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(
        description=(
            "Collect sanitized Android 14 Wi-Fi capability evidence using "
            "read-only ADB or Termux-root commands."
        )
    )
    parser.add_argument("--adb", default="adb", help="adb executable (default: adb)")
    parser.add_argument("--serial", help="adb serial; it is hashed and never printed")
    parser.add_argument("--termux", action="store_true", help="run locally inside Termux without adb")
    parser.add_argument(
        "--allow-unrooted",
        action="store_true",
        help="allow Termux collection when su root is unavailable; protected reads may be UNKNOWN",
    )
    parser.add_argument("--timeout", type=float, default=12.0, help="per-command timeout in seconds")
    parser.add_argument(
        "--runtime-log",
        action="append",
        type=Path,
        help="optional existing runtime log to summarize; repeat for multiple logs",
    )
    parser.add_argument("--format", choices=("json", "md"), default="json")
    parser.add_argument("--out", type=Path, help="local output path; stdout is used when omitted")
    parser.add_argument(
        "--download",
        action="store_true",
        help=(
            "write both sanitized .json and .txt copies to the host or "
            "Termux Downloads directory"
        ),
    )
    parser.add_argument(
        "--downloads-dir",
        type=Path,
        default=None,
        help=(
            "output directory for --download; host defaults to ~/Downloads "
            "and Termux defaults to ~/storage/downloads"
        ),
    )
    parser.add_argument(
        "--basename",
        help=(
            "base filename for --download; default is a UTC timestamp "
            "based name"
        ),
    )
    return parser.parse_args(argv)


def main(argv: list[str] | None = None) -> int:
    args = parse_args(argv or sys.argv[1:])
    try:
        report = collect(args)
    except RuntimeError as exc:
        # Keep failure output sanitized and deterministic. The exception message is a fixed
        # classification, not adb stderr.
        print(f"FAIL: {exc}", file=sys.stderr)
        return 2

    rendered = (
        json.dumps(report, indent=2, sort_keys=True)
        if args.format == "json"
        else markdown(report)
    )

    if args.out:
        args.out.parent.mkdir(parents=True, exist_ok=True)
        args.out.write_text(rendered + "\n", encoding="utf-8")

    if args.download:
        try:
            downloads_dir = args.downloads_dir or default_download_dir(args.termux)
            json_path, txt_path = write_download_bundle(
                report,
                downloads_dir,
                args.basename,
            )
        except RuntimeError as exc:
            print(f"FAIL: {exc}", file=sys.stderr)
            return 2
        except ValueError:
            print("FAIL: invalid --basename", file=sys.stderr)
            return 2
        except OSError as exc:
            print(
                "FAIL: cannot write local Downloads files "
                f"({type(exc).__name__})",
                file=sys.stderr,
            )
            return 2

        print(f"JSON report: {json_path}")
        print(f"TXT report:  {txt_path}")
    elif not args.out:
        print(rendered)

    return 0


if __name__ == "__main__":
    raise SystemExit(main())
