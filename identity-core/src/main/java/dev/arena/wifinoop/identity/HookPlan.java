package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Offline plan for a future adapter. It describes intent only; it cannot apply a MAC or invoke a
 * target method.
 */
public record HookPlan(
        HookTargetGate.Decision targetGate,
        PolicyDecision policy,
        Action action) {
    public HookPlan {
        Objects.requireNonNull(targetGate, "targetGate");
        Objects.requireNonNull(policy, "policy");
        Objects.requireNonNull(action, "action");
    }

    public enum Action {
        PASS_THROUGH,
        RETURN_CUSTOM_MAC_REVIEW_ONLY
    }

    public boolean isMutationFreePlan() {
        return true;
    }
}
