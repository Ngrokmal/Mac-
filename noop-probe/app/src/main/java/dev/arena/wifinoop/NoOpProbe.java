package dev.arena.wifinoop;

import io.github.libxposed.api.XposedModule;
import io.github.libxposed.api.XposedModuleInterface.ModuleLoadedParam;
import io.github.libxposed.api.XposedModuleInterface.SystemServerStartingParam;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Read-only discovery and method-resolution probe.
 *
 * <p>This class deliberately does not install a hook and never invokes the target method.
 * The only reflection performed is class and exact method-signature resolution in the
 * system-server class loader.</p>
 */
public final class NoOpProbe extends XposedModule {
    private static final int LOG_INFO = 4;
    private static final int LOG_WARN = 5;
    private static final int LOG_ERROR = 6;
    private static final String TAG = "WifiNoOpProbe";

    private static final String TARGET_CLASS = "com.android.server.wifi.WifiConfigManager";
    private static final String TARGET_METHOD = "getRandomizedMacAndUpdateIfNeeded";
    private static final String TARGET_PARAMETER = "android.net.wifi.WifiConfiguration";
    private static final String TARGET_RETURN = "android.net.MacAddress";

    private final AtomicBoolean moduleLoadLogged = new AtomicBoolean(false);
    private final AtomicBoolean resolutionAttempted = new AtomicBoolean(false);
    private final AtomicBoolean killSwitchLogged = new AtomicBoolean(false);
    private final AtomicBoolean failureLogged = new AtomicBoolean(false);
    private volatile boolean loadedInSystemServer;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        if (!moduleLoadLogged.compareAndSet(false, true)) {
            return;
        }

        boolean isSystemServer;
        String processName;
        try {
            isSystemServer = param.isSystemServer();
            processName = param.getProcessName();
        } catch (Throwable t) {
            emitOnce(LOG_ERROR, "module_load_failed reason=param_read_failure", t);
            return;
        }

        loadedInSystemServer = isSystemServer;
        if (!BuildConfig.PROBE_ENABLED) {
            emit(LOG_INFO, "module_loaded kill_switch=OFF process=" + safe(processName)
                    + " isSystemServer=" + isSystemServer);
            return;
        }

        emit(LOG_INFO, "module_loaded process=" + safe(processName)
                + " isSystemServer=" + isSystemServer
                + " runtimeApi=" + safeRuntimeApi()
                + " framework=" + safeFramework());

        if (!isSystemServer) {
            // Fail closed: no target lookup outside the expected system-server process.
            emitOnce(LOG_WARN, "fail_closed reason=unexpected_process");
        }
    }

    @Override
    public void onSystemServerStarting(SystemServerStartingParam param) {
        if (!BuildConfig.PROBE_ENABLED) {
            if (killSwitchLogged.compareAndSet(false, true)) {
                emit(LOG_INFO, "system_server_callback kill_switch=OFF");
            }
            return;
        }

        if (!loadedInSystemServer) {
            emitOnce(LOG_WARN, "fail_closed reason=system_server_state_not_confirmed");
            return;
        }

        // The callback is expected once; this also rate-limits accidental duplicate delivery.
        if (!resolutionAttempted.compareAndSet(false, true)) {
            return;
        }

        final ClassLoader classLoader;
        try {
            classLoader = param.getClassLoader();
            emit(LOG_INFO, "system_server_callback entered classLoader="
                    + classLoader.getClass().getName());
        } catch (Throwable t) {
            emitOnce(LOG_ERROR, "resolution_failed reason=class_loader_unavailable", t);
            return;
        }

        try {
            // Loading is explicitly non-initializing. No object is created and no method runs.
            Class<?> targetClass = Class.forName(TARGET_CLASS, false, classLoader);
            Class<?> parameterClass = Class.forName(TARGET_PARAMETER, false, classLoader);
            Class<?> returnClass = Class.forName(TARGET_RETURN, false, classLoader);
            Method targetMethod = targetClass.getDeclaredMethod(
                    TARGET_METHOD, parameterClass, boolean.class);

            boolean returnTypeExact = targetMethod.getReturnType().getName().equals(TARGET_RETURN)
                    && targetMethod.getReturnType().getName().equals(returnClass.getName());
            boolean parameterTypesExact = targetMethod.getParameterTypes().length == 2
                    && targetMethod.getParameterTypes()[0].getName().equals(TARGET_PARAMETER)
                    && targetMethod.getParameterTypes()[1] == boolean.class;
            boolean signatureExact = targetMethod.getName().equals(TARGET_METHOD)
                    && returnTypeExact
                    && parameterTypesExact;

            emit(LOG_INFO, "method_resolution class=" + TARGET_CLASS
                    + " method=" + targetMethod.getName()
                    + " modifiers=" + Modifier.toString(targetMethod.getModifiers())
                    + " return=" + targetMethod.getReturnType().getName()
                    + " parameters=" + targetMethod.getParameterTypes()[0].getName()
                    + "," + targetMethod.getParameterTypes()[1].getName()
                    + " exact=" + signatureExact);

            if (!signatureExact) {
                emitOnce(LOG_WARN, "fail_closed reason=signature_mismatch");
            }
            // Intentionally no target hook, accessibility change, invocation, or interceptor continuation.
        } catch (ClassNotFoundException e) {
            emitOnce(LOG_WARN, "resolution_failed reason=class_not_found", e);
        } catch (NoSuchMethodException e) {
            emitOnce(LOG_WARN, "resolution_failed reason=exact_method_not_found", e);
        } catch (LinkageError e) {
            emitOnce(LOG_ERROR, "resolution_failed reason=linkage_error", e);
        } catch (Throwable t) {
            emitOnce(LOG_ERROR, "resolution_failed reason=unexpected_error", t);
        }
    }

    private String safeRuntimeApi() {
        try {
            return Integer.toString(getApiVersion());
        } catch (Throwable t) {
            return "UNKNOWN";
        }
    }

    private String safeFramework() {
        try {
            return getFrameworkName() + "/" + getFrameworkVersion();
        } catch (Throwable t) {
            return "UNKNOWN";
        }
    }

    private static String safe(String value) {
        return value == null ? "UNKNOWN" : value;
    }

    private void emit(int priority, String message) {
        try {
            log(priority, TAG, message);
        } catch (Throwable ignored) {
            // Logging failure must not change the no-op/fail-closed behavior.
        }
    }

    private void emitOnce(int priority, String message) {
        if (failureLogged.compareAndSet(false, true)) {
            emit(priority, message);
        }
    }

    private void emitOnce(int priority, String message, Throwable throwable) {
        if (failureLogged.compareAndSet(false, true)) {
            try {
                log(priority, TAG, message, throwable);
            } catch (Throwable ignored) {
                // Logging failure must not change the no-op/fail-closed behavior.
            }
        }
    }
}
