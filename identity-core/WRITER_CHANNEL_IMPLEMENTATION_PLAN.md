# Selected writer-channel implementation plan

**Decision:** use `io.github.libxposed:service:101.0.0` from a separate control-side app component. Do not add a custom Binder service. Do not convert `noop-probe` into a writer.

## Build phases

### Phase 1 — offline (completed)

- canonical signed bundle model;
- strict bounded parser;
- Ed25519 verification;
- two-slot publication simulation;
- replay/expiry/invalid-payload rejection;
- shadow-only decision layer;
- 47 JVM tests green.

### Phase 2 — control-side APK build (next)

Create a separate control-side app component with:

- `io.github.libxposed:service:101.0.0`;
- `XposedServiceHelper` listener;
- capability check for `PROP_CAP_REMOTE`;
- no hook entry and no system-server code in the control process;
- Android Keystore-backed signer or an explicitly provisioned signing key;
- fixed remote slot names and pointer keys;
- bounded write, flush, local parse/verify, then pointer update;
- sanitized UI/status only.

The control app must first publish a signed **empty/disabled** bundle. It must not publish a custom-MAC bundle in the first device capability test.

### Phase 3 — module read-only proof

The existing system-server module reads the selected remote slot using the API 101 read-only surface and reports only:

- transport available/unavailable;
- payload accepted/rejected;
- generation status;
- shadow decision status.

It must not install a hook, invoke the Wi-Fi target, return a replacement value, reconnect, change MAC, or change DHCP.

### Phase 4 — mapping review

Only after the writer path is proven can the mapping strategy be reviewed. Current safe behavior remains shadow/pass-through. A custom-MAC bundle must remain disabled until mapping/interface equality and rollback are separately proven.

## Stop conditions

Stop before device activation if:

- service API is unavailable or below API 101;
- remote capability property is absent;
- writer/readback slot differs;
- signature or generation is invalid;
- any raw identity appears in logs;
- module target resolution changes;
- a target invocation or hook would be required for the writer proof.

## User/device action boundary

No installation or phone-side writer test is part of the current phase. Building the separate control APK is safe to do offline; activating it on the phone requires a separate manual confirmation after the APK, signing, and scope review.
