package com.darajahabib.prayertimes;

import android.app.Activity;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.ListView;
import android.widget.SeekBar;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/**
 * Streams the Quran from mp3quran.net in Abdullah Al-Johany's recitation.
 * "Full Quran" plays all 114 surahs in order and moves to the next one automatically.
 */
public class QuranActivity extends Activity {
    private static final String BASE_URL = "https://server13.mp3quran.net/jhn/%03d.mp3";
    private static final String RECITER = "Abdullah Al-Johany";
    private static final int SURAH_COUNT = 114;

    private MediaPlayer player;
    private SeekBar seek;
    private TextView timeText;
    private TextView statusText;
    private Button playPause;
    private int current = -1;
    private boolean fullMode = false;
    private final Handler handler = new Handler(Looper.getMainLooper());

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            if (player != null && player.isPlaying() && seek.getProgress() != player.getCurrentPosition()) {
                seek.setProgress(player.getCurrentPosition());
                timeText.setText(format(player.getCurrentPosition()) + " / " + format(player.getDuration()));
            }
            handler.postDelayed(this, 500);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_quran);

        seek = findViewById(R.id.seek);
        timeText = findViewById(R.id.timeText);
        statusText = findViewById(R.id.statusText);
        playPause = findViewById(R.id.btnPlayPause);

        ListView list = findViewById(R.id.list);
        list.setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, getResources().getStringArray(R.array.surahs)));
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                play(position, false);
            }
        });

        playPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
            }
        });

        findViewById(R.id.btnFull).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                play(0, true);
            }
        });

        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar bar, int progress, boolean fromUser) {
                if (fromUser) {
                    timeText.setText(format(progress));
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar bar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar bar) {
                if (player != null) {
                    player.seekTo(bar.getProgress());
                }
            }
        });

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        statusText.setText(RECITER + " \u2022 Select a surah");
        handler.postDelayed(ticker, 500);
    }

    /** Starts a surah. When autoAdvance is true (full-book mode), it plays the next surah on completion. */
    private void play(final int index, final boolean autoAdvance) {
        if (index < 0 || index >= SURAH_COUNT) {
            return;
        }
        current = index;
        fullMode = autoAdvance;

        if (player != null) {
            player.release();
            player = null;
        }
        final MediaPlayer mp = new MediaPlayer();
        player = mp;
        mp.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        mp.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                if (mp != QuranActivity.this.player) return;
                mp.start();
                playPause.setText("Pause");
                seek.setMax(mp.getDuration());
                timeText.setText(format(mp.getCurrentPosition()) + " / " + format(mp.getDuration()));
                statusText.setText(bookLabel());
            }
        });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                if (mp != QuranActivity.this.player) return;
                if (fullMode && current >= 0 && current < SURAH_COUNT - 1) {
                    play(current + 1, true);
                } else if (fullMode) {
                    finishFullBook();
                } else {
                    playPause.setText("Play");
                    timeText.setText("Select a surah");
                    statusText.setText(RECITER);
                }
            }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                if (mp != QuranActivity.this.player) return true;
                if (fullMode && current >= 0 && current < SURAH_COUNT - 1) {
                    play(current + 1, true); // skip a surah that failed to load
                } else {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            Toast.makeText(QuranActivity.this, "Could not play this surah", Toast.LENGTH_SHORT).show();
                            playPause.setText("Play");
                            timeText.setText("Select a surah");
                        }
                    });
                }
                return true;
            }
        });

        playPause.setEnabled(true);
        playPause.setText("Pause");
        timeText.setText("Loading\u2026");
        statusText.setText(bookLabel());

        final String url = String.format(Locale.US, BASE_URL, index + 1);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    mp.setDataSource(url);
                    mp.prepareAsync();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (mp != player) return;
                            Toast.makeText(QuranActivity.this, "Could not play this surah", Toast.LENGTH_SHORT).show();
                            playPause.setText("Play");
                            timeText.setText("Select a surah");
                        }
                    });
                }
            }
        }).start();
    }

    private void playFull() {
        play(0, true);
    }

    private void finishFullBook() {
        fullMode = false;
        if (player != null) {
            player.release();
            player = null;
        }
        playPause.setEnabled(false);
        playPause.setText("Play");
        timeText.setText("Finished the full Quran");
        statusText.setText(RECITER + " \u2022 " + SURAH_COUNT + "/" + SURAH_COUNT);
    }

    private void togglePlay() {
        if (player == null) return;
        if (player.isPlaying()) {
            player.pause();
            playPause.setText("Play");
        } else {
            player.start();
            playPause.setText("Pause");
        }
    }

    private String bookLabel() {
        if (fullMode) {
            return RECITER + " \u2022 Full Quran " + (current + 1) + "/" + SURAH_COUNT;
        }
        return RECITER + " \u2022 Surah " + (current + 1) + "/" + SURAH_COUNT;
    }

    private static String format(int millis) {
        int total = Math.max(0, millis) / 1000;
        return String.format(Locale.US, "%d:%02d", total / 60, total % 60);
    }

    @Override
    protected void onDestroy() {
        handler.removeCallbacks(ticker);
        if (player != null) {
            player.release();
            player = null;
        }
        super.onDestroy();
    }
}