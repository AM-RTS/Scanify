package com.scanify.assist;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.role.RoleManager;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.File;

public class MainActivity extends Activity {
    private static final int REQUEST_NOTIFICATIONS = 1;

    private TextView setupTitle;
    private TextView setupHint;
    private Button setupAction;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        setupTitle = findViewById(R.id.setup_title);
        setupHint = findViewById(R.id.setup_hint);
        setupAction = findViewById(R.id.setup_action);
        findViewById(R.id.more_options).setOnClickListener(this::showOptions);

        File oldScreenshot = new File(getCacheDir(), "screen.png");
        if (oldScreenshot.exists()) {
            oldScreenshot.delete();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refresh();
    }

    private void refresh() {
        if (!ScanifyVoiceInteractionService.isSelected(this)) {
            showSetup(R.string.setup_assistant,
                    isAssistantSelected() ? R.string.reselect_assistant_hint : R.string.select_assistant_hint,
                    R.string.open_assistant_settings, this::openAssistantSettings);
            return;
        }
        if (CaptureFlow.isLensAvailable(this)) {
            showSetup(R.string.setup_ready, R.string.assistant_shortcut_hint, 0, null);
            return;
        }

        ApplicationInfo lens = findLens();
        if (lens == null) {
            showSetup(R.string.install_lens, 0, R.string.open_google_play, this::openLensStore);
        } else if (!lens.enabled) {
            showSetup(R.string.enable_lens, 0, R.string.lens_app_settings, () -> openOrWarn(new Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", CaptureFlow.LENS_PACKAGE, null))));
        } else {
            showSetup(R.string.update_lens, R.string.update_lens_hint,
                    R.string.open_google_play, this::openLensStore);
        }
    }

    private void showSetup(int title, int hint, int actionLabel, Runnable action) {
        setupTitle.setText(title);
        setupHint.setVisibility(hint == 0 ? View.GONE : View.VISIBLE);
        if (hint != 0) {
            setupHint.setText(hint);
        }
        setupAction.setVisibility(action == null ? View.GONE : View.VISIBLE);
        if (action != null) {
            setupAction.setText(actionLabel);
            setupAction.setOnClickListener(v -> action.run());
        }
    }

    private ApplicationInfo findLens() {
        try {
            return getPackageManager().getApplicationInfo(CaptureFlow.LENS_PACKAGE,
                    PackageManager.MATCH_DISABLED_COMPONENTS);
        } catch (PackageManager.NameNotFoundException e) {
            return null;
        }
    }

    private void openLensStore() {
        String details = "details?id=" + CaptureFlow.LENS_PACKAGE;
        if (!tryStart(new Intent(Intent.ACTION_VIEW, Uri.parse("market://" + details)))) {
            openOrWarn(new Intent(Intent.ACTION_VIEW,
                    Uri.parse("https://play.google.com/store/apps/" + details)));
        }
    }

    private void showOptions(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        if (BootReceiver.isEnabled(this) || (ScanifyVoiceInteractionService.isSelected(this)
                && CaptureFlow.isLensAvailable(this))) {
            menu.getMenu().add(R.string.boot_reminder).setOnMenuItemClickListener(item -> {
                showReminderSettings();
                return true;
            });
        }
        menu.getMenu().add(R.string.about_scanify).setOnMenuItemClickListener(item -> {
            new AlertDialog.Builder(this)
                    .setTitle(R.string.about_scanify)
                    .setMessage(getString(R.string.privacy_details) + "\n\n" + getString(R.string.disclaimer))
                    .setPositiveButton(android.R.string.ok, null)
                    .show();
            return true;
        });
        menu.show();
    }

    private void showReminderSettings() {
        boolean enabled = BootReceiver.isEnabled(this);
        AlertDialog.Builder dialog = new AlertDialog.Builder(this)
                .setTitle(R.string.boot_reminder)
                .setNegativeButton(android.R.string.cancel, null);
        if (enabled && !BootReceiver.notificationsAvailable(this)) {
            dialog.setMessage(R.string.reminder_notifications_blocked)
                    .setNeutralButton(R.string.turn_off, (window, which) -> setReminderEnabled(false))
                    .setPositiveButton(R.string.notification_settings, (window, which) -> openOrWarn(
                            new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                    .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName())));
        } else {
            dialog.setMessage(R.string.boot_reminder_explanation)
                    .setPositiveButton(enabled ? R.string.turn_off : R.string.turn_on,
                            (window, which) -> setReminderEnabled(!enabled));
        }
        dialog.show();
    }

    private void setReminderEnabled(boolean enabled) {
        BootReceiver.setEnabled(this, enabled);
        if (enabled && Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS);
        }
    }

    private void openAssistantSettings() {
        if (tryStart(new Intent(Settings.ACTION_VOICE_INPUT_SETTINGS))) {
            return;
        }
        if (tryStart(new Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))) {
            return;
        }
        openOrWarn(new Intent(Settings.ACTION_SETTINGS));
    }

    private void openOrWarn(Intent intent) {
        if (!tryStart(intent)) {
            Toast.makeText(this, R.string.could_not_open_page, Toast.LENGTH_LONG).show();
        }
    }

    private boolean tryStart(Intent intent) {
        try {
            startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException e) {
            return false;
        }
    }

    private boolean isAssistantSelected() {
        RoleManager roleManager = getSystemService(RoleManager.class);
        if (roleManager != null
                && roleManager.isRoleAvailable(RoleManager.ROLE_ASSISTANT)
                && roleManager.isRoleHeld(RoleManager.ROLE_ASSISTANT)) {
            return true;
        }
        String value = Settings.Secure.getString(getContentResolver(), "assistant");
        if (value == null) {
            return false;
        }
        ComponentName ours = new ComponentName(this, AssistActivity.class);
        return ours.equals(ComponentName.unflattenFromString(value));
    }
}
