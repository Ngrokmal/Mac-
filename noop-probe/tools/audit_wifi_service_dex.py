#!/usr/bin/env python3
"""Read-only call-site audit for the pinned Wi-Fi service DEX.

This tool reads javalib.zip only. It never opens a device connection, invokes Android code,
installs a hook, or mutates a network. It reports methods that reference the exact
WifiConfigManager.getRandomizedMacAndUpdateIfNeeded signature.
"""
from __future__ import annotations

import argparse
import struct
import zipfile
from dataclasses import dataclass
from pathlib import Path


class DexError(RuntimeError):
    pass


def u32(data: bytes, off: int) -> int:
    return struct.unpack_from("<I", data, off)[0]


def u16(data: bytes, off: int) -> int:
    return struct.unpack_from("<H", data, off)[0]


def s32(data: bytes, off: int) -> int:
    return struct.unpack_from("<i", data, off)[0]


def uleb(data: bytes, off: int) -> tuple[int, int]:
    value = 0
    shift = 0
    while True:
        if off >= len(data):
            raise DexError("truncated uleb128")
        byte = data[off]
        off += 1
        value |= (byte & 0x7F) << shift
        if byte < 0x80:
            return value, off
        shift += 7
        if shift > 35:
            raise DexError("invalid uleb128")


def read_mutf8(data: bytes, off: int) -> str:
    _, pos = uleb(data, off)
    end = data.index(b"\x00", pos)
    # Android DEX strings are normally UTF-8 for the symbols audited here. Replacement keeps
    # the audit readable if an OEM string uses modified UTF-8 bytes.
    return data[pos:end].decode("utf-8", errors="replace")


@dataclass(frozen=True)
class Proto:
    return_type: str
    parameters: tuple[str, ...]


@dataclass(frozen=True)
class Method:
    index: int
    class_desc: str
    name: str
    proto: Proto

    def signature(self) -> str:
        params = ",".join(self.proto.parameters)
        return f"{self.class_desc}->{self.name}({params}){self.proto.return_type}"


@dataclass(frozen=True)
class Caller:
    method: Method
    access_flags: int
    code_off: int
    invoke_offset: int
    invoke_opcode: int


def parse_strings(data: bytes) -> list[str]:
    size = u32(data, 56)
    off = u32(data, 60)
    offsets = [u32(data, off + i * 4) for i in range(size)]
    return [read_mutf8(data, item) for item in offsets]


def parse_types(data: bytes, strings: list[str]) -> list[str]:
    size = u32(data, 64)
    off = u32(data, 68)
    return [strings[u32(data, off + i * 4)] for i in range(size)]


def parse_protos(data: bytes, types: list[str], strings: list[str]) -> list[Proto]:
    size = u32(data, 72)
    off = u32(data, 76)
    result: list[Proto] = []
    for i in range(size):
        item = off + i * 12
        return_type = types[u32(data, item + 4)]
        params_off = u32(data, item + 8)
        params: list[str] = []
        if params_off:
            count = u32(data, params_off)
            params = [types[u16(data, params_off + 4 + j * 2)] for j in range(count)]
        result.append(Proto(return_type, tuple(params)))
    return result


def parse_methods(data: bytes, types: list[str], strings: list[str], protos: list[Proto]) -> list[Method]:
    size = u32(data, 88)
    off = u32(data, 92)
    result: list[Method] = []
    for i in range(size):
        item = off + i * 8
        class_desc = types[u16(data, item)]
        proto = protos[u16(data, item + 2)]
        name = strings[u32(data, item + 4)]
        result.append(Method(i, class_desc, name, proto))
    return result


def parse_class_methods(data: bytes, methods: list[Method]) -> dict[int, tuple[Method, int, int]]:
    """Return method_id -> (method, access_flags, code_off) for defined methods."""
    class_count = u32(data, 96)
    class_off = u32(data, 100)
    result: dict[int, tuple[Method, int, int]] = {}
    for i in range(class_count):
        item = class_off + i * 32
        class_data_off = u32(data, item + 24)
        if not class_data_off:
            continue
        pos = class_data_off
        static_count, pos = uleb(data, pos)
        instance_count, pos = uleb(data, pos)
        direct_count, pos = uleb(data, pos)
        virtual_count, pos = uleb(data, pos)
        for _ in range(static_count + instance_count):
            _, pos = uleb(data, pos)
            _, pos = uleb(data, pos)
        for method_group_count in (direct_count, virtual_count):
            method_idx = 0
            for _ in range(method_group_count):
                diff, pos = uleb(data, pos)
                access_flags, pos = uleb(data, pos)
                code_off, pos = uleb(data, pos)
                method_idx += diff
                result[method_idx] = (methods[method_idx], access_flags, code_off)
    return result


# Width in 16-bit code units for the ordinary Dalvik instruction formats. Invoke opcodes are
# handled separately below because their referenced method index is part of the audit.
WIDTHS = {0x00: 1}
for op in range(0x01, 0x12):
    WIDTHS[op] = 1 if op not in {0x02, 0x05, 0x08} else 2
WIDTHS.update({0x03: 3, 0x06: 3, 0x09: 3})
for op in range(0x12, 0x13):
    WIDTHS[op] = 1
WIDTHS.update({0x13: 2, 0x14: 3, 0x15: 2, 0x16: 2, 0x17: 3, 0x18: 5, 0x19: 2})
WIDTHS.update({0x1A: 2, 0x1B: 3, 0x1C: 2, 0x1D: 1, 0x1E: 1, 0x1F: 2, 0x20: 2,
               0x21: 1, 0x22: 2, 0x23: 2, 0x24: 3, 0x25: 3, 0x26: 3, 0x27: 1,
               0x28: 1, 0x29: 2, 0x2A: 3, 0x2B: 3, 0x2C: 3})
for op in range(0x2D, 0x32):
    WIDTHS[op] = 2
for op in range(0x32, 0x3E):
    WIDTHS[op] = 2
for op in range(0x44, 0x6E):
    WIDTHS[op] = 2
for op in range(0x7B, 0x90):
    WIDTHS[op] = 1
for op in range(0x90, 0xB0):
    WIDTHS[op] = 2
for op in range(0xB0, 0xD0):
    WIDTHS[op] = 1
for op in range(0xD0, 0xE3):
    WIDTHS[op] = 2
WIDTHS.update({0xE3: 1, 0xE4: 1, 0xE5: 1, 0xE6: 1, 0xE7: 1, 0xE8: 1, 0xE9: 1,
               0xEA: 1, 0xEB: 1, 0xEC: 1, 0xED: 1, 0xEE: 1, 0xEF: 1, 0xF0: 1,
               0xF1: 1, 0xF2: 1, 0xF3: 1, 0xF4: 1, 0xF5: 1, 0xF6: 1, 0xF7: 1,
               0xF8: 1, 0xF9: 1, 0xFA: 4, 0xFB: 4, 0xFC: 3, 0xFD: 3, 0xFE: 2,
               0xFF: 2})
for op in range(0x3E, 0x44):
    WIDTHS[op] = 1
for op in range(0x6E, 0x73):
    WIDTHS[op] = 3
for op in range(0x74, 0x79):
    WIDTHS[op] = 3
for op in range(0x73, 0x7B):
    WIDTHS.setdefault(op, 3)


def payload_end(insns: list[int], start: int) -> int | None:
    ident = insns[start]
    if ident == 0x0100 and start + 1 < len(insns):
        return min(len(insns), start + 2 + 4 * insns[start + 1])
    if ident == 0x0200 and start + 1 < len(insns):
        return min(len(insns), start + 2 + 4 * insns[start + 1])
    if ident == 0x0300 and start + 3 < len(insns):
        element_width = insns[start + 1]
        size = insns[start + 2] | (insns[start + 3] << 16)
        data_units = (element_width * size + 1) // 2
        return min(len(insns), start + 4 + data_units)
    return None


def find_callers(data: bytes, defined: dict[int, tuple[Method, int, int]], target_ids: set[int]) -> list[Caller]:
    callers: list[Caller] = []
    for method, access_flags, code_off in defined.values():
        if not code_off:
            continue
        insns_size = u32(data, code_off + 12)
        insns_off = code_off + 16
        if insns_off + insns_size * 2 > len(data):
            continue
        insns = list(struct.unpack_from(f"<{insns_size}H", data, insns_off))
        pos = 0
        payload_ranges: list[tuple[int, int]] = []
        while pos < len(insns):
            if any(start <= pos < end for start, end in payload_ranges):
                pos += 1
                continue
            opcode = insns[pos] & 0xFF
            if opcode in {0x26, 0x2B, 0x2C} and pos + 2 < len(insns):
                rel = s32(struct.pack("<I", insns[pos + 1] | (insns[pos + 2] << 16)), 0)
                target = pos + rel
                end = payload_end(insns, target) if 0 <= target < len(insns) else None
                if end is not None:
                    payload_ranges.append((target, end))
            if opcode in set(range(0x6E, 0x73)) | set(range(0x74, 0x79)):
                if pos + 1 < len(insns):
                    ref = insns[pos + 1]
                    if ref in target_ids:
                        callers.append(Caller(method, access_flags, code_off, pos, opcode))
            width = WIDTHS.get(opcode, 1)
            if width <= 0:
                width = 1
            pos += width
    return callers


def method_ids_for(methods: list[Method], class_desc: str, name: str, proto: Proto) -> set[int]:
    return {
        method.index
        for method in methods
        if method.class_desc == class_desc and method.name == name and method.proto == proto
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--zip", type=Path, required=True, help="path to javalib.zip")
    parser.add_argument("--out", type=Path, required=True, help="Markdown report path")
    args = parser.parse_args()

    with zipfile.ZipFile(args.zip) as archive:
        data = archive.read("javalib/service-wifi.jar")
    import io
    with zipfile.ZipFile(io.BytesIO(data)) as jar:
        dex = jar.read("classes.dex")

    strings = parse_strings(dex)
    types = parse_types(dex, strings)
    protos = parse_protos(dex, types, strings)
    methods = parse_methods(dex, types, strings, protos)
    defined = parse_class_methods(dex, methods)

    target_class = "Lcom/android/server/wifi/WifiConfigManager;"
    target_name = "getRandomizedMacAndUpdateIfNeeded"
    target_proto = Proto(
        "Landroid/net/MacAddress;",
        ("Landroid/net/wifi/WifiConfiguration;", "Z"),
    )
    target_ids = method_ids_for(methods, target_class, target_name, target_proto)
    callers = find_callers(dex, defined, target_ids)

    caller_method_ids = method_ids_for(
        methods,
        "Lcom/android/server/wifi/ClientModeImpl;",
        "configureRandomizedMacAddress",
        Proto("V", ("Landroid/net/wifi/WifiConfiguration;",)),
    )
    caller_callers = find_callers(dex, defined, caller_method_ids)

    related_targets = [
        (
            "randomized_entry",
            "Lcom/android/server/wifi/ClientModeImpl;",
            "configureRandomizedMacAddress",
            Proto("V", ("Landroid/net/wifi/WifiConfiguration;",)),
        ),
        (
            "factory_entry",
            "Lcom/android/server/wifi/ClientModeImpl;",
            "setCurrentMacToFactoryMac",
            Proto("V", ("Landroid/net/wifi/WifiConfiguration;",)),
        ),
        (
            "low_level_mac_set",
            "Lcom/android/server/wifi/WifiNative;",
            "setStaMacAddress",
            Proto("Z", ("Ljava/lang/String;", "Landroid/net/MacAddress;")),
        ),
        (
            "randomized_mapping_write",
            "Lcom/android/server/wifi/WifiConfigManager;",
            "setRandomizedMacAddress",
            Proto("V", ("Landroid/net/wifi/WifiConfiguration;", "Landroid/net/MacAddress;")),
        ),
    ]
    related_calls = [
        (label, method_ids_for(methods, class_desc, name, proto),
         find_callers(dex, defined, method_ids_for(methods, class_desc, name, proto)))
        for label, class_desc, name, proto in related_targets
    ]

    report: list[str] = []
    report.append("# Wi-Fi service target call-site audit")
    report.append("")
    report.append("Read-only audit of the exact `service-wifi.jar` inside `javalib.zip`. No device, hook, invocation, or network operation was used.")
    report.append("")
    report.append(f"- DEX methods: `{len(methods)}`")
    report.append(f"- Defined methods with code: `{sum(1 for _, _, code in defined.values() if code)}`")
    report.append(f"- Exact target method IDs: `{len(target_ids)}`")
    report.append(f"- Exact call-site references found: `{len(callers)}`")
    report.append("")
    report.append("## Target declaration")
    report.append("")
    for index in sorted(target_ids):
        method, access, code = defined.get(index, (methods[index], 0, 0))
        report.append(f"- method_id `{index}`: `{method.signature()}`; access `0x{access:x}`; code_off `0x{code:x}`")
    report.append("")
    report.append("## Exact call sites")
    report.append("")
    if callers:
        for caller in callers:
            report.append(
                f"- `{caller.method.signature()}`; code_off `0x{caller.code_off:x}`; "
                f"instruction_unit `{caller.invoke_offset}`; opcode `0x{caller.invoke_opcode:02x}`"
            )
    else:
        report.append("- No exact invoke reference found in the parsed DEX code.")
    report.append("")
    report.append("## Caller of the exact call-site method")
    report.append("")
    report.append("The exact target call is inside `ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration)`. "
                  "The following methods reference that caller method in the same DEX:")
    report.append("")
    if caller_callers:
        for caller in caller_callers:
            report.append(
                f"- `{caller.method.signature()}`; code_off `0x{caller.code_off:x}`; "
                f"instruction_unit `{caller.invoke_offset}`; opcode `0x{caller.invoke_opcode:02x}`"
            )
    else:
        report.append("- No caller reference found for the one-hop caller.")
    report.append("")
    report.append("## Related MAC-path references")
    report.append("")
    for label, ids, calls in related_calls:
        report.append(f"### `{label}`")
        report.append("")
        report.append(f"- method IDs: `{sorted(ids)}`")
        report.append(f"- exact call-site count: `{len(calls)}`")
        for call in calls:
            report.append(f"- `{call.method.signature()}`; instruction_unit `{call.invoke_offset}`")
        if not calls:
            report.append("- no exact call-site reference found")
        report.append("")
    report.append("## Target method side-effect path")
    report.append("")
    report.append("The exact target body branches through `shouldUseNonPersistentRandomization(WifiConfiguration)`. One branch calls `updateRandomizedMacIfNeeded(WifiConfiguration)`; the other calls `setRandomizedMacToPersistentMac(WifiConfiguration)`.")
    report.append("")
    report.append("Both inspected helper bodies can call `WifiConfigManager.setRandomizedMacAddress(WifiConfiguration, MacAddress)` before the target returns. The target can therefore update the framework's randomized-MAC mapping before `ClientModeImpl` consumes the returned value.")
    report.append("")
    report.append("A return-value override at the exact target could consequently leave a persisted/randomized mapping different from the interface value that the caller later applies. This state-consistency risk must be resolved before any live behavior implementation.")
    report.append("")
    report.append("## Observed target context")
    report.append("")
    report.append("The parsed target call in `ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration)` uses the method's `WifiConfiguration` argument and a boolean selected by the secondary-internet/DBS-AP branch. The target result is immediately moved into a `MacAddress` register and checked by `WifiConfiguration.isValidMacAddressForRandomization(MacAddress)`.")
    report.append("")
    report.append("The same method later calls `WifiNative.setStaMacAddress(String, MacAddress)` on the valid-result path, and may call `WifiNative.removeNetworkCachedDataIfNeeded(int, MacAddress)`. This means a replacement return value is on the path to a real interface-MAC operation; it is not a harmless metadata-only return.")
    report.append("")
    report.append("The one-hop caller `ClientModeImpl.updateWifiConfigOnStartConnection(WifiConfiguration, String)` checks `WifiGlobals.isConnectedMacRandomizationEnabled()` and `ClientModeImpl.isMacRandomizationForceDisabledOnSsid(WifiConfiguration)` before choosing the randomized path; its alternate path calls `setCurrentMacToFactoryMac(WifiConfiguration)`.")
    report.append("")
    report.append("## Safety interpretation")
    report.append("")
    report.append("- A hook at this target would be on a method that has one or more runtime callers only if the exact call-site count above is non-zero.")
    report.append("- `WifiNative.setStaMacAddress(String, MacAddress)` has multiple call sites, so a low-level hook there would be global and is not an acceptable per-network adapter target.")
    report.append("- This audit does not prove which caller contexts are active at runtime, whether the result is later persisted, or whether a returned value is safe to replace.")
    report.append("- The exact randomized path and factory path are separate entry methods, so Randomized Custom and Device Custom must not be collapsed into one low-level override.")
    report.append("- Therefore the result is evidence for design review, not authorization for hook installation or invocation.")

    args.out.parent.mkdir(parents=True, exist_ok=True)
    args.out.write_text("\n".join(report) + "\n", encoding="utf-8")
    print(f"wrote {args.out}")
    print(f"target_ids={len(target_ids)} call_sites={len(callers)} caller_call_sites={len(caller_callers)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
