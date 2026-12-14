package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * In-memory model of the two-slot framework remote-file protocol.
 *
 * <p>This class does not access Android remote files. It models the ordering and fail-closed rules
 * that a future API 101 control-side writer must follow: write an inactive slot, validate it, then
 * switch the pointer. The module-side read remains signature-gated.</p>
 */
public final class RemoteHandoffSlotStore {
    public static final String REMOTE_PREF_GROUP = "dev.arena.wifinoop.identity.v1";
    public static final String SLOT_ZERO_FILE = "handoff.slot0";
    public static final String SLOT_ONE_FILE = "handoff.slot1";
    public static final String ACTIVE_SLOT_KEY = "active_slot";
    public static final String ACTIVE_GENERATION_KEY = "active_generation";

    private final ProfileHandoffVerifier verifier;
    private SlotRecord slotZero;
    private SlotRecord slotOne;
    private Slot activeSlot;
    private long activeGeneration;

    public RemoteHandoffSlotStore(ProfileHandoffVerifier verifier) {
        this.verifier = Objects.requireNonNull(verifier, "verifier");
    }

    public synchronized PublishResult publish(byte[] payload, byte[] signature, long nowEpochMs) {
        ProfileHandoffPayloadParser.ParseResult parsed =
                ProfileHandoffPayloadParser.parse(payload, signature);
        if (!parsed.accepted()) {
            return PublishResult.rejected(PublishReason.PAYLOAD_REJECTED, activeGeneration);
        }

        ProfileHandoffVerifier.Verification verification =
                verifier.verify(parsed.bundle(), nowEpochMs);
        if (!verification.accepted()) {
            return PublishResult.rejected(
                    verification.reason() == ProfileHandoffVerifier.Reason.REPLAYED_GENERATION
                            ? PublishReason.REPLAYED_GENERATION
                            : PublishReason.SIGNATURE_OR_POLICY_REJECTED,
                    activeGeneration);
        }
        if (parsed.bundle().generation() <= activeGeneration) {
            return PublishResult.rejected(PublishReason.REPLAYED_GENERATION, activeGeneration);
        }

        Slot next = activeSlot == Slot.ZERO ? Slot.ONE : Slot.ZERO;
        SlotRecord record = new SlotRecord(payload.clone(), signature.clone(), parsed.bundle().generation());
        if (next == Slot.ZERO) {
            slotZero = record;
        } else {
            slotOne = record;
        }
        activeSlot = next;
        activeGeneration = record.generation();
        return PublishResult.accepted(activeGeneration, next);
    }

    public synchronized ReadResult read(long nowEpochMs) {
        SlotRecord record = recordFor(activeSlot);
        if (record == null) {
            return ReadResult.unavailable(ReadReason.NO_ACTIVE_SLOT, activeGeneration);
        }

        ProfileHandoffPayloadParser.ParseResult parsed =
                ProfileHandoffPayloadParser.parse(record.payload(), record.signature());
        if (!parsed.accepted()) {
            return ReadResult.unavailable(ReadReason.ACTIVE_SLOT_INVALID, activeGeneration);
        }
        ProfileHandoffVerifier.Verification verification =
                verifier.verify(parsed.bundle(), nowEpochMs);
        if (!verification.accepted()) {
            return ReadResult.unavailable(
                    verification.reason() == ProfileHandoffVerifier.Reason.EXPIRED
                            ? ReadReason.EXPIRED
                            : ReadReason.ACTIVE_SLOT_REJECTED,
                    activeGeneration);
        }
        return ReadResult.ready(record.generation(), activeSlot);
    }

    public synchronized long activeGeneration() {
        return activeGeneration;
    }

    public synchronized Slot activeSlot() {
        return activeSlot;
    }

    private SlotRecord recordFor(Slot slot) {
        return slot == Slot.ZERO ? slotZero : slot == Slot.ONE ? slotOne : null;
    }

    private record SlotRecord(byte[] payload, byte[] signature, long generation) {
        private SlotRecord {
            payload = payload.clone();
            signature = signature.clone();
        }

        @Override
        public byte[] payload() {
            return payload.clone();
        }

        @Override
        public byte[] signature() {
            return signature.clone();
        }
    }

    public enum Slot {
        ZERO,
        ONE
    }

    public enum PublishReason {
        ACCEPTED,
        PAYLOAD_REJECTED,
        SIGNATURE_OR_POLICY_REJECTED,
        REPLAYED_GENERATION
    }

    public record PublishResult(boolean accepted, PublishReason reason, long generation, Slot slot) {
        public PublishResult {
            Objects.requireNonNull(reason, "reason");
        }

        private static PublishResult accepted(long generation, Slot slot) {
            return new PublishResult(true, PublishReason.ACCEPTED, generation, slot);
        }

        private static PublishResult rejected(PublishReason reason, long generation) {
            return new PublishResult(false, reason, generation, null);
        }
    }

    public enum ReadReason {
        READY,
        NO_ACTIVE_SLOT,
        ACTIVE_SLOT_INVALID,
        ACTIVE_SLOT_REJECTED,
        EXPIRED
    }

    public record ReadResult(boolean ready, ReadReason reason, long generation, Slot slot) {
        public ReadResult {
            Objects.requireNonNull(reason, "reason");
        }

        private static ReadResult ready(long generation, Slot slot) {
            return new ReadResult(true, ReadReason.READY, generation, slot);
        }

        private static ReadResult unavailable(ReadReason reason, long generation) {
            return new ReadResult(false, reason, generation, null);
        }
    }
}
