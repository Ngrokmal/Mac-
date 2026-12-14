# Authenticated profile writer-channel design

**Status: design only. No writer has been installed, no Android preference/file has been written, and no device operation has been performed.**

## Why the current observer is not a writer

The API 101 module currently observes two capability surfaces:

- remote preferences;
- remote files.

The public libxposed API documents that remote preferences are read-only in hooked apps and remote files are opened read-only. The current `NoOpProbe` correctly performs only capability/count observation. It must not be changed to assume that observation grants write access.

Reference: <https://raw.githubusercontent.com/libxposed/api/master/api/src/main/java/io/github/libxposed/api/XposedInterface.java>

## Recommended data flow

```text
Control APK / user UI
        |
        | validate local input
        | create canonical bundle
        | sign with Keystore-held Ed25519 private key
        v
Authenticated transport boundary
        |
        | opaque bounded payload + signature
        | atomic replacement, generation monotonicity
        v
Module-side reader
        |
        | parse strictly
        | verify pinned public key and key id
        | reject replay/expiry/invalid profile set
        v
Atomic in-memory snapshot
        |
        v
Shadow/policy decision only
```

The module never receives or logs a private key. The module-side `ProfileHandoffPayloadParser`, `ProfileHandoffVerifier`, `AtomicProfileStore`, and `RemoteHandoffSlotStore` are the offline reference implementation for the final stages. `RemoteHandoffSlotStore` models inactive-slot publication and pointer switching without touching Android storage.

## Transport decision

**Selected: Candidate A — framework-managed remote file/preferences writer.**

The module-side API 101 observer is read-only, but the official API 101 service-side contract provides the module application with framework-mediated remote preferences/files access. The device report already shows both remote surfaces as available. A separate control-side app component will use the API 101 service artifact, pinned to `io.github.libxposed:service:101.0.0`, while the existing `noop-probe` APK remains read-only and the system-server module continues to use the read-only API surface. The no-op probe itself will not be turned into a writer.

References:

- LSPosed modern API guide: <https://github.com/LSPosed/LSPosed/wiki/Develop-Xposed-Modules-Using-Modern-Xposed-API>
- API 101 service source: <https://raw.githubusercontent.com/libxposed/service/101.0.0/service/src/main/java/io/github/libxposed/service/XposedService.java>
- API 101 service artifact metadata: <https://repo1.maven.org/maven2/io/github/libxposed/service/maven-metadata.xml>

The writer will use framework-managed remote storage rather than a custom Binder protocol, exported provider, root shell, or protected-file edit. Candidate B, a custom signature-protected control service, is **not selected** because it adds a second IPC trust boundary that the framework already supplies.

### Selected transport protocol

- remote preference group: `dev.arena.wifinoop.identity.v1`;
- two fixed remote file slots: `handoff.slot0` and `handoff.slot1`;
- pointer keys: `active_slot` and `active_generation`;
- payload in each slot is an opaque bounded canonical bundle plus signature;
- control app writes the inactive slot, flushes it, locally parses/verifies it, then flips the pointer;
- module reads the pointer and selected slot through read-only APIs;
- invalid/partial slot keeps the last valid in-memory snapshot or falls back to pass-through;
- signed empty bundle is the disable operation;
- old valid slot is not deleted until the new slot is verified.

The pointer is only a selection hint. The signature on the slot payload is the trust decision. A malicious or torn pointer cannot make an unverified profile active.

Required proof remains:

- control package identity and certificate are authenticated by the framework service;
- the framework, not an arbitrary root shell, owns the shared storage boundary;
- writes are bounded and versioned;
- the module can read a complete opaque payload;
- disable/empty bundle is deliverable;
- transport failure leaves the last valid snapshot or pass-through according to policy;
- no raw profile values enter framework logs.

### Candidate B — custom signature-protected control service

**Not selected.** A custom service would require its own exported-component, UID, certificate, lifecycle, Binder-death, and permission review. It is unnecessary while the framework-managed API 101 service provides the required module-app-to-remote-storage boundary.

### Rejected channels

- arbitrary root-shell writer;
- direct edit of `WifiConfigStore.xml`;
- unauthenticated exported `ContentProvider`;
- global shared preference readable by unrelated apps;
- raw profile values in logcat;
- a module-side `SharedPreferences.edit()` attempt on a read-only remote preference surface;
- network/cloud transport for the profile.

## Bundle contract

The existing bundle fields remain the minimum contract:

- schema/domain version;
- pinned `keyId`;
- strictly increasing `generation`;
- `issuedAtEpochMs` and `expiresAtEpochMs`;
- complete profile list;
- Ed25519 signature.

The canonical payload must be signed before transport. The transport must not rewrite fields after signing.

A signed empty profile set is the preferred disable/clear semantic. It causes policy pass-through while preserving generation monotonicity. A local emergency disable must also clear the active in-memory snapshot without deleting unrelated user data.

## Key and replay rules

1. Private key is created/held on the control side, not in the module.
2. Module pins the public key and key ID at build time.
3. Key rotation requires an explicit new trust configuration/review; an arbitrary payload cannot replace the pinned key.
4. `generation <= lastAcceptedGeneration` is rejected.
5. Expired, not-yet-valid, malformed, wrong-key, duplicate-MAC, or invalid-profile bundles are rejected.
6. Rejecting a new bundle leaves the prior valid snapshot unchanged, unless the user invokes the separate disable path.
7. Process restart begins from disabled/pass-through until a fresh valid bundle is read.

## Atomicity and privacy

The control side may prepare a temporary opaque payload and atomically publish it only through the approved transport. The module reads the complete payload into a bounded buffer, parses it, verifies it, and then swaps the immutable snapshot in one operation.

Only sanitized counters/reasons may be logged:

- `handoff=accepted|rejected`;
- `reason=...`;
- generation presence/monotonicity status;
- profile count only if the privacy review allows it.

Never log or report SSID, BSSID, MAC, hostname, serial, fingerprint, password, token, raw bundle bytes, or signature bytes.

## Writer-channel acceptance tests

The transport is not ready for a phone until offline tests prove:

- valid signed bundle accepted;
- bad signature rejected;
- wrong key ID rejected;
- expired/not-yet-valid bundle rejected;
- replayed generation rejected;
- duplicate active MAC rejected;
- malformed hostname rejected;
- truncated/oversized/trailing payload rejected;
- failed replacement leaves old snapshot unchanged;
- signed empty bundle disables to pass-through;
- restart/transport failure is pass-through;
- unauthorized package/UID/certificate is rejected;
- no raw values are present in sanitized logs.

## Current decision

The authenticated writer channel is now selected: **framework-managed API 101 remote file/preferences via `io.github.libxposed:service:101.0.0`**. The two-slot protocol is modeled and tested offline. It cannot be activated on the phone until the module app includes the service-side writer, the installed framework capability is verified, and a signed synthetic bundle can be written/read without any target invocation.

The custom control Binder service is not being used.
