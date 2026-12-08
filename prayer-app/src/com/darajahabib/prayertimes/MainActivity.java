package com.darajahabib.prayertimes;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.res.AssetFileDescriptor;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.text.InputType;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.io.FileDescriptor;
import java.io.FileNotFoundException;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class MainActivity extends Activity {
    private static final String PREFS = "prayer";
    private static final String KEY_LAT = "lat";
    private static final String KEY_LON = "lon";
    private static final String KEY_PLACE = "place";
    private static final String KEY_METHOD = "method";
    private static final String KEY_ASR = "asr";
    private static final String KEY_HL = "hl";
    private static final String KEY_IMSAK = "imsak";
    private static final String KEY_QURAN_AFTER = "quran_after";

    private static final String[] PRAYERS = {"Fajr", "Dhuhr", "Asr", "Maghrib", "Isha"};
    /** Indices into PrayerTimes' {imsak, fajr, sunrise, dhuhr, asr, sunset, maghrib, isha} array. */
    private static final int[] PRAYER_INDEX = {1, 3, 4, 6, 7};
    private static final String[] ATHAN_FILES = {"fajr", "dhuhr", "asr", "maghrib", "isha"};

    private static final String[] METHOD_NAMES = {
            "Muslim World League (18°)", "ISNA (15°)", "Egyptian (19.5°/17.5°)",
            "Karachi (18°)", "Umm al-Qura (18.5°, Isha +90 min)"
    };
    private static final String[] ASR_NAMES = {"Standard", "Hanafi"};
    private static final String[] HL_NAMES = {
            "Middle latitudes", "Angle-based", "One-seventh", "Off"
    };
    private static final String[] IMSAK_NAMES = {"0 min", "5 min", "10 min", "15 min", "20 min", "30 min"};

    private TextView dateText;
    private TextView locText;
    private TextView nextLabel;
    private TextView nextTime;
    private TextView nextCount;
    private TextView statusText;
    private LinearLayout prayerList;
    private Button previewButton;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private MediaPlayer preview;
    private AssetFileDescriptor previewAfd;

    private SharedPreferences prefs;
    private boolean hasLocation;
    private double lat;
    private double lon;
    private String place = "";
    private double[] today = new double[8];
    private double tz;
    private int lastNextIndex = -1;

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            updateNext();
            handler.postDelayed(this, 1000);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        dateText = findViewById(R.id.dateText);
        locText = findViewById(R.id.locText);
        nextLabel = findViewById(R.id.nextLabel);
        nextTime = findViewById(R.id.nextTime);
        nextCount = findViewById(R.id.nextCount);
        statusText = findViewById(R.id.statusText);
        prayerList = findViewById(R.id.prayerList);
        previewButton = findViewById(R.id.btnPreview);

        loadPrefs();

        Button btnLocation = findViewById(R.id.btnLocation);
        Button btnManual = findViewById(R.id.btnManual);
        Button btnQuran = findViewById(R.id.btnQuran);
        Button btnReader = findViewById(R.id.btnReader);
        Button btnSettings = findViewById(R.id.btnSettings);

        btnLocation.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (hasLocationPermission()) {
                    useLocation();
                } else {
                    requestPermissions(
                            new String[]{Manifest.permission.ACCESS_FINE_LOCATION,
                                    Manifest.permission.ACCESS_COARSE_LOCATION}, 10);
                }
            }
        });

        btnManual.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showManualLocation();
            }
        });

        previewButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePreview();
            }
        });

        btnQuran.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, QuranActivity.class));
            }
        });

        btnReader.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(MainActivity.this, ReaderActivity.class));
            }
        });

        btnSettings.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showSettings();
            }
        });

        if (hasLocationPermission() && hasNotificationPermission()) {
            // ok
        } else {
            requestPermissions(new String[]{
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.POST_NOTIFICATIONS
            }, 10);
        }

        if (hasLocation) {
            refresh();
        } else {
            statusText.setText("Choose your location to show prayer times.");
        }

        handler.postDelayed(ticker, 1000);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == 10) {
            if (hasLocationPermission()) {
                useLocation();
            } else if (hasLocation) {
                refresh();
            } else {
                statusText.setText("Location permission denied. Enter coordinates manually.");
            }
        }
        if (results.length > 0 && results[0] != PackageManager.PERMISSION_GRANTED) {
            statusText.setText("Notifications are off; you will not hear the adhan on some phones.");
        }
    }

    private boolean hasLocationPermission() {
        return checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
                || checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
                == PackageManager.PERMISSION_GRANTED;
    }

    private boolean hasNotificationPermission() {
        if (Build.VERSION.SDK_INT < 33) return true;
        return checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED;
    }

    private void loadPrefs() {
        hasLocation = prefs.contains(KEY_LAT) && prefs.contains(KEY_LON);
        if (hasLocation) {
            lat = prefs.getFloat(KEY_LAT, 0);
            lon = prefs.getFloat(KEY_LON, 0);
            place = prefs.getString(KEY_PLACE, "Saved location");
        }
    }

    private void saveLocation(double lat, double lon, String label) {
        this.lat = lat;
        this.lon = lon;
        this.place = label;
        this.hasLocation = true;
        prefs.edit()
                .putFloat(KEY_LAT, (float) lat)
                .putFloat(KEY_LON, (float) lon)
                .putString(KEY_PLACE, label)
                .apply();
        refresh();
    }

    private void useLocation() {
        try {
            LocationManager lm = (LocationManager) getSystemService(Context.LOCATION_SERVICE);
            String provider = LocationManager.GPS_PROVIDER;
            if (!lm.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
                provider = LocationManager.NETWORK_PROVIDER;
            }
            Location last = lm.getLastKnownLocation(provider);
            if (last != null) {
                setLocation(last.getLatitude(), last.getLongitude(), "My location");
                return;
            }
            statusText.setText("Locating...");
            lm.requestSingleUpdate(provider, new LocationListener() {
                @Override
                public void onLocationChanged(Location location) {
                    setLocation(location.getLatitude(), location.getLongitude(), "My location");
                }

                @Override
                public void onProviderDisabled(String provider) {
                    statusText.setText("Location provider is disabled");
                }

                @Override
                public void onProviderEnabled(String provider) {
                }

                @Override
                public void onStatusChanged(String provider, int status, Bundle extras) {
                }
            }, null);
        } catch (Exception e) {
            statusText.setText("Could not get location: " + e.getMessage());
        }
    }

    private void setLocation(double lat, double lon, String label) {
        saveLocation(lat, lon, label);
        statusText.setText("");
        handler.removeCallbacks(ticker);
        handler.postDelayed(ticker, 1000);
    }

    private void showManualLocation() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (16 * getResources().getDisplayMetrics().density);
        root.setPadding(pad, pad, pad, pad);

        final EditText latInput = new EditText(this);
        latInput.setHint("Latitude (-90 to 90)");
        latInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        root.addView(latInput);

        final EditText lonInput = new EditText(this);
        lonInput.setHint("Longitude (-180 to 180)");
        lonInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL
                | InputType.TYPE_NUMBER_FLAG_SIGNED);
        root.addView(lonInput);

        new AlertDialog.Builder(this)
                .setTitle("Manual location")
                .setMessage("Use decimal degrees, e.g. 21.4225 and 39.8262.")
                .setView(root)
                .setPositiveButton("Set", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(android.content.DialogInterface dialog, int which) {
                        try {
                            double la = Double.parseDouble(latInput.getText().toString().trim());
                            double lo = Double.parseDouble(lonInput.getText().toString().trim());
                            if (la < -90 || la > 90 || lo < -180 || lo > 180) {
                                toast("Latitude/longitude out of range");
                                return;
                            }
                            saveLocation(la, lo, "Manual location");
                        } catch (Exception e) {
                            toast("Enter numbers for latitude and longitude");
                        }
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void refresh() {
        if (!hasLocation) {
            dateText.setText("");
            locText.setText("No location set");
            nextTime.setText("--:--");
            nextCount.setText("Set your location to begin");
            prayerList.removeAllViews();
            return;
        }
        Calendar c = Calendar.getInstance();
        int y = c.get(Calendar.YEAR);
        int m = c.get(Calendar.MONTH) + 1;
        int d = c.get(Calendar.DAY_OF_MONTH);

        tz = PrayerTimes.tzOffset(y, m, d);
        today = PrayerTimes.compute(y, m, d, lat, lon, tz, method(), asrType(), highLatMode(), imsakOffset());

        dateText.setText(new SimpleDateFormat("EEEE, d MMMM yyyy", Locale.getDefault()).format(new Date()));
        locText.setText(place + "  •  " + fmt(lat) + ", " + fmt(lon));
        updateNext();
        PrayerScheduler.schedule(this);
    }

    private void updateNext() {
        if (!hasLocation) return;
        Calendar c = Calendar.getInstance();
        double now = c.get(Calendar.HOUR_OF_DAY) + c.get(Calendar.MINUTE) / 60.0
                + c.get(Calendar.SECOND) / 3600.0;

        int idx = -1;
        for (int i = 0; i < 5; i++) {
            if (today[PRAYER_INDEX[i]] > now + 1.0 / 1440.0) {
                idx = i;
                break;
            }
        }
        int dayOffset = 0;
        double[] use = today;
        if (idx < 0) {
            dayOffset = 1;
            use = PrayerTimes.compute(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                    c.get(Calendar.DAY_OF_MONTH) + 1, lat, lon, tz, method(), asrType(),
                    highLatMode(), imsakOffset());
            idx = 0;
        }

        if (idx != lastNextIndex) {
            lastNextIndex = idx;
            renderRows(idx);
        }

        nextLabel.setText("Next: " + PRAYERS[idx]);
        nextTime.setText(formatHour(use[PRAYER_INDEX[idx]]));
        long trigger = epochFor(c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1,
                c.get(Calendar.DAY_OF_MONTH) + dayOffset, use[PRAYER_INDEX[idx]]);
        nextCount.setText("in " + formatDuration(trigger - System.currentTimeMillis()));
    }

    private void renderRows(int nextIndex) {
        prayerList.removeAllViews();
        int pad = (int) (12 * getResources().getDisplayMetrics().density);
        for (int i = 0; i < 5; i++) {
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setPadding(pad, pad, pad, pad);
            row.setBackgroundColor(i == nextIndex ? 0xFFE3F2FD : Color.TRANSPARENT);

            TextView name = new TextView(this);
            name.setText(PRAYERS[i]);
            name.setTextSize(18);
            name.setLayoutParams(new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));

            TextView time = new TextView(this);
            time.setText(formatHour(today[PRAYER_INDEX[i]]));
            time.setTextSize(18);

            row.addView(name);
            row.addView(time);
            prayerList.addView(row);
        }
    }

    private void showSettings() {
        final int pad = (int) (16 * getResources().getDisplayMetrics().density);
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(pad, pad, pad, pad);

        final Spinner methodSpinner = new Spinner(this);
        methodSpinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, METHOD_NAMES));
        methodSpinner.setSelection(prefs.getInt(KEY_METHOD, 0));
        root.addView(label("Calculation method"));
        root.addView(methodSpinner);

        final Spinner asrSpinner = new Spinner(this);
        asrSpinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, ASR_NAMES));
        asrSpinner.setSelection(prefs.getInt(KEY_ASR, 0));
        root.addView(label("Asr calculation"));
        root.addView(asrSpinner);

        final Spinner hlSpinner = new Spinner(this);
        hlSpinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, HL_NAMES));
        hlSpinner.setSelection(prefs.getInt(KEY_HL, 0));
        root.addView(label("High-latitude rule"));
        root.addView(hlSpinner);

        final Spinner imsakSpinner = new Spinner(this);
        imsakSpinner.setAdapter(new ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, IMSAK_NAMES));
        imsakSpinner.setSelection(prefs.getInt(KEY_IMSAK, 2));
        root.addView(label("Imsak offset (before Fajr)"));
        root.addView(imsakSpinner);

        final CheckBox quranBox = new CheckBox(this);
        quranBox.setText("Play Surah al-Fatihah after the adhan");
        quranBox.setChecked(prefs.getBoolean(KEY_QURAN_AFTER, true));
        root.addView(quranBox);

        TextView credit = new TextView(this);
        credit.setText("Adhan recordings: Internet Archive, Public Domain Mark 1.0.\n"
                + "Qur'an audio streams from mp3quran.net (Abdullah Al-Johany).");
        credit.setTextSize(11);
        credit.setPadding(0, pad, 0, 0);
        root.addView(credit);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this);
        scroll.addView(root);

        new AlertDialog.Builder(this)
                .setTitle("Settings")
                .setView(scroll)
                .setPositiveButton("Save", new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        prefs.edit()
                                .putInt(KEY_METHOD, methodSpinner.getSelectedItemPosition())
                                .putInt(KEY_ASR, asrSpinner.getSelectedItemPosition())
                                .putInt(KEY_HL, hlSpinner.getSelectedItemPosition())
                                .putInt(KEY_IMSAK, imsakSpinner.getSelectedItemPosition())
                                .putBoolean(KEY_QURAN_AFTER, quranBox.isChecked())
                                .apply();
                        refresh();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void togglePreview() {
        if (preview != null && preview.isPlaying()) {
            preview.pause();
            previewButton.setText("Preview adhan");
            return;
        }
        if (preview != null) {
            preview.start();
            previewButton.setText("Pause adhan");
            return;
        }
        if (!hasLocation) {
            toast("Set your location first");
            return;
        }
        updateNext();
        int index = lastNextIndex >= 0 ? lastNextIndex : 0;
        try {
            final AssetFileDescriptor afd = getAssets().openFd("athan/" + ATHAN_FILES[index] + ".mp3");
            previewAfd = afd;
            preview = new MediaPlayer();
            preview.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build());
            preview.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            preview.prepare();
            preview.start();
            previewButton.setText("Pause adhan");
            preview.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override
                public void onCompletion(MediaPlayer mp) {
                    releasePreview();
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            previewButton.setText("Preview adhan");
                        }
                    });
                }
            });
        } catch (FileNotFoundException e) {
            toast("Athan file not found in assets");
        } catch (Exception e) {
            toast("Could not play athan");
        }
    }

    private void releasePreview() {
        if (preview != null) {
            preview.release();
            preview = null;
        }
        if (previewAfd != null) {
            try {
                previewAfd.close();
            } catch (Exception ignored) {
            }
            previewAfd = null;
        }
    }

    private TextView label(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(14);
        tv.setPadding(0, dip(12), 0, dip(4));
        return tv;
    }

    private int dip(int value) {
        return (int) (value * getResources().getDisplayMetrics().density);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private int method() {
        return prefs.getInt(KEY_METHOD, 0);
    }

    private int asrType() {
        return prefs.getInt(KEY_ASR, 0) == 1 ? PrayerTimes.ASR_HANAFI : PrayerTimes.ASR_STANDARD;
    }

    private int highLatMode() {
        return prefs.getInt(KEY_HL, 0);
    }

    private int imsakOffset() {
        return (prefs.getInt(KEY_IMSAK, 2)) * 5;
    }

    private static String fmt(double v) {
        return String.format(Locale.US, "%.3f", v);
    }

    private static String formatHour(double h) {
        int hours = (int) Math.floor(h);
        int minutes = (int) Math.round((h - hours) * 60);
        if (minutes == 60) {
            hours++;
            minutes = 0;
        }
        hours = hours % 24;
        return String.format(Locale.US, "%02d:%02d", hours, minutes);
    }

    private static String formatDuration(long millis) {
        if (millis < 0) millis = 0;
        long minutes = millis / 60000;
        long hours = minutes / 60;
        minutes %= 60;
        return hours > 0 ? hours + "h " + minutes + "m" : minutes + "m";
    }

    private static long epochFor(int y, int mo, int d, double hours) {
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

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        if (preview != null) {
            releasePreview();
        }
        super.onDestroy();
    }
}
