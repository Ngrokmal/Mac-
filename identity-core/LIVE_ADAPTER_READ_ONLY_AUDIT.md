# Live-adapter read-only artifact audit

**Status: PASS for offline evidence; no device operation performed.**

This audit uses the pinned `javalib.zip` and the latest sanitized preflight report. It does not install a module, invoke a target, connect to a phone, modify Wi-Fi, or capture network traffic.

## Wi-Fi service artifact

The exact `service-wifi.jar` in `javalib.zip` was parsed again.

- DEX methods: `31,902`;
- methods with code: `26,088`;
- exact `WifiConfigManager.getRandomizedMacAndUpdateIfNeeded(WifiConfiguration, boolean): MacAddress` method IDs: `1`;
- exact call sites: `1`;
- exact call site:
  `ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration)`;
- one-hop caller:
  `ClientModeImpl.updateWifiConfigOnStartConnection(WifiConfiguration, String)`.

### Separate path declarations

| Path | Exact declaration | Call-site count | Result |
|---|---|---:|---|
| Randomized entry | `ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration): void` | 1 | bounded candidate, but mapping side effect remains |
| Factory/device entry | `ClientModeImpl.setCurrentMacToFactoryMac(WifiConfiguration): void` | 1 | separate candidate; needs its own safety audit |
| Randomized mapping write | `WifiConfigManager.setRandomizedMacAddress(WifiConfiguration, MacAddress): void` | 4 | not a live hook target; mapping side effect boundary |
| Low-level interface set | `WifiNative.setStaMacAddress(String, MacAddress): boolean` | 5 | rejected as global/non-per-network target |

The exact target can update the framework randomized mapping before returning. A return-only replacement is therefore rejected until mapping, return value, and interface result can be shown equal.

The factory entry is distinct from the randomized entry. A read-only body audit shows that it directly calls:

- `retrieveFactoryMacAddressAndStoreIfNecessary(): MacAddress`;
- `WifiNative.getMacAddress(String)`;
- `WifiNative.setStaMacAddress(String, MacAddress)`;
- `WifiNative.removeNetworkCachedDataIfNeeded(int, MacAddress)`.

`retrieveFactoryMacAddressAndStoreIfNecessary()` has three callers (`setCurrentMacToFactoryMac`, `setupClientMode`, and `getFactoryMacAddress`), so it is not a safe per-network replacement target. The factory method itself has one observed caller, but it is still a real interface mutation path and includes framework logging. This supports path separation but does **not** authorize a factory-path hook. A future review must prove caller conditions, validation, privacy, and rollback before any adapter code exists.

## NetworkStack / DHCP artifact

No NetworkStack, IpClient, or DHCP artifact is present in the workspace. The uploaded report provides only sanitized runtime evidence:

- a `networkstack` process was observed;
- all fixed candidate package names were absent;
- no exact NetworkStack package, class, loader, or target signature was identified;
- no packet capture was performed;
- no router receipt was observed.

Result:

```text
NETWORKSTACK_ARTIFACT = NOT_IDENTIFIED
DHCP_TARGET           = NOT_IDENTIFIED
DHCP_OPTION_12        = UNVERIFIED
ROUTER_RECEIPT        = NOT_TESTED
```

The design therefore forbids guessing a package or issuing a global hostname command. DHCP hostname remains disabled until an exact Android 14 artifact is obtained through a separate read-only audit.

## Decision from this audit

```text
FACTORY_PATH_EVIDENCE       = OBSERVED_BUT_NOT_AUTHORIZED
RANDOMIZED_RETURN_OVERRIDE  = REJECTED_PENDING_MAPPING_PROOF
LOW_LEVEL_MAC_HOOK          = REJECTED
NETWORKSTACK_DHCP_ADAPTER   = BLOCKED_NO_ARTIFACT
```

The next safe implementation target is the offline strict handoff parser and shadow decision layer. No phone-side action is required for this audit.
