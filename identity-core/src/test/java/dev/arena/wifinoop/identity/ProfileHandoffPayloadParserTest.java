package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

class ProfileHandoffPayloadParserTest {
    private static final String KEY_ID = "control-key-1";
    private static final NetworkKey HOME = new NetworkKey(
            "SyntheticHome", SecurityClass.WPA2_PSK, "0123456789abcdef");

    @Test
    void canonicalPayloadRoundTripsThroughStrictParserAndVerifier() throws Exception {
        KeyPair keyPair = KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
        ProfileHandoffBundle unsigned = bundle(new byte[]{0});
        byte[] payload = ProfileHandoffCanonicalizer.payload(unsigned);
        Signature signer = Signature.getInstance("Ed25519");
        signer.initSign(keyPair.getPrivate());
        signer.update(payload);
        byte[] signature = signer.sign();

        ProfileHandoffPayloadParser.ParseResult parsed =
                ProfileHandoffPayloadParser.parse(payload, signature);

        assertTrue(parsed.accepted());
        assertEquals("home", parsed.bundle().profiles().get(0).profileId());
        assertTrue(new ProfileHandoffVerifier(KEY_ID, keyPair.getPublic(), 0,
                new ProfileSetValidator()).verify(parsed.bundle(), 1_000L).accepted());
    }

    @Test
    void trailingBytesAreRejected() {
        byte[] payload = ProfileHandoffCanonicalizer.payload(bundle(new byte[]{0}));
        byte[] withTrailing = Arrays.copyOf(payload, payload.length + 1);
        withTrailing[withTrailing.length - 1] = 7;

        ProfileHandoffPayloadParser.ParseResult result =
                ProfileHandoffPayloadParser.parse(withTrailing, new byte[]{1});

        assertFalse(result.accepted());
        assertEquals(ProfileHandoffPayloadParser.Reason.TRAILING_BYTES, result.reason());
    }

    @Test
    void wrongDomainAndInvalidSignatureLengthFailClosed() {
        byte[] payload = ProfileHandoffCanonicalizer.payload(bundle(new byte[]{0}));
        byte[] wrongDomain = payload.clone();
        wrongDomain[4] = (byte) 'X';

        ProfileHandoffPayloadParser.ParseResult domainResult =
                ProfileHandoffPayloadParser.parse(wrongDomain, new byte[]{1});
        ProfileHandoffPayloadParser.ParseResult signatureResult =
                ProfileHandoffPayloadParser.parse(payload, new byte[0]);

        assertEquals(ProfileHandoffPayloadParser.Reason.DOMAIN_MISMATCH, domainResult.reason());
        assertEquals(ProfileHandoffPayloadParser.Reason.INVALID_SIGNATURE_LENGTH,
                signatureResult.reason());
    }

    @Test
    void nullAndOversizedPayloadsFailClosed() {
        assertEquals(ProfileHandoffPayloadParser.Reason.NULL_PAYLOAD,
                ProfileHandoffPayloadParser.parse(null, new byte[]{1}).reason());
        assertEquals(ProfileHandoffPayloadParser.Reason.PAYLOAD_TOO_LARGE,
                ProfileHandoffPayloadParser.parse(
                        new byte[ProfileHandoffPayloadParser.MAX_PAYLOAD_BYTES + 1],
                        new byte[]{1}).reason());
    }

    private static ProfileHandoffBundle bundle(byte[] signature) {
        NetworkProfile profile = new NetworkProfile(
                "home",
                HOME,
                ProfileMode.DEVICE_CUSTOM,
                true,
                "02:11:22:33:44:55",
                new DeviceMetadata("synthetic-device", "synthetic-host", "Example", "Model", "Phone", null));
        return new ProfileHandoffBundle(KEY_ID, 1, 1_000L, 10_000L,
                List.of(profile), signature);
    }
}
