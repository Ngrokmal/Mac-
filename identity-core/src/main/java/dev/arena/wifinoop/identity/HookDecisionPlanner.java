package dev.arena.wifinoop.identity;

import java.util.Collection;
import java.util.Objects;

/**
 * Combines the pure profile policy with read-only target evidence. The result is a review plan,
 * never a hook callback and never a target invocation.
 */
public final class HookDecisionPlanner {
    private final ProfilePolicyEngine policyEngine;
    private final HookTargetGate targetGate;

    public HookDecisionPlanner(ProfilePolicyEngine policyEngine, HookTargetGate targetGate) {
        this.policyEngine = Objects.requireNonNull(policyEngine, "policyEngine");
        this.targetGate = Objects.requireNonNull(targetGate, "targetGate");
    }

    public HookPlan plan(
            HookTargetEvidence evidence,
            NetworkKey activeNetwork,
            Collection<NetworkProfile> profiles) {
        HookTargetGate.Decision gate = targetGate.assess(evidence);
        PolicyDecision policy = policyEngine.decide(activeNetwork, profiles);

        if (gate.status() != HookTargetGate.Status.READY_FOR_EXPLICIT_REVIEW
                || policy.action() != PolicyDecision.Action.OVERRIDE_MAC) {
            return new HookPlan(gate, policy, HookPlan.Action.PASS_THROUGH);
        }

        return new HookPlan(gate, policy, HookPlan.Action.RETURN_CUSTOM_MAC_REVIEW_ONLY);
    }
}
