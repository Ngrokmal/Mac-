# Phase 3 hook-adapter boundary

এই ধাপটি device-এর live hook install বা target invocation নয়। এটি exact runtime evidence এবং Phase 3 policy-কে একটি **mutation-free review plan**-এ যুক্ত করে।

## Repository artifact

`/javalib.zip`-এর `framework-wifi.jar` এবং `service-wifi.jar` device report-এর SHA-256-এর সঙ্গে মিলে গেছে। Exact read-only target evidence:

- loader: `/apex/com.android.wifi/javalib/service-wifi.jar`
- class: `com.android.server.wifi.WifiConfigManager`
- method: `getRandomizedMacAndUpdateIfNeeded`
- parameters: `android.net.wifi.WifiConfiguration, boolean`
- return: `android.net.MacAddress`
- API: 101
- process boundary: system server only

## Source boundary

- `HookTargetEvidence` শুধু resolver-এর read-only evidence ধারণ করে।
- `HookTargetGate` system-server, API 101+, exact loader path, exact class, method, parameter, return type এবং `exactSignature=true` না হলে fail-closed করে।
- Positive gate status-এর নাম `READY_FOR_EXPLICIT_REVIEW`; এটি `READY_TO_HOOK` নয়।
- `HookDecisionPlanner` policy result এবং target evidence মিলিয়ে শুধু `HookPlan` তৈরি করে।
- `HookPlan`-এর `RETURN_CUSTOM_MAC_REVIEW_ONLY` একটি future design intent; এটি MAC return করে না, target invoke করে না, hook install করে না।
- pass-through cases এবং DHCP `UNVERIFIED_NOT_APPLIED` status অপরিবর্তিত থাকে।

## Current blocker

Exact call-site audit দেখিয়েছে যে target method-এর helper path আগে `WifiConfigManager.setRandomizedMacAddress(...)` দিয়ে framework mapping update করতে পারে এবং পরে caller `WifiNative.setStaMacAddress(...)`-এ যেতে পারে। তাই শুধু return-value override করলে saved/randomized mapping এবং interface value আলাদা হয়ে যেতে পারে। এই consistency প্রশ্ন মেটানো না পর্যন্ত live behavior source লেখা হবে না।

## Future live adapter gate

যদি কখনও আলাদা অনুমোদনে live adapter লেখা হয়, তার আগে সবগুলো শর্ত একই সঙ্গে সত্য হতে হবে:

1. global kill switch অন;
2. process সত্যিই system server;
3. API 101 বা তার বেশি;
4. exact Wi-Fi service loader path;
5. exact class/method/signature resolution;
6. একটিমাত্র valid enabled per-network profile;
7. matched mode `RANDOMIZED_CUSTOM` বা `DEVICE_CUSTOM`;
8. unmatched, disabled, malformed, ambiguous বা Android-default হলে pass-through;
9. duplicate-MAC এবং malformed-profile checks pass;
10. rollback/disable path আগে নির্ধারিত ও যাচাইযোগ্য।

এই source milestone-এ কোনো Android API, LSPosed hook API, reflection invocation, Wi-Fi configuration write, MAC write, DHCP mutation, reconnect, reboot বা network I/O যোগ করা হয়নি।