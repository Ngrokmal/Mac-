# API 100 no-op probe: dependency ও build pin

এই variantটি current `mywalkb/LSPosed_mod v1.9.3_mod` framework-এর API 100 compatibility-এর জন্য আলাদা রাখা হয়েছে। API 101 variant-এর source বা metadata পরিবর্তন করে এটি বানানো হয়নি।

## API 100 source dependency

- Repository: `https://github.com/libxposed/api`
- Tag: `100`
- Immutable source commit: `9ae4d6ac36ef803e5fde096e543657a6ebc2d60e`
- Source behavior: `XposedInterface.API = 100`
- System-server lifecycle: `onSystemServerLoaded(SystemServerLoadedParam)`
- API 100 Maven publication is not available from Maven Central in this environment.
- CI therefore checks out the exact source commit, builds `api-release.aar`, extracts `classes.jar`, and records both SHA-256 values in the uploaded review files.

The generated classes JAR is compile-only. The framework supplies the API implementation at runtime.

## API 100 dependency-builder toolchain

- Source project AGP: `7.4.2`
- Source project Gradle wrapper/distribution: `8.0.1`
- Android compile SDK for API library build: `33`
- Android build tools for API library build: `33.0.2`
- Java: Temurin 17

## Probe app toolchain

- AGP: `8.7.3`
- Gradle: `8.9`
- Android compile/target SDK: `35`
- Minimum SDK: `34`
- Build tools: `35.0.0`
- API metadata: `minApiVersion=100`, `targetApiVersion=100`, `staticScope=true`
- Scope: exactly `system`

## GitHub Actions immutable references

- `actions/checkout`: `11d5960a326750d5838078e36cf38b85af677262`
- `actions/setup-java`: `cf277c60eb25467037889841efdb72551f06f6c3`
- `gradle/actions/setup-gradle` v6: `e8fca55a592a1b6a1217db26eec54c8faaf5aceb`
- `actions/upload-artifact`: `ea165f8d65b6e75b540449e92b4886f43607fa02`

Android SDK command-line tooling is discovered from the hosted `ubuntu-24.04` runner; exact platform/build-tools package versions are explicitly installed and recorded.

## Safety boundary

এটি source/build-only preparation। Workflow install, enable, scope change, reboot, Wi-Fi operation বা device runtime test করে না। APK তৈরি হলেও আলাদা manifest/metadata/scope/entry/Dex/SHA review এবং পৃথক install/runtime approval প্রয়োজন।
