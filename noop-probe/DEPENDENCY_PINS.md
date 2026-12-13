# No-op probe: dependency ও build pin

এই ফাইলটি documentation-only নয়; CI-তে নিচের byte hash ও version-গুলো যাচাই করা হবে।

## Module API

- Coordinates: `io.github.libxposed:api:101.0.1`
- Upstream source tag: `101.0.1`
- Upstream source tag object/commit observed: `edeb8379c067b16b91af3cb526f5f04db25c06b6`
- Maven Central AAR URL: `https://repo1.maven.org/maven2/io/github/libxposed/api/101.0.1/api-101.0.1.aar`
- AAR size: `12,630` bytes
- AAR SHA-256: `31ef4bd9d8e783354c0706ec29e5bd421011e73d20dbb01e08e9cf2658ba6047`
- Checked-in copy: `app/libs/libxposed-api-101.0.1.aar`
- Extracted compile-time `classes.jar`: `app/libs/libxposed-api-101.0.1-classes.jar`
- Extracted `classes.jar` SHA-256: `2421b40ad9a0015731a1399fd547c7132ad73491a6b6864ce9c9f3d1bbf0a120`
- POM SHA-256 observed: `4d9830f07d0e3c0ca25fe61de6e4f5fcc346830f092b7bcda104e8867692b407`
- Gradle module metadata SHA-256 observed: `0f5be8a4a1e1f0a08deb52458467abfeaf52bec3166f7e3c45eb9887c448c38d`

`module.prop`-এ `minApiVersion=101` এবং `targetApiVersion=101` রাখা হয়েছে। API 102-এর নতুন hot-reload/detach feature ব্যবহার করা হয়নি; এতে পুরোনো modern-API-compatible framework-এর সঙ্গে probe-টি তুলনামূলকভাবে conservative থাকে। The reported LSPosed `v2.0.1 (7639)` runtime acceptance is now confirmed by the later deferred-resolution capture.

## Uploaded LSPosed 2.0.1 runtime evidence

The uploaded archive is reviewed separately from the compile-time AAR pin. The detailed static review is in `LSPOSED_2_0_1_API101_COMPATIBILITY.md`.

- Archive: `LSPosed-v2.0.1-7639-release.zip`
- Archive SHA-256: `63185a9d8fbb887f17628a7d9bd7078b840c887d8a2e832c94fd06611efcb3e1`
- `module.prop`: `v2.0.1 (7639)`, Android 8.1–17, Zygisk required
- `framework.dex` SHA-256: `fd2161ec051c769e95ba9ae309553c47ebc20675c47b3f8f80d77db66098d116`
- Direct framework markers: `API_101`, `LIB_API`, `onModuleLoaded`, `onSystemServerStarting`, `SystemServerStartingParam`, `getApiVersion`
- Archive sidecars: 39/39 payload hashes passed

The user-supplied runtime archives first confirmed device-side callback delivery into `system_server` with `runtimeApi=101` and `framework=LSPosed/2.0.1`; the early base-loader lookup failed closed. A later deferred-resolution archive confirmed the modular Wi-Fi service loader and exact target signature with `exact=true`. No hook or target invocation occurred. The runtime result is documented in `LSPOSED_2_0_1_API101_COMPATIBILITY.md` and `/home/user/NO_OP_PROBE_API101_RUNTIME_LOG_ANALYSIS.md`. It is not a replacement for the compile-time API AAR pin.

## Android build toolchain

- Android Gradle Plugin: `com.android.tools.build:gradle:8.7.3`
- AGP POM URL: `https://dl.google.com/dl/android/maven2/com/android/tools/build/gradle/8.7.3/gradle-8.7.3.pom`
- AGP plugin JAR SHA-256 (observed): `abb4f9e92c9838bd9989ba05968ec892189e16e23f42adba2e063843da04070d`
- AGP POM SHA-256 (observed): `c10a1933d89b11a57593d286530d7fb9884f62aed1afc6390a117baa6bb7be4c`
- AGP Gradle module metadata SHA-256 (observed): `16f4c87b4f1b7b3b99b3dbc237dc0fe2c5a6b6a6b3143ba46e4a35b1db996a65`
- Gradle distribution: `8.9-bin`
- Gradle distribution SHA-256: `d725d707bfabd4dfdc958c624003b3c80accc03f7037b5122c4b1d0ef15cecab`
- Java toolchain: `Temurin 17` in CI
- Android compile/target SDK: `35`; minimum SDK: `34`; build tools: `35.0.0`

## GitHub Actions immutable references

Workflow-এ moving tag নয়, observed immutable commit SHA ব্যবহার করা হয়েছে:

- `actions/checkout`: `11d5960a326750d5838078e36cf38b85af677262`
- `actions/setup-java`: `cf277c60eb25467037889841efdb72551f06f6c3`
- Android SDK command-line tooling: `ubuntu-24.04` hosted runner-এর preinstalled SDK; workflow exact `platforms;android-35` ও `build-tools;35.0.0` install/check করে। পুরোনো `android-actions/setup-android` action ব্যবহার করা হয়নি, কারণ বর্তমান SDK repository-তে তার default `tools` package আর resolve হয় না।
- `gradle/actions/setup-gradle` v6: `e8fca55a592a1b6a1217db26eec54c8faaf5aceb`
- `actions/upload-artifact`: `ea165f8d65b6e75b540449e92b4886f43607fa02`

Action SHA কেবল workflow action revision pin করে; upstream action-এর runtime semantics বা modified LSPosed artifact-এর compatibility-এর প্রমাণ নয়।

## Pin-এর সীমা

- API AAR-এর checked-in bytes এবং SHA-256 CI-তে যাচাই হবে।
- AGP/Gradle/SDK version exact করা হয়েছে; AGP-এর সব transitive artifact-এর পূর্ণ checksum lock এখনও করা হয়নি।
- এই limitation-এর কারণে build artifact-কে trusted/production-ready বলা যাবে না যতক্ষণ না CI log, APK manifest/metadata/scope/entry point এবং APK SHA-256 আলাদা করে review করা হয়।
