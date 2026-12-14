package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.List;

import org.junit.jupiter.api.Test;

class RemoteHandoffSlotStoreTest {
    private static final String KEY_ID = "control-key-1";
    private static final NetworkKey HOME = new NetworkKey(
            "SyntheticHome", SecurityClass.WPA2_PSK, "0123456789abcdef");

    @Test
    void validBundlePublishesToAverifiableSlotAndReadsBack() throws Exception {
        KeyPair keyPair = keyPair();
        RemoteHandoffSlotStore store = new RemoteHandoffSlotStore(verifier(keyPair));
        SignedPayload first = signed(1, keyPair, true);

        RemoteHandoffSlotStore.PublishResult published =
                store.publish(first.payload(), first.signature(), 1_000L);
        RemoteHandoffSlotStore.ReadResult read = store.read(1_000L);

        assertTrue(published.accepted());
        assertTrue(read.ready());
        assertEquals(1, read.generation());
        assertEquals(published.slot(), read.slot());
    }

    @Test
    void rejectedBundleDoesNotMovePointerOrGeneration() throws Exception {
        KeyPair keyPair = keyPair();
        RemoteHandoffSlotStore store = new RemoteHandoffSlotStore(verifier(keyPair));
        SignedPayload first = signed(1, keyPair, true);
        store.publish(first.payload(), first.signature(), 1_000L);
        RemoteHandoffSlotStore.Slot oldSlot = store.activeSlot();

        SignedPayload bad = signed(2, keyPair, false);
        RemoteHandoffSlotStore.PublishResult result =
                store.publish(bad.payload(), new byte[]{1}, 1_000L);

        assertFalse(result.accepted());
        assertEquals(1, store.activeGeneration());
        assertEquals(oldSlot, store.activeSlot());
        assertTrue(store.read(1_000L).ready());
    }

    @Test
    void replayedGenerationIsRejected() throws Exception {
        KeyPair keyPair = keyPair();
        RemoteHandoffSlotStore store = new RemoteHandoffSlotStore(verifier(keyPair));
        SignedPayload first = signed(3, keyPair, true);
        store.publish(first.payload(), first.signature(), 1_000L);
        SignedPayload replay = signed(3, keyPair, false);

        RemoteHandoffSlotStore.PublishResult result =
                store.publish(replay.payload(), replay.signature(), 1_000L);

        assertEquals(RemoteHandoffSlotStore.PublishReason.REPLAYED_GENERATION, result.reason());
        assertEquals(3, store.activeGeneration());
    }

    @Test
    void expiredActiveSlotIsNotReportedReady() throws Exception {
        KeyPair keyPair = keyPair();
        RemoteHandoffSlotStore store = new RemoteHandoffSlotStore(verifier(keyPair));
        SignedPayload first = signed(1, keyPair, true);
        store.publish(first.payload(), first.signature(), 1_000L);

        RemoteHandoffSlotStore.ReadResult read = store.read(10_000L);

        assertFalse(read.ready());
        assertEquals(RemoteHandoffSlotStore.ReadReason.EXPIRED, read.reason());
    }

    private static ProfileHandoffVerifier verifier(KeyPair keyPair) {
        return new ProfileHandoffVerifier(KEY_ID, keyPair.getPublic(), 0,
                new ProfileSetValidator());
    }

    private static SignedPayload signed(long generation, KeyPair keyPair, boolean enabled)
            throws Exception {
        NetworkProfile profile = enabled
                ? new NetworkProfile("home", HOME, ProfileMode.RANDOMIZED_CUSTOM, true,
                        "02:11:22:33:44:55", null)
                : new NetworkProfile("home", HOME, ProfileMode.ANDROID_DEFAULT, true,
                        null, null);
        ProfileHandoffBundle unsigned = new ProfileHandoffBundle(
                KEY_ID, generation, 1_000L, 10_000L,
                List.of(profile), new byte[]{0});
        byte[] payload = ProfileHandoffCanonicalizer.payload(unsigned);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(payload);
        return new SignedPayload(payload, signer.sign());
    }

    private static KeyPair keyPair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private record SignedPayload(byte[] payload, byte[] signature) {
        private SignedPayload {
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
}
