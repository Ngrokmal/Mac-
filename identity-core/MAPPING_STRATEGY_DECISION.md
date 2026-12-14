# Safe per-network mapping strategy decision

**Status: design decision — no target invocation and no framework mapping write performed.**

## Observed Android 14 path

The pinned Wi-Fi service artifact shows:

```text
ClientModeImpl.updateWifiConfigOnStartConnection(...)
  -> randomized entry: ClientModeImpl.configureRandomizedMacAddress(...)
  -> WifiConfigManager.getRandomizedMacAndUpdateIfNeeded(...)
  -> WifiNative.setStaMacAddress(...)
```

The randomized target can update the framework randomized mapping before returning. The same service artifact also contains a separate factory/device entry:

```text
ClientModeImpl.setCurrentMacToFactoryMac(...)
```

The low-level interface setter is called from five different paths and is not a per-network target.

## Strategy review

### R0 — return-only override at the randomized target

**Decision: REJECTED.**

Reason: a replacement return value can diverge from the mapping updated by the original target. The framework mapping, returned value, and interface value could then describe different identities.

### R1 — pass-through unless Android's existing mapping already equals the validated profile

**Decision: SAFE SHADOW/OBSERVATION OPTION.**

This does not provide a useful custom identity change. It can be used only as a shadow decision or as a conservative no-op mode. It never writes the framework mapping.

### R2 — call or hook the internal randomized mapping setter

**Decision: NOT APPROVED.**

This would be a protected framework-state write. It has multiple callers and can affect persistence, reconnect behavior, concurrency, and other network paths. A live implementation would need a separate explicit scope revision, exact call-site proof, atomic transaction semantics, rollback proof, and a test build. The current read-only boundary forbids it.

### R3 — hook `WifiNative.setStaMacAddress` directly

**Decision: REJECTED.**

The audit found five callers, including connected-state, disconnect, randomized, factory, and interface-state paths. It is global rather than per-network and can affect unrelated operations.

### R4 — Device Custom through the factory path

**Decision: BLOCKED PENDING SAFETY REVIEW.**

`setCurrentMacToFactoryMac` is a separate method, but its body directly calls the native interface setter, reads the current interface MAC, removes cached network data, and logs factory-MAC information through framework code. Its helper `retrieveFactoryMacAddressAndStoreIfNecessary` has three callers.

A factory-path design would still need to prove:

- exact caller isolation;
- no randomized mapping mutation;
- no unintended connected-state/global effect;
- validated custom value reaches the intended interface path;
- framework/vendor logs cannot expose the custom value;
- disable/restart returns to stock behavior.

No such proof exists yet.

### R5 — supported framework transaction/API

**Decision: NOT IDENTIFIED.**

No public or device-authorized per-network transaction that atomically binds randomized mapping, target return, and interface state has been identified from the current evidence. It must not be invented from a method name or inferred from the presence of root.

## Safe current strategy

Until an approved transaction exists, the only safe live-adapter behavior is:

```text
valid profile match + no mapping proof -> SHADOW CANDIDATE / PASS_THROUGH
any ambiguity or mismatch          -> PASS_THROUGH
```

The new `ShadowAdapter` implements the offline form of this rule. It never returns a replacement MAC or invokes a target.

## Required evidence for a future apply-capable strategy

All three observations must be captured inside one controlled test run without emitting raw values:

1. randomized framework mapping before/after;
2. target result consumed by the caller;
3. interface MAC after the caller applies the result.

For `RANDOMIZED_CUSTOM`, all three must equal the validated profile value.

For `DEVICE_CUSTOM`:

1. factory/device path must be selected;
2. randomized target return must be absent;
3. randomized mapping before and after must be equal;
4. interface MAC must equal the validated profile value.

Any disagreement is a hard fail-closed result. The router/DHCP result is a separate gate and cannot repair a mapping mismatch.

## Implementation consequence

The project should not jump from the successful Android 14 target-resolution evidence to a live hook. The next concrete code boundary is:

- authenticated writer transport proof;
- shadow-only profile decision;
- read-only factory-path and NetworkStack artifact review.

A real apply-capable mapping adapter remains blocked until a safe, per-network, atomic strategy is demonstrated and separately approved.
