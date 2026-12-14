package dev.arena.wifinoop.identity;

import java.util.List;
import java.util.Objects;

/**
 * Fail-closed assessment for the offline Android 14 core model.
 *
 * <p>A ready result means that sanitized capability and signature evidence is consistent. It
 * never authorizes a hook, target invocation, configuration write, or network operation.</p>
 */
public final class Android14CoreGate {
    public static final int REQUIRED_ANDROID_API = 34;
    public static final int REQUIRED_RUNTIME_API = 101;
    public static final String EXPECTED_PROCESS = "system";
    public static final String EXPECTED_APEX_PACKAGE = "com.android.wifi";
    public static final String EXPECTED_SERVICE_JAR_PATH =
            "/apex/com.android.wifi/javalib/service-wifi.jar";
    public static final String EXPECTED_TARGET_CLASS =
            "com.android.server.wifi.WifiConfigManager";
    public static final String EXPECTED_TARGET_METHOD = "getRandomizedMacAndUpdateIfNeeded";
    public static final String EXPECTED_RETURN_TYPE = "android.net.MacAddress";
    public static final List<String> EXPECTED_PARAMETER_TYPES = List.of(
            "android.net.wifi.WifiConfiguration",
            "boolean");

    public Decision assess(Android14CoreObservation observation) {
        if (observation == null) {
            return Decision.fail(Reason.NO_EVIDENCE);
        }
        if (observation.androidApiLevel() != REQUIRED_ANDROID_API) {
            return Decision.fail(Reason.ANDROID_API_MISMATCH);
        }
        if (!observation.systemServer()) {
            return Decision.fail(Reason.NOT_SYSTEM_SERVER);
        }
        if (!EXPECTED_PROCESS.equals(observation.processName())) {
            return Decision.fail(Reason.PROCESS_MISMATCH);
        }
        if (observation.runtimeApi() < REQUIRED_RUNTIME_API) {
            return Decision.fail(Reason.RUNTIME_API_TOO_OLD);
        }
        if (!EXPECTED_APEX_PACKAGE.equals(observation.apexPackage())) {
            return Decision.fail(Reason.WIFI_APEX_MISMATCH);
        }
        if (!EXPECTED_SERVICE_JAR_PATH.equals(observation.serviceJarPath())) {
            return Decision.fail(Reason.SERVICE_JAR_PATH_MISMATCH);
        }
        if (!observation.readOnlyHandoffSurfacesAvailable()) {
            return Decision.fail(Reason.READ_ONLY_HANDOFF_UNAVAILABLE);
        }
        if (!EXPECTED_TARGET_CLASS.equals(observation.targetClass())) {
            return Decision.fail(Reason.TARGET_CLASS_MISMATCH);
        }
        if (!EXPECTED_TARGET_METHOD.equals(observation.targetMethod())) {
            return Decision.fail(Reason.TARGET_METHOD_MISMATCH);
        }
        if (!EXPECTED_RETURN_TYPE.equals(observation.returnType())) {
            return Decision.fail(Reason.RETURN_TYPE_MISMATCH);
        }
        if (!EXPECTED_PARAMETER_TYPES.equals(observation.parameterTypes())) {
            return Decision.fail(Reason.PARAMETER_TYPES_MISMATCH);
        }
        if (!observation.exactSignature()) {
            return Decision.fail(Reason.SIGNATURE_NOT_EXACT);
        }
        return Decision.ready(Reason.READ_ONLY_CORE_EVIDENCE_CONSISTENT);
    }

    public enum Status {
        FAIL_CLOSED,
        READY_FOR_READ_ONLY_REVIEW
    }

    public enum Reason {
        NO_EVIDENCE,
        ANDROID_API_MISMATCH,
        NOT_SYSTEM_SERVER,
        PROCESS_MISMATCH,
        RUNTIME_API_TOO_OLD,
        WIFI_APEX_MISMATCH,
        SERVICE_JAR_PATH_MISMATCH,
        READ_ONLY_HANDOFF_UNAVAILABLE,
        TARGET_CLASS_MISMATCH,
        TARGET_METHOD_MISMATCH,
        RETURN_TYPE_MISMATCH,
        PARAMETER_TYPES_MISMATCH,
        SIGNATURE_NOT_EXACT,
        READ_ONLY_CORE_EVIDENCE_CONSISTENT
    }

    public record Decision(Status status, Reason reason) {
        public Decision {
            Objects.requireNonNull(status, "status");
            Objects.requireNonNull(reason, "reason");
        }

        public boolean failedClosed() {
            return status == Status.FAIL_CLOSED;
        }

        private static Decision fail(Reason reason) {
            return new Decision(Status.FAIL_CLOSED, reason);
        }

        private static Decision ready(Reason reason) {
            return new Decision(Status.READY_FOR_READ_ONLY_REVIEW, reason);
        }
    }
}
