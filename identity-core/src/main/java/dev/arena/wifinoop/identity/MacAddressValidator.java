package dev.arena.wifinoop.identity;

import java.util.Locale;
import java.util.regex.Pattern;

/** Validates locally administered unicast MAC values without touching a device interface. */
public final class MacAddressValidator {
    private static final Pattern COMPACT = Pattern.compile("[0-9A-Fa-f]{12}");
    private static final Pattern COLON = Pattern.compile("[0-9A-Fa-f]{2}(:[0-9A-Fa-f]{2}){5}");
    private static final Pattern HYPHEN = Pattern.compile("[0-9A-Fa-f]{2}(-[0-9A-Fa-f]{2}){5}");

    private MacAddressValidator() {
    }

    public static Validation validate(String input) {
        if (input == null || input.isEmpty()) {
            return Validation.invalid("empty");
        }
        if (!COMPACT.matcher(input).matches()
                && !COLON.matcher(input).matches()
                && !HYPHEN.matcher(input).matches()) {
            return Validation.invalid("format");
        }

        String compact = input.replace(":", "").replace("-", "").toUpperCase(Locale.ROOT);
        int firstOctet = Integer.parseInt(compact.substring(0, 2), 16);
        if ((firstOctet & 0x01) != 0) {
            return Validation.invalid("multicast");
        }
        if ((firstOctet & 0x02) == 0) {
            return Validation.invalid("not_locally_administered");
        }
        if (compact.equals("000000000000")) {
            return Validation.invalid("all_zero");
        }
        if (compact.equals("FFFFFFFFFFFF")) {
            return Validation.invalid("broadcast");
        }

        String canonical = compact.replaceAll("(..)(?=.)", "$1:");
        return Validation.valid(canonical);
    }

    public record Validation(boolean valid, String canonical, String reason) {
        private static Validation valid(String canonical) {
            return new Validation(true, canonical, "ok");
        }

        private static Validation invalid(String reason) {
            return new Validation(false, null, reason);
        }
    }
}
