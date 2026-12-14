package dev.arena.wifinoop.identity;

import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Pure, side-effect-free encoder for DHCPv4 option 12 (Host Name).
 *
 * <p>This class only validates and encodes a bounded value. It does not send a packet, call
 * NetworkStack, write a Wi-Fi profile, or change a device setting.</p>
 */
public final class DhcpHostnameOption12Codec {
    public static final int OPTION_CODE = 12;
    public static final int MAX_HOSTNAME_LENGTH = 63;

    private static final Pattern HOSTNAME = Pattern.compile(
            "[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?"
                    + "(?:\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*");

    private DhcpHostnameOption12Codec() {
    }

    /**
     * Validates and encodes a hostname as a bounded DHCP option-12 value.
     *
     * @throws IllegalArgumentException when the hostname is empty, non-ASCII, malformed, or too
     *     long
     */
    public static Option encode(String hostname) {
        Objects.requireNonNull(hostname, "hostname");
        if (hostname.isEmpty()) {
            throw new IllegalArgumentException("hostname must not be empty");
        }
        if (hostname.length() > MAX_HOSTNAME_LENGTH) {
            throw new IllegalArgumentException("hostname is too long");
        }
        if (!HOSTNAME.matcher(hostname).matches()) {
            throw new IllegalArgumentException("hostname format is not allowed");
        }

        byte[] value = hostname.getBytes(StandardCharsets.US_ASCII);
        if (!hostname.equals(new String(value, StandardCharsets.US_ASCII))) {
            throw new IllegalArgumentException("hostname must be ASCII");
        }
        return new Option(OPTION_CODE, value);
    }

    /** Immutable option value with defensive byte-array copies. */
    public record Option(int code, byte[] value) {
        public Option {
            if (code != OPTION_CODE) {
                throw new IllegalArgumentException("unexpected DHCP option code");
            }
            Objects.requireNonNull(value, "value");
            if (value.length == 0 || value.length > MAX_HOSTNAME_LENGTH) {
                throw new IllegalArgumentException("invalid option-12 value length");
            }
            value = value.clone();
        }

        @Override
        public byte[] value() {
            return value.clone();
        }
    }
}
