package dev.arena.wifinoop.identity;

import java.util.Collection;
import java.util.List;

/**
 * Fail-closed, side-effect-free selector for target-specific identity mappings.
 *
 * <p>The mapper deliberately produces no mapping while disconnected, while the profile is
 * disabled, when a profile is ambiguous, when a BSSID-qualified profile does not match, or when
 * required runtime capability is unknown.</p>
 */
public final class TargetIdentityMapper {
    public MappingDecision map(
            ConnectionIdentityContext context,
            Collection<TargetProfileBinding> profiles,
            RuntimeCapability capability) {
        if (context == null
                || context.phase() == ConnectionIdentityContext.ConnectionPhase.DISCONNECTED) {
            return MappingDecision.pass(MappingDecision.Reason.NO_ACTIVE_CONNECTION);
        }
        if (profiles == null || profiles.isEmpty()) {
            return MappingDecision.pass(MappingDecision.Reason.NO_MATCH);
        }
        if (capability == null
                || !capability.macWriterVerified()
                || !capability.dhcpHostnamePathVerified()) {
            return MappingDecision.pass(MappingDecision.Reason.CAPABILITY_UNKNOWN_FAIL_CLOSED);
        }

        List<TargetProfileBinding> matches = profiles.stream()
                .filter(binding -> binding != null && binding.profile().enabled())
                .filter(binding -> binding.profile().network().matches(context.network()))
                .filter(binding -> binding.matchesBssid(context.bssid()))
                .toList();
        if (matches.isEmpty()) {
            return MappingDecision.pass(MappingDecision.Reason.NO_MATCH);
        }
        if (matches.size() != 1) {
            return MappingDecision.pass(MappingDecision.Reason.AMBIGUOUS_MATCH);
        }

        NetworkProfile profile = matches.get(0).profile();
        NetworkProfile.Validation validation = profile.validate();
        if (!validation.valid() || profile.customMac() == null) {
            return MappingDecision.pass(MappingDecision.Reason.INVALID_PROFILE);
        }
        String hostname = profile.mode() == ProfileMode.DEVICE_CUSTOM && profile.device() != null
                ? profile.device().dhcpHostname()
                : null;
        return MappingDecision.apply(new TargetIdentityMapping(
                context.generation(),
                context.network(),
                context.bssid(),
                profile.customMac(),
                hostname));
    }

    public record RuntimeCapability(boolean macWriterVerified, boolean dhcpHostnamePathVerified) {
    }

    public record MappingDecision(Action action, Reason reason, TargetIdentityMapping mapping) {
        private static MappingDecision apply(TargetIdentityMapping mapping) {
            return new MappingDecision(Action.APPLY_TARGET_MAPPING, Reason.SINGLE_TARGET_MATCH, mapping);
        }

        private static MappingDecision pass(Reason reason) {
            return new MappingDecision(Action.PASS_THROUGH, reason, null);
        }

        public enum Action {
            APPLY_TARGET_MAPPING,
            PASS_THROUGH
        }

        public enum Reason {
            SINGLE_TARGET_MATCH,
            NO_ACTIVE_CONNECTION,
            NO_MATCH,
            AMBIGUOUS_MATCH,
            INVALID_PROFILE,
            CAPABILITY_UNKNOWN_FAIL_CLOSED
        }
    }
}
