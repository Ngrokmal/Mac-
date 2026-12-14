# SSID-Specific Custom Wi‑Fi Identity

## প্রকল্পের উদ্দেশ্য

এই প্রকল্পের লক্ষ্য হলো **নির্দিষ্ট Wi‑Fi/SSID-এর জন্য আলাদা effective identity** ব্যবহার করা, কিন্তু ফোনের factory/device MAC স্থায়ীভাবে পরিবর্তন না করা।

লক্ষ্যটি হলো:

```text
নির্দিষ্ট SSID
    ├── custom effective/on-air MAC
    └── custom DHCP hostname/device name

অন্য সব Wi‑Fi
    └── Android-এর স্বাভাবিক behavior অপরিবর্তিত
```

এই নথিটিই বর্তমান উদ্দেশ্যের source of truth। এখানে custom value হিসেবে কোনো বাস্তব SSID, MAC, BSSID, IMEI, serial, credential বা ব্যক্তিগত তথ্য রাখা যাবে না।

---

## চূড়ান্ত আচরণের সংজ্ঞা

### Target network mapping

একটি mapping-এর ধারণাগত রূপ:

```text
SSID বা SSID+BSSID match
    -> custom effective MAC
    -> custom DHCP hostname
```

উদাহরণস্বরূপ, প্রকৃত value না লিখে:

```text
TARGET_WIFI_A
    effective_mac = <approved locally-administered unicast MAC>
    dhcp_hostname = <approved hostname>
```

### আবশ্যিক আচরণ

1. **Factory/device MAC অপরিবর্তিত থাকবে।**
2. Target SSID-তে connect করলে কেবল সেই network-এর effective MAC custom mapping অনুযায়ী হবে।
3. Target SSID-র DHCP exchange-এ custom hostname পাঠানোর চেষ্টা হবে।
4. Target SSID ছাড়া অন্য কোনো network-এ mapping, hook, hostname বা MAC override প্রযোজ্য হবে না।
5. Target network থেকে disconnect করলে mapping active থাকবে না।
6. SSID match না হলে module fail closed করবে এবং Android-এর স্বাভাবিক behavior বজায় রাখবে।
7. Mapping ভুল, অসম্পূর্ণ বা unsupported হলে কোনো fallback mutation করা যাবে না।
8. Router-side evidence-এ target network-এর effective MAC এবং DHCP hostname আলাদা করে যাচাই করতে হবে।

---

## MAC terminology

এই প্রকল্পে তিনটি বিষয় আলাদা করে লেখা হবে:

- **Factory/device MAC:** ফোনের স্থায়ী hardware/base identity; পরিবর্তন করা যাবে না।
- **Effective/on-air MAC:** নির্দিষ্ট Wi‑Fi connection-এ router যে Layer‑2 MAC দেখতে পারে। Target network-এর জন্য এটিই custom হতে পারে।
- **DHCP identity:** DHCP option 12 hostname এবং প্রয়োজনে client identifier; এটি MAC-এর বিকল্প নয়।

একটি target network-এ router যে MAC দেখে, সেটি effective/on-air MAC। তাই factory MAC অক্ষত থাকলেও target SSID-তে effective MAC বদলানো network-level identity change হিসেবে গণ্য হবে।

---

## Router-side expectation

Target router ideally নিম্নের তথ্য দেখতে পারবে:

```text
source/effective MAC = configured target MAC
DHCP hostname        = configured target hostname
```

তবে router-এর UI বা lease table সবসময় DHCP hostname সরাসরি দেখাবে এমন নিশ্চয়তা নেই। কিছু router:

- DHCP option 12 hostname ব্যবহার করতে পারে;
- DHCP client identifier বা option 61 ব্যবহার করতে পারে;
- cached client name দেখাতে পারে;
- vendor database বা reverse lookup ব্যবহার করতে পারে;
- MAC address-কে hostname-এর চেয়ে বেশি গুরুত্ব দিতে পারে।

তাই acceptance test-এ router UI-এর পাশাপাশি sanitized DHCP/router receipt ব্যবহার করতে হবে।

---

## প্রস্তাবিত architecture

### A. Per-SSID effective-MAC path

এই অংশের দায়িত্ব:

- current Wi‑Fi network শনাক্ত করা;
- target SSID বা SSID+BSSID mapping match করা;
- target network-এর জন্য approved effective MAC নির্বাচন করা;
- factory MAC overwrite না করা;
- অন্য network-এ কোনো পরিবর্তন না করা।

সম্ভাব্য Android path device-specific হতে পারে:

- `WifiConfigManager` / Wi‑Fi framework;
- `WifiNative` বা Wi‑Fi service boundary;
- Wi‑Fi HAL/driver support;
- Android 14-এর per-network randomized-MAC path।

`WifiConfigManager.getRandomizedMacAndUpdateIfNeeded(...)` method resolve হলেই feature কাজ করবে—এমন ধরে নেওয়া যাবে না। Driver/HAL এবং connection lifecycle-এ returned value বাস্তবে ব্যবহৃত হয় কি না তা আলাদা করে যাচাই করতে হবে।

### B. DHCP hostname path

এই অংশের দায়িত্ব:

- target network match করা;
- DHCP option 12 hostname সেট করার সম্ভাব্য path চিহ্নিত করা;
- প্রয়োজন হলে option 61/client identifier behavior document করা;
- hostname অন্য network-এ না পাঠানো;
- raw identity বা credential log না করা।

Android 14-এ DHCP implementation modular `NetworkStack`/`DhcpClient` process বা APEX-এর মধ্যে থাকতে পারে। শুধু `system_server`-এ LSPosed module scope থাকলেই DHCP path পাওয়া যাবে না। Exact package/process/device build আগে শনাক্ত করতে হবে।

### C. LSPosed/Magisk boundary

Magisk/LSPosed ব্যবহার করা হবে module placement, process scope এবং controlled interception-এর জন্য। কিন্তু:

- module default-disarmed থাকবে;
- target mapping ছাড়া hook active হবে না;
- unsupported path-এ fail closed হবে;
- factory MAC read-only থাকবে;
- arbitrary root shell, protected-file replacement বা uncontrolled driver modification করা হবে না;
- runtime enable/install/activation আলাদা approval ছাড়া করা হবে না।

---

## Mapping rules

প্রস্তাবিত mapping policy:

```text
match_mode = SSID অথবা SSID+BSSID
match_value = sanitized/local configuration reference
custom_effective_mac = locally administered, unicast MAC
custom_dhcp_hostname = bounded hostname
```

### MAC validation

Custom effective MAC গ্রহণের আগে:

- multicast bit সেট থাকা যাবে না;
- locally administered bit policy অনুযায়ী যাচাই করতে হবে;
- broadcast/zero MAC বাতিল করতে হবে;
- malformed বা duplicate mapping reject করতে হবে;
- factory MAC হিসেবে ভুল করে ব্যবহার করা যাবে না;
- mapping-এর বাইরে কোনো random fallback ব্যবহার করা যাবে না।

### Hostname validation

Custom DHCP hostname:

- bounded length-এর হবে;
- অনুমোদিত hostname character set ব্যবহার করবে;
- raw MAC, SSID, IMEI, serial বা credential বহন করবে না;
- target mapping ছাড়া অন্য network-এ পাঠানো যাবে না;
- empty বা malformed value হলে default Android behavior রাখা হবে।

---

## Network lifecycle

```text
DISCONNECTED
    ↓
NETWORK_MATCH_PENDING
    ↓
TARGET_MATCHED অথবা NON_TARGET

TARGET_MATCHED
    ├── effective-MAC capability check
    ├── DHCP-hostname capability check
    └── controlled target-network behavior

NON_TARGET
    └── no override; stock behavior

UNSUPPORTED / ERROR
    └── fail closed; no mutation
```

Roaming, reconnect, captive portal, Wi‑Fi toggle, airplane-mode transition এবং DHCP renewal-এর সময় mapping এক network-এর বাইরে leak হচ্ছে কি না পরীক্ষা করতে হবে।

---

## বর্তমান প্রকল্পের অবস্থান

### যা ইতিমধ্যে হয়েছে

- API 101 read-only probe তৈরি ও GitHub Actions-এ build হয়েছে।
- Probe Wi‑Fi class/method resolution এবং read-only handoff capability দেখে।
- `identity-core`-এ bounded policy, payload, envelope এবং slot-store design/test আছে।
- Control APK source আলাদা এবং default-disarmed।
- API 100 probe source ও artifacts সরানো হয়েছে।
- কোনো ফোনে APK install, module activation, hook, reconnect বা MAC/DHCP mutation করা হয়নি।

### যা এখনো হয়নি

- Per-SSID effective-MAC writer implement হয়নি।
- DHCP option 12 writer implement হয়নি।
- Android 14/XOS-এর exact NetworkStack/DhcpClient package/process verified হয়নি।
- Driver/HAL custom effective-MAC support verified হয়নি।
- Router-side MAC/hostname receipt test হয়নি।
- Live phone behavior test হয়নি।

বর্তমান safety values:

```text
DRIVER_CUSTOM_MAC=UNKNOWN_UNTESTED
DHCP_OPTION_12_PATH=UNVERIFIED
ROUTER_RECEIPT=NOT_TESTED
MODULE_DISABLE_RESTORE=NOT_TESTED
LIVE_PHONE_MUTATION=NOT_PERFORMED
```

---

## Fastest safe implementation plan

### Phase 1 — Device-specific read-only preflight

সংগ্রহ করতে হবে:

- Android/API level;
- OEM/build information;
- Wi‑Fi APEX/HAL/VINTF evidence;
- NetworkStack/DhcpClient package/process evidence;
- driver capability candidate;
- LSPosed framework/API evidence।

Collector sanitized থাকবে এবং raw MAC, SSID, BSSID, IMEI, serial, fingerprint, credential বা profile value report করবে না।

### Phase 2 — Offline mapping and synthetic tests

Device touch না করে test করতে হবে:

- SSID match/mismatch;
- SSID+BSSID match/mismatch;
- custom MAC validation;
- hostname validation;
- non-target network pass-through;
- malformed mapping fail-closed;
- reconnect/roaming state transitions;
- DHCP payload policy model।

### Phase 3 — Module implementation

শুধু verified device path অনুযায়ী:

- per-SSID effective-MAC adapter;
- NetworkStack/DHCP hostname adapter;
- mapping allowlist;
- default-disarmed switch;
- bounded sanitized logging;
- no target method invocation unless separately approved;
- no factory MAC write।

### Phase 4 — GitHub build and static review

Build output review করতে হবে:

- manifest/scope;
- module metadata;
- process/package scope;
- generated DEX strings;
- permissions;
- mapping defaults;
- SHA-256;
- source safety checks।

### Phase 5 — Controlled runtime evidence

শুধু আলাদা approval-এর পরে:

- target SSID-তে controlled test;
- non-target SSID comparison;
- router/DHCP receipt collection;
- disconnect/reconnect cleanup verification;
- factory MAC unchanged evidence;
- no raw identity in uploaded report।

---

## Acceptance criteria

Feature-কে complete বলা যাবে কেবল তখনই যখন সবগুলো সত্য হবে:

1. Factory/device MAC unchanged প্রমাণিত।
2. Target SSID-তে configured effective MAC router-side receipt-এ দেখা যায়।
3. Target SSID-তে configured DHCP hostname router/DHCP evidence-এ দেখা যায়।
4. অন্য SSID-তে কোনো custom MAC বা hostname override দেখা যায় না।
5. Disconnect/reconnect-এর পরে mapping leakage নেই।
6. Invalid mapping হলে fail-closed হয়।
7. No raw MAC/SSID/BSSID/IMEI/serial/credential report-এ থাকে।
8. APK/module default-disarmed থাকে এবং user approval ছাড়া install/enable হয় না।
9. Router-side evidence reproducible হয়।
10. Android 14/XOS build এবং driver-specific limitation documented থাকে।

---

## Non-goals

এই প্রকল্পের লক্ষ্য নয়:

- factory MAC permanently rewrite করা;
- সব Wi‑Fi network-এ global spoof করা;
- router authentication bypass করা;
- arbitrary protected system file replace করা;
- uncontrolled root-shell operation;
- network traffic interception;
- router configuration পরিবর্তন;
- credential বা private identity সংগ্রহ করা।

---

## গুরুত্বপূর্ণ সিদ্ধান্ত

এই প্রকল্পে **factory MAC unchanged + target SSID-specific effective MAC + target-specific DHCP hostname + non-target pass-through**—এই চারটি requirement একসাথে বজায় রাখতে হবে।

বর্তমান API 101 no-op APK কেবল preflight/reference; এটি final writer নয়। Final implementation-এর আগে device-specific Wi‑Fi driver এবং Android 14 NetworkStack path যাচাই বাধ্যতামূলক।
