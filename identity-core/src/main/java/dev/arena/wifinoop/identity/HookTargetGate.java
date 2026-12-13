package dev.arena.wifinoop.identity;

import java.util.List;
import java.util.Objects;

/**
 * Fail-closed gate for a future hook review. A positive result means only that the exact target
 * was resolved and is ready for a separate explicit review; it never means that a hook is allowed.
 */
public final class HookTargetGate {
    public static final int REQUIRED_RUNTIME_API = 101;
    public static final String EXPECTED_LOADER_PATH =
            "/apex/com.android.wifi/javalib/service-wifi.jar";
    public static final String EXPECTED_TARGET_CLASS =
            "com.android.server.wifi.WifiConfigManager";
    public static final String EXPECTED_TARGET_METHOD = "getRandomizedMacAndUpdateIfNeeded";
    public static final String EXPECTED_RETURN_TYPE = "android.net.MacAddress";
    public static final List<String> EXPECTED_PARAMETER_TYPES = List.of(
            "android.net.wifi.WifiConfiguration",
            "boolean");

    public Decision assess(HookTargetEvidence evidence) {
        if (evidence == null) {
            return Decision.fail(Reason.NO_EVIDENCE);
        }
        if (!evidence.systemServer()) {
            return Decision.fail(Reason.NOT_SYSTEM_SERVER);
        }
        if (evidence.runtimeApi() < REQUIRED_RUNTIME_API) {
            return Decision.fail(Reason.RUNTIME_API_TOO_OLD);
        }
        if (!EXPECTED_LOADER_PATH.equals(evidence.loaderPath())) {
            return Decision.fail(Reason.LOADER_PATH_MISMATCH);
        }
        if (!EXPECTED_TARGET_CLASS.equals(evidence.targetClass())) {
            return Decision.fail(Reason.TARGET_CLASS_MISMATCH);
        }
        if (!EXPECTED_TARGET_METHOD.equals(evidence.targetMethod())) {
            return Decision.fail(Reason.TARGET_METHOD_MISMATCH);
        }
        if (!EXPECTED_RETURN_TYPE.equals(evidence.returnType())) {
            return Decision.fail(Reason.RETURN_TYPE_MISMATCH);
        }
        if (!EXPECTED_PARAMETER_TYPES.equals(evidence.parameterTypes())) {
            return Decision.fail(Reason.PARAMETER_TYPES_MISMATCH);
        }
        if (!evidence.exactSignature()) {
            return Decision.fail(Reason.SIGNATURE_NOT_EXACT);
        }
        return Decision.review(Reason.EXACT_TARGET_RESOLVED);
    }

    public enum Status {
        FAIL_CLOSED,
        READY_FOR_EXPLICIT_REVIEW
    }

    public enum Reason {
        NO_EVIDENCE,
        NOT_SYSTEM_SERVER,
        RUNTIME_API_TOO_OLD,
        LOADER_PATH_MISMATCH,
        TARGET_CLASS_MISMATCH,
        TARGET_METHOD_MISMATCH,
        RETURN_TYPE_MISMATCH,
        PARAMETER_TYPES_MISMATCH,
        SIGNATURE_NOT_EXACT,
        EXACT_TARGET_RESOLVED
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

        private static Decision review(Reason reason) {
            return new Decision(Status.READY_FOR_EXPLICIT_REVIEW, reason);
        }
    }
}
