# Mapping-consistency simulation

`MacMappingConsistencySimulator` is a pure source-level safety model. It compares observations; it never changes a mapping, interface, Wi-Fi configuration, or network.

## Randomized Custom

The future randomized path is considered consistent only if all three values are equal to the validated profile MAC:

1. target return value;
2. randomized framework mapping after the call;
3. interface MAC observed after the caller applies the result.

A mismatch is rejected as fail-closed. This directly models the DEX audit finding that the target can update a framework mapping before its return value reaches `WifiNative.setStaMacAddress`.

## Device Custom

Device Custom is deliberately separate. A consistent observation must show:

1. the factory/device path was selected;
2. no randomized target return was used;
3. randomized mapping before and after is unchanged;
4. the separately observed interface MAC equals the validated Device Custom MAC.

The simulator rejects a Device Custom plan that uses the randomized return path or changes the randomized mapping.

## Android Default

Android Default is pass-through and does not require an override observation.

This simulation is not a live test and does not prove that an Android or vendor path can safely produce the observations. It only prevents the future adapter design from silently accepting a mapping/interface divergence.
