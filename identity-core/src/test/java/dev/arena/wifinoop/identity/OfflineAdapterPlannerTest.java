package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import org.junit.jupiter.api.Test;

class OfflineAdapterPlannerTest {
    private static final NetworkKey TARGET = new NetworkKey(
            "target-network", SecurityClass.WPA2_PSK, "abcdef0123456789");
    private static final TargetIdentityMapping MAPPING = new TargetIdentityMapping(
            4, TARGET, "02:11:22:33:44:55", "02:aa:bb:cc:dd:ee", "target-device");
    private static final ScopedMappingGuard.RetentionDecision RETAIN =
            new ScopedMappingGuard.RetentionDecision(
                    ScopedMappingGuard.RetentionDecision.Action.RETAIN,
                    ScopedMappingGuard.RetentionDecision.Reason.SAME_GENERATION_TARGET);
    private static final OfflineAdapterPlanner.CapabilityEvidence MAC_READY =
            new OfflineAdapterPlanner.CapabilityEvidence(true, true, true, false, false, false);
    private static final OfflineAdapterPlanner.CapabilityEvidence HOSTNAME_READY =
            new OfflineAdapterPlanner.CapabilityEvidence(false, false, false, true, true, true);
    private static final OfflineAdapterPlanner.CapabilityEvidence ALL_READY =
            new OfflineAdapterPlanner.CapabilityEvidence(true, true, true, true, true, true);

    @Test
    void missingMappingPassesThrough() {
        OfflineAdapterPlanner.AdapterPlan plan = new OfflineAdapterPlanner().plan(null, RETAIN, ALL_READY);

        assertEquals(OfflineAdapterPlanner.AdapterPlan.OverallAction.PASS_THROUGH,
                plan.overallAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.Reason.NO_MAPPING, plan.reason());
        assertFalse(plan.isApplyAction());
    }

    @Test
    void staleLifecycleStatePassesThroughBeforeCapabilityEvaluation() {
        ScopedMappingGuard.RetentionDecision clear = new ScopedMappingGuard.RetentionDecision(
                ScopedMappingGuard.RetentionDecision.Action.CLEAR,
                ScopedMappingGuard.RetentionDecision.Reason.DISCONNECTED);

        OfflineAdapterPlanner.AdapterPlan plan = new OfflineAdapterPlanner().plan(MAPPING, clear, ALL_READY);

        assertEquals(OfflineAdapterPlanner.AdapterPlan.OverallAction.PASS_THROUGH,
                plan.overallAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.Reason.LIFECYCLE_NOT_RETAINED,
                plan.reason());
    }

    @Test
    void unknownEvidenceBlocksBothPaths() {
        OfflineAdapterPlanner.AdapterPlan plan = new OfflineAdapterPlanner().plan(MAPPING, RETAIN, null);

        assertEquals(OfflineAdapterPlanner.AdapterPlan.OverallAction.BLOCKED,
                plan.overallAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.MacAction.BLOCKED, plan.macAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.HostnameAction.BLOCKED,
                plan.hostnameAction());
    }

    @Test
    void macAndHostnameCapabilitiesAreIndependent() {
        OfflineAdapterPlanner.AdapterPlan macOnly = new OfflineAdapterPlanner()
                .plan(MAPPING, RETAIN, MAC_READY);
        assertEquals(OfflineAdapterPlanner.AdapterPlan.MacAction.REVIEW_ONLY, macOnly.macAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.HostnameAction.BLOCKED,
                macOnly.hostnameAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.Reason.HOSTNAME_CAPABILITY_UNVERIFIED,
                macOnly.reason());

        OfflineAdapterPlanner.AdapterPlan hostnameOnly = new OfflineAdapterPlanner()
                .plan(MAPPING, RETAIN, HOSTNAME_READY);
        assertEquals(OfflineAdapterPlanner.AdapterPlan.MacAction.BLOCKED,
                hostnameOnly.macAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.HostnameAction.REVIEW_ONLY,
                hostnameOnly.hostnameAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.Reason.MAC_CAPABILITY_UNVERIFIED,
                hostnameOnly.reason());
    }

    @Test
    void evenFullyVerifiedEvidenceRemainsReviewOnly() {
        OfflineAdapterPlanner.AdapterPlan plan = new OfflineAdapterPlanner()
                .plan(MAPPING, RETAIN, ALL_READY);

        assertEquals(OfflineAdapterPlanner.AdapterPlan.OverallAction.REVIEW_ONLY,
                plan.overallAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.MacAction.REVIEW_ONLY, plan.macAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.HostnameAction.REVIEW_ONLY,
                plan.hostnameAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.Reason.REVIEW_ONLY_NO_LIVE_ACTION,
                plan.reason());
        assertFalse(plan.isApplyAction());
    }

    @Test
    void missingHostnameDoesNotCreateAHostnameAction() {
        TargetIdentityMapping macOnlyMapping = new TargetIdentityMapping(
                4, TARGET, null, "02:aa:bb:cc:dd:ee", null);

        OfflineAdapterPlanner.AdapterPlan plan = new OfflineAdapterPlanner()
                .plan(macOnlyMapping, RETAIN, MAC_READY);

        assertEquals(OfflineAdapterPlanner.AdapterPlan.MacAction.REVIEW_ONLY, plan.macAction());
        assertEquals(OfflineAdapterPlanner.AdapterPlan.HostnameAction.NOT_REQUESTED,
                plan.hostnameAction());
    }
}
