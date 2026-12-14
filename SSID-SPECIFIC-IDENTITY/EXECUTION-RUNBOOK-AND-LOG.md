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
