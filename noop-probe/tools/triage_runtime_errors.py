#!/usr/bin/env python3
"""Read-only root-cause triage for an Android/LSPosed runtime capture.

This tool deliberately reports categories and counts only. It never executes archive contents,
performs device operations, changes SELinux/network state, or prints raw log lines, fingerprints,
SSIDs, MAC addresses, profile values, or credentials.
"""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path


def read(path: Path | None) -> str:
    return "" if path is None else path.read_text(encoding="utf-8", errors="replace")


def count(pattern: str, text: str, flags: int = re.IGNORECASE) -> int:
    return len(re.findall(pattern, text, flags))


def props(text: str) -> dict[str, str]:
    result: dict[str, str] = {}
    for key, value in re.findall(r"^\[([^]]+)\]: \[([^]]*)\]$", text, re.MULTILINE):
        if key in {
            "ro.build.version.sdk",
            "ro.build.version.release",
            "ro.vendor.api_level",
            "ro.vendor.build.version.sdk",
            "ro.vndk.version",
            "ro.product.first_api_level",
        }:
            result[key] = value
    return result


def triage(verbose: str, full: str, prop_text: str) -> dict[str, object]:
    all_text = verbose + "\n" + full
    module_loaded = bool(re.search(
        r"\[dev\.arena\.wifinoop,WifiNoOpProbe\] module_loaded\s+"
        r"process=system\s+isSystemServer=true\s+runtimeApi=101", all_text))
    files_available = bool(re.search(
        r"handoff_observation remote_files status=available count=\d+", all_text))
    preferences_available = bool(re.search(
        r"handoff_observation remote_preferences status=available\s+"
        r"group=dev\.arena\.wifinoop\.identity\.v1 key_count=\d+", all_text))
    exact_resolution = bool(re.search(
        r"method_resolution class=com\.android\.server\.wifi\.WifiConfigManager\s+"
        r"method=getRandomizedMacAndUpdateIfNeeded.*exact=true", all_text))
    module_error = bool(re.search(
        r"\[dev\.arena\.wifinoop,WifiNoOpProbe\].*"
        r"(?:\bE/|Exception|NoSuchMethod|VerifyError|failed|denied|unsupported)", all_text,
        re.IGNORECASE,
    ))

    version = props(prop_text)
    version_skew = (
        version.get("ro.build.version.sdk") == "34"
        and version.get("ro.vendor.build.version.sdk") not in (None, "34")
    )

    categories = {
        "module": {
            "owner": "this project",
            "status": "PASS" if (
                module_loaded and files_available and preferences_available
                and exact_resolution and not module_error
            ) else "FAIL",
            "module_loaded": module_loaded,
            "handoff_files_available": files_available,
            "handoff_preferences_available": preferences_available,
            "exact_target_resolution": exact_resolution,
            "module_error_line_found": module_error,
            "root_cause": "No module-specific error evidence in this capture."
            if not module_error else "Module-tagged error requires source review.",
        },
        "lsposed_manager_repository": {
            "owner": "third-party LSPosed Manager",
            "count": count(r"LSPosedManager.*(?:403|Failed to load repo|load repo failed)", verbose),
            "root_cause": "Remote repository endpoint returns HTTP 403; unrelated to the system-scope probe.",
            "fix_boundary": "Manager/repository configuration or server-side access; not this APK.",
        },
        "vendor_framework_abi": {
            "owner": "OEM/vendor component",
            "count": count(r"TranCPUBooster.*(?:NoSuchMethodError|setAppTransitionRunning)", full),
            "root_cause": "TranCPUBooster expects WindowManagerService.setAppTransitionRunning(boolean), absent from the loaded services.jar.",
            "fix_boundary": "Matching OEM system/vendor OTA or vendor-supported feature update; do not patch services.jar or add a broad hook.",
        },
        "selinux_vendor_policy": {
            "owner": "device/vendor SELinux policy",
            "count": count(r"avc:\s+denied", full),
            "root_cause": "Enforcing SELinux rejects accesses between vendor/system domains, labels, services, sysfs, or properties.",
            "fix_boundary": "Vendor/device sepolicy and correct object labels in firmware; not an app/module permission problem.",
        },
        "vendor_optional_classes_and_services": {
            "owner": "OEM/vendor framework integration",
            "count": count(r"(?:ClassNotFoundException|MtkSystemServiceRegistry.*Exception|No service published for:)", all_text),
            "root_cause": "Optional vendor classes/services are absent, not published, or built against a different framework integration.",
            "fix_boundary": "OEM/vendor image, feature manifest, or OTA; not the Wi-Fi handoff observer.",
        },
        "radio_modem_stack": {
            "owner": "MediaTek radio/modem/vendor stack",
            "count": count(r"(?:E\s+RILC|E\s+RILJ|E\s+RILMUXD|E\s+MTKSST|E\s+SMSVC)", full),
            "root_cause": "RIL response/OEM hook/telephony-state errors are outside the Wi-Fi module path.",
            "fix_boundary": "Baseband/vendor firmware, SIM/carrier state, or OEM OTA; not this APK.",
        },
        "surfaceflinger_cpu_policy": {
            "owner": "OEM SurfaceFlinger/vendor CPU policy",
            "count": count(r"SfCpu.*sched_setaffinity.*fail", full),
            "root_cause": "Vendor CPU affinity request is rejected by the available CPU/policy configuration.",
            "fix_boundary": "OEM kernel/vendor performance configuration; not this module.",
        },
        "other_app_or_vendor_noise": {
            "owner": "other system/vendor/apps",
            "count": count(r"(?:Finsky|OemNetd|undefined symbol|file does not exist|HardwareBuffer\.close)", full),
            "root_cause": "Independent app/vendor warnings or transient resource/capability failures.",
            "fix_boundary": "Separate component owner; changing this module would not fix them.",
        },
    }

    return {
        "runtime_properties": version,
        "vendor_framework_version_skew_evidence": version_skew,
        "fatal_or_system_server_death": bool(re.search(
            r"FATAL EXCEPTION|system_server.*(?:crash|died)", all_text, re.IGNORECASE)),
        "categories": categories,
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--verbose", type=Path, required=True)
    parser.add_argument("--full", type=Path, required=True)
    parser.add_argument("--props", type=Path, required=True)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()
    result = triage(read(args.verbose), read(args.full), read(args.props))
    if args.json:
        print(json.dumps(result, sort_keys=True))
    else:
        print("fatal_or_system_server_death=" + str(result["fatal_or_system_server_death"]))
        print("vendor_framework_version_skew_evidence=" + str(
            result["vendor_framework_version_skew_evidence"]))
        print("runtime_properties=" + json.dumps(result["runtime_properties"], sort_keys=True))
        for name, category in result["categories"].items():
            print(name + "=" + json.dumps(category, sort_keys=True))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
