# API 101 deferred Wi-Fi class-resolution design

Status: implemented and runtime-validated; no hook or target invocation was performed.

## Root cause established by the runtime stack

The failed callback was delivered while the system-server stack was in:

```text
android.telephony.PlapChaisteasProstee.startBootstrapServices(...)
com.android.server.SystemServer.run(...)
```

The callback therefore ran during the bootstrap-services phase. On modular Android Wi-Fi builds, `WifiConfigManager` is in the Wi-Fi APEX service library:

```text
/apex/com.android.wifi/javalib/service-wifi.jar
```

The Android framework starts that library later through a service-specific class loader when Wi-Fi services are started in `startOtherServices`. The runtime map showed `framework-wifi.jar`, but not a loaded `service-wifi.jar` at the callback point. The checked-in `service-wifi.jar` contains both:

```text
com.android.server.wifi.WifiConfigManager
getRandomizedMacAndUpdateIfNeeded(
    android.net.wifi.WifiConfiguration,
    boolean
): android.net.MacAddress
```

Therefore the previous `Class.forName(..., callbackLoader)` failure is expected at that early lifecycle point; it is not evidence that the target method is absent from the Wi-Fi module.

## Candidate fix

The candidate implementation keeps the same safety boundary and does not install a hook or invoke a target method:

1. Enter API 101 `onSystemServerStarting()` as before.
2. Do not treat the early base-loader lookup as the final target result.
3. Schedule one bounded, delayed read-only resolution attempt after system-server startup progresses.
4. Create a `PathClassLoader` for the documented Wi-Fi APEX service jar with the system-server loader as parent.
5. Resolve `WifiConfigManager` with initialization disabled.
6. Resolve the exact method signature with `getDeclaredMethod()`.
7. Emit `exact=true` only when class, parameters, return type, and method name all match.
8. Never call `setAccessible`, an invoker, `Method.invoke`, a hook API, a Wi-Fi API, a network API, or a configuration write.
9. On any failure, log and stop; no retry loop, mutation, or exception escape.

This is still a diagnostic class-resolution proof, not a hook or behavior test. It must not be described as proof that a future hook would be safe or that the target object instance is being invoked.

## Runtime validation

The user-uploaded archive `LSPosed_20261213_204735.zip` confirms the candidate produced:

```text
method_resolution ... exact=true
```

The exact result occurred through `/apex/com.android.wifi/javalib/service-wifi.jar`. The runtime capture contains no hook installation, target invocation, accessibility change, Wi-Fi/MAC/DHCP operation, network I/O, or configuration mutation.

## Device safety gate

The positive resolution result does not authorize or perform any of the following:

- reboot or soft reboot
- module toggle or scope change
- LSPosed log clearing
- Wi-Fi/MAC/DHCP operation
- network I/O
- target invocation or hook installation

The completed result is limited to read-only class and method-signature resolution.