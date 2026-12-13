package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class HookDecisionPlannerTest {
    private static final NetworkKey HOME = new NetworkKey(
            "Oppo", SecurityClass.WPA2_PSK, "0123456789abcdef");

    @Test
    void exactEvidenceProducesReviewOnlyCustomPlan() {
        HookPlan plan = planner(true).plan(exactEvidence(), HOME,
                List.of(randomizedProfile()));

        assertEquals(HookTargetGate.Status.READY_FOR_EXPLICIT_REVIEW,
                plan.targetGate().status());
        assertEquals(HookPlan.Action.RETURN_CUSTOM_MAC_REVIEW_ONLY, plan.action());
        assertEquals("02:11:22:33:44:55", plan.policy().canonicalMac());
        assertTrue(plan.isMutationFreePlan());
    }

    @Test
    void nonSystemServerEvidenceFailsClosedEvenWithValidProfile() {
        HookTargetEvidence evidence = new HookTargetEvidence(
                101, false, "com.example.app", "LSPosed", "2.0.1",
                HookTargetGate.EXPECTED_LOADER_PATH,
                HookTargetGate.EXPECTED_TARGET_CLASS,
                HookTargetGate.EXPECTED_TARGET_METHOD,
                HookTargetGate.EXPECTED_RETURN_TYPE,
                HookTargetGate.EXPECTED_PARAMETER_TYPES,
                true);

        HookPlan plan = planner(true).plan(evidence, HOME, List.of(randomizedProfile()));

        assertEquals(HookTargetGate.Status.FAIL_CLOSED, plan.targetGate().status());
        assertEquals(HookTargetGate.Reason.NOT_SYSTEM_SERVER, plan.targetGate().reason());
        assertEquals(HookPlan.Action.PASS_THROUGH, plan.action());
    }

    @Test
    void wrongLoaderFailsClosed() {
        HookTargetEvidence evidence = new HookTargetEvidence(
                101, true, "system", "LSPosed", "2.0.1",
                "/apex/other/service-wifi.jar",
                HookTargetGate.EXPECTED_TARGET_CLASS,
                HookTargetGate.EXPECTED_TARGET_METHOD,
                HookTargetGate.EXPECTED_RETURN_TYPE,
                HookTargetGate.EXPECTED_PARAMETER_TYPES,
                true);

        HookPlan plan = planner(true).plan(evidence, HOME, List.of(randomizedProfile()));

        assertEquals(HookTargetGate.Reason.LOADER_PATH_MISMATCH, plan.targetGate().reason());
        assertEquals(HookPlan.Action.PASS_THROUGH, plan.action());
    }

    @Test
    void nonExactSignatureFailsClosed() {
        HookTargetEvidence evidence = new HookTargetEvidence(
                101, true, "system", "LSPosed", "2.0.1",
                HookTargetGate.EXPECTED_LOADER_PATH,
                HookTargetGate.EXPECTED_TARGET_CLASS,
                HookTargetGate.EXPECTED_TARGET_METHOD,
                HookTargetGate.EXPECTED_RETURN_TYPE,
                HookTargetGate.EXPECTED_PARAMETER_TYPES,
                false);

        HookPlan plan = planner(true).plan(evidence, HOME, List.of(randomizedProfile()));

        assertEquals(HookTargetGate.Reason.SIGNATURE_NOT_EXACT, plan.targetGate().reason());
        assertEquals(HookPlan.Action.PASS_THROUGH, plan.action());
    }

    @Test
    void killSwitchStillPassesThroughWithExactEvidence() {
        HookPlan plan = planner(false).plan(exactEvidence(), HOME,
                List.of(randomizedProfile()));

        assertEquals(PolicyDecision.Reason.GLOBAL_KILL_SWITCH_OFF, plan.policy().reason());
        assertEquals(HookPlan.Action.PASS_THROUGH, plan.action());
    }

    @Test
    void noMatchPassesThroughWithExactEvidence() {
        NetworkKey other = new NetworkKey("Other", SecurityClass.WPA2_PSK, "fedcba9876543210");

        HookPlan plan = planner(true).plan(exactEvidence(), other,
                List.of(randomizedProfile()));

        assertEquals(PolicyDecision.Reason.NO_MATCH, plan.policy().reason());
        assertEquals(HookPlan.Action.PASS_THROUGH, plan.action());
    }

    @Test
    void deviceCustomPlanKeepsDhcpUnverified() {
        NetworkProfile profile = new NetworkProfile(
                "device-home", HOME, ProfileMode.DEVICE_CUSTOM, true,
                "02:11:22:33:44:55",
                new DeviceMetadata("local", "local-host", "Example", "Model", "Phone", null));

        HookPlan plan = planner(true).plan(exactEvidence(), HOME, List.of(profile));

        assertEquals(HookPlan.Action.RETURN_CUSTOM_MAC_REVIEW_ONLY, plan.action());
        assertEquals(PolicyDecision.DhcpStatus.UNVERIFIED_NOT_APPLIED,
                plan.policy().dhcpStatus());
    }

    private static HookDecisionPlanner planner(boolean enabled) {
        return new HookDecisionPlanner(new ProfilePolicyEngine(enabled), new HookTargetGate());
    }

    private static NetworkProfile randomizedProfile() {
        return new NetworkProfile(
                "home", HOME, ProfileMode.RANDOMIZED_CUSTOM, true,
                "02:11:22:33:44:55", null);
    }

    private static HookTargetEvidence exactEvidence() {
        return new HookTargetEvidence(
                101, true, "system", "LSPosed", "2.0.1",
                HookTargetGate.EXPECTED_LOADER_PATH,
                HookTargetGate.EXPECTED_TARGET_CLASS,
                HookTargetGate.EXPECTED_TARGET_METHOD,
                HookTargetGate.EXPECTED_RETURN_TYPE,
                HookTargetGate.EXPECTED_PARAMETER_TYPES,
                true);
    }
}
