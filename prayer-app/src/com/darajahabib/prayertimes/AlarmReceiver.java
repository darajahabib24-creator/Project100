package com.darajahabib.prayertimes;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.os.Build;

/** Fires at prayer time and starts the adhan service. */
public class AlarmReceiver extends BroadcastReceiver {
    private static final String[] NAMES = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};

    @Override
    public void onReceive(Context context, Intent intent) {
        int index = intent.getIntExtra("prayer", 0);
        PrayerScheduler.schedule(context);

        Intent service = new Intent(context, PrayerService.class)
                .putExtra(PrayerService.EXTRA_PRAYER, index);
        try {
            context.startForegroundService(service);
        } catch (Exception e) {
            showFallback(context, index);
        }
    }

    private void showFallback(Context context, int index) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationChannel channel = new NotificationChannel(
                "prayers", "Prayer times", NotificationManager.IMPORTANCE_HIGH);
        NotificationManager nm = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        nm.createNotificationChannel(channel);

        Intent open = new Intent(context, MainActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Notification notification = new Notification.Builder(context, "prayers")
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle("Prayer time: " + NAMES[index])
                .setContentText("Tap to open the app")
                .setContentIntent(PendingIntent.getActivity(
                        context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .setAutoCancel(true)
                .build();
        nm.notify(2000 + index, notification);
    }
}
