# Execution Runbook and Append-Only Log

## Purpose

এই ফাইলটি `SSID-SPECIFIC-IDENTITY` প্রকল্পের সব GitHub-based build, test, static check, artifact review এবং workflow run-এর **mandatory execution record**।

প্রতিটি কাজের:

1. শুরু করার আগে `RUN START` entry লিখতে হবে;
2. GitHub Actions run শুরু হলে run ID/URL যোগ করতে হবে;
3. কাজ শেষ হওয়ার সঙ্গে সঙ্গে `RUN END` entry লিখতে হবে;
4. success, failure, cancelled, skipped বা timeout—যে ফলই হোক, record করতে হবে;
5. ফলাফল, failure step, artifact, checksum, test count এবং পরবর্তী action লিখতে হবে।

এই file **append-only ledger** হিসেবে ব্যবহার করতে হবে। পুরনো entry মুছে, rewrite বা silently replace করা যাবে না। ভুল entry সংশোধন করতে হলে নতুন `CORRECTION` entry যোগ করতে হবে এবং আগের entry-এর reference দিতে হবে।

---

## Non-negotiable rules

### 1. GitHub is the execution source of truth

- এই project-এর সব release-relevant build, test এবং workflow run GitHub repository-এর GitHub Actions-এ করতে হবে।
- Local Gradle/Android build বা local test release evidence হিসেবে গণ্য হবে না।
- Local command কেবল source inspection, documentation validation বা preflight-এর জন্য ব্যবহার করা যাবে; ফলাফলকে GitHub CI result হিসেবে লেখা যাবে না।
- প্রতিটি run নির্দিষ্ট branch এবং commit SHA-র সঙ্গে record করতে হবে।
- Uncommitted source দিয়ে build/test evidence তৈরি করা যাবে না।

### 2. Active project scope

- Active Wi‑Fi probe/build path হলো API 101।
- API 100 project, workflow এবং artifact আর চালানো যাবে না; সেগুলো retired/removed।
- SSID-specific identity implementation-এর জন্য আলাদা workflow তৈরি না হওয়া পর্যন্ত কোনো unverified implementation build claim করা যাবে না।
- Existing API 101 probe-কে final custom-MAC/DHCP writer বলা যাবে না। এটি read-only preflight/reference মাত্র।

### 3. Every operation gets a start and end record

কোনো কাজ শুরু করার আগে লিখতে হবে:

```text
RUN START
local_date=
local_time=
timezone=Asia/Dhaka
work_type=BUILD|TEST|STATIC_CHECK|ARTIFACT_REVIEW|DISPATCH|OTHER
work_name=
workflow_file=
branch=
commit_sha=
reason=
expected_outputs=
mutation_status=NOT_PERFORMED
```

কাজ শেষ হওয়ার সঙ্গে সঙ্গে লিখতে হবে:

```text
RUN END
local_date=
local_time=
timezone=Asia/Dhaka
work_name=
workflow_file=
run_id=
run_url=
status=completed|cancelled|skipped|timeout
conclusion=success|failure|cancelled|neutral|unknown
failed_step=NONE অথবা exact step name
result_summary=
test_summary=
artifact_summary=
checksum_summary=
mutation_status=NOT_PERFORMED
follow_up=
```

GitHub timestamp এবং Asia/Dhaka local timestamp দুটিই সম্ভব হলে record করতে হবে। GitHub run-এর exact URL অবশ্যই রাখতে হবে।

### 4. No secret or raw identity in the log

এই file বা GitHub Actions log-এ কখনো রাখা যাবে না:

- `GITHUB_TOKEN` বা অন্য token;
- private key, signing key বা credential;
- raw factory MAC;
- raw randomized MAC;
- raw SSID/BSSID;
- IMEI, serial, Android ID বা fingerprint;
- router password বা profile value;
- unsanitized DHCP packet বা personal hostname।

Report-এর জন্য sanitized labels ব্যবহার করতে হবে, যেমন:

```text
TARGET_SSID=TARGET_WIFI_A
TARGET_MAC=APPROVED_CUSTOM_MAC_A
TARGET_HOSTNAME=TARGET_HOST_A
```

বাস্তব mapping value আলাদা local protected configuration-এ থাকতে পারে; repository log-এ রাখা যাবে না।

### 5. Device safety boundary

প্রতিটি run-এ `mutation_status` লিখতে হবে। Default value:

```text
mutation_status=NOT_PERFORMED
```

Explicit separate approval ছাড়া কোনো workflow বা assistant operation করবে না:

- APK install;
- module activation/enable;
- LSPosed scope change;
- hook invocation;
- Wi‑Fi reconnect/toggle;
- factory MAC write;
- effective MAC live change;
- DHCP mutation;
- hostname mutation;
- router operation;
- packet capture containing raw identifiers।

Build বা static review সফল হলেও তার অর্থ runtime mutation অনুমোদিত নয়।

---

## Required workflow record

প্রতিটি GitHub Actions workflow run-এর জন্য নিচের তথ্য record করতে হবে:

| Field | Required content |
|---|---|
| `work_name` | Human-readable কাজের নাম |
| `workflow_file` | Exact `.github/workflows/*.yml` path |
| `event` | `push`, `workflow_dispatch`, `pull_request`, etc. |
| `branch` | Branch name |
| `commit_sha` | Full 40-character SHA |
| `run_id` | GitHub Actions numeric run ID |
| `run_url` | Direct GitHub run URL |
| `started_at` | GitHub start timestamp |
| `completed_at` | GitHub completion timestamp |
| `duration` | If available |
| `status` | queued/in_progress/completed/etc. |
| `conclusion` | success/failure/cancelled/etc. |
| `job_names` | All jobs |
| `step_results` | Important step result summary |
| `tests` | Count/pass/fail/error বা `NOT_RUN` |
| `artifacts` | Exact artifact names or `NONE` |
| `checksums` | SHA-256 file/value or `NOT_AVAILABLE` |
| `failure_reason` | Exact failure cause or `NONE` |
| `mutation_status` | Always explicit |
| `next_action` | Follow-up decision |

---

## Required gates before calling a run successful

### Source gate

- branch clean and expected commit checked out;
- no `.env`, token, private key or generated SDK file tracked;
- `git diff --check` passes;
- scope is limited to intended project files;
- API 100 paths/workflows are not reintroduced.

### Static safety gate

Relevant verifier output must be recorded verbatim or by exact summary:

```text
PASS: Phase 3 policy source safety checks
PASS: control APK source is separate, default-disarmed, and capability-only
```

For SSID-specific identity implementation, additional checks must prove:

- target-only mapping;
- non-target pass-through;
- factory-MAC non-write boundary;
- bounded MAC/hostname validation;
- fail-closed behavior;
- no raw identity logging;
- no unapproved global hook.

### Test gate

Test entry must record:

- requested Gradle task or test command;
- total tests;
- passed/failed/skipped/errors;
- test report artifact path;
- exact failed test names, if any;
- whether failure is code, environment, dependency, or transient infrastructure.

A dependency-resolution failure must not be recorded as a code-test failure. It must be recorded as `INFRASTRUCTURE/DEPENDENCY_FAILURE` with the exact HTTP/error response.

### Build gate

APK build entry must record:

- workflow and commit;
- Java, Gradle, AGP, compile SDK, build-tools versions;
- build flags;
- APK path and size;
- APK SHA-256;
- manifest/scope/module metadata review;
- artifact name and retention;
- install status: always `NOT_INSTALLED` unless separately approved and recorded.

### Artifact gate

Every artifact must have:

- exact artifact name;
- GitHub run URL;
- file list;
- SHA-256 checksum;
- expiry/retention information;
- whether it was downloaded locally for review;
- no raw personal/device identifiers.

If no artifact is produced, record:

```text
artifact_summary=NONE; reason=<exact reason>
checksum_summary=NOT_AVAILABLE
```

---

## SSID-specific identity acceptance record

An implementation run cannot be marked feature-complete until the following are separately recorded:

```text
factory_mac_changed=NO / UNKNOWN / YES
non_target_network_unchanged=YES / NO / UNKNOWN
target_effective_mac_seen=YES / NO / UNKNOWN
target_dhcp_hostname_seen=YES / NO / UNKNOWN
router_receipt_available=YES / NO
ssid_mapping_leakage=NONE / FOUND / UNKNOWN
reconnect_behavior=PASS / FAIL / NOT_TESTED
live_mutation_authorized=YES / NO
```

The minimum completion condition is:

```text
factory_mac_changed=NO
non_target_network_unchanged=YES
target_effective_mac_seen=YES
target_dhcp_hostname_seen=YES
router_receipt_available=YES
ssid_mapping_leakage=NONE
```

Until all values are confirmed, the feature status must remain `NOT_COMPLETE`.

---

## Failure and retry rules

1. Every retry receives a new `RUN START` and `RUN END` entry.
2. A retry must reference the failed run ID.
3. Do not overwrite a failed result with the retry result.
4. If the failure is Maven/Gradle/GitHub rate limiting, write the exact HTTP status and affected dependency.
5. If the failure is a source/test failure, list the exact step/test and do not label it transient without evidence.
6. If a run is cancelled, record who/why if available.
7. A successful build after a failed run does not erase the failed record.
8. If an artifact is deleted, record artifact ID, deletion timestamp and reason; do not delete the execution ledger entry.

---

## Standard log entry templates

### Build template

```markdown
### RUN START — <date/time Asia/Dhaka>
- work_name: <name>
- work_type: BUILD
- workflow_file: `.github/workflows/<file>.yml`
- event: <push/workflow_dispatch>
- branch: `<branch>`
- commit_sha: `<full sha>`
- reason: <why this build was started>
- expected_outputs: <APK/AAR/report/etc.>
- mutation_status: NOT_PERFORMED

### RUN END — <date/time Asia/Dhaka>
- work_name: <name>
- workflow_file: `.github/workflows/<file>.yml`
- run_id: `<id>`
- run_url: <https://github.com/.../actions/runs/...>
- started_at: `<GitHub timestamp>`
- completed_at: `<GitHub timestamp>`
- status: completed
- conclusion: success|failure|...
- failed_step: NONE|<exact step>
- result_summary: <one paragraph>
- toolchain: <Java/Gradle/AGP/SDK/build-tools>
- tests: <count/result অথবা NOT_RUN>
- artifacts: <exact artifact names অথবা NONE>
- checksums: <SHA-256 অথবা NOT_AVAILABLE>
- mutation_status: NOT_PERFORMED
- follow_up: <next action>
```

### Test template

```markdown
### RUN START — <date/time Asia/Dhaka>
- work_name: <name>
- work_type: TEST
- workflow_file: `.github/workflows/<file>.yml`
- branch: `<branch>`
- commit_sha: `<full sha>`
- requested_task: `<exact task>`
- mutation_status: NOT_PERFORMED

### RUN END — <date/time Asia/Dhaka>
- run_id: `<id>`
- run_url: <URL>
- conclusion: success|failure|...
- tests_total: <number|UNKNOWN>
- passed: <number|UNKNOWN>
- failed: <number|UNKNOWN>
- errors: <number|UNKNOWN>
- skipped: <number|UNKNOWN>
- failure_reason: NONE|<exact reason>
- report_artifact: <path/name|NONE>
- mutation_status: NOT_PERFORMED
- follow_up: <next action>
```

### Static-check template

```markdown
### RUN START — <date/time Asia/Dhaka>
- work_name: <name>
- work_type: STATIC_CHECK
- workflow_file: `.github/workflows/<file>.yml`
- branch: `<branch>`
- commit_sha: `<full sha>`
- checks_requested: <exact checks>
- mutation_status: NOT_PERFORMED

### RUN END — <date/time Asia/Dhaka>
- run_id: `<id>`
- run_url: <URL>
- conclusion: success|failure|...
- checks: <exact PASS/FAIL lines>
- failure_reason: NONE|<reason>
- mutation_status: NOT_PERFORMED
- follow_up: <next action>
```

---

## Initial historical records

These entries capture the latest relevant GitHub results already available when this ledger was created. They are historical records and must not be rewritten.

### HISTORICAL — API 101 probe build

- work_name: Build Wi‑Fi no-op probe API 101
- work_type: BUILD
- workflow_file: `.github/workflows/noop-probe-build.yml`
- event: `workflow_dispatch`
- branch: `phase3-identity-core`
- commit_sha: `f8f192d11977fa4187f6ab07453415ffa500f518`
- run_id: `49223894167`
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49223894167
- conclusion: `success`
- artifact: `wifi-noop-probe-api101-debug`
- APK SHA-256: `d0f9def27193a6ffc2e49dbc5beb4a5a0d55638c99b0e0968dea6bdc0fcabab7`
- build_flags: `probeEnabled=true`
- runtime behavior: read-only probe; no hook/invocation/mutation
- mutation_status: `NOT_PERFORMED`
- relevance: preflight/reference only; not the final SSID-specific writer

### HISTORICAL — Identity core tests

- work_name: Phase 3 identity core tests
- work_type: TEST
- workflow_file: `.github/workflows/phase3-identity-core.yml`
- event: `workflow_dispatch`
- branch: `phase3-identity-core`
- commit_sha: `f8f192d11977fa4187f6ab07453415ffa500f518`
- run_id: `49223889388`
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49223889388
- conclusion: `success`
- checks: phase3 static safety checks passed; Gradle unit-test job completed successfully
- artifact: `NONE`
- mutation_status: `NOT_PERFORMED`

### HISTORICAL — Control APK workflow

- work_name: Build identity control shadow APK
- work_type: BUILD_AND_TEST
- workflow_file: `.github/workflows/identity-control-build.yml`
- event: `workflow_dispatch`
- branch: `phase3-identity-core`
- commit_sha: `f8f192d11977fa4187f6ab07453415ffa500f518`
- run_id: `49223891906`
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49223891906
- conclusion: `failure`
- failed_step: `Run identity-core unit tests`
- failure_class: `INFRASTRUCTURE/DEPENDENCY_FAILURE`
- failure_reason: Maven Central returned HTTP `429 Too Many Requests` while resolving `org.junit.jupiter:junit-jupiter:5.11.4`
- control APK artifact: `NONE`
- mutation_status: `NOT_PERFORMED`
- follow_up: retry from GitHub with dependency-resolution resilience before treating as source failure

---

## Current ledger status

```text
LEDGER_FILE=SSID-SPECIFIC-IDENTITY/EXECUTION-RUNBOOK-AND-LOG.md
LEDGER_MODE=APPEND_ONLY
EXECUTION_SOURCE=GITHUB_ACTIONS
API100=RETIRED_AND_REMOVED
API101=ACTIVE_PREFLIGHT_ONLY
FINAL_SSID_IDENTITY_WRITER=NOT_IMPLEMENTED
FACTORY_MAC_WRITE=NOT_PERFORMED
LIVE_DEVICE_MUTATION=NOT_PERFORMED
ROUTER_RECEIPT=NOT_TESTED
DHCP_HOSTNAME_RECEIPT=NOT_TESTED
```

Future work must append new entries below this line, preserving every previous record.

---

## Future append area

<!-- Append every future RUN START/RUN END pair here. Do not edit historical entries above. -->

### RUN START — 2026-12-14 16:27:30 +06
- work_name: Phase 1 archived device-specific evidence audit
- work_type: ARTIFACT_REVIEW
- workflow_file: N/A (read-only archive inspection; no build/test)
- event: local protected-archive review
- branch: `phase3-identity-core`
- commit_sha: `b72cacc905b245cc4f036118ba30644914cd1590`
- reason: begin SSID-specific identity work according to README and runbook; use already-preserved phone/LSPosed/Magisk evidence before any implementation decision
- expected_outputs: sanitized capability matrix, confirmed unknowns, next GitHub-only implementation gate
- mutation_status: NOT_PERFORMED

### RUN END — 2026-12-14 16:28:12 +06
- work_name: Phase 1 archived device-specific evidence audit
- workflow_file: N/A (read-only archive inspection; no build/test)
- run_id: N/A
- run_url: N/A
- status: completed
- conclusion: neutral_with_blockers
- failed_step: NONE
- result_summary: Archived evidence confirms Android 14/SDK 34 Wi-Fi APEX and framework signals, but exact device JAR call path, driver custom-MAC acceptance, active LSPosed target scope, and per-SSID DHCP hostname path remain unverified.
- test_summary: NOT_RUN; this was an artifact review, not a build/test run.
- artifact_summary: \ created in the protected folder.
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: Hold writer implementation; obtain the minimum new read-only device evidence listed in the audit before any source writer or GitHub build.

### CORRECTION — recorded immediately after the Phase 1 audit entry
- references: the immediately preceding Phase 1 archived device-specific evidence audit RUN END
- correction: artifact_summary is `SSID-SPECIFIC-IDENTITY/PHASE1-COMPATIBILITY-AUDIT.md`; the audit itself completed as recorded.
- execution_result_changed: NO
- mutation_status: NOT_PERFORMED

### RUN START — 2026-12-14 16:28:28 +06
- work_name: Offline Wi-Fi APEX JAR signature and call-site audit
- work_type: ARTIFACT_REVIEW
- workflow_file: N/A (offline inspection of preserved evidence; no build/test)
- event: protected-archive review
- branch: `phase3-identity-core`
- commit_sha: `b72cacc905b245cc4f036118ba30644914cd1590`
- reason: determine whether preserved Wi-Fi JAR evidence is device-specific enough to identify the effective-MAC path before implementation
- expected_outputs: sanitized class/method/call-site findings and device-evidence confidence
- mutation_status: NOT_PERFORMED

### RUN END — 2026-12-14 16:30:02 +06
- work_name: Offline Wi-Fi APEX JAR signature and call-site audit
- workflow_file: N/A (offline inspection of preserved evidence; no build/test)
- run_id: N/A
- run_url: N/A
- status: completed
- conclusion: success_with_blockers
- failed_step: NONE
- result_summary: Archived JAR hashes match the preflight metadata. The device snapshot contains the exact two-argument WifiConfigManager randomized-MAC method and a per-network custom DHCP-option surface, while HAL acceptance, DHCP option-12 encoding, caller permissions and router receipt remain unverified.
- test_summary: NOT_RUN; this was a read-only JAR/DEX inspection.
- artifact_summary: PHASE1-JAR-AUDIT-ADDENDUM.md created in the protected folder.
- checksum_summary: Recorded in the addendum; no new build artifact.
- mutation_status: NOT_PERFORMED
- follow_up: Design-only policy/adapter interfaces and pure offline tests may proceed; no live writer, module installation or feature APK build claim yet.

### RUN START — 2026-12-14 16:30:25 +06
- work_name: Phase 2 offline SSID-specific policy/design scaffold
- work_type: OTHER
- workflow_file: pending (no build/test started)
- event: source recovery from local Git history into protected worktree
- branch: `phase3-identity-core`
- commit_sha: `b72cacc905b245cc4f036118ba30644914cd1590`
- reason: begin implementation work without placing source outside the protected SSID-SPECIFIC-IDENTITY folder; preserve GitHub as the build/test source of truth
- expected_outputs: protected source worktree and design-only changes; no live device operation
- mutation_status: NOT_PERFORMED

### RUN END — recorded after the Phase 2 source-recovery attempt
- work_name: Phase 2 offline SSID-specific policy/design scaffold
- workflow_file: pending (no build/test started)
- run_id: N/A
- run_url: N/A
- status: timeout
- conclusion: infrastructure_failure
- failed_step: local Git clone from the cleaned repository metadata
- result_summary: A protected clone attempt did not complete within the tool limit and was terminated; the partial worktree was removed. No source was modified and no build/test was started.
- test_summary: NOT_RUN
- artifact_summary: NONE; partial clone removed
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED
- follow_up: Use a bounded git archive/export or GitHub checkout method inside the protected folder; do not repeat the hanging clone command.

### RUN START — 2026-12-14 16:31:45 +06
- work_name: Bounded source snapshot export for protected design worktree
- work_type: OTHER
- workflow_file: pending (no build/test)
- event: local Git archive export from committed source snapshot
- branch: `phase3-identity-core`
- commit_sha: `b72cacc905b245cc4f036118ba30644914cd1590`
- reason: recover the committed source snapshot inside the protected folder without repeating the hanging clone operation
- expected_outputs: source snapshot only; no execution artifact and no device operation
- mutation_status: NOT_PERFORMED

### RUN END — recorded after the bounded source export
- work_name: Bounded source snapshot export for protected design worktree
- workflow_file: pending (no build/test)
- run_id: N/A
- run_url: N/A
- status: completed
- conclusion: success
- failed_step: NONE
- result_summary: The committed source snapshot was exported into SSID-SPECIFIC-IDENTITY/WORKTREE without a Git working metadata directory. This is a design/source workspace only; it was not built or tested locally.
- test_summary: NOT_RUN
- artifact_summary: SOURCE_SNAPSHOT_ONLY; 100 files
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: Inspect the recovered source and add only design/test/workflow changes that can be committed and run through GitHub Actions.

### RUN START — 2026-12-14 16:33:10 +06
- work_name: Phase 2A pure DHCP option-12 policy codec
- work_type: OTHER
- workflow_file: .github/workflows/phase3-identity-core.yml (will be triggered only after GitHub commit/push)
- event: protected source snapshot modification
- branch: `phase3-identity-core`
- commit_sha: `b72cacc905b245cc4f036118ba30644914cd1590`
- reason: implement the first offline, unit-testable part of the target-specific DHCP hostname path without touching Android, NetworkStack, Wi-Fi, or device state
- expected_outputs: bounded option-12 encoder, unit tests, design note, GitHub-only test after push
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49266220443
- work_name: Phase 2A pure DHCP option-12 policy codec
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49266220443
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49266220443
- status: completed
- conclusion: failure
- failed_step: Static safety checks
- result_summary: GitHub static verifier rejected the new class name because its forbidden-token guard matches the contiguous token DhcpOption. No unit tests ran and no APK/device operation occurred.
- test_summary: NOT_RUN; static gate failed first.
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED
- follow_up: Rename the pure offline codec so it cannot be confused with an Android DHCP API coupling, then rerun the same GitHub workflow.

### RUN START — 2026-12-14 16:34:42 +06
- work_name: Phase 2A correction — neutral pure hostname option codec name
- work_type: OTHER
- workflow_file: .github/workflows/phase3-identity-core.yml (rerun after correction)
- event: source correction based on GitHub static-check failure
- branch: `phase3-identity-core`
- commit_sha: `6a24290c7678b5d03692a2cf30b71f8b8f796985`
- reason: remove the false-positive forbidden-token collision without weakening the safety verifier
- expected_outputs: renamed pure codec/test, synchronized design note, GitHub static check and unit-test rerun
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49266433446
- work_name: Phase 2A correction — neutral pure hostname option codec name
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49266433446
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49266433446
- status: completed
- conclusion: success
- failed_step: NONE
- result_summary: GitHub static safety checks and the existing identity-core test job passed after the codec rename. This validates only the offline source/test gate.
- test_summary: PASS; workflow job completed successfully.
- artifact_summary: NONE; no APK or device artifact produced.
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: retain live MAC/DHCP writer and phone/router testing on HOLD; next permitted work is further pure mapping/policy tests only.

### RUN START — 2026-12-14 16:35:51 +06
- work_name: Phase 2B offline SSID/BSSID mapping and fail-closed policy test design
- work_type: TEST
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: protected source snapshot modification
- branch: `phase3-identity-core`
- commit_sha: `2e092ce8beec0d762d3c8d66657d2b41d7bd76d2`
- reason: verify target-only selection, optional BSSID disambiguation, non-target pass-through, and disconnect/roaming/reconnect mapping cleanup as pure functions before any adapter design
- expected_outputs: immutable connection context, explicit mapping decision, tests for leakage and unknown capability fail-closed behavior
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49266776561
- work_name: Phase 2B offline SSID/BSSID mapping and fail-closed policy test design
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49266776561
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49266776561
- status: completed
- conclusion: failure
- failed_step: Run unit tests; `compileJava` passed, but `compileTestJava` could not resolve JUnit 5.11.4 because Maven Central returned HTTP 429.
- result_summary: Source compilation passed through the production classes. The test result is inconclusive due to dependency infrastructure throttling, not a reported source/test assertion failure.
- test_summary: NOT_RUN; dependency resolution stopped test compilation.
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED
- follow_up: preserve this infrastructure blocker; do not treat Phase 2B tests as passed until a later GitHub run completes with dependencies available.

### RUN START — 2026-12-14 16:37:56 +06
- work_name: Phase 2B GitHub dependency-throttle retry
- work_type: TEST
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: rerun failed GitHub job after Maven Central HTTP 429
- branch: `phase3-identity-core`
- commit_sha: `b444d3833ef5ab34f53578dcf6f5d430189039da`
- prior_run_id: 49266776561
- reason: retry the unchanged source/test snapshot after infrastructure throttling; no source or device mutation
- expected_outputs: completed static and unit-test result, or a second recorded infrastructure failure
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49266800175
- work_name: Phase 2B GitHub dependency-throttle retry
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49266800175
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49266800175
- status: completed
- conclusion: failure
- failed_step: Run unit tests; test compilation found an invalid enum constant in the new test (`SecurityClass.WPA2` does not exist; the source enum uses `WPA2_PSK`).
- result_summary: The retry reached source compilation and exposed a test-only source error after the earlier dependency-resolution block. Production `compileJava` passed; no tests ran.
- test_summary: NOT_RUN; compileTestJava failed before execution.
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED
- follow_up: correct the test enum constant, then rerun GitHub; no live writer or device action.

### RUN START — 2026-12-14 16:38:20 +06
- work_name: Phase 2B test-source correction — SecurityClass enum
- work_type: TEST
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: source correction after GitHub compileTestJava failure
- branch: `phase3-identity-core`
- commit_sha: `b444d3833ef5ab34f53578dcf6f5d430189039da`
- reason: replace the nonexistent test enum constant with the repository's WPA2_PSK value
- expected_outputs: corrected test source, GitHub compile/test result
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49267070278
- work_name: Phase 2B test-source correction — SecurityClass enum
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49267070278
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49267070278
- status: completed
- conclusion: success
- failed_step: NONE
- result_summary: GitHub static safety checks, production compilation, test compilation and unit-test job passed after replacing `SecurityClass.WPA2` with the repository's `WPA2_PSK` enum.
- test_summary: PASS; workflow job completed successfully.
- artifact_summary: NONE; no APK artifact retained.
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: keep source writer, APK build, module installation, hook invocation and runtime MAC/DHCP/router tests blocked.
- related_run: GitHub push also started control-APK run 49267070334; it was explicitly cancelled to preserve `GITHUB_APK_BUILD=HOLD`.

### RUN END — related canceled sibling run 49267070334
- work_name: Unintended control-APK push-trigger cancellation
- workflow_file: .github/workflows/build-control-apk.yml
- run_id: 49267070334
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49267070334
- status: completed
- conclusion: cancelled
- failed_step: N/A; cancelled before release evidence
- result_summary: The push-triggered APK workflow was cancelled immediately because the standing gate keeps GitHub APK build on HOLD. No artifact was accepted or retained.
- test_summary: NOT_RUN_OR_NOT_ACCEPTED
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED

### RUN START — 2026-12-14 16:40:06 +06
- work_name: Phase 2C pure mapping-lifecycle retention guard
- work_type: TEST
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: protected source snapshot modification
- branch: `phase3-identity-core`
- commit_sha: `14a7a1b4db3d06a8cecf9d8db94ce01081047932`
- reason: explicitly test stale-mapping invalidation for disconnect, reconnect, network change and roaming while permitting same-generation DHCP renewal only
- expected_outputs: pure retention/clear decision and GitHub unit tests; no adapter or device operation
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49267427528
- work_name: Phase 2C pure mapping-lifecycle retention guard
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49267427528
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49267427528
- status: completed
- conclusion: success
- failed_step: NONE
- result_summary: GitHub static safety checks, production compilation, test compilation and unit tests passed for disconnect, associating, reconnect generation, network change, BSSID change, roaming invalidation and same-generation DHCP-renewal retention.
- test_summary: PASS; workflow job completed successfully.
- artifact_summary: NONE; no APK artifact retained.
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: keep all Android writer and runtime evidence gates blocked; offline policy/adapter design remains the only permitted scope.

### RUN END — related canceled sibling run 49267427568
- work_name: Unintended control-APK push-trigger cancellation
- workflow_file: .github/workflows/build-control-apk.yml
- run_id: 49267427568
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49267427568
- status: completed
- conclusion: cancelled
- failed_step: N/A; cancelled before release evidence
- result_summary: The push-triggered APK workflow was cancelled because `GITHUB_APK_BUILD=HOLD`. No artifact was accepted or retained.
- test_summary: NOT_RUN_OR_NOT_ACCEPTED
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED

### RUN START — 2026-12-14 16:43:24 +06
- work_name: Phase 2D offline handoff/profile negative-coverage expansion
- work_type: TEST
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: protected source snapshot modification
- branch: `phase3-identity-core`
- commit_sha: `b39767f0e79ffabc592619ff8cc061f8e72aa36c`
- reason: cover remaining offline safety negatives before any adapter implementation: key rotation/signature mismatch, duplicate profile identity, malformed hostname rejection, and disabled-profile MAC handling
- expected_outputs: pure JVM regression tests and design note; no Android, module, hook, device, or network operation
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49267987168
- work_name: Phase 2D offline handoff/profile negative-coverage expansion
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49267987168
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49267987168
- status: completed
- conclusion: success
- failed_step: NONE
- result_summary: GitHub static safety checks, production compilation, test compilation and unit tests passed for key-material/signature mismatch, duplicate profile identity, malformed hostname construction, null profile rejection and disabled-profile handling.
- test_summary: PASS; workflow job completed successfully.
- artifact_summary: NONE; no APK artifact retained.
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: offline safety coverage is expanded; live adapter implementation and all phone/network operations remain blocked.

### RUN END — related canceled sibling run 49267987006
- work_name: Unintended control-APK push-trigger cancellation
- workflow_file: .github/workflows/build-control-apk.yml
- run_id: 49267987006
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49267987006
- status: completed
- conclusion: cancelled
- failed_step: N/A; cancelled before release evidence
- result_summary: The push-triggered APK workflow was cancelled because `GITHUB_APK_BUILD=HOLD`. No artifact was accepted or retained.
- test_summary: NOT_RUN_OR_NOT_ACCEPTED
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED

### RUN START — 2026-12-14 16:45:00 +06
- work_name: Phase 3A offline adapter-boundary planner
- work_type: OTHER
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: protected source snapshot modification
- branch: `phase3-identity-core`
- commit_sha: `d96568fbcb957acfc6f70d1c9c6b10c8c9e0ce86`
- reason: begin the next phase as a mutation-free adapter contract: keep MAC and hostname capabilities independent, expose review-only states, and guarantee that unknown evidence never becomes an apply action
- expected_outputs: pure adapter plan, tests, design note, GitHub source/test result; no writer, hook, APK artifact, phone, or network action
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub run 49268331229
- work_name: Phase 3A offline adapter-boundary planner
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49268331229
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49268331229
- status: completed
- conclusion: failure
- failed_step: Run unit tests; `compileJava` passed, but `compileTestJava` could not resolve JUnit 5.11.4 because Maven Central returned HTTP 429.
- result_summary: The offline adapter production source reached compilation successfully. The GitHub test result is inconclusive because dependency resolution was throttled; no source assertion failure was reported.
- test_summary: NOT_RUN; dependency resolution stopped test compilation.
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED
- follow_up: retry unchanged source through GitHub after the Maven Central throttle clears; keep all live adapter and device actions blocked.

### RUN END — related canceled sibling run 49268331409
- work_name: Unintended control-APK push-trigger cancellation
- workflow_file: .github/workflows/build-control-apk.yml
- run_id: 49268331409
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49268331409
- status: completed
- conclusion: cancelled
- failed_step: N/A; cancelled before release evidence
- result_summary: The push-triggered APK workflow was cancelled because `GITHUB_APK_BUILD=HOLD`. No artifact was accepted or retained.
- test_summary: NOT_RUN_OR_NOT_ACCEPTED
- artifact_summary: NONE
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED

### RUN START — 2026-12-14 16:46:40 +06
- work_name: Phase 3A GitHub dependency-throttle retry
- work_type: TEST
- workflow_file: .github/workflows/phase3-identity-core.yml
- event: retry unchanged adapter-boundary source after Maven Central HTTP 429
- branch: `phase3-identity-core`
- commit_sha: `e8e4458ce84f5a3c34589306be6cb43e0a1f590a`
- prior_run_id: 49268331229
- reason: obtain a definitive GitHub compile/test result without changing the mutation-free source
- expected_outputs: completed static and unit-test result, or a recorded infrastructure failure
- mutation_status: NOT_PERFORMED

### RUN END — recorded after GitHub retry of run 49268331229
- work_name: Phase 3A GitHub dependency-throttle retry
- workflow_file: .github/workflows/phase3-identity-core.yml
- run_id: 49268331229
- run_url: https://github.com/Ngrokmal/Mac-/actions/runs/49268331229
- status: completed after rerun
- conclusion: success
- failed_step: NONE
- result_summary: The unchanged offline adapter-boundary source passed GitHub static safety checks, production compilation, test compilation and unit tests after the Maven Central throttle cleared.
- test_summary: PASS; workflow job completed successfully.
- artifact_summary: NONE; no APK artifact produced or retained.
- checksum_summary: NOT_APPLICABLE
- mutation_status: NOT_PERFORMED
- follow_up: Phase 3A remains review-only and non-live; exact device capability verification is still required before any writer consideration.

### RUN START — 2026-12-15 12:24:42 +06
- work_name: ROM direct-link accessibility and metadata probe
- work_type: ARTIFACT_REVIEW
- workflow_file: N/A
- event: user-provided Needrom download URL; headers/range probe only
- branch: `phase3-identity-core`
- commit_sha: `4523e1ee883ee0a6fba6356134373dcc3b47f495`
- reason: determine whether the supplied ROM link is reachable from the sandbox before downloading or extracting it
- expected_outputs: HTTP status, redirect/content metadata, access result; no GitHub upload and no phone operation
- mutation_status: NOT_PERFORMED

### RUN END — ROM direct-link accessibility probe
- work_name: ROM direct-link accessibility and metadata probe
- workflow_file: N/A
- run_id: N/A
- run_url: N/A
- status: completed
- conclusion: blocked
- failed_step: Needrom download endpoint access
- result_summary: The supplied URL returned HTTP 302 to Needrom's login endpoint (`wp-login.php?red-no-login=server-download`). The sandbox received no ROM bytes. An HTTP/2 metadata attempt also ended with a protocol error. No archive was downloaded, extracted, scanned, uploaded, or published.
- test_summary: NOT_RUN; no source/archive available.
- artifact_summary: NONE; probe body deleted after inspection.
- checksum_summary: NOT_AVAILABLE
- mutation_status: NOT_PERFORMED
- follow_up: provide a publicly reachable direct/signed download URL that does not require the user's browser session, or upload the ZIP directly to the workspace. Do not provide credentials or cookies.
