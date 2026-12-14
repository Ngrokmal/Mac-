#!/usr/bin/env python3
"""Sanitized, read-only analyzer for the API 101 Android runtime observation log.

The analyzer extracts only capability/signature metadata and coarse error categories. It never
executes archive contents, performs device operations, performs network I/O, or prints raw log
lines that may contain user/device data.
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

MODULE = "dev.arena.wifinoop,WifiNoOpProbe"


def read_text(paths: list[Path]) -> str:
    chunks: list[str] = []
    for path in paths:
        chunks.append(path.read_text(encoding="utf-8", errors="replace"))
    return "\n".join(chunks)


def analyze(text: str) -> dict[str, object]:
    module_loaded = bool(re.search(
        r"\[dev\.arena\.wifinoop,WifiNoOpProbe\] module_loaded\s+"
        r"process=system\s+isSystemServer=true\s+runtimeApi=(\d+)", text))
    runtime_match = re.search(
        r"\[dev\.arena\.wifinoop,WifiNoOpProbe\] module_loaded\s+"
        r"process=system\s+isSystemServer=true\s+runtimeApi=(\d+)", text)
    files = re.findall(
        r"handoff_observation remote_files status=([a-z_]+)(?: count=(\d+))?", text)
    preferences = re.findall(
        r"handoff_observation remote_preferences status=([a-z_]+)\s+"
        r"group=([^\s]+) key_count=(\d+)", text)
    resolution = re.findall(
        r"method_resolution class=([^\s]+) method=([^\s]+).*?"
        r"return=([^\s]+) parameters=([^\s]+) loaderPath=([^\s]+) exact=(true|false)",
        text,
    )

    issues: list[str] = []
    if re.search(r"LSPosedManager.*(?:403|load repo failed)", text, re.IGNORECASE):
        issues.append("LSPOSED_MANAGER_REPOSITORY_FETCH")
    if re.search(r"ClassNotFoundException.*(?:Tran|transsion)", text, re.IGNORECASE):
        issues.append("VENDOR_OPTIONAL_CLASS_MISSING")
    if re.search(r"MtkSystemServiceRegistry.*Exception", text, re.IGNORECASE):
        issues.append("VENDOR_FM_RADIO_REGISTRY")
    if re.search(r"TranCPUBooster.*NoSuchMethodError", text, re.IGNORECASE):
        issues.append("VENDOR_CPU_BOOSTER_API_MISMATCH")
    if re.search(r"FATAL EXCEPTION|system_server.*(?:crash|died)", text, re.IGNORECASE):
        issues.append("FATAL_OR_SYSTEM_SERVER_FAILURE")

    return {
        "module_loaded": module_loaded,
        "runtime_api": int(runtime_match.group(1)) if runtime_match else None,
        "remote_files": [
            {"status": status, "count": int(count) if count else None}
            for status, count in files
        ],
        "remote_preferences": [
            {"status": status, "group": group, "key_count": int(count)}
            for status, group, count in preferences
        ],
        "exact_method_resolutions": [
            {
                "class": klass,
                "method": method,
                "return": return_type,
                "parameters": parameters,
                "loader_path": loader_path,
                "exact": exact == "true",
            }
            for klass, method, return_type, parameters, loader_path, exact in resolution
        ],
        "coarse_issue_categories": sorted(set(issues)),
    }


def success(result: dict[str, object]) -> bool:
    files = result["remote_files"]
    preferences = result["remote_preferences"]
    resolutions = result["exact_method_resolutions"]
    return bool(
        result["module_loaded"]
        and any(item["status"] == "available" for item in files)
        and any(item["status"] == "available" for item in preferences)
        and any(item["exact"] is True for item in resolutions)
        and "FATAL_OR_SYSTEM_SERVER_FAILURE" not in result["coarse_issue_categories"]
    )


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("logs", nargs="+", type=Path)
    parser.add_argument("--json", action="store_true")
    args = parser.parse_args()

    try:
        result = analyze(read_text(args.logs))
    except OSError as exc:
        print(f"FAIL: cannot read log: {exc}", file=sys.stderr)
        return 2

    if args.json:
        print(json.dumps(result, sort_keys=True))
    else:
        print("module_loaded=" + str(result["module_loaded"]))
        print("runtime_api=" + str(result["runtime_api"]))
        print("remote_files=" + json.dumps(result["remote_files"], sort_keys=True))
        print("remote_preferences=" + json.dumps(result["remote_preferences"], sort_keys=True))
        print("exact_method_resolutions=" + json.dumps(
            result["exact_method_resolutions"], sort_keys=True))
        print("coarse_issue_categories=" + json.dumps(
            result["coarse_issue_categories"], sort_keys=True))
        print("read_only_observation=" + ("PASS" if success(result) else "FAIL"))
    return 0 if success(result) else 1


if __name__ == "__main__":
    raise SystemExit(main())
