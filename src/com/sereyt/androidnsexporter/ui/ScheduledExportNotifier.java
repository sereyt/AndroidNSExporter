package com.sereyt.androidnsexporter.ui;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;

import com.sereyt.androidnsexporter.R;
import com.sereyt.androidnsexporter.core.DiagLog;

/** User-visible error notification for a background scheduled export. */
final class ScheduledExportNotifier {

    private static final String CHANNEL_ID = "scheduled_export";
    private static final int BASE_ID = 3000;

    private ScheduledExportNotifier() {
    }

    static void notifyError(Context context, String profileId, String profileName, String message) {
        notify(context, profileId, profileName, message, false);
    }

    static void notifyPaused(Context context, String profileId, String profileName, String message) {
        notify(context, profileId, profileName, message, true);
    }

    static void clear(Context context, String profileId) {
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.cancel(notificationId(profileId));
            }
        } catch (Throwable ignored) {
            // A missing notification permission must not break the export.
        }
    }

    private static void notify(Context context, String profileId, String profileName,
                               String message, boolean paused) {
        try {
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager == null) {
                return;
            }
            String channelName = context.getString(R.string.schedule_notification_title);
            NotificationChannel channel = new NotificationChannel(CHANNEL_ID, channelName,
                    NotificationManager.IMPORTANCE_DEFAULT);
            manager.createNotificationChannel(channel);

            String name = profileName == null ? "" : profileName.trim();
            if (name.isEmpty()) {
                name = context.getString(R.string.common_unnamed_profile);
            }
            String detail = message == null || message.trim().isEmpty()
                    ? context.getString(R.string.main_export_error_unknown) : message;
            String title = context.getString(paused
                    ? R.string.schedule_notification_paused_title
                    : R.string.schedule_notification_title);
            String text = context.getString(paused
                    ? R.string.schedule_notification_paused_text
                    : R.string.schedule_notification_error_text, name, detail);

            Intent open = new Intent(context, MainActivity.class);
            open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
            PendingIntent pending = PendingIntent.getActivity(context, notificationId(profileId),
                    open, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

            Notification notification = new Notification.Builder(context, CHANNEL_ID)
                    .setSmallIcon(R.drawable.ic_notification_export)
                    .setContentTitle(title)
                    .setContentText(text)
                    .setStyle(new Notification.BigTextStyle().bigText(text))
                    .setAutoCancel(true)
                    .setShowWhen(true)
                    .setContentIntent(pending)
                    .setCategory(Notification.CATEGORY_ERROR)
                    .build();
            manager.notify(notificationId(profileId), notification);
        } catch (Throwable e) {
            DiagLog.warn("Scheduled export notification failed");
        }
    }

    private static int notificationId(String profileId) {
        return BASE_ID + (profileId == null ? 0 : profileId.hashCode() & 0x7ff);
    }
}
