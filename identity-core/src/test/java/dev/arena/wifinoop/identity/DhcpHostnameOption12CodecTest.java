package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class DhcpHostnameOption12CodecTest {
    @Test
    void encodesOption12AsAsciiWithTheCorrectCode() {
        DhcpHostnameOption12Codec.Option option = DhcpHostnameOption12Codec.encode("target-device-1");

        assertEquals(12, option.code());
        assertArrayEquals(
                "target-device-1".getBytes(StandardCharsets.US_ASCII), option.value());
    }

    @Test
    void acceptsAValidDottedHostname() {
        assertEquals(12, DhcpHostnameOption12Codec.encode("lab-device.example").code());
    }

    @Test
    void rejectsEmptyNullAndMalformedValues() {
        assertThrows(NullPointerException.class, () -> DhcpHostnameOption12Codec.encode(null));
        assertThrows(IllegalArgumentException.class, () -> DhcpHostnameOption12Codec.encode(""));
        assertThrows(IllegalArgumentException.class, () -> DhcpHostnameOption12Codec.encode("-device"));
        assertThrows(IllegalArgumentException.class, () -> DhcpHostnameOption12Codec.encode("device-"));
        assertThrows(IllegalArgumentException.class, () -> DhcpHostnameOption12Codec.encode("device_name"));
        assertThrows(IllegalArgumentException.class, () -> DhcpHostnameOption12Codec.encode("dévïce"));
    }

    @Test
    void rejectsValuesLongerThanTheDhcpHostnameBound() {
        String tooLong = "a".repeat(64);

        assertThrows(IllegalArgumentException.class, () -> DhcpHostnameOption12Codec.encode(tooLong));
    }

    @Test
    void returnsDefensiveCopies() {
        DhcpHostnameOption12Codec.Option option = DhcpHostnameOption12Codec.encode("device");
        byte[] first = option.value();
        first[0] = 'X';

        assertArrayEquals("device".getBytes(StandardCharsets.US_ASCII), option.value());
    }
}
