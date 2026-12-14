package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class ProfileSetValidatorTest {
    private static final NetworkKey TARGET = new NetworkKey(
            "target-network", SecurityClass.WPA2_PSK, "abcdef0123456789");
    private static final NetworkKey OTHER = new NetworkKey(
            "other-network", SecurityClass.WPA2_PSK, "abcdef0123456780");

    @Test
    void duplicateProfileIdsAreRejected() {
        NetworkProfile first = profile("same-id", TARGET, true, "02:aa:bb:cc:dd:ee");
        NetworkProfile second = profile("same-id", OTHER, true, "06:aa:bb:cc:dd:ee");

        ProfileSetValidator.Validation result = new ProfileSetValidator()
                .validate(List.of(first, second));

        assertFalse(result.valid());
        assertEquals("duplicate_profile_id:same-id", result.reason());
    }

    @Test
    void malformedHostnameCannotBeConstructedForADeviceProfile() {
        assertThrows(
                IllegalArgumentException.class,
                () -> new DeviceMetadata(
                        "target-device", "target_device", null, null, null, null));
    }

    @Test
    void disabledDuplicateMacDoesNotBlockAnEnabledProfile() {
        NetworkProfile disabled = profile("disabled", TARGET, false, "02:aa:bb:cc:dd:ee");
        NetworkProfile enabled = profile("enabled", OTHER, true, "02:aa:bb:cc:dd:ee");

        ProfileSetValidator.Validation result = new ProfileSetValidator()
                .validate(List.of(disabled, enabled));

        assertTrue(result.valid());
    }

    @Test
    void nullProfileIsRejected() {
        ProfileSetValidator.Validation result = new ProfileSetValidator()
                .validate(java.util.Arrays.asList((NetworkProfile) null));

        assertFalse(result.valid());
        assertEquals("null_profile", result.reason());
    }

    private static NetworkProfile profile(
            String id, NetworkKey network, boolean enabled, String mac) {
        return new NetworkProfile(id, network, ProfileMode.RANDOMIZED_CUSTOM, enabled, mac, null);
    }
}
