# Phase 3 authenticated profile handoff design

এই ধাপটি শুধু pure-Java source এবং simulation। কোনো Android provider/service, file write, remote preference write, network I/O বা device operation যোগ করা হয়নি।

## কেন signed bundle

API 101 contract অনুযায়ী hooked app-এ `getRemotePreferences(...)` read-only এবং `openRemoteFile(...)` read-only। তাই module যেন untrusted UI payload সরাসরি বিশ্বাস না করে, bundle-এ control side-এর signature থাকতে হবে। Module-side source-এ private key থাকবে না; শুধু pinned Ed25519 public key ও key ID থাকবে।

## Bundle rules

`ProfileHandoffBundle`-এ থাকে:

- pinned `keyId`
- strictly increasing `generation`
- `issuedAtEpochMs` ও `expiresAtEpochMs`
- complete profile list
- Ed25519 signature

`ProfileHandoffCanonicalizer` deterministic length-prefixed bytes তৈরি করে। Profile order `profileId` দিয়ে sort হয়, তাই input collection order signature বদলায় না। Signature-র মধ্যে password, token বা raw protected Wi-Fi configuration নেই।

## Verification rules

`ProfileHandoffVerifier`:

1. key ID match করে;
2. time window ও clock skew যাচাই করে;
3. complete profile set validate করে;
4. active custom MAC duplicate reject করে;
5. pinned Ed25519 public key দিয়ে signature verify করে;
6. invalid বা unverifiable payload reject করে।

Private key control APK/secure keystore-side থাকবে—এই module source-এ নয়। Actual writer channel এখনও নির্ধারিত/implemented নয়। Exported unauthenticated provider বা arbitrary root shell writer অনুমোদিত নয়।

## Atomic/rollback simulation

`AtomicProfileStore`:

- valid signed bundle একবারে replace করে;
- bad signature, expired, wrong key, invalid profile বা replayed generation-এ আগের snapshot অক্ষুণ্ণ রাখে;
- `disable()` custom snapshot সরিয়ে stock/pass-through snapshot রাখে;
- disable-এর পর পুরোনো generation replay করা যায় না;
- কোনো persistent file বা Android API ব্যবহার করে না।

## Scope boundary

এই source layer এখনও:

- profile JSON parse করে না;
- Android configuration handoff channel লেখে না;
- LSPosed hook install করে না;
- target invoke করে না;
- MAC/DHCP/Wi-Fi পরিবর্তন করে না।

পরবর্তী implementation review-এ actual control channel বেছে নিতে হলে authentication, atomic replacement, UID/package identity, replay protection এবং disable semantics একই সঙ্গে প্রমাণ করতে হবে।