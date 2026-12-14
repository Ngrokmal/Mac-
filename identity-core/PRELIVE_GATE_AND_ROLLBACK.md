# Phase 3 pre-live gate and rollback status

## Current decision

**Live hook is not yet approved by the safety gate.** The exact target is resolved, but the read-only DEX audit found that the target sits on a real MAC-application path and can update the framework's randomized-MAC mapping before returning.

No device hook, invocation, reconnect, reboot, MAC change, DHCP change, or network operation has been performed.

## Evidence already passing

- Device: Infinix X6531, Android 14 / API 34.
- Magisk root and `zygisk_lsposed` v2.0.1 (7639) are present.
- API 101 system-server delivery and deferred exact resolution were runtime-confirmed.
- Repository `javalib.zip` JAR hashes match the device report.
- Exact target resolves through `/apex/com.android.wifi/javalib/service-wifi.jar`:
  `WifiConfigManager.getRandomizedMacAndUpdateIfNeeded(WifiConfiguration, boolean): MacAddress`.
- Phase 3 policy and fail-closed hook boundary tests pass.

## New read-only call-site result

The pinned `service-wifi.jar` contains one exact call site:

```text
ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration)
```

Its caller is:

```text
ClientModeImpl.updateWifiConfigOnStartConnection(WifiConfiguration, String)
```

The update method chooses between separate randomized and factory-MAC paths. The lower-level:

```text
WifiNative.setStaMacAddress(String, MacAddress)
```

has five call sites and is therefore rejected as a global/per-network hook target.

The exact randomized target first branches through:

```text
shouldUseNonPersistentRandomization(WifiConfiguration)
updateRandomizedMacIfNeeded(WifiConfiguration)
setRandomizedMacToPersistentMac(WifiConfiguration)
```

Both helper paths can call:

```text
WifiConfigManager.setRandomizedMacAddress(WifiConfiguration, MacAddress)
```

before the target returns. The returned `MacAddress` is then validated and can reach `WifiNative.setStaMacAddress`. A simple return-value replacement could therefore make the saved/randomized mapping differ from the interface value.

## Remaining gates before any live behavior source

1. Decide whether the product contract permits changing the framework randomized-MAC mapping or only returning an already-consistent value.
2. Keep `RANDOMIZED_CUSTOM` and `DEVICE_CUSTOM` on separate entry-path designs; do not route both through `WifiNative.setStaMacAddress`.
3. Define a read-only configuration handoff with authenticated profile data, duplicate rejection, malformed-profile rejection, and global kill switch default OFF.
4. Define a rollback state machine: no-op default, one-tap disable, no retry loop, no persistent framework write by the module, and recovery after process restart.
5. Add tests for the mapping-consistency decision before any hook API is introduced.
6. Only after the above gates pass may a separately approved live adapter be reviewed. Installing/enabling/invoking it remains outside this milestone.

## Rollback contract for future review

- Build default: disabled.
- Runtime default: pass-through unless every gate is positive.
- Any resolver, profile, loader, process, signature, or handoff error: pass-through.
- Any ambiguity or duplicate profile: pass-through.
- Any hook exception: protective handling and pass-through; no exception escapes into `system_server`.
- Disable path: disable the module/feature and restore Android default behavior; do not clear logs, reconnect Wi-Fi, reboot, or mutate the interface automatically.
- Recovery path: after disable or process restart, no custom identity is attempted until the exact gates succeed again.

This document is a design/verification artifact only. It does not authorize live hook installation or target invocation.
