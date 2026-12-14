package dev.arena.wifinoop.control;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import io.github.libxposed.service.XposedService;
import io.github.libxposed.service.XposedServiceHelper;

/**
 * Read-only capability screen for the separate control-side APK.
 *
 * <p>This screen never publishes a bundle. It only proves whether the framework service and remote
 * capability are available. The writer remains disabled by the build flag.</p>
 */
public final class MainActivity extends Activity {
    private TextView statusView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        statusView = new TextView(this);
        statusView.setTextSize(16f);
        statusView.setGravity(Gravity.START);
        statusView.setPadding(32, 32, 32, 32);
        statusView.setText("Control-side capability probe\n\n"
                + "writer_armed=false\n"
                + "waiting_for_framework_service=true\n"
                + "no_remote_write_performed=true");

        ScrollView scroll = new ScrollView(this);
        scroll.addView(statusView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        setContentView(scroll);

        XposedServiceHelper.registerListener(new XposedServiceHelper.OnServiceListener() {
            @Override
            public void onServiceBind(XposedService service) {
                updateStatus(service, null);
            }

            @Override
            public void onServiceDied(XposedService service) {
                updateStatus(null, "framework_service_died");
            }
        });
    }

    private void updateStatus(XposedService service, String failure) {
        runOnUiThread(() -> {
            if (failure != null) {
                statusView.setText("Control-side capability probe\n\n"
                        + "writer_armed=false\n"
                        + "framework_service=" + failure + "\n"
                        + "no_remote_write_performed=true");
                return;
            }
            try {
                int api = service.getApiVersion();
                long properties = service.getFrameworkProperties();
                boolean remote = (properties & XposedService.PROP_CAP_REMOTE) != 0L;
                int fileCount = remote ? service.listRemoteFiles().length : -1;
                int preferenceKeyCount = remote
                        ? service.getRemotePreferences(
                                "dev.arena.wifinoop.identity.v1").getAll().size()
                        : -1;
                statusView.setText("Control-side capability probe\n\n"
                        + "writer_armed=false\n"
                        + "service_api_101_or_newer=" + (api >= 101) + "\n"
                        + "remote_capability=" + remote + "\n"
                        + "remote_file_count_observed=" + fileCount + "\n"
                        + "remote_preference_key_count_observed=" + preferenceKeyCount + "\n"
                        + "no_remote_write_performed=true\n"
                        + "no_hook_or_wifi_operation_performed=true");
            } catch (Throwable ignored) {
                statusView.setText("Control-side capability probe\n\n"
                        + "writer_armed=false\n"
                        + "framework_service_status=unavailable\n"
                        + "no_remote_write_performed=true");
            }
        });
    }
}
