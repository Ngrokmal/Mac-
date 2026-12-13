# LSPosed v2.0.1 (7639) / API 101 compatibility analysis

Status: API 101 loading is runtime-confirmed; target class resolution is not.

## Inputs and provenance

- LSPosed archive: `LSPosed-v2.0.1-7639-release.zip`
- Reported release: `v2.0.1 (7639)`
- Archive SHA-256: `63185a9d8fbb887f17628a7d9bd7078b840c887d8a2e832c94fd06611efcb3e1`
- Embedded sidecar verification: 39/39 SHA-256 checks passed
- Framework dex SHA-256: `fd2161ec051c769e95ba9ae309553c47ebc20675c47b3f8f80d77db66098d116`
- Runtime archive: `LSPosed_20261213_192156.zip`
- Runtime archive was extracted and inspected read-only.

The static release archive contains API 101 framework markers including `API_101`, `LIB_API`, `onModuleLoaded`, `onSystemServerStarting`, and `getApiVersion`.

The pinned API dependency is the real `io.github.libxposed:api:101.0.1` contract:

- AAR SHA-256: `31ef4bd9d8e783354c0706ec29e5bd421011e73d20dbb01e08e9cf2658ba6047`
- classes JAR SHA-256: `2421b40ad9a0015731a1399fd547c7132ad73491a6b6864ce9c9f3d1bbf0a120`

## Static contract match

The API 101 module uses the separate API 101 source/lifecycle implementation and declares:

- `minApiVersion=101`
- `targetApiVersion=101`
- `staticScope=true`
- `exceptionMode=protective`
- exact scope: `system`
- entry class: `dev.arena.wifinoop.NoOpProbe`

The entry class extends the API 101 `XposedModule` and uses the API 101 `onModuleLoaded()` and `onSystemServerStarting(SystemServerStartingParam)` callbacks. The callback obtains the supplied class loader and performs only guarded, read-only reflection. It does not call an invoker, install a hook, invoke a target, write configuration, access the network, or perform a MAC/DHCP operation.

Conclusion: **static API 101 contract and metadata compatibility PASS**.

## Runtime lifecycle result

The user independently installed and activated the final API 101 APK. The runtime capture proves delivery into the intended process:

```text
(system)[dev.arena.wifinoop,WifiNoOpProbe]
module_loaded process=system isSystemServer=true runtimeApi=101 framework=LSPosed/2.0.1
system_server_callback entered classLoader=dalvik.system.PathClassLoader
```

The LSPosed database also maps `dev.arena.wifinoop` to `system`, user `0`.

Conclusion: **API 101 runtime lifecycle and system-only scope delivery PASS**.

## Target resolution result

The next result is:

```text
resolution_failed reason=class_not_found
java.lang.ClassNotFoundException: com.android.server.wifi.WifiConfigManager
```

No `exact=true` result exists in the runtime archive. The failure occurs on the first class lookup, before method enumeration or any possible hook/invocation path.

Therefore this run proves:

- API 101 callback delivery works.
- The module is scoped to system server as intended.
- The supplied system-server `PathClassLoader` could not resolve `com.android.server.wifi.WifiConfigManager` at that callback time.
- The fail-closed behavior works.
- No hook or target invocation occurred.

It does **not** prove that the class is absent from every process/class loader or from the device image.

## Why the static dependency and runtime result differ

The checked-in `service-wifi.jar` from the uploaded `javalib.zip` contains descriptors/strings for `WifiConfigManager` and `getRandomizedMacAndUpdateIfNeeded`. That is a static presence signal only. It is not proof that the callback's loader has that jar in its search path.

The runtime `system_server` memory map shows the modular Wi-Fi framework jar:

```text
/apex/com.android.wifi/javalib/framework-wifi.jar
```

The same map does not show a mapped `service-wifi.jar` in the observed callback window. The callback is documented by API 101 as the system-server startup phase, before critical services are started. On this Android 14/OEM build, the Wi-Fi implementation is modularized and may be loaded through a service-specific or APEX class-loader path rather than the base system-server loader.

The current evidence supports this diagnosis:

```text
callback delivery: working
system-server scope: working
base callback PathClassLoader lookup: working as a loader, but target not visible
WifiConfigManager at that time: not visible through that loader
```

Possible technical causes, in decreasing order of support from the capture:

1. `WifiConfigManager` is packaged in a modular Wi-Fi/service jar not visible through the callback's base `PathClassLoader`.
2. The class is loaded later or by a child/service-specific loader than the early `onSystemServerStarting()` loader.
3. This OEM's class/package layout differs from the checked-in/reference `javalib` artifact; the descriptor is present in the uploaded library but not necessarily in the boot-time runtime image/class path.
4. The target class name has changed or is hidden/relocated in this exact firmware build.

A `ClassNotFoundException` at the first lookup cannot distinguish these causes by itself. No claim of a successful target match should be made.

## Refined lifecycle diagnosis

The captured stack makes the timing issue more specific:

```text
android.telephony.PlapChaisteasProstee.startBootstrapServices(...)
com.android.server.SystemServer.run(...)
```

The API 101 callback is therefore running during the bootstrap-services phase. Android's modular Wi-Fi design places the service implementation, including `com.android.server.wifi.WifiConfigManager`, in `/apex/com.android.wifi/javalib/service-wifi.jar`; the Wi-Fi APEX also contains the separate `framework-wifi.jar`. The service jar is loaded later through a service-specific loader when the Wi-Fi system service is started from the later `startOtherServices` phase. This explains why the callback's base `PathClassLoader` cannot resolve the target at that point.

A candidate branch, `api101-deferred-wifi-loader`, records a read-only design that schedules one bounded delayed lookup and creates a `PathClassLoader` for the documented APEX service jar. It still does not install a hook, invoke a method, change accessibility, or perform Wi-Fi/network I/O. The candidate has passed the source verifier and a temporary Java syntax check, but it has **not** yet gone through the hosted Android APK build/review and has **not** been installed or device-tested.

This diagnosis is supported by the Android Open Source Project's Wi-Fi module documentation, which identifies `service-wifi.jar` and `framework-wifi.jar` as separate components of the `com.android.wifi` APEX: https://source.android.com/docs/core/ota/modular-system/wifi. The positive `exact=true` result remains unverified until the candidate is built and separately approved for a device retest.

## Stability and attribution boundary

In the post-callback `full.log` window, the capture shows no `FATAL EXCEPTION`, `system_server died`, `am_crash`, `am_anr`, `SIGSEGV`, `SIGABRT`, or probe-specific tombstone. The system-server PID continues logging after the callback.

The archive contains older system-server/Launcher ANRs and older tombstones, including a `zygote64` SIGSEGV at approximately 10:07:30, well before the API 101 callback at approximately 19:17:53. Those events are not evidence that this probe caused instability.

## Compatibility conclusion

| Layer | Result | Evidence |
|---|---|---|
| LSPosed release contains API 101 framework symbols | PASS | `framework.dex`, release archive inspection |
| API 101 module metadata/entry point | PASS | final APK and static verifier |
| API 101 callback delivery | PASS | `module_loaded`, `system_server_callback entered` |
| system-only scope delivery | PASS | runtime module DB/scope data |
| `WifiConfigManager` visible via callback loader | FAIL CLOSED | `ClassNotFoundException` |
| exact target method resolved | NOT REACHED | no `exact=true` |
| hook/invocation/mutation | NOT PERFORMED | source boundary and logs |
| post-callback probe-induced crash | NOT OBSERVED | continuing PID/logs; no crash markers |

The API 101 artifact is compatible with the reported LSPosed lifecycle, but the current target discovery is not compatible with this device's observed class-loader/package layout at `onSystemServerStarting()` time. Diagnosis is incomplete and remains a static/read-only engineering task. No Wi-Fi operation, MAC operation, DHCP operation, network I/O, reboot, scope change, or configuration mutation is authorized by this report.
