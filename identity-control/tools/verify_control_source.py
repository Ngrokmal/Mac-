#!/usr/bin/env python3
"""Static safety checks for the separate control-side shadow APK."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
app = ROOT / "app"
source = "\n".join(p.read_text(encoding="utf-8") for p in app.rglob("*.java"))
gradle = (app / "build.gradle").read_text(encoding="utf-8")

required = [
    'io.github.libxposed:service:101.0.0',
    'buildConfigField "boolean", "WRITER_ARMED", "false"',
    'XposedServiceHelper.registerListener',
    'no_remote_write_performed=true',
    'RemoteHandoffEnvelopeCodec',
]
for token in required:
    if token not in source + "\n" + gradle:
        raise SystemExit(f"FAIL: required control token missing: {token}")

main = (app / "src/main/java/dev/arena/wifinoop/control/MainActivity.java").read_text(
    encoding="utf-8"
)
if ".publish(" in main or "openRemoteFile(" in main or ".edit()" in main:
    raise SystemExit("FAIL: launcher capability screen contains a writer operation")

forbidden = [
    r"HookBuilder",
    r"\.hook\(",
    r"getInvoker",
    r"Method\.invoke",
    r"setAccessible",
    r"ip link",
    r"settings put",
    r"setprop",
    r"WifiNative",
    r"DhcpClient",
    r"java\.net",
]
for pattern in forbidden:
    if re.search(pattern, source, flags=re.IGNORECASE):
        raise SystemExit(f"FAIL: forbidden control token {pattern}")

print("PASS: control APK source is separate, default-disarmed, and capability-only")
