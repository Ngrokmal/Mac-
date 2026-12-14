package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import org.junit.jupiter.api.Test;

class TargetIdentityMapperTest {
    private static final NetworkKey TARGET = new NetworkKey(
            "target-network", SecurityClass.WPA2_PSK, "abcdef0123456789");
    private static final NetworkKey OTHER = new NetworkKey(
            "other-network", SecurityClass.WPA2_PSK, "abcdef0123456780");
    private static final TargetIdentityMapper.RuntimeCapability VERIFIED =
            new TargetIdentityMapper.RuntimeCapability(true, true);
    private static final TargetIdentityMapper.RuntimeCapability UNKNOWN =
            new TargetIdentityMapper.RuntimeCapability(false, false);

    @Test
    void appliesOnlyToTheSingleMatchingTargetNetwork() {
        TargetIdentityMapper.MappingDecision decision = new TargetIdentityMapper().map(
                connected(TARGET, "02:11:22:33:44:55", 7),
                List.of(binding(TARGET, null, "02:aa:bb:cc:dd:ee", "target-device")),
                VERIFIED);

        assertEquals(TargetIdentityMapper.MappingDecision.Action.APPLY_TARGET_MAPPING,
                decision.action());
        assertNotNull(decision.mapping());
        assertEquals(7, decision.mapping().generation());
        assertEquals("02:AA:BB:CC:DD:EE", decision.mapping().effectiveMac());
        assertEquals("target-device", decision.mapping().dhcpHostname());
    }

    @Test
    void passesThroughANonTargetNetwork() {
        TargetIdentityMapper.MappingDecision decision = new TargetIdentityMapper().map(
                connected(OTHER, "02:11:22:33:44:55", 1),
                List.of(binding(TARGET, null, "02:aa:bb:cc:dd:ee", "target-device")),
                VERIFIED);

        assertEquals(TargetIdentityMapper.MappingDecision.Action.PASS_THROUGH, decision.action());
        assertEquals(TargetIdentityMapper.MappingDecision.Reason.NO_MATCH, decision.reason());
        assertNull(decision.mapping());
    }

    @Test
    void requiresConfiguredBssidWhenProfileIsBssidQualified() {
        TargetIdentityMapper.MappingDecision decision = new TargetIdentityMapper().map(
                connected(TARGET, "02:11:22:33:44:56", 2),
                List.of(binding(
                        TARGET,
                        "02:11:22:33:44:55",
                        "02:aa:bb:cc:dd:ee",
                        "target-device")),
                VERIFIED);

        assertEquals(TargetIdentityMapper.MappingDecision.Reason.NO_MATCH, decision.reason());
        assertNull(decision.mapping());
    }

    @Test
    void unknownRuntimeCapabilityFailsClosed() {
        TargetIdentityMapper.MappingDecision decision = new TargetIdentityMapper().map(
                connected(TARGET, "02:11:22:33:44:55", 3),
                List.of(binding(TARGET, null, "02:aa:bb:cc:dd:ee", "target-device")),
                UNKNOWN);

        assertEquals(TargetIdentityMapper.MappingDecision.Reason.CAPABILITY_UNKNOWN_FAIL_CLOSED,
                decision.reason());
        assertNull(decision.mapping());
    }

    @Test
    void disconnectedContextCannotRetainAStaleMapping() {
        TargetIdentityMapper.MappingDecision decision = new TargetIdentityMapper().map(
                new ConnectionIdentityContext(
                        TARGET,
                        null,
                        ConnectionIdentityContext.ConnectionPhase.DISCONNECTED,
                        8),
                List.of(binding(TARGET, null, "02:aa:bb:cc:dd:ee", "target-device")),
                VERIFIED);

        assertEquals(TargetIdentityMapper.MappingDecision.Reason.NO_ACTIVE_CONNECTION,
                decision.reason());
        assertNull(decision.mapping());
    }

    @Test
    void roamingGenerationIsCarriedIntoTheNewMapping() {
        TargetIdentityMapper.MappingDecision decision = new TargetIdentityMapper().map(
                new ConnectionIdentityContext(
                        TARGET,
                        "02:11:22:33:44:56",
                        ConnectionIdentityContext.ConnectionPhase.ROAMING,
                        9),
                List.of(binding(TARGET, null, "02:aa:bb:cc:dd:ee", "target-device")),
                VERIFIED);

        assertEquals(TargetIdentityMapper.MappingDecision.Action.APPLY_TARGET_MAPPING,
                decision.action());
        assertEquals(9, decision.mapping().generation());
    }

    private static ConnectionIdentityContext connected(
            NetworkKey network, String bssid, long generation) {
        return new ConnectionIdentityContext(
                network, bssid, ConnectionIdentityContext.ConnectionPhase.CONNECTED, generation);
    }

    private static TargetProfileBinding binding(
            NetworkKey network, String bssid, String customMac, String hostname) {
        NetworkProfile profile = new NetworkProfile(
                "target-profile",
                network,
                ProfileMode.DEVICE_CUSTOM,
                true,
                customMac,
                new DeviceMetadata("target-device", hostname, null, null, null, null));
        return new TargetProfileBinding(profile, bssid);
    }
}
