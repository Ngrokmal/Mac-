package dev.arena.wifinoop.identity;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Validates a complete profile set before it can cross a configuration boundary. */
public final class ProfileSetValidator {
    public static final int MAX_PROFILES = 256;

    public Validation validate(Collection<NetworkProfile> profiles) {
        if (profiles == null) {
            return Validation.invalid("profiles_null");
        }
        if (profiles.size() > MAX_PROFILES) {
            return Validation.invalid("too_many_profiles");
        }

        Map<String, String> profileIds = new HashMap<>();
        Map<String, String> activeMacs = new HashMap<>();
        List<String> errors = new ArrayList<>();
        for (NetworkProfile profile : profiles) {
            if (profile == null) {
                errors.add("null_profile");
                continue;
            }
            if (profileIds.put(profile.profileId(), profile.profileId()) != null) {
                errors.add("duplicate_profile_id:" + profile.profileId());
            }
            NetworkProfile.Validation validation = profile.validate();
            if (!validation.valid()) {
                errors.add("invalid_profile:" + profile.profileId() + ":" + validation.reason());
                continue;
            }
            if (profile.enabled() && profile.mode() != ProfileMode.ANDROID_DEFAULT) {
                String mac = Objects.requireNonNull(profile.customMac(), "customMac");
                String previous = activeMacs.put(mac, profile.profileId());
                if (previous != null) {
                    errors.add("duplicate_active_custom_mac:" + mac);
                }
            }
        }
        if (!errors.isEmpty()) {
            return new Validation(false, errors.get(0), List.copyOf(errors));
        }
        return Validation.ok();
    }

    public record Validation(boolean valid, String reason, List<String> details) {
        public Validation {
            details = List.copyOf(Objects.requireNonNull(details, "details"));
        }

        private static Validation ok() {
            return new Validation(true, "ok", List.of());
        }

        private static Validation invalid(String reason) {
            return new Validation(false, reason, List.of(reason));
        }
    }
}
