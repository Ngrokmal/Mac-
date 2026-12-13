package dev.arena.wifinoop.identity;

import java.util.Collection;
import java.util.List;

/**
 * Pure, fail-closed policy layer. It decides but never hooks, invokes, writes, or performs I/O.
 */
public final class ProfilePolicyEngine {
    private final boolean globallyEnabled;

    public ProfilePolicyEngine(boolean globallyEnabled) {
        this.globallyEnabled = globallyEnabled;
    }

    public PolicyDecision decide(NetworkKey activeNetwork, Collection<NetworkProfile> profiles) {
        if (!globallyEnabled) {
            return PolicyDecision.pass(PolicyDecision.Reason.GLOBAL_KILL_SWITCH_OFF);
        }
        if (activeNetwork == null) {
            return PolicyDecision.pass(PolicyDecision.Reason.NO_ACTIVE_NETWORK);
        }
        if (profiles == null) {
            return PolicyDecision.pass(PolicyDecision.Reason.NO_MATCH);
        }

        List<NetworkProfile> matches = profiles.stream()
                .filter(profile -> profile != null && profile.network().matches(activeNetwork))
                .toList();
        if (matches.isEmpty()) {
            return PolicyDecision.pass(PolicyDecision.Reason.NO_MATCH);
        }
        if (matches.size() != 1) {
            return PolicyDecision.pass(PolicyDecision.Reason.AMBIGUOUS_MATCH);
        }

        NetworkProfile profile = matches.get(0);
        if (!profile.enabled()) {
            return PolicyDecision.pass(PolicyDecision.Reason.PROFILE_DISABLED);
        }
        NetworkProfile.Validation validation = profile.validate();
        if (!validation.valid()) {
            return PolicyDecision.pass(PolicyDecision.Reason.INVALID_PROFILE);
        }
        if (profile.mode() == ProfileMode.ANDROID_DEFAULT) {
            return PolicyDecision.pass(PolicyDecision.Reason.ANDROID_DEFAULT);
        }

        PolicyDecision.DhcpStatus dhcpStatus = profile.mode() == ProfileMode.DEVICE_CUSTOM
                ? PolicyDecision.DhcpStatus.UNVERIFIED_NOT_APPLIED
                : PolicyDecision.DhcpStatus.NOT_APPLICABLE;
        return new PolicyDecision(
                PolicyDecision.Action.OVERRIDE_MAC,
                PolicyDecision.Reason.MATCHED_CUSTOM_PROFILE,
                profile.mode(),
                profile.customMac(),
                dhcpStatus);
    }
}
