package dev.arena.wifinoop.identity;

/** Pure decision output; it does not apply a MAC or call Android/Wi-Fi APIs. */
public record PolicyDecision(
        Action action,
        Reason reason,
        ProfileMode mode,
        String canonicalMac,
        DhcpStatus dhcpStatus) {
    public enum Action {
        PASS_THROUGH,
        OVERRIDE_MAC
    }

    public enum Reason {
        GLOBAL_KILL_SWITCH_OFF,
        NO_ACTIVE_NETWORK,
        NO_MATCH,
        AMBIGUOUS_MATCH,
        PROFILE_DISABLED,
        INVALID_PROFILE,
        ANDROID_DEFAULT,
        MATCHED_CUSTOM_PROFILE
    }

    public enum DhcpStatus {
        NOT_APPLICABLE,
        UNVERIFIED_NOT_APPLIED
    }

    public static PolicyDecision pass(Reason reason) {
        return new PolicyDecision(Action.PASS_THROUGH, reason, ProfileMode.ANDROID_DEFAULT, null,
                DhcpStatus.NOT_APPLICABLE);
    }
}
