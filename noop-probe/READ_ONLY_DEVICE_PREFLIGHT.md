# Android 14 device-side capability preflight

`tools/collect_android14_preflight.py` হলো **host-side ADB collector**। এটি ফোনে কোনো module install, enable, hook, reconnect বা network change করে না। Repository-তে থাকা `javalib.zip`/JAR-এর static DEX audit আলাদা tool-এর কাজ; এই collector সেই JAR parse করে না। প্রয়োজন হলে device-এর fixed `service-wifi.jar`-এর **metadata ও SHA-256 hash মাত্র** নেয়, byte/content report করে না—local uploaded JAR-এর সঙ্গে runtime identity মিলানোর জন্য।

## কী সংগ্রহ করে

- Android release/SDK, first API, vendor API/build SDK, VNDK এবং safe boot/SELinux state;
- `com.android.wifi` package/APEX path, `service-wifi.jar` metadata/hash এবং `system_server` map evidence;
- Binder/HAL service names, `lshal`/`hwservicemanager` signal এবং relevant VINTF Wi-Fi HAL entries;
- Wi-Fi interface state, MTU, driver/firmware metadata এবং current interface address-এর SHA-256—raw MAC নয়;
- `dumpsys wifi`/`dumpsys connectivity` থেকে field-count/boolean signal মাত্র—SSID, BSSID, PSK, hostname বা profile value নয়;
- NetworkStack/DHCP candidate package/process/property-key evidence;
- redacted `WifiConfigStore.xml` presence, size ও hash; file content পড়ে report করে না;
- `dev.arena.wifinoop` package/process/runtime-log summary; optional runtime log দিলে system scope, API, exact target এবং handoff capability metadata parse করে;
- final classification:

```text
FRAMEWORK_PATH          = READY / MISSING / UNKNOWN
WIFI_HAL_PRESENT        = YES / NO / UNKNOWN
DRIVER_CUSTOM_MAC       = UNKNOWN_UNTESTED
DHCP_OPTION_12_PATH     = UNVERIFIED
ROUTER_RECEIPT          = NOT_TESTED
SYSTEM_BASELINE_MUTATED = NO_BY_THIS_SCRIPT
MODULE_DISABLE_RESTORE  = NOT_TESTED
```

## Run

ফোনে USB debugging চালু রেখে host-এ:

```bash
python3 noop-probe/tools/collect_android14_preflight.py \
  --format md \
  --out /tmp/android14_preflight.md
```

একাধিক device থাকলে serial ব্যবহার করা যাবে; report-এ raw serial আসে না, শুধু SHA-256 digest থাকে:

```bash
python3 noop-probe/tools/collect_android14_preflight.py \
  --serial '<adb-serial>' \
  --format json \
  --out /tmp/android14_preflight.json
```

সর্বশেষ runtime log archive থেকে optional summary যোগ করতে:

```bash
python3 noop-probe/tools/collect_android14_preflight.py \
  --runtime-log '/path/to/verbose.log' \
  --runtime-log '/path/to/full.log' \
  --format md \
  --out /tmp/android14_preflight.md
```

Host computer-এর Downloads folder-এ একই sanitized result-এর `.json` এবং `.txt` দুইটি copy বানাতে:

```bash
python3 noop-probe/tools/collect_android14_preflight.py \\
  --download
```

এতে সাধারণত তৈরি হবে:

```text
~/Downloads/android14_preflight_YYYYMMDD_HHMMSS.json
~/Downloads/android14_preflight_YYYYMMDD_HHMMSS.txt
```

ADB ছাড়া ফোনের Termux থেকে root read-only collection এবং ফোনের Download folder-এ automatic save করতে:

```bash
termux-setup-storage   # প্রথমবার একবার; storage permission দিন
python3 ~/storage/downloads/collect_android14_preflight.py \\
  --termux \\
  --download
```

Termux mode-এ `su`/Magisk root access আবশ্যক। এই mode Android 14 / XOS 14.5-এর জন্য optional বা OEM-ভেদে অনুপস্থিত `cmd wifi status`, `iw`, `hwservicemanager` এবং repeated settings/package-path command ইচ্ছাকৃতভাবে চালায় না। Fixed APEX/JAR metadata, `dumpsys wifi`, `dumpsys connectivity`, sysfs, `lshal`, VINTF, process list এবং guarded package-list ব্যবহার করে। তাই unsupported command-এর shell error report-এ ঢোকে না। Default output `~/storage/downloads/`-এ যায়, যা ফোনের shared `Download` folder। `.txt` ফাইলটি full sanitized JSON-এর plain-text copy। অন্য folder চাইলে `--downloads-dir '/path/to/folder'` ব্যবহার করুন।

এই local file write-ও report save করার জন্যই; ফোনের system/vendor/modem/SELinux, MAC, DHCP, Wi-Fi association বা saved mapping mutate করে না।

## ইচ্ছাকৃতভাবে যা করে না

- `setprop`, `settings put`, `ip link`, `iw scan/connect/disconnect`;
- Wi-Fi association/reconnect, DHCP renew/release বা packet injection;
- interface MAC/hostname mutation, global hostname change বা `WifiConfigStore` write;
- `adb root`, install/push/pull, reboot, module/LSPosed configuration change;
- hook target resolve করার পর invoke করা;
- router-এ custom MAC/hostname পাঠানোর দাবি করা।

`DRIVER_CUSTOM_MAC`, `DHCP_OPTION_12_PATH` এবং `ROUTER_RECEIPT` ইচ্ছাকৃতভাবে non-success state-এ থাকে। এগুলো প্রমাণ করতে পরের ধাপে আলাদা controlled behavioral test এবং router-side evidence লাগবে।
