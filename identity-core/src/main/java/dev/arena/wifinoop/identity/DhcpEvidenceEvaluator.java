package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Pure evidence classifier for DHCP option 12. A profile request alone never produces an emitted
 * or received status; those statuses require independent observations supplied by a future test.
 */
public final class DhcpEvidenceEvaluator {
    public Result assess(boolean option12ObservedOnWire, boolean routerReceiptObserved) {
        if (!option12ObservedOnWire) {
            return new Result(Status.UNVERIFIED, Reason.NO_PACKET_EVIDENCE);
        }
        if (!routerReceiptObserved) {
            return new Result(Status.EMITTED, Reason.PACKET_EVIDENCE_ONLY);
        }
        return new Result(Status.RECEIVED, Reason.PACKET_AND_ROUTER_EVIDENCE);
    }

    public enum Status {
        UNVERIFIED,
        EMITTED,
        RECEIVED
    }

    public enum Reason {
        NO_PACKET_EVIDENCE,
        PACKET_EVIDENCE_ONLY,
        PACKET_AND_ROUTER_EVIDENCE
    }

    public record Result(Status status, Reason reason) {
        public Result {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
        }
    }
}
