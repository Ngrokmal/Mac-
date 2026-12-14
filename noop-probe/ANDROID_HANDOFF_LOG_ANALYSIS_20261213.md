# Android handoff/log observation analysis

পর্যালোচিত runtime archive:

- `/home/user/lsposed_runtime_20261213_204735.zip`
- extracted verbose log: `log/verbose_2026-12-13T20:45:40.096257.log`
- module log: `log/modules_2026-12-13T20:45:40.098587.log`
- module DB exports: `db_modules.txt`, `db_scope.txt`

## Positive result: system-only no-op probe loaded

নিম্নলিখিত sequence পাওয়া গেছে:

1. `module_loaded process=system isSystemServer=true runtimeApi=101 framework=LSPosed/2.0.1`
2. `system_server_callback entered classLoader=dalvik.system.PathClassLoader`
3. deferred resolution scheduled for `/apex/com.android.wifi/javalib/service-wifi.jar`
4. deferred resolution entered after 30 seconds
5. exact target resolution succeeded:
   - class: `com.android.server.wifi.WifiConfigManager`
   - method: `getRandomizedMacAndUpdateIfNeeded`
   - return: `android.net.MacAddress`
   - parameters: `android.net.wifi.WifiConfiguration,boolean`
   - `exact=true`

এটি module loading এবং read-only class/method resolution প্রমাণ করে। Method invoke, hook বা Wi-Fi mutation-এর কোনো log নেই।

## Handoff observer-এর ফল

এই archive-এ `handoff_observation`, `remote_files` বা `remote_preferences` কোনো line নেই। কারণ archive-এর APK review-তে source commit ছিল:

`f247ab2178337892606d3d86ade06d69e5add837` — `Defer API 101 Wi-Fi class resolution`

বর্তমান read-only handoff observer commit `f58cdda` পরে যোগ হয়েছে। তাই এই runtime capture নতুন observer build-এর নয়। নতুন observer-এর capability log এই archive থেকে দাবি করা যাবে না।

Runtime DB-তে module এবং system scope active দেখা যাচ্ছে:

- module: `dev.arena.wifinoop`
- scope: `system`
- APK build flag: `probeEnabled=true`

## প্রধান error/warning শ্রেণিবিন্যাস

### Module-এর সঙ্গে সরাসরি সম্পর্ক পাওয়া যায়নি

- `LSPosedManager Failed to load repo ... 403` — LSPosed Manager-এর module-repository fetch ব্যর্থতা; system-server module load বা target resolution ব্যর্থ হয়নি।
- Transsion optional `ClassNotFoundException` — `TranActivityThreadLinkplusImpl` এবং `NotificationLiceFactory`; log-এই default implementation fallback দেখা যায়।
- `MtkSystemServiceRegistry Exception while getting FmRadioPackageManager class` — vendor FM-radio integration; Wi-Fi probe-এর target নয়।
- optional `.dm` file missing এবং early SQLite global-setting warning — startup-time platform/vendor warnings।
- `TranCPUBooster NoSuchMethodError` — vendor compatibility issue; repeated হলেও `WifiNoOpProbe` থেকে আসেনি।
- resource/package-ID এবং large package-manager transaction warnings — system/vendor startup noise; module-specific নয়।

### Crash attribution

এই runtime window-তে `WifiNoOpProbe`-এর exception, `NoSuchMethodError`, `FATAL EXCEPTION`, hook failure বা system-server death-এর evidence পাওয়া যায়নি। Archive-এ পুরনো ANR/tombstone আছে, কিন্তু সেগুলো এই module-load event-এর সঙ্গে সময়গতভাবে যুক্ত নয়।

## Wi-Fi requirement conclusion

Target resolution-এর সময় Wi-Fi connection প্রয়োজন হয়নি। Full log-এ পরে `isWifiConnected=false` থাকা অবস্থায়ও system-server/module চলমান ছিল। এই observer/capability test-এর জন্য Wi-Fi connected রাখা প্রয়োজন নেই।

## পরবর্তী নিরাপদ observation gate

বর্তমান `f58cdda` source-এর নতুন APK install/activate না করে `handoff_observation` log প্রত্যাশা করা যাবে না। নতুন capture-এ কেবল এই metadata lines খোঁজা উচিত:

- `handoff_observation remote_files ...`
- `handoff_observation remote_preferences ...`

এই ধাপেও profile content, key material, file content, Wi-Fi state, MAC বা DHCP data log করার কথা নয়। Device install, LSPosed change, reboot এবং log capture আলাদা user-authorized action; এই analysis কোনো live device mutation করেনি।
