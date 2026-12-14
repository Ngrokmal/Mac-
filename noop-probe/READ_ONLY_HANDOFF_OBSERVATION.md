# API 101 Android handoff observation boundary

এই source change actual writer বা live configuration handoff নয়। এটি existing system-only no-op probe-এর মধ্যে API 101-এর read-only surfaces observe করার জন্য:

- `listRemoteFiles()` — শুধু capability status এবং file count;
- `getRemotePreferences("dev.arena.wifinoop.identity.v1")` — শুধু capability status এবং key count।

কোনো preference value, remote file content, token, password বা user data log হয় না। `SharedPreferences.edit()` এবং `openRemoteFile()` source-এ রাখা হয়নি।

## কী প্রমাণ হবে

পরবর্তী separately approved build/observation-এ এগুলো আলাদা করে report করা যাবে:

- remote file surface supported/unsupported/denied/failed;
- remote preference surface supported/unsupported/denied/failed;
- observed key count metadata।

## কী প্রমাণ হবে না

এই observer একা প্রমাণ করবে না:

- ordinary control APK এই channel-এ লিখতে পারে;
- signature বা authentication bypass করা যাবে;
- profile bundle successfully delivered হয়েছে;
- framework mapping বা interface MAC বদলেছে;
- DHCP hostname transmitted হয়েছে;
- router কোনো metadata দেখেছে।

## Device gate

Source default kill switch `PROBE_ENABLED=false` থাকে। এই change build করা হলেও device-এ APK install, LSPosed enablement/scope change, reboot, hook invocation, target invocation, Wi-Fi operation বা network mutation স্বয়ংক্রিয়ভাবে হবে না। Actual observation পেতে আলাদা user-authorized build/install/activation এবং read-only log capture প্রয়োজন।
