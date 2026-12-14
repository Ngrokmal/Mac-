package dev.arena.wifinoop.control;

import android.content.SharedPreferences;
import android.os.ParcelFileDescriptor;

import java.io.IOException;
import java.util.Objects;

import dev.arena.wifinoop.identity.RemoteHandoffEnvelopeCodec;
import dev.arena.wifinoop.identity.ProfileHandoffPayloadParser;
import dev.arena.wifinoop.identity.ProfileHandoffVerifier;
import dev.arena.wifinoop.identity.RemoteHandoffSlotStore;
import io.github.libxposed.service.XposedService;

/**
 * Control-side writer for the selected framework-managed remote-file protocol.
 *
 * <p>The application build keeps this writer disarmed. Even when separately enabled, it accepts
 * only an already signed bundle and never creates a private signing key or applies Wi-Fi state.</p>
 */
public final class RemoteFileSlotPublisher {
    private final XposedService service;
    private final ProfileHandoffVerifier verifier;

    public RemoteFileSlotPublisher(XposedService service, ProfileHandoffVerifier verifier) {
        this.service = Objects.requireNonNull(service, "service");
        this.verifier = Objects.requireNonNull(verifier, "verifier");
    }

    public Result publish(byte[] payload, byte[] signature, long nowEpochMs) {
        if (!BuildConfig.WRITER_ARMED) {
            return Result.rejected(Reason.WRITER_DISABLED);
        }

        ProfileHandoffPayloadParser.ParseResult parsed =
                ProfileHandoffPayloadParser.parse(payload, signature);
        if (!parsed.accepted()) {
            return Result.rejected(Reason.PAYLOAD_REJECTED);
        }
        if (!verifier.verify(parsed.bundle(), nowEpochMs).accepted()) {
            return Result.rejected(Reason.SIGNATURE_OR_POLICY_REJECTED);
        }

        SharedPreferences preferences = service.getRemotePreferences(
                RemoteHandoffSlotStore.REMOTE_PREF_GROUP);
        long currentGeneration = preferences.getLong(
                RemoteHandoffSlotStore.ACTIVE_GENERATION_KEY, 0L);
        if (parsed.bundle().generation() <= currentGeneration) {
            return Result.rejected(Reason.REPLAYED_GENERATION);
        }

        String currentSlot = preferences.getString(
                RemoteHandoffSlotStore.ACTIVE_SLOT_KEY, "");
        String nextSlot = RemoteHandoffSlotStore.SLOT_ZERO_FILE.equals(currentSlot)
                ? RemoteHandoffSlotStore.SLOT_ONE_FILE
                : RemoteHandoffSlotStore.SLOT_ZERO_FILE;
        byte[] envelope = RemoteHandoffEnvelopeCodec.encode(payload, signature);

        try (ParcelFileDescriptor descriptor = service.openRemoteFile(nextSlot);
             ParcelFileDescriptor.AutoCloseOutputStream output =
                     new ParcelFileDescriptor.AutoCloseOutputStream(descriptor)) {
            output.write(envelope);
            output.flush();
            output.getFD().sync();
        } catch (IOException | RuntimeException e) {
            return Result.rejected(Reason.REMOTE_FILE_WRITE_FAILED);
        }

        boolean pointerUpdated = preferences.edit()
                .putString(RemoteHandoffSlotStore.ACTIVE_SLOT_KEY, nextSlot)
                .putLong(RemoteHandoffSlotStore.ACTIVE_GENERATION_KEY,
                        parsed.bundle().generation())
                .commit();
        if (!pointerUpdated) {
            return Result.rejected(Reason.POINTER_UPDATE_FAILED);
        }
        return Result.accepted(parsed.bundle().generation(), nextSlot);
    }

    public enum Reason {
        ACCEPTED,
        WRITER_DISABLED,
        PAYLOAD_REJECTED,
        SIGNATURE_OR_POLICY_REJECTED,
        REPLAYED_GENERATION,
        REMOTE_FILE_WRITE_FAILED,
        POINTER_UPDATE_FAILED
    }

    public record Result(boolean accepted, Reason reason, long generation, String slot) {
        public Result {
            Objects.requireNonNull(reason, "reason");
        }

        private static Result accepted(long generation, String slot) {
            return new Result(true, Reason.ACCEPTED, generation, slot);
        }

        private static Result rejected(Reason reason) {
            return new Result(false, reason, 0L, null);
        }
    }
}
