# Phase 1 JAR Audit Addendum

## Scope

This addendum records a read-only offline inspection of the preserved Wi‑Fi APEX JAR snapshots. It does not claim live device execution and does not change any source, setting or device state.

The two copies under `REPO-EVIDENCE/` have the same sizes and SHA-256 values as the archived preflight metadata:

```text
framework-wifi.jar
size=1167121
sha256=ba98155eb3a28c9f1c9ec9c10ad44bd072f656d2e53549181a6fecc6112e5796

service-wifi.jar
size=4868573
sha256=35aed2037e931aac5ce3feccaec4ea41a14380fc2d7b60fbd0fb9d0c5ba7ab76
```

The matching hashes increase confidence that these are the same archived Wi‑Fi APEX snapshots referenced by the phone preflight report. They still do not prove that the current phone has not changed since collection.

---

## Confirmed method signatures from the preserved service JAR

Offline DEX method-ID inspection found these exact signatures:

```text
com.android.server.wifi.WifiConfigManager
  getRandomizedMacAndUpdateIfNeeded(
      android.net.wifi.WifiConfiguration,
      boolean
  ): android.net.MacAddress

com.android.server.wifi.WifiConfigManager
  updateRandomizedMacIfNeeded(
      android.net.wifi.WifiConfiguration
  ): android.net.MacAddress

com.android.server.wifi.WifiConfigManager
  setRandomizedMacToPersistentMac(
      android.net.wifi.WifiConfiguration
  ): android.net.MacAddress

com.android.server.wifi.ClientModeImpl
  configureRandomizedMacAddress(
      android.net.wifi.WifiConfiguration
  ): void
```

This is stronger than the earlier AOSP-only hypothesis: the preserved service snapshot contains the two-argument `getRandomizedMacAndUpdateIfNeeded` form. The exact call-site order and whether a vendor layer replaces the returned value are still not proven.

---

## Effective-MAC/HAL evidence

The service snapshot also contains these relevant interfaces/methods:

```text
com.android.server.wifi.WifiNative / Wi‑Fi HAL path
  IWifiStaIface.setMacAddress(android.net.MacAddress): boolean
  WifiStaIface.setMacAddress(android.net.MacAddress): boolean
  WifiStaIfaceHidlImpl.setMacAddressInternal(String, android.net.MacAddress): boolean
  WifiStaIfaceAidlImpl.setMacAddress(android.net.MacAddress): boolean
```

The DEX strings include failure and capability signals such as:

```text
Error, MAC address customization requires HAL support
Failed to set random MAC address on interface up
Failed to set random MAC address on disconnect
failed to set explicitly requested MAC address
isSetMacAddressSupported
```

Interpretation:

- The framework has a real lower-level STA MAC-setting path.
- The framework itself expects HAL support; a Java hook alone cannot guarantee success.
- Driver/HAL acceptance remains `UNKNOWN_UNTESTED`.
- No live `setMacAddress` call was made during this audit.

---

## DHCP/custom-option evidence

The preserved framework/service snapshots contain a per-SSID-looking custom DHCP option surface:

```text
android.net.wifi.WifiManager
  addCustomDhcpOptions(android.net.wifi.WifiSsid, byte[], java.util.List): void
  removeCustomDhcpOptions(android.net.wifi.WifiSsid, byte[]): void

android.net.wifi.IWifiManager
  addCustomDhcpOptions(android.net.wifi.WifiSsid, byte[], java.util.List): void
  removeCustomDhcpOptions(android.net.wifi.WifiSsid, byte[]): void

com.android.server.wifi.WifiServiceImpl
  addCustomDhcpOptions(android.net.wifi.WifiSsid, byte[], java.util.List): void
  removeCustomDhcpOptions(android.net.wifi.WifiSsid, byte[]): void

com.android.server.wifi.WifiConfigManager
  addCustomDhcpOptions(android.net.wifi.WifiSsid, byte[], java.util.List): void
  getCustomDhcpOptions(android.net.wifi.WifiSsid, java.util.List): java.util.List
  removeCustomDhcpOptions(android.net.wifi.WifiSsid, byte[]): void
```

Additional strings include:

```text
DhcpOption
mCustomDhcpOptions
getCustomDhcpOptions
convertToInternalDhcpOptions
hostnameSetting
mHostnameSetting
getHostname
```

This is a promising platform surface for a target-network DHCP option, but it is not yet a hostname success claim. Still unverified:

- the exact `DhcpOption` encoding for DHCP option 12;
- the meaning of the `byte[]` argument;
- permission and caller checks on this vendor snapshot;
- whether the option is sent on the next DHCP exchange;
- whether the router displays it as the desired device name;
- whether the API is callable from a module/control APK without privileged identity.

The implementation should prefer a verified per-network custom-option path over a global hostname property. No global hostname change was made.

---

## Framework value evidence

The framework snapshot contains:

```text
android.net.wifi.WifiConfiguration
  getRandomizedMacAddress(): android.net.MacAddress
  setRandomizedMacAddress(android.net.MacAddress): void

android.net.wifi.WifiManager
  addCustomDhcpOptions(...)
  removeCustomDhcpOptions(...)
```

These methods show that the target behavior has framework representations. They do not establish that an ordinary third-party APK can invoke them or that the vendor driver will accept an arbitrary deterministic value.

---

## Updated decision

```text
PER_SSID_EFFECTIVE_MAC_TARGET_CLASS = IDENTIFIED
PER_SSID_EFFECTIVE_MAC_SIGNATURE = CONFIRMED_IN_ARCHIVED_SNAPSHOT
HAL_DRIVER_ACCEPTANCE = UNKNOWN_UNTESTED
PER_SSID_DHCP_OPTION_SURFACE = PRESENT_IN_ARCHIVED_SNAPSHOT
DHCP_OPTION_12_ENCODING = UNVERIFIED
ROUTER_RECEIPT = NOT_TESTED
```

The project can now proceed to a **source/design-only compatibility gate** around these exact signatures. It must not yet proceed to a live writer, module installation, hook invocation or GitHub APK build claiming feature completion.

---

## Next implementation gate

The next safe task is to create offline unit-testable policy and adapter interfaces for:

1. SSID/SSID+BSSID matching;
2. locally administered unicast MAC validation;
3. non-target pass-through;
4. bounded hostname validation;
5. DHCP option 12 encoding as a pure function;
6. fail-closed behavior when HAL or DHCP capability is unknown;
7. explicit separation between profile-saved, framework-accepted and router-observed states.

Any actual source implementation/build must first receive a new `RUN START` entry and must run through GitHub Actions according to the execution ledger. No phone mutation is part of this gate.
