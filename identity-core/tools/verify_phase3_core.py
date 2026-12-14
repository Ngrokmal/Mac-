#!/usr/bin/env python3
"""Static safety checks for the Phase 3 pure policy module."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
source = "\n".join(
    p.read_text(encoding="utf-8") for p in (ROOT / "src/main/java").rglob("*.java")
)
source = re.sub(r"/\*.*?\*/", "", source, flags=re.DOTALL)
source = re.sub(r"//[^\n]*", "", source)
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
for pattern in forbidden:
    if re.search(pattern, source, flags=re.IGNORECASE):
        raise SystemExit(f"FAIL: forbidden token {pattern}")
required = [
    "GLOBAL_KILL_SWITCH_OFF",
    "RANDOMIZED_CUSTOM",
    "DEVICE_CUSTOM",
    "UNVERIFIED_NOT_APPLIED",
    "AMBIGUOUS_MATCH",
    "READY_FOR_EXPLICIT_REVIEW",
    "RETURN_CUSTOM_MAC_REVIEW_ONLY",
    "REPLAYED_GENERATION",
    "ProfileHandoffVerifier",
    "RANDOMIZED_MAPPING_DIVERGED",
    "DEVICE_MODE_CHANGED_RANDOMIZED_MAPPING",
    "Android14CoreObservation",
    "Android14CoreGate",
    "READY_FOR_READ_ONLY_REVIEW",
    "READ_ONLY_CORE_EVIDENCE_CONSISTENT",
    "ProfileHandoffPayloadParser",
    "PAYLOAD_TOO_LARGE",
    "ShadowAdapter",
    "CUSTOM_PROFILE_CANDIDATE",
    "DhcpEvidenceEvaluator",
    "PACKET_AND_ROUTER_EVIDENCE",
    "RemoteHandoffSlotStore",
    "PAYLOAD_REJECTED",
    "handoff.slot0",
    "dev.arena.wifinoop.identity.v1",
    "RemoteHandoffEnvelopeCodec",
    "MAGIC_MISMATCH",
]
for token in required:
    if token not in source:
        raise SystemExit(f"FAIL: required policy token missing: {token}")
print("PASS: Phase 3 policy source safety checks")
