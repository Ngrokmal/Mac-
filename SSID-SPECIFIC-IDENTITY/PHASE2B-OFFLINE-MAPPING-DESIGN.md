# Phase 2B — Offline SSID/BSSID Mapping Design

## Scope

Phase 2B adds only immutable context, a pure target selector, and JVM tests. It does not call Android, LSPosed, Magisk, Wi-Fi HAL, NetworkStack, or a router.

The optional BSSID selector is represented by `TargetProfileBinding`, which wraps the existing persisted `NetworkProfile` without changing its handoff/payload wire format.

## Safety properties tested

- one matching SSID/network profile can produce a mapping;
- an optional configured BSSID must match when present;
- a non-target network passes through with no mapping;
- disconnected context produces no mapping, preventing stale identity leakage;
- roaming creates a new generation-scoped mapping;
- unknown or unverified MAC/DHCP runtime capability fails closed;
- the selected mapping retains the connection generation for later adapter invalidation.

## Deliberate non-claims

These tests do not prove that any mapping is accepted by the Wi-Fi driver, reaches the air, becomes a DHCP option, survives a renewal, or appears in a router UI. They also do not implement a writer, hook, reconnect operation, or restore action.

```text
DRIVER_CUSTOM_MAC=UNKNOWN_UNTESTED
DHCP_OPTION_12_PATH=UNVERIFIED
ROUTER_RECEIPT=NOT_TESTED
MODULE_DISABLE_RESTORE=NOT_TESTED
LIVE_PHONE_MUTATION=NOT_PERFORMED
```
