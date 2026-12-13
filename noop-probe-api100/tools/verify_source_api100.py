#!/usr/bin/env python3
"""Static boundary checks for the API 100 read-only no-op probe."""

from __future__ import annotations

import pathlib
import re
import sys

ROOT = pathlib.Path(__file__).resolve().parents[1]
APP = ROOT / "app"
EXPECTED_ENTRY = "dev.arena.wifinoop.api100.NoOpProbe"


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
    ]
    for pattern in forbidden:
        if re.search(pattern, source):
            fail(f"forbidden source token matched: {pattern}")

    required = [
        "com.android.server.wifi.WifiConfigManager",
        "getRandomizedMacAndUpdateIfNeeded",
        "android.net.wifi.WifiConfiguration",
        "android.net.MacAddress",
        "onSystemServerLoaded",
        "getAPIVersion",
        "XposedContext base",
        "Class.forName(TARGET_CLASS, false, classLoader)",
        "getDeclaredMethod",
    ]
    for token in required:
        if token not in source:
            fail(f"required API 100/source token is absent: {token}")
    if "onSystemServerStarting" in source:
        fail("API 101 lifecycle name is present in API 100 variant")

    manifest = (APP / "src/main/AndroidManifest.xml").read_text(encoding="utf-8")
    if "uses-permission" in manifest or "INTERNET" in manifest:
        fail("manifest declares a permission; no permission is expected")

    module_prop = (APP / "src/main/resources/META-INF/xposed/module.prop").read_text(
        encoding="utf-8"
    ).splitlines()
    props = dict(line.split("=", 1) for line in module_prop if line.strip())
    for key, value in {
        "minApiVersion": "100",
        "targetApiVersion": "100",
        "staticScope": "true",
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

    build_gradle = (APP / "build.gradle").read_text(encoding="utf-8")
    if "libxposed-api-100-classes.jar" not in build_gradle:
        fail("build does not consume generated API 100 classes JAR")

    print("PASS: API 100 source, metadata, narrow scope, and no-op boundary checks")


if __name__ == "__main__":
    main()
