package dev.arena.wifinoop.identity;

import java.util.List;
import java.util.Objects;

/**
 * Sanitized, read-only evidence for an Android 14 Wi-Fi/APEX runtime boundary.
 *
 * <p>This model deliberately contains no Android classes, device handles, MAC values, profile
 * contents, or network operations. It is suitable for an offline JVM harness only.</p>
 */
public record Android14CoreObservation(
        int androidApiLevel,
        int runtimeApi,
        boolean systemServer,
        String processName,
        String frameworkName,
        String frameworkVersion,
        String apexPackage,
        String serviceJarPath,
        String remoteFilesStatus,
        int remoteFileCount,
        String remotePreferencesStatus,
        String handoffGroup,
        int preferenceKeyCount,
        String targetClass,
        String targetMethod,
        String returnType,
        List<String> parameterTypes,
        boolean exactSignature) {

    public static final String AVAILABLE = "available";
    public static final String EXPECTED_HANDOFF_GROUP =
            "dev.arena.wifinoop.identity.v1";

    public Android14CoreObservation {
        if (androidApiLevel < 0) {
            throw new IllegalArgumentException("androidApiLevel must not be negative");
        }
        if (runtimeApi < 0) {
            throw new IllegalArgumentException("runtimeApi must not be negative");
        }
        processName = required(processName, "processName", 128);
        frameworkName = required(frameworkName, "frameworkName", 128);
        frameworkVersion = required(frameworkVersion, "frameworkVersion", 128);
        apexPackage = required(apexPackage, "apexPackage", 128);
        serviceJarPath = required(serviceJarPath, "serviceJarPath", 512);
        remoteFilesStatus = required(remoteFilesStatus, "remoteFilesStatus", 32);
        remotePreferencesStatus = required(
                remotePreferencesStatus, "remotePreferencesStatus", 32);
        handoffGroup = required(handoffGroup, "handoffGroup", 128);
        targetClass = required(targetClass, "targetClass", 256);
        targetMethod = required(targetMethod, "targetMethod", 256);
        returnType = required(returnType, "returnType", 256);
        parameterTypes = List.copyOf(Objects.requireNonNull(parameterTypes, "parameterTypes"));
        if (parameterTypes.stream().anyMatch(type -> type == null || type.isEmpty())) {
            throw new IllegalArgumentException("parameterTypes must not contain empty values");
        }
        if (remoteFileCount < 0 || preferenceKeyCount < 0) {
            throw new IllegalArgumentException("metadata counts must not be negative");
        }
    }

    public boolean readOnlyHandoffSurfacesAvailable() {
        return AVAILABLE.equals(remoteFilesStatus)
                && AVAILABLE.equals(remotePreferencesStatus)
                && EXPECTED_HANDOFF_GROUP.equals(handoffGroup);
    }

    private static String required(String value, String name, int maxLength) {
        if (value == null || value.isEmpty() || value.length() > maxLength) {
            throw new IllegalArgumentException("invalid " + name);
        }
        return value;
    }
}
