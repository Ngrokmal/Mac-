package dev.arena.wifinoop.identity;

import java.util.Objects;

/** Saved-network identity; BSSID is intentionally not the primary key. */
public record NetworkKey(String ssid, SecurityClass securityClass, String configurationFingerprint) {
    public NetworkKey {
        if (ssid == null || ssid.isEmpty()) {
            throw new IllegalArgumentException("ssid must not be empty");
        }
        Objects.requireNonNull(securityClass, "securityClass");
        if (configurationFingerprint != null
                && !configurationFingerprint.matches("[A-Fa-f0-9]{16,128}")) {
            throw new IllegalArgumentException("invalid configuration fingerprint");
        }
    }

    /**
     * A missing fingerprint is tolerated for migration, but multiple matches are rejected by the
     * policy engine rather than guessed.
     */
    public boolean matches(NetworkKey active) {
        if (active == null || !ssid.equals(active.ssid) || securityClass != active.securityClass) {
            return false;
        }
        return configurationFingerprint == null
                || active.configurationFingerprint() == null
                || configurationFingerprint.equalsIgnoreCase(active.configurationFingerprint());
    }
}
