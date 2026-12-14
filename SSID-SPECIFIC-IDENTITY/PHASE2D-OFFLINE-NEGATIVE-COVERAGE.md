# Phase 2D — Offline Negative-Coverage Expansion

## Scope

Phase 2D expands pure JVM regression coverage around the authenticated handoff and profile boundary. It does not invoke Android, LSPosed, Magisk, Wi-Fi, NetworkStack, DHCP, a router, or a phone.

## Added coverage

- a changed signing key with the same key identifier is rejected as a bad signature;
- duplicate profile identifiers are rejected;
- malformed device hostnames cannot be constructed;
- a disabled profile does not reserve an active custom MAC;
- null profile entries are rejected by the complete-set validator.

Existing tests already cover expiry, future-issued bundles, replayed generations, duplicate active MACs, disabled policy pass-through, malformed MACs, and kill-switch pass-through.

## Safety status

This is still an offline source/test milestone. It does not establish permission to build an APK, install or enable a module, invoke a hook, write a MAC/DHCP value, reconnect, or perform router testing.

```text
DRIVER_CUSTOM_MAC=UNKNOWN_UNTESTED
DHCP_OPTION_12_PATH=UNVERIFIED
ROUTER_RECEIPT=NOT_TESTED
MODULE_DISABLE_RESTORE=NOT_TESTED
LIVE_PHONE_MUTATION=NOT_PERFORMED
```
