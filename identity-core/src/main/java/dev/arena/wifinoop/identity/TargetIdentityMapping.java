package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Pure mapping result. A selected mapping is scoped to one connection generation and target
 * network; it is not an instruction to mutate a device.
 */
public record TargetIdentityMapping(
        long generation,
        NetworkKey network,
        String bssid,
        String effectiveMac,
        String dhcpHostname) {
    public TargetIdentityMapping {
        if (generation < 0) {
            throw new IllegalArgumentException("generation must not be negative");
        }
        Objects.requireNonNull(network, "network");
        if (bssid != null && !bssid.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")) {
            throw new IllegalArgumentException("invalid bssid format");
        }
        MacAddressValidator.Validation mac = MacAddressValidator.validate(effectiveMac);
        if (!mac.valid()) {
            throw new IllegalArgumentException("invalid effectiveMac: " + mac.reason());
        }
        effectiveMac = mac.canonical();
        if (dhcpHostname != null) {
            DhcpHostnameOption12Codec.encode(dhcpHostname);
        }
    }
}
