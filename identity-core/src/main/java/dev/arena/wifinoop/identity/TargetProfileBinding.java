package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Pure configuration binding that adds an optional BSSID selector without changing the persisted
 * profile wire format.
 */
public record TargetProfileBinding(NetworkProfile profile, String bssid) {
    public TargetProfileBinding {
        Objects.requireNonNull(profile, "profile");
        if (bssid != null && !bssid.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")) {
            throw new IllegalArgumentException("invalid bssid format");
        }
    }

    public boolean matchesBssid(String activeBssid) {
        return bssid == null || (activeBssid != null && bssid.equalsIgnoreCase(activeBssid));
    }
}
