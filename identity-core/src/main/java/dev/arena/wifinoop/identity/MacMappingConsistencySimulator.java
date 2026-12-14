package dev.arena.wifinoop.identity;

import java.util.Objects;

/**
 * Compares an observed framework mapping/interface transition without applying any transition.
 * This is a pure safety simulation for the future live adapter.
 */
public final class MacMappingConsistencySimulator {
    public Assessment assess(ProfileMode mode, String desiredMac, Observation observation) {
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(observation, "observation");

        if (mode == ProfileMode.ANDROID_DEFAULT) {
            return Assessment.pass(Reason.ANDROID_DEFAULT_PASS_THROUGH);
        }
        MacAddressValidator.Validation desired = MacAddressValidator.validate(desiredMac);
        if (!desired.valid()) {
            return Assessment.reject(Reason.INVALID_DESIRED_MAC);
        }
        String canonical = desired.canonical();

        if (mode == ProfileMode.RANDOMIZED_CUSTOM) {
            if (observation.factoryPathUsed()) {
                return Assessment.reject(Reason.RANDOMIZED_MODE_USED_FACTORY_PATH);
            }
            if (!canonical.equals(observation.returnedMac())) {
                return Assessment.reject(Reason.RETURN_VALUE_DIVERGED);
            }
            if (!canonical.equals(observation.randomizedMappingAfter())) {
                return Assessment.reject(Reason.RANDOMIZED_MAPPING_DIVERGED);
            }
            if (!canonical.equals(observation.interfaceMacAfter())) {
                return Assessment.reject(Reason.INTERFACE_MAC_DIVERGED);
            }
            return Assessment.pass(Reason.RANDOMIZED_MAPPING_AND_INTERFACE_MATCH);
        }

        if (!observation.factoryPathUsed()) {
            return Assessment.reject(Reason.DEVICE_MODE_MISSING_FACTORY_PATH);
        }
        if (observation.returnedMac() != null) {
            return Assessment.reject(Reason.DEVICE_MODE_USED_RANDOMIZED_RETURN);
        }
        if (!Objects.equals(observation.randomizedMappingBefore(), observation.randomizedMappingAfter())) {
            return Assessment.reject(Reason.DEVICE_MODE_CHANGED_RANDOMIZED_MAPPING);
        }
        if (!canonical.equals(observation.interfaceMacAfter())) {
            return Assessment.reject(Reason.INTERFACE_MAC_DIVERGED);
        }
        return Assessment.pass(Reason.DEVICE_PATH_SEPARATE_AND_INTERFACE_MATCH);
    }

    public enum Status {
        CONSISTENT,
        REJECTED
    }

    public enum Reason {
        ANDROID_DEFAULT_PASS_THROUGH,
        INVALID_DESIRED_MAC,
        RETURN_VALUE_DIVERGED,
        RANDOMIZED_MAPPING_DIVERGED,
        INTERFACE_MAC_DIVERGED,
        RANDOMIZED_MODE_USED_FACTORY_PATH,
        DEVICE_MODE_MISSING_FACTORY_PATH,
        DEVICE_MODE_USED_RANDOMIZED_RETURN,
        DEVICE_MODE_CHANGED_RANDOMIZED_MAPPING,
        RANDOMIZED_MAPPING_AND_INTERFACE_MATCH,
        DEVICE_PATH_SEPARATE_AND_INTERFACE_MATCH
    }

    public record Assessment(Status status, Reason reason) {
        public Assessment {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
        }

        public boolean consistent() {
            return status == Status.CONSISTENT;
        }

        private static Assessment pass(Reason reason) {
            return new Assessment(Status.CONSISTENT, reason);
        }

        private static Assessment reject(Reason reason) {
            return new Assessment(Status.REJECTED, reason);
        }
    }

    /** Read-only observation supplied by an offline test or future diagnostic adapter. */
    public record Observation(
            String randomizedMappingBefore,
            String randomizedMappingAfter,
            String returnedMac,
            String interfaceMacAfter,
            boolean factoryPathUsed) {
    }
}
