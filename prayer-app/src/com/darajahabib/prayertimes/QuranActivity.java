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

/** Streams any surah from cdn.mp3quran.net (Mishary Alafasy). */
public class QuranActivity extends Activity {
    private MediaPlayer player;
    private SeekBar seek;
    private TextView timeText;
    private Button playPause;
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
        playPause = findViewById(R.id.btnPlayPause);

        ListView list = findViewById(R.id.list);
        list.setAdapter(new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, getResources().getStringArray(R.array.surahs)));
        list.setOnItemClickListener(new android.widget.AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(android.widget.AdapterView<?> parent, View view, int position, long id) {
                play(position);
            }
        });

        playPause.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                togglePlay();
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

        handler.postDelayed(ticker, 500);
    }

    private void play(int index) {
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
                if (mp != player) return;
                mp.start();
                playPause.setText("Pause");
                seek.setMax(mp.getDuration());
                timeText.setText(format(mp.getCurrentPosition()) + " / " + format(mp.getDuration()));
            }
        });
        mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                if (mp != player) return;
                playPause.setText("Play");
                timeText.setText("Select a surah");
                seek.setProgress(0);
            }
        });
        mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        Toast.makeText(QuranActivity.this, "Could not play this surah", Toast.LENGTH_SHORT).show();
                        playPause.setText("Play");
                        timeText.setText("Select a surah");
                    }
                });
                return true;
            }
        });

        playPause.setEnabled(true);
        playPause.setText("Pause");
        timeText.setText("Loading…");

        final String url = "https://cdn.mp3quran.net/audio/mishary-alafasy/r1/"
                + String.format(Locale.US, "%03d", index + 1) + ".mp3";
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
                            Toast.makeText(QuranActivity.this, "Could not play this surah", Toast.LENGTH_SHORT).show();
                            playPause.setText("Play");
                            timeText.setText("Select a surah");
                        }
                    });
                }
            }
        }).start();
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
