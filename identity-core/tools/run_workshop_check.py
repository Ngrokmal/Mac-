#!/usr/bin/env python3
"""Run the offline workshop check without touching a device or network.

This is intentionally a capability/boundary check, not a live MAC/DHCP test.  It reads the
sanitized preflight report and pure-Java source, then writes only sanitized pass/fail metadata.
"""
from __future__ import annotations

import argparse
import json
import re
import subprocess
import sys
from datetime import datetime, timezone
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
DEFAULT_REPORT = Path("/home/user/uploads/android14_preflight_20261214_042432.txt")
DEFAULT_JSON = ROOT / "WORKSHOP_BEHAVIORAL_CHECK.json"
DEFAULT_MARKDOWN = ROOT / "WORKSHOP_BEHAVIORAL_CHECK.md"


def strip_comments(text: str) -> str:
    text = re.sub(r"/\*.*?\*/", "", text, flags=re.DOTALL)
    return re.sub(r"//[^\n]*", "", text)


def check(results: dict[str, dict[str, object]], name: str, passed: bool, detail: str) -> None:
    results[name] = {"status": "PASS" if passed else "FAIL", "detail": detail}


def load_report(path: Path) -> dict[str, object] | None:
    if not path.is_file():
        return None
    with path.open("r", encoding="utf-8") as handle:
        value = json.load(handle)
    if not isinstance(value, dict):
        raise ValueError("report root is not an object")
    return value


def run_static_verifier() -> tuple[bool, str]:
    verifier = ROOT / "tools" / "verify_phase3_core.py"
    completed = subprocess.run(
        [sys.executable, str(verifier)],
        cwd=ROOT.parent,
        check=False,
        capture_output=True,
        text=True,
    )
    output = (completed.stdout + completed.stderr).strip().splitlines()
    detail = output[-1] if output else "no verifier output"
    return completed.returncode == 0, detail


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--report", type=Path, default=DEFAULT_REPORT)
    parser.add_argument("--json", type=Path, default=DEFAULT_JSON)
    parser.add_argument("--markdown", type=Path, default=DEFAULT_MARKDOWN)
    args = parser.parse_args()

    results: dict[str, dict[str, object]] = {}
    report = load_report(args.report)
    check(results, "sanitized_report_available", report is not None,
          "latest uploaded report was readable" if report is not None else "report not found")

    if report is not None:
        statuses = report.get("command_statuses", [])
        all_ok = isinstance(statuses, list) and all(
            isinstance(item, dict) and item.get("status") == "ok" for item in statuses
        )
        check(results, "all_collector_commands_ok", all_ok,
              f"{len(statuses) if isinstance(statuses, list) else 0} command status records")

        adb = report.get("adb_access", {})
        classification = report.get("classification", {})
        profile = report.get("platform_profile", {})
        boundary = report.get("read_only_boundary", {})
        identity = report.get("device_identity", {})
        hal = report.get("wifi_hal", {})
        interfaces = report.get("interfaces", {})
        check(results, "android14_confirmed", profile.get("android14") == "CONFIRMED",
              "Android 14 classification is confirmed")
        check(results, "root_read_available", adb.get("root_read_access") == "AVAILABLE",
              "root read access is available")
        check(results, "framework_and_hal_evidence", (
            classification.get("FRAMEWORK_PATH") == "READY"
            and classification.get("WIFI_HAL_PRESENT") == "YES"
            and hal.get("classification") == "YES"
        ), "framework path and Wi-Fi HAL are present")
        check(results, "mutation_boundary_clean", (
            boundary.get("device_write_commands_issued") == []
            and boundary.get("network_mutation_commands_issued") == []
            and boundary.get("install_reboot_reconnect_dhcp_mutation_performed") is False
            and boundary.get("raw_identity_or_profile_values_emitted") is False
        ), "no device/network mutation or raw identity emission reported")
        check(results, "sanitized_identity", (
            identity.get("raw_serial_emitted") is False
            and interfaces.get("raw_mac_values_emitted") is False
        ), "serial and MAC values are not emitted")

    java_files = sorted((ROOT / "src" / "main" / "java").rglob("*.java"))
    source = strip_comments("\n".join(path.read_text(encoding="utf-8") for path in java_files))
    forbidden = [
        r"Method\.invoke",
        r"setAccessible",
        r"WifiManager",
        r"WifiNative",
        r"setStaMacAddress",
        r"DhcpOption",
        r"java\.net",
        r"ProcessBuilder",
        r"Runtime\.getRuntime",
        r"ip link",
        r"/sys/class/net",
    ]
    found = [pattern for pattern in forbidden if re.search(pattern, source, flags=re.IGNORECASE)]
    check(results, "pure_java_live_boundary", not found,
          "no Android/Wi-Fi/network writer tokens in identity-core"
          if not found else "forbidden tokens found: " + ", ".join(found))

    required_tokens = [
        "GLOBAL_KILL_SWITCH_OFF",
        "DEVICE_CUSTOM",
        "UNVERIFIED_NOT_APPLIED",
        "AMBIGUOUS_MATCH",
        "REPLAYED_GENERATION",
        "RANDOMIZED_MAPPING_DIVERGED",
        "DEVICE_MODE_CHANGED_RANDOMIZED_MAPPING",
    ]
    missing = [token for token in required_tokens if token not in source]
    check(results, "fail_closed_policy_tokens", not missing,
          "policy and mapping fail-closed tokens are present"
          if not missing else "missing tokens: " + ", ".join(missing))

    static_ok, static_detail = run_static_verifier()
    check(results, "static_policy_verifier", static_ok, static_detail)

    test_files = sorted((ROOT / "src" / "test" / "java").rglob("*Test.java"))
    check(results, "offline_test_inventory", bool(test_files),
          f"{len(test_files)} JUnit test classes are present; live tests were not invoked")

    overall = all(item["status"] == "PASS" for item in results.values())
    outcome = {
        "schema": "identity-core-workshop-check/v1",
        "collected_at_utc": datetime.now(timezone.utc).isoformat(),
        "overall": "PASS" if overall else "FAIL",
        "live_behavioral_test": "NOT_RUN_BY_DESIGN",
        "live_behavioral_test_reason": (
            "The repository has no authenticated writer or live hook; identity-core is pure and "
            "the approved boundary forbids device/network mutation."
        ),
        "router_packet_capture": "NOT_AVAILABLE_IN_WORKSPACE",
        "xos14_5": "NOT_EXPLICITLY_IDENTIFIED_IN_UPLOADED_REPORT",
        "checks": results,
    }

    args.json.parent.mkdir(parents=True, exist_ok=True)
    args.json.write_text(json.dumps(outcome, indent=2, sort_keys=True) + "\n", encoding="utf-8")

    lines = [
        "# Offline workshop behavioral check",
        "",
        f"- Overall: **{outcome['overall']}**",
        "- Live MAC/DHCP test: **NOT RUN BY DESIGN**",
        "- Router packet capture: **NOT AVAILABLE IN WORKSPACE**",
        "- Device/network mutation performed by this check: **NO**",
        "",
        "## What was checked",
        "",
    ]
    for name, item in results.items():
        lines.append(f"- `{name}`: **{item['status']}** — {item['detail']}")
    lines += [
        "",
        "## Decision",
        "",
        "The offline lab confirms the preflight evidence and the fail-closed policy boundary. It "
        "does not claim that a custom MAC reached the interface or that DHCP option 12 reached a "
        "router. The current source intentionally has no profile writer, hook installation, target "
        "invocation, Wi-Fi operation, or network capture path.",
        "",
        "A live MAC plus DHCP-hostname experiment therefore remains blocked until a separately "
        "approved adapter and authenticated profile channel exist. No extra Termux command is "
        "required or issued by this workshop check.",
        "",
    ]
    args.markdown.parent.mkdir(parents=True, exist_ok=True)
    args.markdown.write_text("\n".join(lines), encoding="utf-8")
    print(f"JSON report: {args.json}")
    print(f"Markdown report: {args.markdown}")
    print(f"overall={outcome['overall']}")
    return 0 if overall else 1


if __name__ == "__main__":
    raise SystemExit(main())
