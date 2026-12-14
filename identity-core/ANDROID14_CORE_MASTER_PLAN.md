# Android 14 Core Lab — safe master plan

## Scope and honesty boundary

এই পরিকল্পনা একটি **offline Android 14 core compatibility lab** তৈরি করে। এটি rooted Android ফোন, Android kernel, `system_server`, SELinux domain বা LSPosed runtime-কে sandbox-এর মধ্যে সত্যিকারভাবে পুনর্নির্মাণ করে না। Sandbox-এ সে privilege boundary নেই। তার বদলে:

- official Android 14 architecture-এর sanitized model;
- exact APEX/classloader/method evidence gate;
- authenticated profile policy model;
- deterministic mapping-consistency simulation;
- runtime-log capability analyzer;
- fail-closed test suite

একসঙ্গে চালানো হবে। এতে false success দেখানো হবে না এবং কোনো live device mutation গোপনভাবে করা হবে না।

## Online Android 14 facts used

1. AOSP Wi-Fi Mainline documentation বলছে Wi-Fi একটি updatable `com.android.wifi` APEX; এতে `framework-wifi.jar` এবং `service-wifi.jar` থাকে, এবং Wi-Fi system service `system_server`-এ চলে:  
   https://source.android.com/docs/core/ota/modular-system/wifi
2. AOSP Wi-Fi overview অনুযায়ী application framework Binder-এর মাধ্যমে Wi-Fi service-এ কথা বলে; service system service-এ থাকে:  
   https://source.android.com/docs/core/connect/wifi-overview
3. Android 14 বা তার বেশি-তে Wi-Fi HAL surfaces AIDL-based:  
   https://source.android.com/docs/core/connect/wifi-hal
4. AOSP MAC-randomization documentation persistent ও non-persistent behavior আলাদা করে এবং per-network behavior বর্ণনা করে:  
   https://source.android.com/docs/core/connect/wifi-mac-randomization-behavior
5. AOSP source evidence-এ `WifiConfigManager.getRandomizedMacAndUpdateIfNeeded(WifiConfiguration)` returned MAC নির্বাচন/আপডেটের boundary হিসেবে দেখা যায়:  
   https://android.googlesource.com/platform/frameworks/opt/net/wifi/+/db04b29f0f6a96b19850fc17e23818855f800d61/service/java/com/android/server/wifi/WifiConfigManager.java
6. Modern libxposed API-এর public project/reference:  
   https://github.com/libxposed/api

এই online facts কোনো device mutation অনুমোদন করে না; এগুলো architecture এবং compatibility model-এর reference মাত্র।

## Current runtime evidence

সর্বশেষ uploaded archive: `LSPosed_20261214_074842.zip`। Sanitized observation:

- module loaded in `system`, `isSystemServer=true`, runtime API 101;
- `remote_files`: `available`, count `0`;
- `remote_preferences`: `available`, group `dev.arena.wifinoop.identity.v1`, key count `0`;
- Wi-Fi APEX service path resolved: `/apex/com.android.wifi/javalib/service-wifi.jar`;
- exact target signature resolved:
  - class `com.android.server.wifi.WifiConfigManager`;
  - method `getRandomizedMacAndUpdateIfNeeded`;
  - return `android.net.MacAddress`;
  - parameters `android.net.wifi.WifiConfiguration, boolean`;
  - `exact=true`.

**Interpretation:** read-only handoff surfaces এবং exact target-resolution observation সফল। Count `0` capability available প্রমাণ করে; profile delivery বা writer success প্রমাণ করে না।

## Staged gates

### Gate 0 — evidence ingestion — PASS

Latest runtime archive parse করা হয়েছে। Raw profile/file content report-এ রাখা হয়নি।

### Gate 1 — pure Android 14 core model — PASS/this commit

`Android14CoreObservation` এবং `Android14CoreGate` pure Java model:

- API 34 requirement;
- `system_server` process requirement;
- `com.android.wifi` APEX এবং exact `service-wifi.jar` path;
- API 101 minimum;
- read-only remote surfaces available;
- exact target signature;
- mismatch হলে `FAIL_CLOSED`।

এই model কোনো Android class import, reflection, network I/O, hook, invocation বা mutation করে না।

### Gate 2 — runtime log regression checker — PASS/this commit

`noop-probe/tools/analyze_runtime_observation.py` কেবল metadata বের করে:

- module load;
- handoff surface status/count;
- exact target resolution;
- coarse unrelated error categories।

এটি raw lines, profile values বা secrets reprint করে না। `FATAL`/system-server failure থাকলে read-only observation pass করবে না।

### Gate 3 — authenticated profile handoff — source simulation PASS; device writer NOT IMPLEMENTED

Ed25519, canonical payload, expiry, generation replay protection, duplicate-MAC rejection এবং atomic rollback pure source-এ আছে। Actual APK writer, secure key storage এবং remote-file/profile transport এখনো intentionally blocked.

### Gate 4 — mapping consistency — simulation PASS; live invocation NOT AUTHORIZED

Randomized Custom এবং Device Custom আলাদা থাকবে। Returned MAC, randomized mapping এবং interface MAC divergence হলে fail-closed হবে। Device Custom randomized path ব্যবহার করতে পারবে না।

### Gate 5 — device capability observation — PASS

Latest log-এ capability surfaces `available` দেখা গেছে। Wi-Fi connected থাকা এই capability observation-এর requirement নয়।

### Gate 6 — live framework behavior — BLOCKED

এই gate-এর আগে লাগবে:

- explicit written scope;
- separate rollback/kill-switch proof;
- target invocation safety review;
- per-network isolation proof;
- returned/mapping/interface equality measurement;
- no-DHCP-promise boundary;
- user-controlled device action.

Current project এই gate অতিক্রম করবে না।

## Error triage policy

Latest log-এর following categories project failure হিসেবে গণ্য করা হবে না:

- LSPosed Manager repository `403`;
- optional Transsion class missing/fallback;
- optional MediaTek FM-radio registry error;
- vendor `TranCPUBooster` API mismatch;
- startup `.dm`/SQLite warnings;
- transient `LSPosedService ... wait 1s` যা পরে bridge delivery-তে শেষ হয়েছে।

কিন্তু নিচেরগুলো hard failure:

- module load missing;
- system scope missing;
- handoff surface unavailable/denied;
- wrong APEX/classloader path;
- non-exact target signature;
- `FATAL EXCEPTION` বা `system_server` death;
- কোনো profile content বা secret log হওয়া;
- কোনো mutation/network operation source-এ ঢুকে যাওয়া।

## Success definition

এই safe lab-এ success মানে:

1. latest runtime observation deterministic analyzer-এ PASS;
2. Android 14 core gate exact evidence-এ `READY_FOR_READ_ONLY_REVIEW` দেয়;
3. malformed/mismatched evidence fail-closed test-এ ধরা পড়ে;
4. existing authenticated policy/mapping tests green থাকে;
5. live hook বা device mutation না করেও report reproducible হয়।

এটি “rooted phone তৈরি হয়েছে” দাবি নয়; এটি rooted-device-dependent boundary-র honest, offline compatibility model।
