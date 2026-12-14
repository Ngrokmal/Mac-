package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class DhcpEvidenceEvaluatorTest {
    private final DhcpEvidenceEvaluator evaluator = new DhcpEvidenceEvaluator();

    @Test
    void profileRequestAloneIsNotEvidence() {
        assertEquals(DhcpEvidenceEvaluator.Status.UNVERIFIED,
                evaluator.assess(false, false).status());
        assertEquals(DhcpEvidenceEvaluator.Reason.NO_PACKET_EVIDENCE,
                evaluator.assess(false, false).reason());
    }

    @Test
    void packetCaptureProvesEmissionButNotRouterReceipt() {
        assertEquals(DhcpEvidenceEvaluator.Status.EMITTED,
                evaluator.assess(true, false).status());
        assertEquals(DhcpEvidenceEvaluator.Reason.PACKET_EVIDENCE_ONLY,
                evaluator.assess(true, false).reason());
    }

    @Test
    void packetAndRouterEvidenceAreRequiredForReceived() {
        assertEquals(DhcpEvidenceEvaluator.Status.RECEIVED,
                evaluator.assess(true, true).status());
        assertEquals(DhcpEvidenceEvaluator.Reason.PACKET_AND_ROUTER_EVIDENCE,
                evaluator.assess(true, true).reason());
    }
}
