package dev.arena.wifinoop.identity;

import java.util.Objects;

/** Immutable profile with mode invariants checked before policy use. */
public record NetworkProfile(
        String profileId,
        NetworkKey network,
        ProfileMode mode,
        boolean enabled,
        String customMac,
        DeviceMetadata device) {
    public NetworkProfile {
        if (profileId == null || profileId.isEmpty() || profileId.length() > 80) {
            throw new IllegalArgumentException("invalid profileId");
        }
        Objects.requireNonNull(network, "network");
        Objects.requireNonNull(mode, "mode");
        if (customMac != null) {
            MacAddressValidator.Validation mac = MacAddressValidator.validate(customMac);
            if (!mac.valid()) {
                throw new IllegalArgumentException("invalid customMac: " + mac.reason());
            }
            customMac = mac.canonical();
        }
    }

    public Validation validate() {
        if (mode == ProfileMode.ANDROID_DEFAULT) {
            if (customMac != null || device != null) {
                return Validation.invalid("default_mode_has_override_fields");
            }
            return Validation.valid();
        }

        if (customMac == null) {
            return Validation.invalid("custom_mode_missing_mac");
        }
        MacAddressValidator.Validation mac = MacAddressValidator.validate(customMac);
        if (!mac.valid()) {
            return Validation.invalid("invalid_mac_" + mac.reason());
        }
        if (mode == ProfileMode.RANDOMIZED_CUSTOM && device != null) {
            return Validation.invalid("randomized_mode_has_device_fields");
        }
        return Validation.valid();
    }

    public record Validation(boolean valid, String reason) {
        private static Validation valid() {
            return new Validation(true, "ok");
        }

        private static Validation invalid(String reason) {
            return new Validation(false, reason);
        }
    }
}
