package dev.arena.wifinoop;

import android.content.SharedPreferences;
import android.os.Handler;
import android.os.Looper;
import dalvik.system.PathClassLoader;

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
 * The only reflection performed is class and exact method-signature resolution. The target
 * service class is loaded from the modular Wi-Fi APEX path after system-server startup has
 * progressed beyond the early API 101 callback phase.</p>
 */
public final class NoOpProbe extends XposedModule {
    private static final int LOG_INFO = 4;
    private static final int LOG_WARN = 5;
    private static final int LOG_ERROR = 6;
    private static final String TAG = "WifiNoOpProbe";
    private static final String HANDOFF_GROUP = "dev.arena.wifinoop.identity.v1";

    private static final long RESOLUTION_DELAY_MS = 30_000L;
    private static final String WIFI_SERVICE_JAR_PATH =
            "/apex/com.android.wifi/javalib/service-wifi.jar";

    private static final String TARGET_CLASS = "com.android.server.wifi.WifiConfigManager";
    private static final String TARGET_METHOD = "getRandomizedMacAndUpdateIfNeeded";
    private static final String TARGET_PARAMETER = "android.net.wifi.WifiConfiguration";
    private static final String TARGET_RETURN = "android.net.MacAddress";

    private final AtomicBoolean moduleLoadLogged = new AtomicBoolean(false);
    private final AtomicBoolean resolutionScheduled = new AtomicBoolean(false);
    private final AtomicBoolean resolutionStarted = new AtomicBoolean(false);
    private final AtomicBoolean handoffObservationLogged = new AtomicBoolean(false);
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

        if (isSystemServer) {
            observeReadOnlyHandoffSurface();
        }

        if (!isSystemServer) {
            // Fail closed: no target lookup outside the expected system-server process.
            emitOnce(LOG_WARN, "fail_closed reason=unexpected_process");
        }
    }

    /**
     * Observes only the API 101 read surfaces. Remote preferences and remote files are read-only
     * in hooked apps; this method never edits preferences, opens a file, logs values, or selects a
     * writer channel. It is guarded by the compile-time probe kill switch and system-server scope.
     */
    private void observeReadOnlyHandoffSurface() {
        if (!handoffObservationLogged.compareAndSet(false, true)) {
            return;
        }

        try {
            String[] files = listRemoteFiles();
            emit(LOG_INFO, "handoff_observation remote_files status=available count="
                    + (files == null ? -1 : files.length));
        } catch (UnsupportedOperationException e) {
            emit(LOG_INFO, "handoff_observation remote_files status=unsupported");
        } catch (SecurityException e) {
            emit(LOG_WARN, "handoff_observation remote_files status=denied");
        } catch (Throwable t) {
            emit(LOG_WARN, "handoff_observation remote_files status=failed reason="
                    + t.getClass().getSimpleName());
        }

        try {
            SharedPreferences preferences = getRemotePreferences(HANDOFF_GROUP);
            int keyCount = preferences.getAll().size();
            emit(LOG_INFO, "handoff_observation remote_preferences status=available group="
                    + HANDOFF_GROUP + " key_count=" + keyCount);
        } catch (UnsupportedOperationException e) {
            emit(LOG_INFO, "handoff_observation remote_preferences status=unsupported");
        } catch (SecurityException e) {
            emit(LOG_WARN, "handoff_observation remote_preferences status=denied");
        } catch (Throwable t) {
            emit(LOG_WARN, "handoff_observation remote_preferences status=failed reason="
                    + t.getClass().getSimpleName());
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

        if (!resolutionScheduled.compareAndSet(false, true)) {
            return;
        }

        final ClassLoader callbackLoader;
        try {
            callbackLoader = param.getClassLoader();
            emit(LOG_INFO, "system_server_callback entered classLoader="
                    + callbackLoader.getClass().getName());
        } catch (Throwable t) {
            emitOnce(LOG_ERROR, "resolution_failed reason=class_loader_unavailable", t);
            return;
        }

        scheduleDeferredResolution(callbackLoader);
    }

    private void scheduleDeferredResolution(final ClassLoader parentLoader) {
        try {
            Handler handler = new Handler(Looper.getMainLooper());
            boolean posted = handler.postDelayed(
                    () -> resolveFromWifiServiceJar(parentLoader), RESOLUTION_DELAY_MS);
            if (!posted) {
                emitOnce(LOG_ERROR, "resolution_failed reason=deferred_post_rejected");
                return;
            }
            emit(LOG_INFO, "deferred_resolution scheduled delayMs=" + RESOLUTION_DELAY_MS
                    + " path=" + WIFI_SERVICE_JAR_PATH);
        } catch (Throwable t) {
            emitOnce(LOG_ERROR, "resolution_failed reason=deferred_scheduler_unavailable", t);
        }
    }

    private void resolveFromWifiServiceJar(ClassLoader parentLoader) {
        if (!resolutionStarted.compareAndSet(false, true)) {
            return;
        }

        try {
            // This creates a read-only loader for the modular service jar. No class is initialized.
            PathClassLoader wifiClassLoader = new PathClassLoader(
                    WIFI_SERVICE_JAR_PATH, parentLoader);
            emit(LOG_INFO, "deferred_resolution entered loader="
                    + wifiClassLoader.getClass().getName()
                    + " path=" + WIFI_SERVICE_JAR_PATH);

            Class<?> targetClass = Class.forName(TARGET_CLASS, false, wifiClassLoader);
            Class<?> parameterClass = Class.forName(TARGET_PARAMETER, false, wifiClassLoader);
            Class<?> returnClass = Class.forName(TARGET_RETURN, false, wifiClassLoader);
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
                    + " loaderPath=" + WIFI_SERVICE_JAR_PATH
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
