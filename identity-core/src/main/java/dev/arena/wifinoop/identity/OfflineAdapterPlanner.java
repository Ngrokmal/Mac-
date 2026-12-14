package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Pure boundary planner for the future MAC and hostname adapters.
 *
 * <p>This planner never returns an apply action, a callback, a replacement value, or a target
 * invocation. It keeps the two capability paths independent and exposes only pass-through,
 * blocked, or review-only states.</p>
 */
public final class OfflineAdapterPlanner {
    public AdapterPlan plan(
            TargetIdentityMapping mapping,
            ScopedMappingGuard.RetentionDecision lifecycle,
            CapabilityEvidence evidence) {
        if (mapping == null) {
            return AdapterPlan.pass(AdapterPlan.Reason.NO_MAPPING);
        }
        if (lifecycle == null
                || lifecycle.action() != ScopedMappingGuard.RetentionDecision.Action.RETAIN) {
            return AdapterPlan.pass(AdapterPlan.Reason.LIFECYCLE_NOT_RETAINED);
        }
        if (evidence == null) {
            return AdapterPlan.blocked(AdapterPlan.Reason.CAPABILITY_EVIDENCE_MISSING);
        }

        boolean macReady = evidence.macTargetResolved()
                && evidence.macMappingConsistencyVerified()
                && evidence.macDriverAcceptanceVerified();
        boolean hostnameRequested = mapping.dhcpHostname() != null;
        boolean hostnameReady = hostnameRequested
                && evidence.hostnameTargetResolved()
                && evidence.hostnamePerNetworkScopeVerified()
                && evidence.hostnameEncodingVerified();

        AdapterPlan.MacAction macAction = macReady
                ? AdapterPlan.MacAction.REVIEW_ONLY
                : AdapterPlan.MacAction.BLOCKED;
        AdapterPlan.HostnameAction hostnameAction;
        if (!hostnameRequested) {
            hostnameAction = AdapterPlan.HostnameAction.NOT_REQUESTED;
        } else {
            hostnameAction = hostnameReady
                    ? AdapterPlan.HostnameAction.REVIEW_ONLY
                    : AdapterPlan.HostnameAction.BLOCKED;
        }

        if (macReady || hostnameReady) {
            AdapterPlan.Reason reason = macReady && (!hostnameRequested || hostnameReady)
                    ? AdapterPlan.Reason.REVIEW_ONLY_NO_LIVE_ACTION
                    : macReady
                    ? AdapterPlan.Reason.HOSTNAME_CAPABILITY_UNVERIFIED
                    : AdapterPlan.Reason.MAC_CAPABILITY_UNVERIFIED;
            return new AdapterPlan(
                    AdapterPlan.OverallAction.REVIEW_ONLY,
                    macAction,
                    hostnameAction,
                    reason);
        }
        return new AdapterPlan(
                AdapterPlan.OverallAction.BLOCKED,
                macAction,
                hostnameAction,
                hostnameRequested
                        ? AdapterPlan.Reason.BOTH_CAPABILITIES_UNVERIFIED
                        : AdapterPlan.Reason.MAC_CAPABILITY_UNVERIFIED);
    }

    /** Independent, sanitized evidence flags; all default-unknown values should be false. */
    public record CapabilityEvidence(
            boolean macTargetResolved,
            boolean macMappingConsistencyVerified,
            boolean macDriverAcceptanceVerified,
            boolean hostnameTargetResolved,
            boolean hostnamePerNetworkScopeVerified,
            boolean hostnameEncodingVerified) {
    }

    public record AdapterPlan(
            OverallAction overallAction,
            MacAction macAction,
            HostnameAction hostnameAction,
            Reason reason) {
        public AdapterPlan {
            Objects.requireNonNull(overallAction, "overallAction");
            Objects.requireNonNull(macAction, "macAction");
            Objects.requireNonNull(hostnameAction, "hostnameAction");
            Objects.requireNonNull(reason, "reason");
        }

        public boolean isApplyAction() {
            return false;
        }

        private static AdapterPlan pass(Reason reason) {
            return new AdapterPlan(
                    OverallAction.PASS_THROUGH,
                    MacAction.PASS_THROUGH,
                    HostnameAction.NOT_REQUESTED,
                    reason);
        }

        private static AdapterPlan blocked(Reason reason) {
            return new AdapterPlan(
                    OverallAction.BLOCKED,
                    MacAction.BLOCKED,
                    HostnameAction.BLOCKED,
                    reason);
        }

        public enum OverallAction {
            PASS_THROUGH,
            BLOCKED,
            REVIEW_ONLY
        }

        public enum MacAction {
            PASS_THROUGH,
            BLOCKED,
            REVIEW_ONLY
        }

        public enum HostnameAction {
            NOT_REQUESTED,
            BLOCKED,
            REVIEW_ONLY
        }

        public enum Reason {
            NO_MAPPING,
            LIFECYCLE_NOT_RETAINED,
            CAPABILITY_EVIDENCE_MISSING,
            MAC_CAPABILITY_UNVERIFIED,
            HOSTNAME_CAPABILITY_UNVERIFIED,
            BOTH_CAPABILITIES_UNVERIFIED,
            REVIEW_ONLY_NO_LIVE_ACTION
        }
    }
}
