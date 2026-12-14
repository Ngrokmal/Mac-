package dev.arena.wifinoop.identity;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Strict, bounded parser for the canonical profile handoff payload.
 *
 * <p>This class performs no Android, file, network, hook, or target operation. It only converts
 * bounded bytes into an immutable bundle; {@link ProfileHandoffVerifier} must still verify the
 * returned bundle before it can be considered trusted.</p>
 */
public final class ProfileHandoffPayloadParser {
    public static final int MAX_PAYLOAD_BYTES = 1_048_576;
    public static final int MAX_STRING_BYTES = 2_048;
    public static final int MAX_PROFILES = ProfileSetValidator.MAX_PROFILES;
    private static final byte[] DOMAIN =
            "ARENA-WIFI-PROFILE-HANDOFF-V1".getBytes(StandardCharsets.US_ASCII);

    private ProfileHandoffPayloadParser() {
    }

    public static ParseResult parse(byte[] payload, byte[] signature) {
        if (payload == null) {
            return ParseResult.reject(Reason.NULL_PAYLOAD);
        }
        if (payload.length == 0) {
            return ParseResult.reject(Reason.EMPTY_PAYLOAD);
        }
        if (payload.length > MAX_PAYLOAD_BYTES) {
            return ParseResult.reject(Reason.PAYLOAD_TOO_LARGE);
        }
        if (signature == null || signature.length == 0 || signature.length > 256) {
            return ParseResult.reject(Reason.INVALID_SIGNATURE_LENGTH);
        }

        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(payload));
            int domainLength = input.readInt();
            if (domainLength != DOMAIN.length) {
                return ParseResult.reject(Reason.DOMAIN_MISMATCH);
            }
            byte[] domain = input.readNBytes(domainLength);
            if (domain.length != domainLength || !java.util.Arrays.equals(domain, DOMAIN)) {
                return ParseResult.reject(Reason.DOMAIN_MISMATCH);
            }

            String keyId = readString(input, 64);
            long generation = input.readLong();
            long issuedAt = input.readLong();
            long expiresAt = input.readLong();
            int profileCount = input.readInt();
            if (profileCount < 0 || profileCount > MAX_PROFILES) {
                return ParseResult.reject(Reason.PROFILE_COUNT_OUT_OF_RANGE);
            }

            List<NetworkProfile> profiles = new ArrayList<>(profileCount);
            for (int index = 0; index < profileCount; index++) {
                profiles.add(readProfile(input));
            }
            if (input.available() != 0) {
                return ParseResult.reject(Reason.TRAILING_BYTES);
            }

            return ParseResult.accept(new ProfileHandoffBundle(
                    keyId, generation, issuedAt, expiresAt, profiles, signature));
        } catch (IllegalArgumentException e) {
            return ParseResult.reject(Reason.MALFORMED_PAYLOAD);
        } catch (IOException e) {
            return ParseResult.reject(Reason.MALFORMED_PAYLOAD);
        }
    }

    private static NetworkProfile readProfile(DataInputStream input) throws IOException {
        String profileId = readString(input, 80);
        String ssid = readString(input, 128);
        String securityName = readString(input, 32);
        String fingerprint = readString(input, 128);
        String modeName = readString(input, 32);
        boolean enabled = readBooleanStrict(input);
        String customMac = readString(input, 32);
        boolean hasDevice = readBooleanStrict(input);

        DeviceMetadata device = null;
        if (hasDevice) {
            device = new DeviceMetadata(
                    readString(input, 128),
                    readString(input, 63),
                    readString(input, 128),
                    readString(input, 128),
                    readString(input, 128),
                    readString(input, 2_048));
        }

        SecurityClass securityClass = enumValue(SecurityClass.class, securityName);
        ProfileMode mode = enumValue(ProfileMode.class, modeName);
        return new NetworkProfile(
                profileId,
                new NetworkKey(ssid, securityClass, fingerprint),
                mode,
                enabled,
                customMac,
                device);
    }

    private static boolean readBooleanStrict(DataInputStream input) throws IOException {
        int value = input.readUnsignedByte();
        if (value != 0 && value != 1) {
            throw new IllegalArgumentException("boolean must be 0 or 1");
        }
        return value == 1;
    }

    private static String readString(DataInputStream input, int maxBytes) throws IOException {
        if (maxBytes < 0 || maxBytes > MAX_STRING_BYTES) {
            throw new IllegalArgumentException("invalid string limit");
        }
        int length = input.readInt();
        if (length == -1) {
            return null;
        }
        if (length < 0 || length > maxBytes) {
            throw new IllegalArgumentException("string length out of range");
        }
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length) {
            throw new EOFException("truncated string");
        }
        return decodeUtf8(bytes);
    }

    private static String decodeUtf8(byte[] bytes) throws CharacterCodingException {
        return StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(bytes))
                .toString();
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value) {
        if (value == null) {
            throw new IllegalArgumentException("enum value is null");
        }
        return Enum.valueOf(type, value);
    }

    public enum Reason {
        ACCEPTED,
        NULL_PAYLOAD,
        EMPTY_PAYLOAD,
        PAYLOAD_TOO_LARGE,
        INVALID_SIGNATURE_LENGTH,
        DOMAIN_MISMATCH,
        PROFILE_COUNT_OUT_OF_RANGE,
        TRAILING_BYTES,
        MALFORMED_PAYLOAD
    }

    public record ParseResult(boolean accepted, ProfileHandoffBundle bundle, Reason reason) {
        private static ParseResult accept(ProfileHandoffBundle bundle) {
            return new ParseResult(true, bundle, Reason.ACCEPTED);
        }

        private static ParseResult reject(Reason reason) {
            return new ParseResult(false, null, reason);
        }
    }
}
