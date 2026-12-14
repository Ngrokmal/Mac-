package dev.arena.wifinoop.identity;

/**
 * Pure lifecycle guard for a previously selected mapping.
 *
 * <p>A mapping is retained only for the same connection generation and the same target network.
 * Disconnect, association, roaming, reconnect, BSSID change and network change clear the prior
 * mapping. A same-generation DHCP renewal is the only renewal phase that may retain it.</p>
 */
public final class ScopedMappingGuard {
    public RetentionDecision evaluate(
            TargetIdentityMapping previous,
            ConnectionIdentityContext current) {
        if (previous == null) {
            return RetentionDecision.clear(RetentionDecision.Reason.NO_PREVIOUS_MAPPING);
        }
        if (current == null
                || current.phase() == ConnectionIdentityContext.ConnectionPhase.DISCONNECTED) {
            return RetentionDecision.clear(RetentionDecision.Reason.DISCONNECTED);
        }
        if (current.phase() == ConnectionIdentityContext.ConnectionPhase.ASSOCIATING) {
            return RetentionDecision.clear(RetentionDecision.Reason.ASSOCIATING);
        }
        if (current.phase() == ConnectionIdentityContext.ConnectionPhase.ROAMING) {
            return RetentionDecision.clear(RetentionDecision.Reason.ROAMING);
        }
        if (previous.generation() != current.generation()) {
            return RetentionDecision.clear(RetentionDecision.Reason.GENERATION_CHANGED);
        }
        if (!previous.network().matches(current.network())) {
            return RetentionDecision.clear(RetentionDecision.Reason.NETWORK_CHANGED);
        }
        if (previous.bssid() != null
                && !previous.bssid().equalsIgnoreCase(current.bssid())) {
            return RetentionDecision.clear(RetentionDecision.Reason.BSSID_CHANGED);
        }
        return RetentionDecision.retain(RetentionDecision.Reason.SAME_GENERATION_TARGET);
    }

    public record RetentionDecision(Action action, Reason reason) {
        private static RetentionDecision retain(Reason reason) {
            return new RetentionDecision(Action.RETAIN, reason);
        }

        private static RetentionDecision clear(Reason reason) {
            return new RetentionDecision(Action.CLEAR, reason);
        }

        public enum Action {
            RETAIN,
            CLEAR
        }

        public enum Reason {
            SAME_GENERATION_TARGET,
            NO_PREVIOUS_MAPPING,
            DISCONNECTED,
            ASSOCIATING,
            ROAMING,
            GENERATION_CHANGED,
            NETWORK_CHANGED,
            BSSID_CHANGED
        }
    }
}
