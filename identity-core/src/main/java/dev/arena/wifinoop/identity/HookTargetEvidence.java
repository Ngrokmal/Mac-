package dev.arena.wifinoop.identity;

import java.util.List;
import java.util.Objects;

/**
 * Read-only evidence produced by the API 101 resolver for a future hook review.
 *
 * <p>This type contains no Android classes and does not authorize, install, or invoke a hook.</p>
 */
public record HookTargetEvidence(
        int runtimeApi,
        boolean systemServer,
        String processName,
        String frameworkName,
        String frameworkVersion,
        String loaderPath,
        String targetClass,
        String targetMethod,
        String returnType,
        List<String> parameterTypes,
        boolean exactSignature) {
    public HookTargetEvidence {
        if (runtimeApi < 0) {
            throw new IllegalArgumentException("runtimeApi must not be negative");
        }
        processName = required(processName, "processName", 128);
        frameworkName = required(frameworkName, "frameworkName", 128);
        frameworkVersion = required(frameworkVersion, "frameworkVersion", 128);
        loaderPath = required(loaderPath, "loaderPath", 512);
        targetClass = required(targetClass, "targetClass", 256);
        targetMethod = required(targetMethod, "targetMethod", 256);
        returnType = required(returnType, "returnType", 256);
        parameterTypes = List.copyOf(Objects.requireNonNull(parameterTypes, "parameterTypes"));
        if (parameterTypes.stream().anyMatch(type -> type == null || type.isEmpty())) {
            throw new IllegalArgumentException("parameterTypes must not contain empty values");
        }
    }

    private static String required(String value, String name, int maxLength) {
        if (value == null || value.isEmpty() || value.length() > maxLength) {
            throw new IllegalArgumentException("invalid " + name);
        }
        return value;
    }
}
