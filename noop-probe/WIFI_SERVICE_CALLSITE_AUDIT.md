# Wi-Fi service target call-site audit

Read-only audit of the exact `service-wifi.jar` inside `javalib.zip`. No device, hook, invocation, or network operation was used.

- DEX methods: `31902`
- Defined methods with code: `26088`
- Exact target method IDs: `1`
- Exact call-site references found: `1`

## Target declaration

- method_id `7562`: `Lcom/android/server/wifi/WifiConfigManager;->getRandomizedMacAndUpdateIfNeeded(Landroid/net/wifi/WifiConfiguration;,Z)Landroid/net/MacAddress;`; access `0x1`; code_off `0x128824`

## Exact call sites

- `Lcom/android/server/wifi/ClientModeImpl;->configureRandomizedMacAddress(Landroid/net/wifi/WifiConfiguration;)V`; code_off `0xc9418`; instruction_unit `43`; opcode `0x6e`

## Caller of the exact call-site method

The exact target call is inside `ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration)`. The following methods reference that caller method in the same DEX:

- `Lcom/android/server/wifi/ClientModeImpl;->updateWifiConfigOnStartConnection(Landroid/net/wifi/WifiConfiguration;,Ljava/lang/String;)V`; code_off `0xcd434`; instruction_unit `81`; opcode `0x70`

## Related MAC-path references

### `randomized_entry`

- method IDs: `[3225]`
- exact call-site count: `1`
- `Lcom/android/server/wifi/ClientModeImpl;->updateWifiConfigOnStartConnection(Landroid/net/wifi/WifiConfiguration;,Ljava/lang/String;)V`; instruction_unit `81`

### `factory_entry`

- method IDs: `[3400]`
- exact call-site count: `1`
- `Lcom/android/server/wifi/ClientModeImpl;->updateWifiConfigOnStartConnection(Landroid/net/wifi/WifiConfiguration;,Ljava/lang/String;)V`; instruction_unit `85`

### `low_level_mac_set`

- method IDs: `[9855]`
- exact call-site count: `5`
- `Lcom/android/server/wifi/ClientModeImpl$ConnectableState;->enterImpl()V`; instruction_unit `67`
- `Lcom/android/server/wifi/ClientModeImpl$ConnectingOrConnectedState;->exitImpl()V`; instruction_unit `77`
- `Lcom/android/server/wifi/ClientModeImpl;->configureRandomizedMacAddress(Landroid/net/wifi/WifiConfiguration;)V`; instruction_unit `92`
- `Lcom/android/server/wifi/ClientModeImpl;->setCurrentMacToFactoryMac(Landroid/net/wifi/WifiConfiguration;)V`; instruction_unit `38`
- `Lcom/android/server/wifi/ClientModeImpl;->onUpChanged(Z)V`; instruction_unit `22`

### `randomized_mapping_write`

- method IDs: `[7642]`
- exact call-site count: `4`
- `Lcom/android/server/wifi/WifiConfigManager;->initRandomizedMacForInternalConfig(Landroid/net/wifi/WifiConfiguration;)V`; instruction_unit `17`
- `Lcom/android/server/wifi/WifiConfigManager;->maskRandomizedMacAddressInWifiConfiguration(Landroid/net/wifi/WifiConfiguration;)V`; instruction_unit `2`
- `Lcom/android/server/wifi/WifiConfigManager;->setRandomizedMacToPersistentMac(Landroid/net/wifi/WifiConfiguration;)Landroid/net/MacAddress;`; instruction_unit `23`
- `Lcom/android/server/wifi/WifiConfigManager;->updateRandomizedMacIfNeeded(Landroid/net/wifi/WifiConfiguration;)Landroid/net/MacAddress;`; instruction_unit `49`

## Target method side-effect path

The exact target body branches through `shouldUseNonPersistentRandomization(WifiConfiguration)`. One branch calls `updateRandomizedMacIfNeeded(WifiConfiguration)`; the other calls `setRandomizedMacToPersistentMac(WifiConfiguration)`.

Both inspected helper bodies can call `WifiConfigManager.setRandomizedMacAddress(WifiConfiguration, MacAddress)` before the target returns. The target can therefore update the framework's randomized-MAC mapping before `ClientModeImpl` consumes the returned value.

A return-value override at the exact target could consequently leave a persisted/randomized mapping different from the interface value that the caller later applies. This state-consistency risk must be resolved before any live behavior implementation.

## Observed target context

The parsed target call in `ClientModeImpl.configureRandomizedMacAddress(WifiConfiguration)` uses the method's `WifiConfiguration` argument and a boolean selected by the secondary-internet/DBS-AP branch. The target result is immediately moved into a `MacAddress` register and checked by `WifiConfiguration.isValidMacAddressForRandomization(MacAddress)`.

The same method later calls `WifiNative.setStaMacAddress(String, MacAddress)` on the valid-result path, and may call `WifiNative.removeNetworkCachedDataIfNeeded(int, MacAddress)`. This means a replacement return value is on the path to a real interface-MAC operation; it is not a harmless metadata-only return.

The one-hop caller `ClientModeImpl.updateWifiConfigOnStartConnection(WifiConfiguration, String)` checks `WifiGlobals.isConnectedMacRandomizationEnabled()` and `ClientModeImpl.isMacRandomizationForceDisabledOnSsid(WifiConfiguration)` before choosing the randomized path; its alternate path calls `setCurrentMacToFactoryMac(WifiConfiguration)`.

## Safety interpretation

- A hook at this target would be on a method that has one or more runtime callers only if the exact call-site count above is non-zero.
- `WifiNative.setStaMacAddress(String, MacAddress)` has multiple call sites, so a low-level hook there would be global and is not an acceptable per-network adapter target.
- This audit does not prove which caller contexts are active at runtime, whether the result is later persisted, or whether a returned value is safe to replace.
- The exact randomized path and factory path are separate entry methods, so Randomized Custom and Device Custom must not be collapsed into one low-level override.
- Therefore the result is evidence for design review, not authorization for hook installation or invocation.
