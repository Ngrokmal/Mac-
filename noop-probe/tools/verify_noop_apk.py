#!/usr/bin/env python3
"""Review the built APK without installing or executing it."""

from __future__ import annotations

import hashlib
import pathlib
import sys
import zipfile

EXPECTED_ENTRY_DOT = b"dev.arena.wifinoop.NoOpProbe"
EXPECTED_ENTRY_DESCRIPTOR = b"dev/arena/wifinoop/NoOpProbe"
EXPECTED_AAR_SHA256 = "31ef4bd9d8e783354c0706ec29e5bd421011e73d20dbb01e08e9cf2658ba6047"
EXPECTED_CLASSES_JAR_SHA256 = "2421b40ad9a0015731a1399fd547c7132ad73491a6b6864ce9c9f3d1bbf0a120"
REQUIRED = {
    "META-INF/xposed/module.prop",
    "META-INF/xposed/scope.list",
    "META-INF/xposed/java_init.list",
}
FORBIDDEN_DEX_TOKENS = [
    b"setStaMacAddress",
    b"setMacAddress",
    b"WifiManager",
    b"WifiNative",
    b"DhcpOption",
    b"IpClient",
    b"HttpURLConnection",
    b"java.net",
    b"Socket",
    b"NetworkRequest",
    b"setWifiEnabled",
    b"startScan",
    b"addNetwork",
    b"updateNetwork",
    b"removeNetwork",
    b"registerNetworkCallback",
    b"chain.proceed",
]


def fail(message: str) -> None:
    print(f"FAIL: {message}", file=sys.stderr)
    raise SystemExit(1)


def main() -> None:
    if len(sys.argv) != 2:
        fail("usage: verify_noop_apk.py path/to/app-debug.apk")
    apk = pathlib.Path(sys.argv[1])
    if not apk.is_file():
        fail(f"APK does not exist: {apk}")

    apk_sha = hashlib.sha256(apk.read_bytes()).hexdigest()
    with zipfile.ZipFile(apk) as zf:
        names = set(zf.namelist())
        missing = REQUIRED - names
        if missing:
            fail(f"missing Xposed metadata files: {sorted(missing)}")

        module_prop = zf.read("META-INF/xposed/module.prop").decode("utf-8")
        expected_props = (
            "minApiVersion=101\n"
            "targetApiVersion=101\n"
            "staticScope=true\n"
            "exceptionMode=protective\n"
        )
        if module_prop != expected_props:
            fail(f"module.prop mismatch: {module_prop!r}")

        scope = zf.read("META-INF/xposed/scope.list").decode("utf-8").split()
        if scope != ["system"]:
            fail(f"scope.list mismatch: {scope!r}")

        entry = zf.read("META-INF/xposed/java_init.list").decode("utf-8").split()
        if entry != [EXPECTED_ENTRY_DOT.decode("ascii")]:
            fail(f"java_init.list mismatch: {entry!r}")

        dex_names = sorted(n for n in names if n.startswith("classes") and n.endswith(".dex"))
        if not dex_names:
            fail("no classes.dex file found")
        dex = b"".join(zf.read(n) for n in dex_names)
        if EXPECTED_ENTRY_DOT not in dex and EXPECTED_ENTRY_DESCRIPTOR not in dex:
            fail("entry class name/descriptor is absent from DEX")
        for token in FORBIDDEN_DEX_TOKENS:
            if token in dex:
                fail(f"forbidden DEX token found: {token.decode('ascii')}")

        all_bytes = b"".join(zf.read(n) for n in names if not n.endswith(".SF"))
        if b"android.permission.INTERNET" in all_bytes:
            fail("INTERNET permission string found in APK")
        if any(n.startswith("lib/") for n in names):
            fail("native library found; no native code is expected")

    libs = pathlib.Path(__file__).resolve().parents[1] / "app/libs"
    aar = libs / "libxposed-api-101.0.1.aar"
    classes_jar = libs / "libxposed-api-101.0.1-classes.jar"
    aar_note = "not found"
    classes_note = "not found"
    if aar.is_file():
        aar_note = hashlib.sha256(aar.read_bytes()).hexdigest()
        if aar_note != EXPECTED_AAR_SHA256:
            fail(f"checked-in API AAR SHA-256 mismatch: {aar_note}")
    if classes_jar.is_file():
        classes_note = hashlib.sha256(classes_jar.read_bytes()).hexdigest()
        if classes_note != EXPECTED_CLASSES_JAR_SHA256:
            fail(f"checked-in API classes JAR SHA-256 mismatch: {classes_note}")

    print(f"PASS: APK review; sha256={apk_sha}")
    print(f"metadata={sorted(REQUIRED)}")
    print("scope=['system'] entry=['dev.arena.wifinoop.NoOpProbe']")
    print(f"dex_files={dex_names} api_aar_sha256={aar_note} api_classes_sha256={classes_note}")
    print("no mutation/network/native-library tokens detected")


if __name__ == "__main__":
    main()
