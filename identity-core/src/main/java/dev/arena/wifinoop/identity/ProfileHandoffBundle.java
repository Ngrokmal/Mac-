package dev.arena.wifinoop.identity;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Signed, versioned profile bundle exchanged across the future control boundary. */
public record ProfileHandoffBundle(
        String keyId,
        long generation,
        long issuedAtEpochMs,
        long expiresAtEpochMs,
        List<NetworkProfile> profiles,
        byte[] signature) {
    public ProfileHandoffBundle {
        if (keyId == null || keyId.isEmpty() || keyId.length() > 64) {
            throw new IllegalArgumentException("invalid keyId");
        }
        if (generation < 1) {
            throw new IllegalArgumentException("generation must be positive");
        }
        if (issuedAtEpochMs < 0 || expiresAtEpochMs <= issuedAtEpochMs) {
            throw new IllegalArgumentException("invalid time window");
        }
        profiles = List.copyOf(Objects.requireNonNull(profiles, "profiles"));
        signature = Objects.requireNonNull(signature, "signature").clone();
        if (signature.length == 0 || signature.length > 256) {
            throw new IllegalArgumentException("invalid signature length");
        }
    }

    @Override
    public byte[] signature() {
        return signature.clone();
    }

    public boolean signatureEquals(byte[] other) {
        return Arrays.equals(signature, other);
    }
}
