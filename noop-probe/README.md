# Wi-Fi No-op Probe API 101

এটি একটি **read-only, no-op modern LSPosed API 101 probe**। এটি MAC, DHCP, Wi-Fi configuration বা network state পরিবর্তন করে না। The API 101 source/lifecycle is separate from the API 100 variant in `noop-probe-api100/`.

The uploaded LSPosed `v2.0.1 (7639)` framework was statically reviewed and directly exposes the API 101 contract used here. See `LSPOSED_2_0_1_API101_COMPATIBILITY.md`. The `api101-deferred-wifi-loader` implementation addresses the modular Wi-Fi APEX lifecycle/class-loader timing mismatch without adding a hook or target invocation; runtime `exact=true` is confirmed in the latest user-uploaded log.

## কী পরীক্ষা করে

1. Module entry `onModuleLoaded()`-এ load/process diagnostics লেখে।
2. কেবল `system` scope-এ প্রত্যাশিত `system_server` process confirmation থাকলে পরের ধাপে যায়।
3. `onSystemServerStarting()` callback এবং framework-provided class loader reach হয়েছে কি না লেখে।
4. Exact class/method resolution করে:
   - class: `com.android.server.wifi.WifiConfigManager`
   - method: `getRandomizedMacAndUpdateIfNeeded`
   - parameters: `android.net.wifi.WifiConfiguration, boolean`
   - return: `android.net.MacAddress`
5. API 101-এর read-only handoff surfaces observe করে:
   - `listRemoteFiles()` capability ও file count;
   - fixed group `dev.arena.wifinoop.identity.v1`-এর `getRemotePreferences()` availability ও key count;
   - কোনো preference value, file content বা personal data log করে না।

Resolution-এর সময় `Class.forName(..., initialize=false)` এবং `getDeclaredMethod(...)` ছাড়া target-এর ওপর কোনো operation নেই। Handoff observation-এ কোনো preference edit, file open, method invoke, hook, `setAccessible`, `chain.proceed`, configuration write, Wi-Fi reconnect, DHCP/network I/O—কোনোটিই নেই।

## Safety boundaries

- `META-INF/xposed/scope.list`-এ একমাত্র scope: `system`।
- `staticScope=true` এবং `exceptionMode=protective`।
- Compile-time kill switch: `PROBE_ENABLED`; default build-এ `false`। CI build-এ এটি কেবল explicit `-PprobeEnabled=true` দিয়ে on করা হয়।
- Unexpected process, missing class, missing exact method, signature mismatch বা অন্য error হলে fail closed; fallback hook বা mutation নেই।
- প্রতি module generation-এ load/resolution/failure log একবারের বেশি করার চেষ্টা নেই।
- APK-তে কোনো `INTERNET` permission নেই এবং কোনো activity/service/provider/receiver declare করা হয়নি।

## Build

Local environment-এ Android SDK/Gradle না থাকায় local APK build করা হয়নি। নির্দিষ্ট GitHub Actions workflow:

```text
.github/workflows/noop-probe-build.yml
```

Workflow Android SDK 35, build tools 35.0.0, Temurin 17, AGP 8.7.3 এবং Gradle 8.9 ব্যবহার করে। API AAR-এর checked-in copy SHA-256 দিয়ে যাচাই করে তারপর debug APK বানায়।

## Installation gate

Build হলেও install/enable/scope change/runtime test স্বয়ংক্রিয় নয়। প্রথমে APK-এর manifest, `module.prop`, `scope.list`, `java_init.list`, generated DEX strings, build flag এবং SHA-256 review করতে হবে। এরপর আলাদা user approval ছাড়া device-এ কোনো install/enable বা LSPosed setting change করা যাবে না। User independently activated the deferred API 101 module; the latest capture confirms `WifiConfigManager` exact method resolution with `exact=true` and both read-only handoff surfaces available with zero entries. No hook, invocation, Wi-Fi/MAC/DHCP operation, or network I/O occurred. See `LSPOSED_2_0_1_API101_COMPATIBILITY.md` and `ANDROID14_RUNTIME_ANALYSIS_20261214.md` for the runtime analysis; the offline Android 14 core gate is documented in `../identity-core/ANDROID14_CORE_MASTER_PLAN.md`.

## Device capability preflight

JAR/Dex static audit-এর বাইরে phone থেকে প্রয়োজনীয় sanitized evidence সংগ্রহের জন্য:

```bash
python3 tools/collect_android14_preflight.py \\
  --format md \\
  --out /tmp/android14_preflight.md
```

Host computer-এর Downloads folder-এ sanitized JSON এবং একই JSON-এর TXT copy বানাতে:

```bash
python3 tools/collect_android14_preflight.py \\
  --download
```

এতে `~/Downloads/android14_preflight_YYYYMMDD_HHMMSS.json` এবং `.txt` তৈরি হবে। এই write শুধু host computer-এ হয়; ফোনে কোনো `adb push` বা device mutation হয় না।

ADB ছাড়া ফোনের Termux থেকে root read-only collection চালাতে:

```bash
termux-setup-storage   # প্রথমবার একবার; Android storage permission দিন
python3 ~/storage/downloads/collect_android14_preflight.py \\
  --termux \\
  --download
```

এটাই final Termux command। `su`/Magisk root access লাগবে। Report সরাসরি `~/storage/downloads/` অর্থাৎ ফোনের `Download` folder-এ `.json` এবং `.txt` হিসেবে যাবে। Android 14 / XOS 14.5-safe mode-এ optional `cmd wifi status`, `iw`, `hwservicemanager` এবং OEM-অনির্ভর settings/package-path command চালানো হয় না; fixed APEX, `dumpsys`, sysfs, lshal, VINTF, process এবং guarded package-list evidence ব্যবহার করা হয়। ফলে unsupported shell command-এর error report-এ আসবে না। Root না থাকলে script fail-closed করবে।

এই collector ADB অথবা Termux-root read-only commands ব্যবহার করে APEX/HAL/VINTF/driver/DHCP-candidate/LSPosed metadata সংগ্রহ করে। Raw MAC, SSID, BSSID, hostname, profile value বা serial report-এ দেয় না। `DRIVER_CUSTOM_MAC`, DHCP option 12 এবং router receipt ইচ্ছাকৃতভাবে unverified/not-tested থাকে; এগুলোর জন্য পরের controlled behavioral test প্রয়োজন। পূর্ণ boundary ও field তালিকা দেখুন `READ_ONLY_DEVICE_PREFLIGHT.md`-এ।
