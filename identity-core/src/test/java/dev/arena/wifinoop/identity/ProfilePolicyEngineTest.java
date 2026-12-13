package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ProfilePolicyEngineTest {
    private static final NetworkKey HOME = new NetworkKey(
            "Oppo", SecurityClass.WPA2_PSK, "0123456789abcdef");
    private static final NetworkKey OTHER = new NetworkKey(
            "Other", SecurityClass.WPA2_PSK, "fedcba9876543210");

    @Test
    void killSwitchPassesThroughEvenWithValidProfile() {
        NetworkProfile profile = randomized("home", HOME, "02:11:22:33:44:55");
        PolicyDecision result = new ProfilePolicyEngine(false).decide(HOME, List.of(profile));
        assertEquals(PolicyDecision.Action.PASS_THROUGH, result.action());
        assertEquals(PolicyDecision.Reason.GLOBAL_KILL_SWITCH_OFF, result.reason());
    }

    @Test
    void randomizedCustomProfileReturnsOnlyItsMac() {
        NetworkProfile profile = randomized("home", HOME, "02-11-22-33-44-55");
        PolicyDecision result = new ProfilePolicyEngine(true).decide(HOME, List.of(profile));
        assertEquals(PolicyDecision.Action.OVERRIDE_MAC, result.action());
        assertEquals(ProfileMode.RANDOMIZED_CUSTOM, result.mode());
        assertEquals("02:11:22:33:44:55", result.canonicalMac());
        assertEquals(PolicyDecision.DhcpStatus.NOT_APPLICABLE, result.dhcpStatus());
    }

    @Test
    void otherNetworkPassesThrough() {
        NetworkProfile profile = randomized("home", HOME, "02:11:22:33:44:55");
        PolicyDecision result = new ProfilePolicyEngine(true).decide(OTHER, List.of(profile));
        assertEquals(PolicyDecision.Action.PASS_THROUGH, result.action());
        assertEquals(PolicyDecision.Reason.NO_MATCH, result.reason());
    }

    @Test
    void duplicateMatchesFailClosed() {
        NetworkProfile first = randomized("home-a", HOME, "02:11:22:33:44:55");
        NetworkProfile second = randomized("home-b", HOME, "06:11:22:33:44:55");
        PolicyDecision result = new ProfilePolicyEngine(true).decide(HOME, List.of(first, second));
        assertEquals(PolicyDecision.Action.PASS_THROUGH, result.action());
        assertEquals(PolicyDecision.Reason.AMBIGUOUS_MATCH, result.reason());
    }

    @Test
    void deviceModeDoesNotClaimDhcpSuccess() {
        NetworkProfile profile = new NetworkProfile(
                "device-home", HOME, ProfileMode.DEVICE_CUSTOM, true,
                "02:11:22:33:44:55",
                new DeviceMetadata("My phone", "my-phone", "Example", "Model", "Phone", null));
        PolicyDecision result = new ProfilePolicyEngine(true).decide(HOME, List.of(profile));
        assertEquals(PolicyDecision.Action.OVERRIDE_MAC, result.action());
        assertEquals(PolicyDecision.DhcpStatus.UNVERIFIED_NOT_APPLIED, result.dhcpStatus());
    }

    @Test
    void disabledProfilePassesThrough() {
        NetworkProfile profile = new NetworkProfile(
                "home", HOME, ProfileMode.RANDOMIZED_CUSTOM, false,
                "02:11:22:33:44:55", null);
        PolicyDecision result = new ProfilePolicyEngine(true).decide(HOME, List.of(profile));
        assertEquals(PolicyDecision.Action.PASS_THROUGH, result.action());
        assertEquals(PolicyDecision.Reason.PROFILE_DISABLED, result.reason());
    }

    @Test
    void invalidMacsAreRejected() {
        assertFalse(MacAddressValidator.validate("01:11:22:33:44:55").valid());
        assertFalse(MacAddressValidator.validate("00:00:00:00:00:00").valid());
        assertFalse(MacAddressValidator.validate("00:11:22:33:44:55").valid());
        assertThrows(IllegalArgumentException.class, () ->
                new NetworkProfile("bad", HOME, ProfileMode.RANDOMIZED_CUSTOM, true,
                        "02:11:22:33:44:GG", null));
    }

    @Test
    void defaultModeCannotCarryOverrideFields() {
        NetworkProfile profile = new NetworkProfile(
                "default", HOME, ProfileMode.ANDROID_DEFAULT, true,
                null, new DeviceMetadata("local", null, null, null, null, null));
        assertFalse(profile.validate().valid());
        assertTrue(profile.validate().reason().contains("default_mode"));
    }

    private static NetworkProfile randomized(String id, NetworkKey key, String mac) {
        return new NetworkProfile(id, key, ProfileMode.RANDOMIZED_CUSTOM, true, mac, null);
    }
}
