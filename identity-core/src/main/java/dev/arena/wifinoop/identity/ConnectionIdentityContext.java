package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Immutable connection context used by the pure target-selection layer.
 *
 * <p>The values are identifiers only. This class does not read Android state and does not imply
 * that any selected identity reached the Wi-Fi driver or router.</p>
 */
public record ConnectionIdentityContext(
        NetworkKey network,
        String bssid,
        ConnectionPhase phase,
        long generation) {
    public ConnectionIdentityContext {
        Objects.requireNonNull(network, "network");
        if (bssid != null && !bssid.matches("(?i)[0-9a-f]{2}(:[0-9a-f]{2}){5}")) {
            throw new IllegalArgumentException("invalid bssid format");
        }
        Objects.requireNonNull(phase, "phase");
        if (generation < 0) {
            throw new IllegalArgumentException("generation must not be negative");
        }
    }

    public enum ConnectionPhase {
        DISCONNECTED,
        ASSOCIATING,
        CONNECTED,
        ROAMING,
        DHCP_RENEWAL
    }
}
