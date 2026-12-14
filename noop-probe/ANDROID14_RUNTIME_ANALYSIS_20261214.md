# Android 14 runtime observation — 2026-12-14

## Input

- GitHub main upload: `LSPosed_20261214_074842.zip`
- extracted runtime log: `log/verbose_2026-12-14T07:41:38.118439.log`
- module log: `log/modules_2026-12-14T07:41:38.120776.log`

## Observation result: PASS

The new build produced all required read-only metadata:

```text
module_loaded process=system isSystemServer=true runtimeApi=101
handoff_observation remote_files status=available count=0
handoff_observation remote_preferences status=available group=dev.arena.wifinoop.identity.v1 key_count=0
system_server_callback entered classLoader=dalvik.system.PathClassLoader
deferred_resolution entered loader=dalvik.system.PathClassLoader path=/apex/com.android.wifi/javalib/service-wifi.jar
method_resolution class=com.android.server.wifi.WifiConfigManager method=getRandomizedMacAndUpdateIfNeeded ... exact=true
```

The observer proves that the two API 101 read surfaces are available. Both counts are zero, so no profile/file content was delivered. The observer does not read values, write preferences, open files, invoke the target, or modify Wi-Fi state.

## Error classification

### Separate from this module

- `LSPosedManager` module-repository fetch errors (`403`): manager UI/network repository issue.
- optional Transsion class-not-found/fallback messages;
- MediaTek `FmRadioPackageManager` registry message;
- startup `.dm` and SQLite warnings;
- vendor `TranCPUBooster` `NoSuchMethodError` later in the full log.

### Non-fatal framework startup timing

`LSPosedService ... service package is not started, wait 1s` appears during startup, followed by `sent service to bridge`. The module still loads and emits the required observations.

### Hard-failure search

No module-specific `FATAL EXCEPTION`, target-resolution failure, handoff `denied/unsupported/failed`, or system-server death was found in the reviewed runtime window.

## Conclusion

The repeated errors do not explain a failure of the Android handoff observer. The observer itself now passes. The remaining `0` counts are an empty handoff state, not an unavailable capability. Actual authenticated profile delivery remains intentionally unimplemented and must not be inferred from this log.
