# Wi-Fi No-op Probe API 100

এটি current `mywalkb/LSPosed_mod v1.9.3_mod`-এর API 100-এর জন্য আলাদা read-only no-op variant।

## কী করে

- API 100 constructor-এ module load/process diagnostics লেখে।
- কেবল `system` scope এবং confirmed system-server process-এ এগোয়।
- API 100 `onSystemServerLoaded()` callback reach log করে।
- exact `WifiConfigManager.getRandomizedMacAndUpdateIfNeeded(WifiConfiguration, boolean): MacAddress` signature resolve করে।
- কোনো hook, method invocation, MAC/DHCP mutation, Wi-Fi configuration write, reconnect বা network I/O করে না।

## API 100-specific boundary

এই variant-এর entry lifecycle API 101 variant-এর মতো `onModuleLoaded()`/`onSystemServerStarting()` নয়। এটি API 100 source contract অনুযায়ী:

```text
XposedModule(XposedContext, ModuleLoadedParam)
onSystemServerLoaded(SystemServerLoadedParam)
```

## Build path

Workflow:

```text
.github/workflows/api100-noop-probe-build.yml
```

Workflow আগে pinned `libxposed/api` source commit থেকে API 100 AAR বানায়, তারপর probe APK বানায়, এবং install না করে artifact review করে।

## Default safety

`PROBE_ENABLED` default OFF। CI-তে explicit `-PprobeEnabled=true` ছাড়া diagnostics active build হয় না। Unexpected process, missing class/method, signature mismatch বা exception হলে fail closed হয়।
