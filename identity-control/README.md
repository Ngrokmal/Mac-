# Wi-Fi Identity Control Shadow APK

This is a separate control-side Android app project for the selected API 101 framework-managed remote-file channel.

## Safety status

- `WRITER_ARMED=false` in the build.
- The launcher screen only checks framework service/remote capability.
- It does not publish a bundle.
- It does not install a hook, invoke a target, change Wi-Fi/MAC/DHCP, reconnect, reboot, or perform network I/O.
- The no-op system-server probe remains a separate read-only APK.

The dormant `RemoteFileSlotPublisher` accepts only an already signed bounded bundle and is not called by the app. It is included for compile-time contract review only; key provisioning and writer activation require a separate review.

## Selected dependency

```text
io.github.libxposed:service:101.0.0
```

The control app uses the framework service to observe remote capability. The system-server side reads the same framework-managed storage through the API 101 read-only surface.

## Intended next gate

Build and inspect this APK offline first. Do not install or launch it on the phone until the APK diff, signing/key provisioning, and writer-disable status are reviewed. The first future device run, if separately approved, should use a signed empty/disabled bundle and should not enable a MAC/DHCP behavior.
