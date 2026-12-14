package dev.arena.wifinoop.identity;

import java.util.List;
import java.util.Objects;

/**
 * In-memory atomic handoff/rollback simulation. It performs no file, Android, or network I/O.
 */
public final class AtomicProfileStore {
    private final ProfileHandoffVerifier verifier;
    private Snapshot active = Snapshot.disabled(0);

    public AtomicProfileStore(ProfileHandoffVerifier verifier) {
        this.verifier = Objects.requireNonNull(verifier, "verifier");
    }

    public synchronized ApplyResult apply(ProfileHandoffBundle bundle, long nowEpochMs) {
        ProfileHandoffVerifier.Verification verification = verifier.verify(bundle, nowEpochMs);
        if (!verification.accepted()) {
            return ApplyResult.rejected(verification.reason(), active);
        }
        if (bundle.generation() <= active.generation()) {
            return ApplyResult.rejected(ProfileHandoffVerifier.Reason.REPLAYED_GENERATION, active);
        }

        active = Snapshot.enabled(bundle.generation(), bundle.expiresAtEpochMs(), bundle.profiles());
        return ApplyResult.accepted(active);
    }

    /** Disable means stock/pass-through behavior; it does not restore a previous custom bundle. */
    public synchronized Snapshot disable() {
        active = Snapshot.disabled(active.generation());
        return active;
    }

    public synchronized Snapshot snapshot() {
        return active;
    }

    public record Snapshot(boolean enabled, long generation, long expiresAtEpochMs,
                           List<NetworkProfile> profiles) {
        public Snapshot {
            profiles = List.copyOf(Objects.requireNonNull(profiles, "profiles"));
        }

        private static Snapshot enabled(
                long generation, long expiresAtEpochMs, List<NetworkProfile> profiles) {
            return new Snapshot(true, generation, expiresAtEpochMs, profiles);
        }

        private static Snapshot disabled(long generation) {
            return new Snapshot(false, generation, 0, List.of());
        }
    }

    public record ApplyResult(boolean accepted, ProfileHandoffVerifier.Reason reason,
                              Snapshot snapshot) {
        public ApplyResult {
            Objects.requireNonNull(reason, "reason");
            Objects.requireNonNull(snapshot, "snapshot");
        }

        private static ApplyResult accepted(Snapshot snapshot) {
            return new ApplyResult(true, ProfileHandoffVerifier.Reason.ACCEPTED, snapshot);
        }

        private static ApplyResult rejected(
                ProfileHandoffVerifier.Reason reason, Snapshot snapshot) {
            return new ApplyResult(false, reason, snapshot);
        }
    }
}
