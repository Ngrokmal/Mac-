package dev.arena.wifinoop.identity;

import java.security.GeneralSecurityException;
import java.security.PublicKey;
import java.security.Signature;
import java.util.Objects;

/** Verifies a signed bundle against a pinned public key before atomic application. */
public final class ProfileHandoffVerifier {
    public static final long DEFAULT_MAX_CLOCK_SKEW_MS = 5 * 60 * 1000L;

    private final String trustedKeyId;
    private final PublicKey trustedKey;
    private final long maxClockSkewMs;
    private final ProfileSetValidator profileSetValidator;

    public ProfileHandoffVerifier(String trustedKeyId, PublicKey trustedKey) {
        this(trustedKeyId, trustedKey, DEFAULT_MAX_CLOCK_SKEW_MS, new ProfileSetValidator());
    }

    public ProfileHandoffVerifier(
            String trustedKeyId,
            PublicKey trustedKey,
            long maxClockSkewMs,
            ProfileSetValidator profileSetValidator) {
        if (trustedKeyId == null || trustedKeyId.isEmpty()) {
            throw new IllegalArgumentException("invalid trustedKeyId");
        }
        if (trustedKey == null || !isEd25519Key(trustedKey)) {
            throw new IllegalArgumentException("trustedKey must be Ed25519-compatible");
        }
        if (maxClockSkewMs < 0) {
            throw new IllegalArgumentException("maxClockSkewMs must not be negative");
        }
        this.trustedKeyId = trustedKeyId;
        this.trustedKey = trustedKey;
        this.maxClockSkewMs = maxClockSkewMs;
        this.profileSetValidator = Objects.requireNonNull(profileSetValidator, "profileSetValidator");
    }

    private static boolean isEd25519Key(PublicKey key) {
        String algorithm = key.getAlgorithm();
        return "Ed25519".equalsIgnoreCase(algorithm) || "EdDSA".equalsIgnoreCase(algorithm);
    }

    public Verification verify(ProfileHandoffBundle bundle, long nowEpochMs) {
        if (bundle == null) {
            return Verification.reject(Reason.NULL_BUNDLE);
        }
        if (!trustedKeyId.equals(bundle.keyId())) {
            return Verification.reject(Reason.KEY_ID_MISMATCH);
        }
        if (nowEpochMs < 0) {
            return Verification.reject(Reason.INVALID_CLOCK);
        }
        if (bundle.issuedAtEpochMs() > nowEpochMs + maxClockSkewMs) {
            return Verification.reject(Reason.NOT_YET_VALID);
        }
        if (bundle.expiresAtEpochMs() <= nowEpochMs) {
            return Verification.reject(Reason.EXPIRED);
        }

        ProfileSetValidator.Validation profiles = profileSetValidator.validate(bundle.profiles());
        if (!profiles.valid()) {
            return new Verification(false, Reason.INVALID_PROFILE_SET, profiles.reason());
        }

        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(trustedKey);
            verifier.update(ProfileHandoffCanonicalizer.payload(bundle));
            if (!verifier.verify(bundle.signature())) {
                return Verification.reject(Reason.BAD_SIGNATURE);
            }
            return Verification.accept();
        } catch (GeneralSecurityException e) {
            return new Verification(false, Reason.CRYPTO_FAILURE, e.getClass().getSimpleName());
        }
    }

    public enum Reason {
        ACCEPTED,
        NULL_BUNDLE,
        KEY_ID_MISMATCH,
        INVALID_CLOCK,
        NOT_YET_VALID,
        EXPIRED,
        INVALID_PROFILE_SET,
        BAD_SIGNATURE,
        CRYPTO_FAILURE,
        REPLAYED_GENERATION
    }

    public record Verification(boolean accepted, Reason reason, String detail) {
        private static Verification accept() {
            return new Verification(true, Reason.ACCEPTED, "ok");
        }

        private static Verification reject(Reason reason) {
            return new Verification(false, reason, reason.name().toLowerCase());
        }
    }
}
