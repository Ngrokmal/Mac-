# Android 14 live-adapter design

**Status: DESIGN STARTED — no live hook, target invocation, APK install, device mutation, reconnect, DHCP mutation, or router operation has been performed.**

This document uses the existing sanitized device/runtime evidence to define a separate future live-behavior phase. It does not convert read-only evidence into a false claim that custom MAC or DHCP hostname behavior already works.

## 1. Current evidence used

The design is pinned to the observed device boundary:

- Android release: `14`;
- SDK/API: `34`;
- hardware platform: `mt6768`;
- device family: Infinix X6531;
- root read access: available;
- SELinux: enforcing;
- Wi-Fi framework path: ready;
- Wi-Fi HAL presence: yes;
- exact read-only runtime target evidence from the API 101 probe:
  - process: `system_server`;
  - loader: `/apex/com.android.wifi/javalib/service-wifi.jar`;
  - class: `com.android.server.wifi.WifiConfigManager`;
  - method: `getRandomizedMacAndUpdateIfNeeded(WifiConfiguration, boolean)`;
  - return type: `android.net.MacAddress`;
  - exact signature: `true` in the prior runtime observation.

The report does **not** explicitly identify `XOS 14.5`; the design therefore treats XOS as an observed-device compatibility target, not as a guaranteed OEM API contract.

The current device report also shows a `networkstack` process but no known candidate NetworkStack package name. The DHCP hostname implementation must therefore not guess a package, class, or command.

## 2. What this design is and is not

### It is

- a fail-closed architecture for a future, separately reviewed live adapter;
- a plan for authenticated profile handoff;
- a separation between randomized-MAC, device-MAC, and DHCP-hostname paths;
- an acceptance matrix for mapping/interface consistency;
- a manual-confirmation and rollback protocol;
- a basis for offline implementation and tests before any phone activation.

### It is not

- an LSPosed hook implementation;
- permission to invoke the Wi-Fi target;
- permission to install or enable an APK/module;
- proof that a custom MAC reaches the interface;
- proof that DHCP option 12 is transmitted;
- proof that a router receives a custom hostname;
- permission to write `WifiConfigStore`, sysfs, system/vendor state, NVRAM, SELinux policy, or network state.

## 3. Non-negotiable safety contract

The future adapter must satisfy all of these rules:

1. Build default is disabled.
2. Runtime default is pass-through.
3. No profile, target, process, loader, signature, or network ambiguity may produce an override.
4. Only one authenticated, unexpired, non-replayed profile may match the active network.
5. Raw MAC, SSID, BSSID, hostname, serial, IMEI, fingerprint, profile contents, or credentials never enter logs or reports.
6. `RANDOMIZED_CUSTOM` and `DEVICE_CUSTOM` use separate entry-path designs.
7. DHCP hostname is a separate capability. It is never implied by a MAC decision.
8. Any exception, timeout, unavailable handoff, resolver mismatch, mapping mismatch, or router-evidence failure produces pass-through.
9. Disable means stock Android behavior; it does not clear user data, reconnect Wi-Fi, reboot, or repair a mapping automatically.
10. No retry loop may repeatedly touch a framework target or network path.

## 4. Proposed components

### 4.1 Control plane

A control APK or other user-controlled profile authoring side creates a signed `ProfileHandoffBundle`.

- Private signing key stays outside the module, preferably in an Android Keystore-backed control side.
- Module contains only a pinned public key and key ID.
- Bundle has a strictly increasing generation, issuance/expiry window, complete profile set, and Ed25519 signature.
- The selected writer channel is the framework-managed API 101 remote-file/preferences service (`io.github.libxposed:service:101.0.0`) from the module application process; the system-server module continues to read the surfaces read-only. An unauthenticated exported provider, custom Binder service, arbitrary root-shell writer, or direct edit of protected Wi-Fi files is rejected.

Existing pure-Java pieces already model the verifier and atomic replacement:

- `ProfileHandoffCanonicalizer`;
- `ProfileHandoffVerifier`;
- `ProfileSetValidator`;
- `AtomicProfileStore`.

Before live work, the actual control-to-module transport must prove package/UID identity, atomic replacement, signature verification, replay protection, disable semantics, and failure behavior. API 101 read-only observation alone is not a writer proof.

### 4.2 Module-side handoff reader

The future reader may consume only the approved authenticated channel. It must:

1. read a bounded payload;
2. parse a strict versioned schema;
3. verify key ID, signature, time window, generation, and profile-set invariants;
4. replace the in-memory snapshot atomically;
5. retain only sanitized status counters/reasons;
6. default to an empty disabled snapshot after process restart or reader failure.

It must not read or emit raw protected Wi-Fi configuration.

### 4.3 Policy engine

The existing `ProfilePolicyEngine` remains the pure decision boundary:

- `ANDROID_DEFAULT` → pass-through;
- no active network → pass-through;
- no match → pass-through;
- more than one match → pass-through;
- disabled/invalid profile → pass-through;
- valid custom match → a review decision only until the live target gate and mapping gate also pass.

The active-network key must be based on the saved-network identity model, not BSSID alone. Missing fingerprints are tolerated only when exactly one profile remains; ambiguity is not guessed.

### 4.4 Target gate

The target gate must independently verify, at runtime and without logging values:

- process is `system_server`;
- runtime API is at least 101;
- loader is exactly `/apex/com.android.wifi/javalib/service-wifi.jar`;
- class, method, parameters, return type, and exact signature match;
- the target is still the intended call-site boundary for this build.

The positive state must remain named `READY_FOR_EXPLICIT_REVIEW`, never `READY_TO_HOOK`.

A low-level `WifiNative.setStaMacAddress` hook is rejected because the audit found five call sites and it is not a per-network boundary.

### 4.5 MAC adapter split

#### Randomized Custom

The existing audit found this path:

`ClientModeImpl.configureRandomizedMacAddress` → `WifiConfigManager.getRandomizedMacAndUpdateIfNeeded` → validation → `WifiNative.setStaMacAddress`.

The target can update the framework randomized mapping before returning. Therefore a return-only override is **not acceptable** unless the framework mapping, target return, and interface result are all proven equal.

The future adapter must choose one of these outcomes during design review:

- **supported consistent path:** an exact, bounded path updates/observes the framework mapping and interface result consistently;
- **shadow-only path:** compute and record only a sanitized decision reason, leaving Android's result untouched;
- **pass-through:** if consistency cannot be proven.

The adapter must never silently accept a returned-MAC/interface mismatch.

#### Device Custom

Device Custom must use the factory/device entry path, not the randomized target. The second read-only DEX audit identified the factory entry and its direct operations, but it did not authorize this path. The observed method calls `retrieveFactoryMacAddressAndStoreIfNecessary`, `WifiNative.getMacAddress`, `WifiNative.setStaMacAddress`, and `WifiNative.removeNetworkCachedDataIfNeeded`. The factory retrieval helper has three callers, so it is not a safe per-network replacement target.

Before Device Custom can move beyond pass-through, review must still prove that:

- the randomized target is not used;
- randomized mapping before and after is unchanged;
- the selected factory/device path reaches the intended interface operation;
- the interface result equals the validated profile value;
- no global low-level hook is required;
- framework/vendor logging cannot expose the custom identity.

Until those gates exist, Device Custom remains pass-through.

### 4.6 DHCP hostname adapter

DHCP hostname is deliberately independent from MAC selection.

The current evidence does not identify a safe NetworkStack package/class path and does not prove an outbound DHCP option 12 exchange. Therefore the initial design state is:

```text
DHCP hostname action = DISABLED
DHCP option 12        = UNVERIFIED
router receipt        = NOT_TESTED
```

A future DHCP adapter would require a separate read-only target audit of the Android 14 NetworkStack/IP-client path, exact process/class/signature evidence, per-network association, and a router-side capture. It must not use `settings put`, global `net.hostname`, packet injection, shell DHCP tools, or a global hostname mutation.

Even after an adapter exists, the result must be reported as:

- `REQUESTED` — profile decision only;
- `EMITTED` — packet capture proves option 12 left the device;
- `RECEIVED` — router capture/lease evidence proves receipt;
- `UNVERIFIED` — any required evidence is absent.

## 5. State machine

```text
OFF
  -> HANDOFF_VERIFIED
  -> TARGET_EVIDENCE_VERIFIED
  -> SHADOW_DECISION_ONLY
  -> APPLY_ELIGIBLE (only after separate written approval)
  -> OBSERVED_RESULT
  -> DISABLED / PASS_THROUGH
```

Any failure returns to `OFF` or `PASS_THROUGH`:

- missing/invalid/replayed bundle;
- profile ambiguity;
- wrong process/API/loader/signature;
- target side-effect uncertainty;
- mapping/interface divergence;
- DHCP target uncertainty;
- missing router evidence;
- exception or timeout;
- manual disable.

`APPLY_ELIGIBLE` is a review state, not an automatic action. It may not be entered by a read-only preflight report alone.

## 6. Required implementation order

### Step A — finish offline design and tests

Implemented in the current design milestone:

- bounded strict `ProfileHandoffPayloadParser` for the canonical payload;
- `ShadowAdapter` that reports only a custom-profile candidate and never applies it;
- `DhcpEvidenceEvaluator` that requires independent packet/router evidence;
- parser, shadow, and DHCP evidence regression tests;
- existing signature, replay, mapping, and kill-switch tests retained.

Remaining offline work:

- add negative tests for key rotation, expiry, duplicate profile, duplicate active MAC, malformed hostname, and disabled state where coverage is still useful;
- keep all source checks green.

### Step B — perform more read-only artifact audits, not phone mutations

- Re-audit the exact factory/device MAC path in the pinned `service-wifi.jar`.
- Identify whether a supported per-network mapping API exists for the observed build.
- Locate the actual NetworkStack/IP-client artifact without guessing package names.
- Reject the path if it requires a global hook or protected-file mutation.

### Step C — implement shadow mode only

Shadow mode may load and validate a signed profile and produce sanitized decision counters, but it must not:

- install a behavior hook;
- invoke the target;
- return a replacement value;
- touch Wi-Fi, MAC, DHCP, or network state.

Shadow mode is the first device-facing artifact, and it remains default-off.

### Step D — separate live adapter review

Only after Steps A–C pass can a separately approved live adapter be reviewed. The review must include source diff, exact call-site audit, rollback proof, package/UID proof, and a manual device runbook. No automatic enablement is allowed.

## 7. Controlled mobile-test acceptance matrix

This is a future runbook, not an instruction to run now.

| Gate | Evidence required | Failure action |
|---|---|---|
| Baseline | existing sanitized preflight report | stop |
| Test network | isolated user-owned SSID/VLAN and router admin access | stop |
| Profile | valid signed synthetic profile, one network only | pass-through |
| Target | exact system-server/API/loader/signature evidence | pass-through |
| Mapping | randomized mapping, target result, and interface result equal | pass-through |
| Device path | factory path separate from randomized path | pass-through |
| DHCP | independent packet capture for option 12 | report unverified |
| Router | independent receipt/lease evidence | report not tested |
| Rollback | disable returns to stock behavior without reconnect/reboot | stop and disable |
| Privacy | sanitized logs and no raw identity | stop and discard report |

Each device action requires a manual confirmation immediately before that action. The baseline capture and the post-action observation must be separate reports, both sanitized.

## 8. Current decision

The existing evidence is sufficient to start and pin this design. It is **not** sufficient to authorize live behavior.

Current safe status:

```text
READ_ONLY_PREFLIGHT       = COMPLETE
WRITER_CHANNEL             = FRAMEWORK_REMOTE_FILE_API101_SELECTED
LIVE_ADAPTER_DESIGN       = STARTED
RANDOMIZED_CUSTOM         = BLOCKED_PENDING_MAPPING_STRATEGY
DEVICE_CUSTOM             = BLOCKED_PENDING_FACTORY_PATH_SAFETY_REVIEW
DHCP_HOSTNAME             = DISABLED / UNVERIFIED
LIVE_PHONE_MUTATION       = NOT PERFORMED
```

No additional system/version report is requested from the user at this design stage.
