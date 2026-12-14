package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class MacMappingConsistencySimulatorTest {
    private final MacMappingConsistencySimulator simulator = new MacMappingConsistencySimulator();

    @Test
    void randomizedCustomRequiresMappingReturnAndInterfaceToMatch() {
        MacMappingConsistencySimulator.Assessment result = simulator.assess(
                ProfileMode.RANDOMIZED_CUSTOM,
                "02-11-22-33-44-55",
                new MacMappingConsistencySimulator.Observation(
                        "06:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        false));

        assertTrue(result.consistent());
        assertEquals(MacMappingConsistencySimulator.Reason.RANDOMIZED_MAPPING_AND_INTERFACE_MATCH,
                result.reason());
    }

    @Test
    void randomizedMappingDivergenceIsRejected() {
        MacMappingConsistencySimulator.Assessment result = simulator.assess(
                ProfileMode.RANDOMIZED_CUSTOM,
                "02:11:22:33:44:55",
                new MacMappingConsistencySimulator.Observation(
                        "06:11:22:33:44:55",
                        "06:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        false));

        assertEquals(MacMappingConsistencySimulator.Status.REJECTED, result.status());
        assertEquals(MacMappingConsistencySimulator.Reason.RANDOMIZED_MAPPING_DIVERGED,
                result.reason());
    }

    @Test
    void deviceCustomUsesSeparateFactoryPathAndLeavesRandomizedMappingUntouched() {
        MacMappingConsistencySimulator.Assessment result = simulator.assess(
                ProfileMode.DEVICE_CUSTOM,
                "06:11:22:33:44:55",
                new MacMappingConsistencySimulator.Observation(
                        "02:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        null,
                        "06:11:22:33:44:55",
                        true));

        assertTrue(result.consistent());
        assertEquals(MacMappingConsistencySimulator.Reason.DEVICE_PATH_SEPARATE_AND_INTERFACE_MATCH,
                result.reason());
    }

    @Test
    void deviceCustomCannotUseRandomizedReturnOrChangeRandomizedMapping() {
        MacMappingConsistencySimulator.Assessment returnedResult = simulator.assess(
                ProfileMode.DEVICE_CUSTOM,
                "06:11:22:33:44:55",
                new MacMappingConsistencySimulator.Observation(
                        "02:11:22:33:44:55",
                        "02:11:22:33:44:55",
                        "06:11:22:33:44:55",
                        "06:11:22:33:44:55",
                        true));
        assertEquals(MacMappingConsistencySimulator.Reason.DEVICE_MODE_USED_RANDOMIZED_RETURN,
                returnedResult.reason());

        MacMappingConsistencySimulator.Assessment mappingResult = simulator.assess(
                ProfileMode.DEVICE_CUSTOM,
                "06:11:22:33:44:55",
                new MacMappingConsistencySimulator.Observation(
                        "02:11:22:33:44:55",
                        "06:11:22:33:44:55",
                        null,
                        "06:11:22:33:44:55",
                        true));
        assertEquals(MacMappingConsistencySimulator.Reason.DEVICE_MODE_CHANGED_RANDOMIZED_MAPPING,
                mappingResult.reason());
    }

    @Test
    void defaultModeIsPassThroughWithoutAnObservationRequirement() {
        MacMappingConsistencySimulator.Assessment result = simulator.assess(
                ProfileMode.ANDROID_DEFAULT,
                null,
                new MacMappingConsistencySimulator.Observation(null, null, null, null, false));

        assertTrue(result.consistent());
        assertEquals(MacMappingConsistencySimulator.Reason.ANDROID_DEFAULT_PASS_THROUGH,
                result.reason());
    }

    @Test
    void invalidDesiredMacIsRejected() {
        MacMappingConsistencySimulator.Assessment result = simulator.assess(
                ProfileMode.RANDOMIZED_CUSTOM,
                "00:11:22:33:44:55",
                new MacMappingConsistencySimulator.Observation(
                        null, null, null, null, false));

        assertEquals(MacMappingConsistencySimulator.Reason.INVALID_DESIRED_MAC, result.reason());
    }
}
