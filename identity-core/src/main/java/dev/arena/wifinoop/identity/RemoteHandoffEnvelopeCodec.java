package dev.arena.wifinoop.identity;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** Strict bounded envelope for one remote-file slot containing payload bytes and a signature. */
public final class RemoteHandoffEnvelopeCodec {
    public static final int MAX_ENVELOPE_BYTES =
            ProfileHandoffPayloadParser.MAX_PAYLOAD_BYTES + 4_096;
    private static final byte[] MAGIC =
            "ARENA-WIFI-HANDOFF-ENVELOPE-V1".getBytes(StandardCharsets.US_ASCII);

    private RemoteHandoffEnvelopeCodec() {
    }

    public static byte[] encode(byte[] payload, byte[] signature) {
        if (payload == null || payload.length == 0
                || payload.length > ProfileHandoffPayloadParser.MAX_PAYLOAD_BYTES) {
            throw new IllegalArgumentException("invalid payload");
        }
        if (signature == null || signature.length == 0 || signature.length > 256) {
            throw new IllegalArgumentException("invalid signature");
        }
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream output = new DataOutputStream(bytes);
            output.writeInt(MAGIC.length);
            output.write(MAGIC);
            output.writeInt(payload.length);
            output.write(payload);
            output.writeInt(signature.length);
            output.write(signature);
            output.flush();
            byte[] result = bytes.toByteArray();
            if (result.length > MAX_ENVELOPE_BYTES) {
                throw new IllegalArgumentException("envelope too large");
            }
            return result;
        } catch (IOException impossible) {
            throw new IllegalStateException("in-memory envelope encoding failed", impossible);
        }
    }

    public static DecodeResult decode(byte[] envelope) {
        if (envelope == null) {
            return DecodeResult.reject(Reason.NULL_ENVELOPE);
        }
        if (envelope.length == 0) {
            return DecodeResult.reject(Reason.EMPTY_ENVELOPE);
        }
        if (envelope.length > MAX_ENVELOPE_BYTES) {
            return DecodeResult.reject(Reason.ENVELOPE_TOO_LARGE);
        }
        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(envelope));
            int magicLength = input.readInt();
            if (magicLength != MAGIC.length) {
                return DecodeResult.reject(Reason.MAGIC_MISMATCH);
            }
            byte[] magic = input.readNBytes(magicLength);
            if (magic.length != magicLength || !java.util.Arrays.equals(magic, MAGIC)) {
                return DecodeResult.reject(Reason.MAGIC_MISMATCH);
            }
            byte[] payload = readBytes(input, ProfileHandoffPayloadParser.MAX_PAYLOAD_BYTES);
            byte[] signature = readBytes(input, 256);
            if (input.available() != 0) {
                return DecodeResult.reject(Reason.TRAILING_BYTES);
            }
            return DecodeResult.accept(new Envelope(payload, signature));
        } catch (IllegalArgumentException e) {
            return DecodeResult.reject(Reason.MALFORMED_ENVELOPE);
        } catch (IOException e) {
            return DecodeResult.reject(Reason.MALFORMED_ENVELOPE);
        }
    }

    private static byte[] readBytes(DataInputStream input, int maxBytes) throws IOException {
        int length = input.readInt();
        if (length <= 0 || length > maxBytes) {
            throw new IllegalArgumentException("invalid byte field length");
        }
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length) {
            throw new EOFException("truncated byte field");
        }
        return bytes;
    }

    public record Envelope(byte[] payload, byte[] signature) {
        public Envelope {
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

    public enum Reason {
        ACCEPTED,
        NULL_ENVELOPE,
        EMPTY_ENVELOPE,
        ENVELOPE_TOO_LARGE,
        MAGIC_MISMATCH,
        TRAILING_BYTES,
        MALFORMED_ENVELOPE
    }

    public record DecodeResult(boolean accepted, Envelope envelope, Reason reason) {
        private static DecodeResult accept(Envelope envelope) {
            return new DecodeResult(true, envelope, Reason.ACCEPTED);
        }

        private static DecodeResult reject(Reason reason) {
            return new DecodeResult(false, null, reason);
        }
    }
}
