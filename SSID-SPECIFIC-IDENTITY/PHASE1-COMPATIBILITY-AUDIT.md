# Phase 1 — SSID-Specific Identity Compatibility Audit

## Audit status

```text
AUDIT_TYPE=READ_ONLY_ARCHIVED_EVIDENCE_REVIEW
AUDIT_STATUS=COMPLETED_WITH_BLOCKERS
IMPLEMENTATION_STATUS=NOT_READY
SOURCE_MODIFIED=NO
GITHUB_BUILD_STARTED=NO
DEVICE_MUTATION=NOT_PERFORMED
ROUTER_OPERATION=NOT_PERFORMED
```

এই audit কেবল `SSID-SPECIFIC-IDENTITY/ARCHIVE/`-এ রাখা আগের sanitized/preflight evidence, handoff notes এবং build review ব্যবহার করে তৈরি করা হয়েছে। কোনো ফোনে command, install, reboot, reconnect, hook, DHCP change বা MAC change করা হয়নি।

---

## Objective under audit

```text
factory/device MAC       = unchanged
specific SSID            = custom effective/on-air MAC
same target SSID         = custom DHCP hostname
all other Wi-Fi networks = stock behavior / no override
```

Acceptance evidence হবে আলাদা করে:

1. factory MAC unchanged;
2. target SSID-তে effective MAC router-side receipt-এ দেখা যায়;
3. target SSID-তে DHCP hostname router/DHCP evidence-এ দেখা যায়;
4. non-target SSID-তে কোনো override নেই;
5. disconnect/reconnect-এর পরে mapping leakage নেই।

---

## Confirmed from archived evidence

| Area | Finding | Confidence |
|---|---|---|
| Android platform | Android 14, SDK 34 | Confirmed |
| Device profile | Infinix X6531 / Hot 50i family evidence | Confirmed in handoff report |
| Root context | Root read access was available during the archived preflight | Confirmed for that collection |
| SELinux | Enforcing | Confirmed |
| Wi‑Fi APEX | `framework-wifi.jar` and `service-wifi.jar` were present under the Wi‑Fi APEX | Confirmed |
| Wi‑Fi framework | System-server Wi‑Fi map and Wi‑Fi service dump were available | Confirmed |
| Wi‑Fi HAL surface | Wi‑Fi HAL/service indicators were present | Confirmed |
| Interfaces | `wlan0` and `wlan1` were observed; raw addresses were redacted | Confirmed |
| Randomized-MAC evidence | Wi‑Fi framework dump contained randomized-MAC field occurrences; values were not emitted | Presence only |
| NetworkStack process | A process signal named `networkstack` was observed | Process signal only |
| Candidate packages | Common NetworkStack package candidates were not present in the package-presence check | Confirmed for that build snapshot |
| DHCP path | DHCP text/process signals existed, but option 12 path was not identified | Unverified |
| Driver custom MAC | Driver name/capability was not identified; custom MAC acceptance is unknown | Unverified |
| LSPosed/Magisk | Archived report records Magisk/Zygisk and LSPosed indicators | Confirmed for historical snapshot |
| LSPosed module | Historical report states no user module was installed at collection time | Historical only |
| Router evidence | No router receipt was collected | Not tested |

No raw SSID, BSSID, MAC, IMEI, serial, credential or token is reproduced in this audit.

---

## Findings for the effective-MAC path

### What is promising

- Android 14 Wi‑Fi framework and Wi‑Fi APEX are present.
- The archived framework dump exposes randomized-MAC-related fields by count only.
- The device exposes Wi‑Fi service/HAL indicators and at least two WLAN interfaces.
- The project requirement can be modeled as an SSID/SSID+BSSID allowlisted mapping with non-target pass-through.

### What is not proven

- The exact installed `WifiConfigManager` class and method signature were not inspected from the device JAR.
- It is not proven that the AOSP method hypothesis is used unchanged by this vendor build.
- It is not proven that a returned custom `MacAddress` reaches the association/driver path.
- It is not proven that the MediaTek/vendor driver accepts a deterministic locally administered address.
- It is not proven that the value survives reconnect, roaming or DHCP renewal.
- The factory MAC was not changed by the archived collector, but target effective-MAC behavior was not tested.

### Current decision

```text
PER_SSID_EFFECTIVE_MAC_IMPLEMENTATION = BLOCKED_PENDING_DEVICE_JAR_AND_DRIVER_EVIDENCE
```

No writer or hook should be coded from the AOSP method name alone.

---

## Findings for the DHCP-hostname path

### What is promising

- A network-stack-like process signal was observed.
- DHCP and hostname-related text fields were observed by count-only collection.
- The collector did not perform packet capture or DHCP mutation.

### What is not proven

- The exact NetworkStack/DhcpClient package or process owner is not identified.
- Common AOSP package candidates were absent in the archived package check.
- DHCP option 12 was not directly observed.
- Per-SSID hostname configuration is not known to be supported on this ROM.
- Router-side hostname display behavior is unknown.

### Current decision

```text
PER_SSID_DHCP_HOSTNAME_IMPLEMENTATION = BLOCKED_PENDING_NETWORKSTACK_PATH_EVIDENCE
```

A global hostname property or global DHCP modification must not be used as a substitute for an SSID-specific path.

---

## Findings for the Magisk/LSPosed path

Historical evidence records:

- Magisk/Zygisk indicators were present;
- an LSPosed module environment was present;
- system-server skip/bridge events were observed;
- no target Wi‑Fi module was installed at the time of the historical report;
- the exact active LSPosed framework/API and target process scope were not independently proven by the archived evidence.

Therefore:

```text
LSPOSED_FRAMEWORK_READY_FOR_FINAL_WRITER = NOT_PROVEN
TARGET_PROCESS_SCOPE = UNKNOWN
TARGET_MODULE_ACTIVE = NO_HISTORICAL_MODULE
```

The current API 101 no-op APK is not a custom-MAC or DHCP writer and must not be represented as one.

---

## Phase 1 compatibility matrix

| Feature | Evidence available | Current result | Next required evidence |
|---|---|---|---|
| Factory MAC remains unchanged | Collector write boundary | No mutation by collector | Runtime before/after read-only comparison during approved test |
| Per-SSID effective MAC | Randomized-MAC field presence only | Not ready | Device JAR call-site inspection + driver capability evidence |
| Custom DHCP hostname | NetworkStack process signal only | Not ready | Exact DHCP client owner/path + option 12 behavior |
| Non-target pass-through | No runtime mapping test | Not tested | Offline mapping tests, then controlled comparison |
| LSPosed target scope | Historical indicators only | Unknown | Exact active framework/API and process scope evidence |
| Router sees intended MAC | No receipt | Not tested | Controlled router receipt |
| Router sees intended hostname | No receipt | Not tested | Controlled DHCP/router receipt |
| Rollback/disable | No runtime test | Not tested | Separate approved disable/restore test |

---

## Go/no-go decision

```text
READ_ONLY_AUDIT              = GO
OFFLINE_MAPPING_TESTS        = GO
SOURCE WRITER IMPLEMENTATION  = HOLD
GITHUB APK BUILD              = HOLD
MODULE INSTALL/ENABLE         = NO
LIVE MAC/DHCP TEST            = NO
ROUTER TEST                   = NO
```

The project can proceed to an offline, GitHub-recorded design/test phase. It cannot honestly claim a working per-SSID custom MAC or DHCP hostname implementation yet.

---

## Next single gate

Before implementation, obtain a new **read-only device evidence package** containing only the minimum required facts:

1. exact content/call-site evidence from the device's Wi‑Fi service JARs;
2. exact Wi‑Fi service process/class-loader ownership;
3. active LSPosed framework/API and target scope evidence;
4. exact DHCP/NetworkStack process and hostname path;
5. driver capability evidence without changing the interface.

The evidence must remain sanitized. No module install, enablement, hook invocation, reconnect, MAC write, DHCP mutation, hostname mutation or router operation is part of this gate.
