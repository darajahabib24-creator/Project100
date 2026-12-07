package com.darajahabib.prayertimes;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import java.util.Calendar;

/** Schedules the five daily alarms for the saved location. */
public final class PrayerScheduler {
    private static final String PREFS = "prayer";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_METHOD = "method";
    private static final String KEY_ASR = "asr";
    private static final String KEY_HL = "hl";
    private static final String KEY_IMSAK = "imsak";
    /** Indices into the 8-value PrayerTimes array (imsak, fajr, sunrise, dhuhr, asr, sunset, maghrib, isha). */
    private static final int[] PRAYER_INDEX = {1, 3, 4, 6, 7};

    private PrayerScheduler() {
    }

    public static void schedule(Context ctx) {
        SharedPreferences p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        if (!p.contains(KEY_LAT) || !p.contains(KEY_LON)) return;
        double lat = p.getFloat(KEY_LAT, 0);
        double lon = p.getFloat(KEY_LON, 0);
        if (lat == 0 && lon == 0) return;

        AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
        for (int i = 0; i < 5; i++) {
            am.cancel(pending(ctx, i));
        }

        Calendar now = Calendar.getInstance();
        int y = now.get(Calendar.YEAR);
        int m = now.get(Calendar.MONTH) + 1;
        int d = now.get(Calendar.DAY_OF_MONTH);

        double tz0 = PrayerTimes.tzOffset(y, m, d);
        double tz1 = PrayerTimes.tzOffset(y, m, d + 1);
        int method = p.getInt(KEY_METHOD, 0);
        int asr = p.getInt(KEY_ASR, 0) == 1 ? PrayerTimes.ASR_HANAFI : PrayerTimes.ASR_STANDARD;
        int hl = p.getInt(KEY_HL, 0);
        int imsak = p.getInt(KEY_IMSAK, 2) * 5;

        double[] t0 = PrayerTimes.compute(y, m, d, lat, lon, tz0, method, asr, hl, imsak);
        double[] t1 = PrayerTimes.compute(y, m, d + 1, lat, lon, tz1, method, asr, hl, imsak);

        long nowMs = System.currentTimeMillis();
        boolean exact = Build.VERSION.SDK_INT >= 31 && am.canScheduleExactAlarms();
        for (int i = 0; i < 5; i++) {
            long today = epoch(y, m, d, t0[PRAYER_INDEX[i]]);
            long tomorrow = epoch(y, m, d + 1, t1[PRAYER_INDEX[i]]);
            long target = today > nowMs + 60000 ? today : tomorrow;
            PendingIntent pi = pending(ctx, i);
            if (exact) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, target, pi);
            }
        }
    }

    private static PendingIntent pending(Context ctx, int index) {
        Intent intent = new Intent(ctx, AlarmReceiver.class).putExtra("prayer", index);
        return PendingIntent.getBroadcast(ctx, 100 + index, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    private static long epoch(int y, int mo, int d, double hours) {
        Calendar c = Calendar.getInstance();
        c.clear();
        int hh = (int) hours;
        int mm = (int) Math.round((hours - hh) * 60);
        if (mm == 60) {
            hh++;
            mm = 0;
        }
        c.set(y, mo - 1, d, hh, mm, 0);
        return c.getTimeInMillis();
    }
}
