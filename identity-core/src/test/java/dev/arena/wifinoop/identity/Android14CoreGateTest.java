package dev.arena.wifinoop.identity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import org.junit.jupiter.api.Test;

class Android14CoreGateTest {
    private final Android14CoreGate gate = new Android14CoreGate();

    @Test
    void latestRuntimeObservationIsReadyOnlyForReadOnlyReview() {
        Android14CoreGate.Decision decision = gate.assess(observation(
                34,
                true,
                "available",
                "available",
                true));

        assertEquals(Android14CoreGate.Status.READY_FOR_READ_ONLY_REVIEW, decision.status());
        assertEquals(Android14CoreGate.Reason.READ_ONLY_CORE_EVIDENCE_CONSISTENT,
                decision.reason());
    }

    @Test
    void zeroFilesAndZeroPreferenceKeysStillProveCapabilityOnly() {
        Android14CoreObservation evidence = observation(34, true, "available", "available", true);

        assertTrue(evidence.readOnlyHandoffSurfacesAvailable());
        assertEquals(0, evidence.remoteFileCount());
        assertEquals(0, evidence.preferenceKeyCount());
    }

    @Test
    void missingReadOnlySurfaceFailsClosed() {
        Android14CoreGate.Decision decision = gate.assess(observation(
                34,
                true,
                "available",
                "unsupported",
                true));

        assertTrue(decision.failedClosed());
        assertEquals(Android14CoreGate.Reason.READ_ONLY_HANDOFF_UNAVAILABLE,
                decision.reason());
    }

    @Test
    void nonAndroid14EvidenceFailsClosed() {
        Android14CoreGate.Decision decision = gate.assess(observation(
                33,
                true,
                "available",
                "available",
                true));

        assertTrue(decision.failedClosed());
        assertEquals(Android14CoreGate.Reason.ANDROID_API_MISMATCH, decision.reason());
    }

    @Test
    void wrongApexPathOrSignatureFailsClosed() {
        Android14CoreObservation wrongPath = new Android14CoreObservation(
                34, 101, true, "system", "LSPosed", "2.0.1", "com.android.wifi",
                "/system/framework/service-wifi.jar", "available", 0, "available", 
                Android14CoreObservation.EXPECTED_HANDOFF_GROUP, 0,
                Android14CoreGate.EXPECTED_TARGET_CLASS, Android14CoreGate.EXPECTED_TARGET_METHOD,
                Android14CoreGate.EXPECTED_RETURN_TYPE,
                Android14CoreGate.EXPECTED_PARAMETER_TYPES, true);
        assertEquals(Android14CoreGate.Reason.SERVICE_JAR_PATH_MISMATCH,
                gate.assess(wrongPath).reason());

        assertEquals(Android14CoreGate.Reason.SIGNATURE_NOT_EXACT,
                gate.assess(observation(34, true, "available", "available", false)).reason());
    }

    private static Android14CoreObservation observation(
            int androidApi,
            boolean systemServer,
            String filesStatus,
            String preferencesStatus,
            boolean exactSignature) {
        return new Android14CoreObservation(
                androidApi,
                101,
                systemServer,
                "system",
                "LSPosed",
                "2.0.1",
                "com.android.wifi",
                Android14CoreGate.EXPECTED_SERVICE_JAR_PATH,
                filesStatus,
                0,
                preferencesStatus,
                Android14CoreObservation.EXPECTED_HANDOFF_GROUP,
                0,
                Android14CoreGate.EXPECTED_TARGET_CLASS,
                Android14CoreGate.EXPECTED_TARGET_METHOD,
                Android14CoreGate.EXPECTED_RETURN_TYPE,
                List.of("android.net.wifi.WifiConfiguration", "boolean"),
                exactSignature);
    }
}
