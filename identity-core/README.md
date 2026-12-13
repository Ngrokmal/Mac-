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

The API 101 read-only target-resolution probe remains in the separate `noop-probe/` project. The next implementation milestone must separately solve the authenticated APK-to-module configuration handoff before any live behavior code is enabled.
