#!/usr/bin/env python3
"""Static boundary checks for the read-only no-op probe source tree."""

from __future__ import annotations

import hashlib
import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "app"

EXPECTED_AAR_SHA256 = "31ef4bd9d8e783354c0706ec29e5bd421011e73d20dbb01e08e9cf2658ba6047"
EXPECTED_CLASSES_JAR_SHA256 = "2421b40ad9a0015731a1399fd547c7132ad73491a6b6864ce9c9f3d1bbf0a120"
EXPECTED_ENTRY = "dev.arena.wifinoop.NoOpProbe"


def fail(message: str) -> None:
    print(f"FAIL: {message}", file=sys.stderr)
    raise SystemExit(1)


def strip_java_comments(text: str) -> str:
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.DOTALL)
    return re.sub(r"//[^\n]*", "", text)


def main() -> None:
    java_files = sorted((APP / "src/main/java").rglob("*.java"))
    if len(java_files) != 1:
        fail(f"expected one Java entry source, found {len(java_files)}")

    source = strip_java_comments(java_files[0].read_text(encoding="utf-8"))
    forbidden = [
        r"setStaMacAddress",
        r"setMacAddress",
        r"WifiManager",
        r"WifiNative",
        r"DhcpOption",
        r"IpClient",
        r"HttpURLConnection",
        r"java\.net",
        r"Socket",
        r"NetworkRequest",
        r"setWifiEnabled",
        r"reconnect",
        r"disconnect",
        r"startScan",
        r"addNetwork",
        r"updateNetwork",
        r"removeNetwork",
        r"registerNetworkCallback",
        r"\.hook\s*\(",
        r"chain\.proceed",
        r"setAccessible",
        r"\.invoke\s*\(",
        r"\.edit\s*\(",
        r"openRemoteFile",
    ]
    for pattern in forbidden:
        if re.search(pattern, source):
            fail(f"forbidden source token matched: {pattern}")

    if "getRandomizedMacAndUpdateIfNeeded" not in source:
        fail("exact target method name is absent")
    if "com.android.server.wifi.WifiConfigManager" not in source:
        fail("exact target class name is absent")
    if "android.net.wifi.WifiConfiguration" not in source:
        fail("exact target parameter class name is absent")
    if "android.net.MacAddress" not in source:
        fail("exact target return class name is absent")
    if "Class.forName(TARGET_CLASS, false, wifiClassLoader)" not in source:
        fail("target class is not loaded with initialization disabled")
    if "PathClassLoader" not in source or "service-wifi.jar" not in source:
        fail("modular Wi-Fi service loader path is absent")
    if "postDelayed" not in source or "RESOLUTION_DELAY_MS" not in source:
        fail("deferred resolution boundary is absent")
    if "DexClassLoader" in source or "Runtime.getRuntime" in source or "ProcessBuilder" in source:
        fail("unsafe dynamic execution or dex loading token matched")
    if "getDeclaredMethod" not in source:
        fail("exact method resolution is absent")
    if "observeReadOnlyHandoffSurface" not in source:
        fail("read-only handoff observation method is absent")
    if "listRemoteFiles" not in source or "getRemotePreferences" not in source:
        fail("read-only API 101 handoff surfaces are absent")
    if "handoff_observation" not in source or "key_count" not in source:
        fail("handoff observation must log capability metadata only")

    manifest = (APP / "src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    if "uses-permission" in manifest or "INTERNET" in manifest:
        fail("manifest declares a permission; no permission is expected")

    build_gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    if "versionCode 101" not in build_gradle or 'versionName "0.1.0-api101-noop"' not in build_gradle:
        fail("API 101 application version identity is not explicit")

    strings_xml = (APP / "src/main/res/values/strings.xml").read_text(encoding="utf-8")
    if "Wi-Fi No-op Probe API 101" not in strings_xml:
        fail("API 101 application label is not explicit")

    module_prop = (APP / "src/main/resources/META-INF/xposed/module.prop").read_text(
        encoding="utf-8"
    ).splitlines()
    props = dict(line.split("=", 1) for line in module_prop if line.strip())
    for key, value in {
        "minApiVersion": "101",
        "targetApiVersion": "101",
        "staticScope": "true",
        "exceptionMode": "protective",
    }.items():
        if props.get(key) != value:
            fail(f"module.prop {key} must be {value!r}, got {props.get(key)!r}")

    scope = (APP / "src/main/resources/META-INF/xposed/scope.list").read_text(
        encoding="utf-8"
    ).split()
    if scope != ["system"]:
        fail(f"scope.list must contain exactly system, got {scope!r}")

    entry = (APP / "src/main/resources/META-INF/xposed/java_init.list").read_text(
        encoding="utf-8"
    ).split()
    if entry != [EXPECTED_ENTRY]:
        fail(f"java_init.list must contain exactly {EXPECTED_ENTRY}, got {entry!r}")

    aar = APP / "libs/libxposed-api-101.0.1.aar"
    if not aar.is_file():
        fail(f"checked-in API AAR is missing: {aar}")
    actual = hashlib.sha256(aar.read_bytes()).hexdigest()
    if actual != EXPECTED_AAR_SHA256:
        fail(f"API AAR SHA-256 mismatch: {actual}")

    classes_jar = APP / "libs/libxposed-api-101.0.1-classes.jar"
    if not classes_jar.is_file():
        fail(f"extracted API classes JAR is missing: {classes_jar}")
    classes_sha = hashlib.sha256(classes_jar.read_bytes()).hexdigest()
    if classes_sha != EXPECTED_CLASSES_JAR_SHA256:
        fail(f"API classes JAR SHA-256 mismatch: {classes_sha}")

    print("PASS: source, metadata, narrow scope, and dependency hash checks")


if __name__ == "__main__":
    main()
