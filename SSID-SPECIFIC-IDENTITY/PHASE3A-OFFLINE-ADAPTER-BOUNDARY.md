# Phase 3A — Offline Adapter Boundary

## Scope

This milestone begins Phase 3 as a pure planner only. It does not implement a live writer, LSPosed hook, Magisk module, Android API call, DHCP operation, APK build artifact, phone mutation, reconnect, or router test.

## Boundary contract

`OfflineAdapterPlanner` receives:

- a target mapping selected by the pure policy layer;
- a lifecycle retention result;
- independent, sanitized capability evidence for the MAC and hostname paths.

It returns only:

- `PASS_THROUGH` when there is no mapping or the lifecycle scope is stale;
- `BLOCKED` when required evidence is unknown or unverified;
- `REVIEW_ONLY` when evidence is complete enough for a future human review.

It has no `APPLY` action and never returns a replacement MAC, hostname, callback, or target invocation.

## Independent capability gates

MAC review requires all of:

```text
macTargetResolved=true
macMappingConsistencyVerified=true
macDriverAcceptanceVerified=true
```

Hostname review requires all of:

```text
hostnameTargetResolved=true
hostnamePerNetworkScopeVerified=true
hostnameEncodingVerified=true
```

The two paths do not imply one another. In the current project the capability flags remain unverified, so live behavior remains blocked.

## Current safety values

```text
DRIVER_CUSTOM_MAC=UNKNOWN_UNTESTED
DHCP_OPTION_12_PATH=UNVERIFIED
ROUTER_RECEIPT=NOT_TESTED
MODULE_DISABLE_RESTORE=NOT_TESTED
LIVE_PHONE_MUTATION=NOT_PERFORMED
```
