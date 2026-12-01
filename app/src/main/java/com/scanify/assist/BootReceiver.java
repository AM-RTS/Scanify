package com.scanify.assist;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Build;

/**
 * Posts an opt-in reminder when the device reboots with another assistant selected.
 */
public class BootReceiver extends BroadcastReceiver {
    private static final String CHANNEL_ID = "assistant";
    private static final int NOTIFICATION_ID = 1;
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_NOTIFIED = "notified";

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !"android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            return;
        }
        if (!isEnabled(context) || ScanifyVoiceInteractionService.isSelected(context)
                || preferences(context).getBoolean(KEY_NOTIFIED, false)) {
            return;
        }
        showReminder(context);
    }

    static boolean isEnabled(Context context) {
        return preferences(context).getBoolean(KEY_ENABLED, false);
    }

    static void setEnabled(Context context, boolean enabled) {
        preferences(context).edit().putBoolean(KEY_ENABLED, enabled).remove(KEY_NOTIFIED).apply();
        if (!enabled) {
            cancelReminder(context);
        }
    }

    static void assistantSelected(Context context) {
        if (preferences(context).getBoolean(KEY_NOTIFIED, false)) {
            preferences(context).edit().remove(KEY_NOTIFIED).apply();
            cancelReminder(context);
        }
    }

    static boolean notificationsAvailable(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null || !manager.areNotificationsEnabled()) {
            return false;
        }
        NotificationChannel channel = manager.getNotificationChannel(CHANNEL_ID);
        return channel == null || channel.getImportance() != NotificationManager.IMPORTANCE_NONE;
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences("assistant_reminder", Context.MODE_PRIVATE);
    }

    private static void cancelReminder(Context context) {
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager != null) {
            manager.cancel(NOTIFICATION_ID);
        }
    }

    private void showReminder(Context context) {
        if (!notificationsAvailable(context)
                || (Build.VERSION.SDK_INT >= 33
                    && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED)) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);

        NotificationChannel channel = new NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel),
                NotificationManager.IMPORTANCE_DEFAULT);
        manager.createNotificationChannel(channel);

        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pending = PendingIntent.getActivity(
                context,
                0,
                open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Notification notification = new Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(context.getString(R.string.notification_title))
                .setContentText(context.getString(R.string.notification_text))
                .setContentIntent(pending)
                .setAutoCancel(true)
                .build();
        manager.notify(NOTIFICATION_ID, notification);
        preferences(context).edit().putBoolean(KEY_NOTIFIED, true).apply();
    }
}
