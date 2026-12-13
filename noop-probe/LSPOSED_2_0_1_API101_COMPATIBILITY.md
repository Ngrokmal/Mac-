# LSPosed 2.0.1 / API 101 compatibility review

This document records a read-only static review of the LSPosed archive uploaded to the repository and the API 101 no-op probe contract. It is not proof of device-side module callback success.

## Uploaded framework identity

- Repository upload commit observed: `a58119fa...` (`Add files via upload`)
- Archive: `LSPosed-v2.0.1-7639-release.zip`
- Whole archive SHA-256: `63185a9d8fbb887f17628a7d9bd7078b840c887d8a2e832c94fd06611efcb3e1`
- Archive size: `11,392,759` bytes
- `module.prop` identity:
  - `id=zygisk_lsposed`
  - `version=v2.0.1 (7639)`
  - `versionCode=7639`
  - `description=... Supports Android 8.1 ~ 17. Requires Zygisk enabled.`
- The uploaded archive contains 39 SHA-256 sidecars; all 39 sidecar hashes match their corresponding payload files.

Core payload hashes:

```text
module.prop:
282e4bcf7244a5a23e9ab183e6b4c69d6aca38d0fb85d64484c7d3aff2a0ea58

framework.dex:
fd2161ec051c769e95ba9ae309553c47ebc20675c47b3f8f80d77db66098d116

daemon.apk:
7efb106f1d8f638fdbb2407a9e4b6b9d509d9c28a3ff3908d96164939b45805a

manager.apk:
55074c31d27d3147986d2458a994daaf9ea1035525eebbcd52f8db3748c0ae89

arm64 libframework.so:
9bf7150b3f0ccb15273f7bd754132e14b5272b04d1e60dc66795e16637f4a450

arm64 libpreload.so:
35f58673de592b192086b1ea9ce3b3e2e12acd55783dfc4342b8066a129e0835
```

Sidecar consistency is an integrity check of the uploaded archive only; it is not an independent cryptographic authenticity/signature verification of the release source.

## Direct API 101 evidence in the uploaded framework

`framework.dex` is Dalvik DEX version 038. Static strings and class descriptors include:

- `API_101`
- `LIB_API`
- `PROP_CAP_SYSTEM`
- `PROP_CAP_REMOTE`
- `PROP_RT_API_PROTECTION`
- `io/github/libxposed/api/XposedInterface`
- `io/github/libxposed/api/XposedModule`
- `XposedModuleInterface$ModuleLoadedParam`
- `XposedModuleInterface$SystemServerStartingParam`
- `onModuleLoaded`
- `onSystemServerStarting`
- `getApiVersion`
- `HookBuilder`
- `detachFd`
- `callOnSystemServerLoaded`

No `API_100` or `API_102` marker was found in the extracted framework dex strings. This is only a static observation, not a complete feature census. The direct evidence therefore points to API 101 as the intended modern libxposed contract for this uploaded framework; it is not a reason to mutate the existing API 100 source/lifecycle.

The framework therefore exposes the modern API 101 lifecycle used by this project. The presence of the internal `callOnSystemServerLoaded` string does not change the selected public module lifecycle: the API 101 module contract is `onModuleLoaded` followed by `onSystemServerStarting`.

## Pinned compile-time API 101 contract

The checked-in API dependency is independent from the LSPosed runtime ZIP:

- Coordinate: `io.github.libxposed:api:101.0.1`
- Source commit recorded in `DEPENDENCY_PINS.md`: `edeb8379c067b16b91af3cb526f5f04db25c06b6`
- AAR SHA-256: `31ef4bd9d8e783354c0706ec29e5bd421011e73d20dbb01e08e9cf2658ba6047`
- classes.jar SHA-256: `2421b40ad9a0015731a1399fd547c7132ad73491a6b6864ce9c9f3d1bbf0a120`

Bytecode inspection of the checked-in API 101 classes JAR confirms:

- `XposedInterface.API_101 = 101`
- `XposedInterface.LIB_API = 101`
- `XposedInterface.getApiVersion()` exists
- `XposedModule` has the no-argument constructor
- `ModuleLoadedParam.isSystemServer()` and `getProcessName()` exist
- `SystemServerStartingParam.getClassLoader()` exists
- `XposedInterface.log(int, String, String)` and throwable overload exist

## Probe/source alignment

The API 101 source in this project:

- Uses the no-argument API 101 `XposedModule` constructor.
- Overrides `onModuleLoaded(ModuleLoadedParam)`.
- Overrides `onSystemServerStarting(SystemServerStartingParam)`.
- Uses `system` as its only scope.
- Declares `minApiVersion=101` and `targetApiVersion=101`.
- Resolves only:
  - `com.android.server.wifi.WifiConfigManager`
  - `getRandomizedMacAndUpdateIfNeeded(android.net.wifi.WifiConfiguration, boolean)`
  - return type `android.net.MacAddress`
- Uses `Class.forName(..., false, classLoader)` and `getDeclaredMethod(...)` only.
- Does not register a hook, invoke the target method, change accessibility, write Wi-Fi state, perform network I/O, or load a native library.
- Fails closed on unexpected process, missing classes, missing method, linkage errors, and other resolution failures.

Local source verifier result before the API 101 branch build: `PASS: source, metadata, narrow scope, and dependency hash checks`.

## Compatibility conclusion

Static compatibility is **strongly supported**:

1. The uploaded LSPosed 2.0.1 framework directly contains API 101 identifiers and the exact modern lifecycle symbols used by the probe.
2. The checked-in compile-time API 101 contract has matching constants, constructor, callbacks, and parameter interfaces.
3. The device is Android 14 / API 34, inside the uploaded framework's stated Android 8.1–17 range.
4. The API 100 lifecycle is intentionally not being substituted or represented by metadata changes; this build remains a separate API 101 source/lifecycle implementation.

Runtime status remains unproven until a later, separately approved enablement/reboot and log review. No device install, scope change, probe enablement, Wi-Fi/MAC/DHCP operation, or runtime test is part of this static review.
