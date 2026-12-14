package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;

import org.junit.jupiter.api.Test;

class ShadowAdapterTest {
    private static final NetworkKey HOME = new NetworkKey(
            "SyntheticHome", SecurityClass.WPA2_PSK, "0123456789abcdef");

    @Test
    void unverifiedHandoffAlwaysPassesThrough() {
        ShadowAdapter.ShadowDecision result = adapter(true).inspect(
                false, exactEvidence(), HOME, List.of(profile()));

        assertEquals(ShadowAdapter.Status.PASS_THROUGH, result.status());
        assertEquals(ShadowAdapter.Reason.HANDOFF_NOT_VERIFIED, result.reason());
        assertTrue(result.isMutationFree());
    }

    @Test
    void validCustomProfileProducesOnlyAReviewCandidate() {
        ShadowAdapter.ShadowDecision result = adapter(true).inspect(
                true, exactEvidence(), HOME, List.of(profile()));

        assertEquals(ShadowAdapter.Status.CUSTOM_PROFILE_CANDIDATE, result.status());
        assertEquals(ShadowAdapter.Reason.CUSTOM_PROFILE_REVIEW_ONLY, result.reason());
        assertTrue(result.isMutationFree());
    }

    @Test
    void targetMismatchPassesThrough() {
        HookTargetEvidence mismatch = new HookTargetEvidence(
                101, true, "system", "LSPosed", "2.0.1",
                "/apex/other/service-wifi.jar",
                HookTargetGate.EXPECTED_TARGET_CLASS,
                HookTargetGate.EXPECTED_TARGET_METHOD,
                HookTargetGate.EXPECTED_RETURN_TYPE,
                HookTargetGate.EXPECTED_PARAMETER_TYPES,
                true);

        ShadowAdapter.ShadowDecision result = adapter(true).inspect(
                true, mismatch, HOME, List.of(profile()));

        assertEquals(ShadowAdapter.Status.PASS_THROUGH, result.status());
        assertEquals(ShadowAdapter.Reason.TARGET_GATE_FAILED_CLOSED, result.reason());
    }

    @Test
    void killSwitchProducesPassThrough() {
        ShadowAdapter.ShadowDecision result = adapter(false).inspect(
                true, exactEvidence(), HOME, List.of(profile()));

        assertEquals(ShadowAdapter.Status.PASS_THROUGH, result.status());
        assertEquals(ShadowAdapter.Reason.POLICY_PASS_THROUGH, result.reason());
    }

    private static ShadowAdapter adapter(boolean enabled) {
        return new ShadowAdapter(new ProfilePolicyEngine(enabled), new HookTargetGate());
    }

    private static NetworkProfile profile() {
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
