package com.darajahabib.prayertimes;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.IBinder;
import android.util.Log;

import java.util.Locale;

import java.io.FileDescriptor;
import java.io.IOException;

/**
 * Plays the prayer adhan (bundled MP3) and then Surah al-Fatihah
 * streamed from cdn.mp3quran.net, with a notification that stays up.
 */
public class PrayerService extends Service {
    public static final String EXTRA_PRAYER = "prayer";

    private static final String ACTION_STOP = "com.darajahabib.prayertimes.STOP";
    private static final String CHANNEL_ID = "prayers";
    private static final int FOREGROUND_TYPE_MEDIA_PLAYBACK = 2; // ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
    private static final int NOTIF_ID = 1001;
    private static final String[] NAMES = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    private static final String[] ATHAN = {"fajr", "dhuhr", "asr", "maghrib", "isha"};
    private static final String QURAN_URL = "https://cdn.mp3quran.net/audio/mishary-alafasy/r1/%03d.mp3";

    private MediaPlayer player;
    private AssetFileDescriptor athanFd;
    private int index = 0;
    private boolean quranAfter = true;

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID, "Prayer times", NotificationManager.IMPORTANCE_HIGH);
            getNotificationManager().createNotificationChannel(channel);
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null && ACTION_STOP.equals(intent.getAction())) {
            stopAll();
            return START_NOT_STICKY;
        }
        if (intent != null) {
            index = intent.getIntExtra(EXTRA_PRAYER, 0);
        }
        SharedPreferences prefs = getSharedPreferences("prayer", MODE_PRIVATE);
        quranAfter = prefs.getBoolean("quran_after", true);

        startForegroundCompat(NOTIF_ID, notification("Prayer time", "Playing adhan…"));
        playAthan();
        return START_NOT_STICKY;
    }

    private void startForegroundCompat(int id, Notification notification) {
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(id, notification, FOREGROUND_TYPE_MEDIA_PLAYBACK);
        } else {
            startForeground(id, notification);
        }
    }

    private void playAthan() {
        try {
            final MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            athanFd = getAssets().openFd("athan/" + ATHAN[index] + ".mp3");
            FileDescriptor fd = athanFd.getFileDescriptor();
            mp.setDataSource(fd, athanFd.getStartOffset(), athanFd.getLength());
            mp.prepare();
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    release(mp);
                    athanFd = null;
                    if (quranAfter) {
                        playQuran();
                    } else {
                        stopAll();
                    }
                }
            });
            mp.start();
            player = mp;
            updateNotification("Adhan — " + NAMES[index], "Playing");
        } catch (Exception e) {
            Log.w("PrayerService", "Athan audio unavailable", e);
            if (quranAfter) {
                playQuran();
            } else {
                stopAll();
            }
        }
    }

    private void playQuran() {
        try {
            final MediaPlayer mp = new MediaPlayer();
            mp.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
                @Override
                public void onPrepared(MediaPlayer mp) {
                    mp.start();
                    updateNotification("Qur'an", "Surah al-Fatihah");
                }
            });
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    stopAll();
                }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override
                public boolean onError(MediaPlayer mp, int what, int extra) {
                    release(mp);
                    stopAll();
                    return true;
                }
            });
            player = mp;
            updateNotification("Qur'an recitation", "Surah al-Fatihah");

            final String url = String.format(Locale.US, QURAN_URL, 1);
            new Thread(new Runnable() {
                @Override
                public void run() {
                    try {
                        mp.setDataSource(url);
                        mp.prepareAsync();
                    } catch (Exception e) {
                        Log.w("PrayerService", "Quran stream failed", e);
                        release(mp);
                        stopAll();
                    }
                }
            }).start();
        } catch (Exception e) {
            Log.w("PrayerService", "Quran playback failed", e);
            stopAll();
        }
    }

    private void updateNotification(String title, String text) {
        getNotificationManager().notify(NOTIF_ID, notification(title, text));
    }

    private Notification notification(String title, String text) {
        Intent open = new Intent(this, MainActivity.class);
        PendingIntent content = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        Intent stop = new Intent(this, PrayerService.class).setAction(ACTION_STOP);
        PendingIntent stopPi = PendingIntent.getService(this, 1, stop,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);

        return new Notification.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(true)
                .setPriority(Notification.PRIORITY_HIGH)
                .setContentIntent(content)
                .addAction(0, "Stop", stopPi)
                .build();
    }

    private void stopAll() {
        release(player);
        player = null;
        if (athanFd != null) {
            try {
                athanFd.close();
            } catch (IOException ignored) {
            }
            athanFd = null;
        }
        getNotificationManager().cancel(NOTIF_ID);
        stopForeground(true);
        stopSelf();
    }

    private static void release(MediaPlayer mp) {
        if (mp != null) {
            try {
                mp.release();
            } catch (Exception ignored) {
            }
        }
    }

    private NotificationManager getNotificationManager() {
        return (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
    }

    @Override
    public void onDestroy() {
        release(player);
        player = null;
        if (athanFd != null) {
            try {
                athanFd.close();
            } catch (IOException ignored) {
            }
        }
        super.onDestroy();
    }
}
