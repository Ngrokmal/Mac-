# Phase 3 identity core

This module is the first controlled source implementation for the Wi-Fi MAC Identity Manager. It is deliberately pure Java and device-independent.

Implemented in this milestone:

- per-network `ANDROID_DEFAULT`, `RANDOMIZED_CUSTOM`, and `DEVICE_CUSTOM` modes;
- locally administered unicast MAC validation and canonicalization;
- saved-network matching by SSID/security/configuration fingerprint, not BSSID alone;
- duplicate/ambiguous-match fail-closed behavior;
- global kill switch and per-profile disable pass-through;
- mode isolation;
- explicit `UNVERIFIED_NOT_APPLIED` DHCP status for Device Custom mode;
- JUnit tests for the policy boundary.

This module does **not**:

- install an LSPosed hook;
- invoke `WifiConfigManager`;
- change a MAC address;
- write Wi-Fi configuration or sysfs;
- implement DHCP hostname changes;
- perform network I/O or device tests.

The API 101 read-only target-resolution probe remains in the separate `noop-probe/` project. The exact Wi-Fi call-site audit found a framework mapping side effect before the target returns; see `../noop-probe/WIFI_SERVICE_CALLSITE_AUDIT.md` and `PRELIVE_GATE_AND_ROLLBACK.md`.

The safe source milestone now also contains:

- `HookTargetEvidence`, `HookTargetGate`, `HookDecisionPlanner`, and `HookPlan` for mutation-free exact-target review;
- `ProfileSetValidator` for active duplicate-MAC rejection;
- `MacMappingConsistencySimulator` for separate Randomized Custom/Device Custom mapping-path checks;
- Ed25519-signed `ProfileHandoffBundle` verification with deterministic canonical bytes;
- bounded strict `ProfileHandoffPayloadParser` for the canonical handoff payload;
- `ShadowAdapter` for mutation-free custom-profile candidacy decisions;
- `RemoteHandoffSlotStore` simulation for two-slot versioned remote-file publication;
- `DhcpEvidenceEvaluator` that cannot claim option 12 without independent packet/router evidence;
- `AtomicProfileStore` simulation for atomic replacement, replay rejection, and disable-to-pass-through rollback.

These classes do not implement a writer channel, install a hook, invoke a target, write Android/Wi-Fi state, or perform network I/O. The actual authenticated APK-to-module channel remains a separate design gate before any live behavior code is enabled. The approved design is documented in `LIVE_ADAPTER_DESIGN.md`, with transport details in `AUTHENTICATED_WRITER_CHANNEL_DESIGN.md`, the selected build sequence in `WRITER_CHANNEL_IMPLEMENTATION_PLAN.md`, and mapping decisions in `MAPPING_STRATEGY_DECISION.md`; none installs a hook, invokes a target, or authorizes device mutation.
