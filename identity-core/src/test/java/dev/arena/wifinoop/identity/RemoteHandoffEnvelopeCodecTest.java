package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;

import org.junit.jupiter.api.Test;

class RemoteHandoffEnvelopeCodecTest {
    @Test
    void payloadAndSignatureRoundTrip() {
        byte[] payload = new byte[]{1, 2, 3, 4};
        byte[] signature = new byte[64];
        byte[] encoded = RemoteHandoffEnvelopeCodec.encode(payload, signature);

        RemoteHandoffEnvelopeCodec.DecodeResult result =
                RemoteHandoffEnvelopeCodec.decode(encoded);

        assertTrue(result.accepted());
        assertArrayEquals(payload, result.envelope().payload());
        assertArrayEquals(signature, result.envelope().signature());
    }

    @Test
    void trailingBytesAreRejected() {
        byte[] encoded = RemoteHandoffEnvelopeCodec.encode(new byte[]{1}, new byte[]{2});
        byte[] trailing = Arrays.copyOf(encoded, encoded.length + 1);

        RemoteHandoffEnvelopeCodec.DecodeResult result =
                RemoteHandoffEnvelopeCodec.decode(trailing);

        assertFalse(result.accepted());
        assertEquals(RemoteHandoffEnvelopeCodec.Reason.TRAILING_BYTES, result.reason());
    }

    @Test
    void invalidInputsFailClosed() {
        assertEquals(RemoteHandoffEnvelopeCodec.Reason.NULL_ENVELOPE,
                RemoteHandoffEnvelopeCodec.decode(null).reason());
        assertEquals(RemoteHandoffEnvelopeCodec.Reason.EMPTY_ENVELOPE,
                RemoteHandoffEnvelopeCodec.decode(new byte[0]).reason());
        assertEquals(RemoteHandoffEnvelopeCodec.Reason.MAGIC_MISMATCH,
                RemoteHandoffEnvelopeCodec.decode(new byte[]{0, 0, 0, 1, 0}).reason());
    }
}
