package dev.arena.wifinoop.identity;

import java.util.Collection;
import java.util.Objects;

/**
 * Mutation-free decision layer for a future device-facing shadow mode.
 *
 * <p>It consumes only sanitized evidence and profile objects. It never installs a hook, invokes a
 * target, returns a replacement MAC, writes configuration, or performs network I/O.</p>
 */
public final class ShadowAdapter {
    private final HookDecisionPlanner planner;

    public ShadowAdapter(ProfilePolicyEngine policyEngine, HookTargetGate targetGate) {
        planner = new HookDecisionPlanner(
                Objects.requireNonNull(policyEngine, "policyEngine"),
                Objects.requireNonNull(targetGate, "targetGate"));
    }

    public ShadowDecision inspect(
            boolean handoffVerified,
            HookTargetEvidence evidence,
            NetworkKey activeNetwork,
            Collection<NetworkProfile> profiles) {
        if (!handoffVerified) {
            return ShadowDecision.pass(Reason.HANDOFF_NOT_VERIFIED);
        }

        HookPlan plan = planner.plan(evidence, activeNetwork, profiles);
        if (plan.action() == HookPlan.Action.RETURN_CUSTOM_MAC_REVIEW_ONLY) {
            return ShadowDecision.candidate();
        }
        if (plan.targetGate().failedClosed()) {
            return ShadowDecision.pass(Reason.TARGET_GATE_FAILED_CLOSED);
        }
        return ShadowDecision.pass(Reason.POLICY_PASS_THROUGH);
    }

    public enum Status {
        PASS_THROUGH,
        CUSTOM_PROFILE_CANDIDATE
    }

    public enum Reason {
        HANDOFF_NOT_VERIFIED,
        TARGET_GATE_FAILED_CLOSED,
        POLICY_PASS_THROUGH,
        CUSTOM_PROFILE_REVIEW_ONLY
    }

    public record ShadowDecision(Status status, Reason reason) {
        public ShadowDecision {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
        }

        public boolean isMutationFree() {
            return true;
        }

        private static ShadowDecision candidate() {
            return new ShadowDecision(Status.CUSTOM_PROFILE_CANDIDATE,
                    Reason.CUSTOM_PROFILE_REVIEW_ONLY);
        }

        private static ShadowDecision pass(Reason reason) {
            return new ShadowDecision(Status.PASS_THROUGH, reason);
        }
    }
}
