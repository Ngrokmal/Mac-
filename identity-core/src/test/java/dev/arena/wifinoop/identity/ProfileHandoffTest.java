package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.List;

import org.junit.jupiter.api.Test;

class ProfileHandoffTest {
    private static final String KEY_ID = "control-key-1";
    private static final NetworkKey HOME = new NetworkKey(
            "Oppo", SecurityClass.WPA2_PSK, "0123456789abcdef");
    private static final NetworkKey OFFICE = new NetworkKey(
            "Office", SecurityClass.WPA2_PSK, "fedcba9876543210");

    @Test
    void canonicalPayloadDoesNotDependOnProfileOrder() throws Exception {
        KeyPair keyPair = keyPair();
        ProfileHandoffBundle first = unsignedBundle(10, List.of(randomized("home"), randomized("office")));
        ProfileHandoffBundle second = unsignedBundle(10, List.of(randomized("office"), randomized("home")));

        assertArrayEquals(
                ProfileHandoffCanonicalizer.payload(first),
                ProfileHandoffCanonicalizer.payload(second));
        assertTrue(keyPair.getPublic().getAlgorithm().equalsIgnoreCase("Ed25519")
                || keyPair.getPublic().getAlgorithm().equalsIgnoreCase("EdDSA"));
    }

    @Test
    void duplicateActiveMacIsRejectedBeforeSignatureAcceptance() throws Exception {
        KeyPair keyPair = keyPair();
        NetworkProfile duplicate = new NetworkProfile(
                "office", OFFICE, ProfileMode.DEVICE_CUSTOM, true,
                "02:11:22:33:44:55", new DeviceMetadata("office", null, null, null, null, null));
        ProfileHandoffBundle bundle = signedBundle(10, List.of(randomized("home"), duplicate), keyPair);
        ProfileHandoffVerifier.Verification result = verifier(keyPair).verify(bundle, 1_000L);

        assertFalse(result.accepted());
        assertEquals(ProfileHandoffVerifier.Reason.INVALID_PROFILE_SET, result.reason());
    }

    @Test
    void validBundleIsAcceptedAndTamperingIsRejected() throws Exception {
        KeyPair keyPair = keyPair();
        ProfileHandoffBundle bundle = signedBundle(10, List.of(randomized("home")), keyPair);
        ProfileHandoffVerifier verifier = verifier(keyPair);

        assertTrue(verifier.verify(bundle, 1_000L).accepted());

        ProfileHandoffBundle tampered = new ProfileHandoffBundle(
                KEY_ID, bundle.generation(), bundle.issuedAtEpochMs(), bundle.expiresAtEpochMs(),
                List.of(randomized("tampered")), bundle.signature());
        ProfileHandoffVerifier.Verification result = verifier.verify(tampered, 1_000L);
        assertFalse(result.accepted());
        assertEquals(ProfileHandoffVerifier.Reason.BAD_SIGNATURE, result.reason());
    }

    @Test
    void wrongKeyAndExpiredBundleAreRejected() throws Exception {
        KeyPair keyPair = keyPair();
        ProfileHandoffBundle bundle = signedBundle(10, List.of(randomized("home")), keyPair);

        ProfileHandoffBundle wrongKeyId = new ProfileHandoffBundle(
                "other-key", bundle.generation(), bundle.issuedAtEpochMs(), bundle.expiresAtEpochMs(),
                bundle.profiles(), bundle.signature());
        assertEquals(ProfileHandoffVerifier.Reason.KEY_ID_MISMATCH,
                verifier(keyPair).verify(wrongKeyId, 1_000L).reason());
        KeyPair rotatedKey = keyPair();
        assertEquals(ProfileHandoffVerifier.Reason.BAD_SIGNATURE,
                new ProfileHandoffVerifier(KEY_ID, rotatedKey.getPublic(), 0,
                        new ProfileSetValidator()).verify(bundle, 1_000L).reason());
        assertEquals(ProfileHandoffVerifier.Reason.EXPIRED,
                verifier(keyPair).verify(bundle, 11_000L).reason());
    }

    @Test
    void atomicStorePreservesOldSnapshotOnRejectAndDisablesToPassThrough() throws Exception {
        KeyPair keyPair = keyPair();
        ProfileHandoffVerifier verifier = verifier(keyPair);
        AtomicProfileStore store = new AtomicProfileStore(verifier);
        ProfileHandoffBundle first = signedBundle(10, List.of(randomized("home")), keyPair);

        AtomicProfileStore.ApplyResult accepted = store.apply(first, 1_000L);
        assertTrue(accepted.accepted());
        assertTrue(store.snapshot().enabled());
        assertEquals(10, store.snapshot().generation());

        ProfileHandoffBundle replay = signedBundle(10, List.of(randomized("office")), keyPair);
        AtomicProfileStore.ApplyResult replayResult = store.apply(replay, 1_000L);
        assertFalse(replayResult.accepted());
        assertEquals(ProfileHandoffVerifier.Reason.REPLAYED_GENERATION, replayResult.reason());
        assertEquals("home", store.snapshot().profiles().get(0).profileId());

        AtomicProfileStore.Snapshot disabled = store.disable();
        assertFalse(disabled.enabled());
        assertTrue(disabled.profiles().isEmpty());
        assertEquals(10, disabled.generation());
    }

    @Test
    void futureIssuedBundleIsRejectedWithinVerifierClockPolicy() throws Exception {
        KeyPair keyPair = keyPair();
        ProfileHandoffBundle bundle = signedBundle(10, List.of(randomized("home")), keyPair);
        ProfileHandoffBundle future = new ProfileHandoffBundle(
                KEY_ID, bundle.generation(), 100_000L, 101_000L, bundle.profiles(), bundle.signature());
        assertEquals(ProfileHandoffVerifier.Reason.NOT_YET_VALID,
                verifier(keyPair).verify(future, 1_000L).reason());
    }

    private static ProfileHandoffVerifier verifier(KeyPair keyPair) {
        return new ProfileHandoffVerifier(KEY_ID, keyPair.getPublic(), 0,
                new ProfileSetValidator());
    }

    private static ProfileHandoffBundle signedBundle(
            long generation, List<NetworkProfile> profiles, KeyPair keyPair) throws Exception {
        ProfileHandoffBundle unsigned = unsignedBundle(generation, profiles);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(ProfileHandoffCanonicalizer.payload(unsigned));
        return new ProfileHandoffBundle(
                unsigned.keyId(), unsigned.generation(), unsigned.issuedAtEpochMs(),
                unsigned.expiresAtEpochMs(), unsigned.profiles(), signer.sign());
    }

    private static ProfileHandoffBundle unsignedBundle(
            long generation, List<NetworkProfile> profiles) {
        return new ProfileHandoffBundle(KEY_ID, generation, 1_000L, 10_000L, profiles,
                new byte[]{0});
    }

    private static KeyPair keyPair() throws Exception {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    private static NetworkProfile randomized(String id) {
        NetworkKey key = id.equals("home") ? HOME : OFFICE;
        return new NetworkProfile(id, key, ProfileMode.RANDOMIZED_CUSTOM, true,
                id.equals("home") ? "02:11:22:33:44:55" : "06:11:22:33:44:55", null);
    }
}
