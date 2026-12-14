# Phase 2C — Offline Mapping-Lifecycle Guard

## Scope

Phase 2C adds a pure retention decision for a previously selected target mapping. It does not write a Wi-Fi setting, invoke a hook, reconnect, send DHCP, or inspect a device.

## Retention contract

A prior mapping may be retained only when all of these are true:

- a connection context exists;
- the connection is not disconnected, associating, or roaming;
- the connection generation is unchanged;
- the saved network still matches;
- a BSSID-qualified mapping still has the same BSSID.

This allows same-generation DHCP renewal to reuse the target mapping while clearing stale state for disconnect, reconnect, network change, roaming, association, or BSSID change.

## Non-claims

The guard does not prove that a future adapter will restore stock MAC/DHCP state, nor that a Wi-Fi driver or NetworkStack accepts any selected value. Those remain device-specific and untested.

```text
DRIVER_CUSTOM_MAC=UNKNOWN_UNTESTED
DHCP_OPTION_12_PATH=UNVERIFIED
ROUTER_RECEIPT=NOT_TESTED
MODULE_DISABLE_RESTORE=NOT_TESTED
LIVE_PHONE_MUTATION=NOT_PERFORMED
```
