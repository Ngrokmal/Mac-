# Phase 2A — Offline DHCP Hostname Design

## Scope

Phase 2A adds only a pure JVM policy/encoding unit. It does not call Android `WifiManager`, NetworkStack or `DhcpClient`, and it does not send a DHCP packet.

## What was added in the protected source snapshot

```text
identity-core/src/main/java/dev/arena/wifinoop/identity/DhcpHostnameOption12Codec.java
identity-core/src/test/java/dev/arena/wifinoop/identity/DhcpHostnameOption12CodecTest.java
```

The codec:

- encodes DHCPv4 option 12;
- accepts only bounded ASCII hostnames;
- rejects empty, Unicode, malformed, overlong, leading-hyphen and trailing-hyphen values;
- returns defensive byte-array copies;
- performs no Android/device/network I/O.

## What this does not prove

A pure option-12 encoder does not prove that:

- this ROM accepts the option through its per-SSID custom-DHCP surface;
- the caller has the required privileged permission;
- Android sends the option in the next DHCP exchange;
- the router displays the hostname;
- a hostname change is applied to non-target SSIDs.

Those are later capability/runtime evidence gates and remain untested.

## CI requirement

The source and tests must be committed to the GitHub repository and executed by the existing GitHub Actions identity-core workflow. No local Gradle test is being used as release evidence.

```text
mutation_status=NOT_PERFORMED
router_receipt=NOT_TESTED
dhcp_option_12_path=UNVERIFIED
```
