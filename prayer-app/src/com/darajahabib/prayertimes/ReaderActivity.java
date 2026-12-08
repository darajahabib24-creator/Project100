package com.darajahabib.prayertimes;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.media.AudioAttributes;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;

/**
 * Page-by-page Quran reader: 604 mushaf pages, zoom, juz/hizb navigation,
 * three colour themes and optional automatic recitation of the current surah.
 */
public class ReaderActivity extends Activity {
    private static final int PAGE_COUNT = 604;
    private static final String AUDIO_BASE = "https://server13.mp3quran.net/jhn/%03d.mp3";
    private static final String PREFS = "reader_prefs";

    private static final int[] THEME_BG = {0xFF0B1518, 0xFFF4E9D0, 0xFFFFFFFF};
    private static final int[] THEME_PANEL = {0xFF122329, 0xFFEAD9B8, 0xFFEAF0F4};
    private static final int[] THEME_PAGE = {0xFF102227, 0xFFF1E2C4, 0xFFF7F9FA};
    private static final int[] THEME_TEXT = {0xFFF2E9D8, 0xFF3B2A1A, 0xFF1F2933};
    private static final int[] THEME_MUTED = {0xFF9FB3B8, 0xFF6B5540, 0xFF5B6B76};
    private static final int[] THEME_INPUT = {0x33FFFFFF, 0x33000000, 0x10000000};
    private static final int[] THEME_BUTTON_BG = {0x33FFFFFF, 0x66000000, 0x14000000};
    private static final String[] THEME_NAMES = {"Night", "Sepia", "Light"};

    private int current = 1;
    private int zoom = 22;
    private int theme = 0;
    private boolean autoRecite = false;

    private TextView pageText, title, status, textLabel;
    private EditText pageInput;
    private Button btnTheme, btnAuto, btnPlay, btnJuz, btnHizb;
    private ViewGroup root, toolbar, controls;

    private MediaPlayer player;
    private int audioSurah = -1;

    private String[] surahNameEn = new String[114];
    private String[] surahNameAr = new String[114];
    private int[] ayahCounts = new int[114];
    private String[] pageTexts = new String[PAGE_COUNT];
    private int[][] pageMeta = new int[PAGE_COUNT][];

    private android.content.SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_reader);

        root = findViewById(R.id.root);
        toolbar = findViewById(R.id.toolbar);
        controls = findViewById(R.id.controls);
        pageText = findViewById(R.id.pageText);
        title = findViewById(R.id.title);
        status = findViewById(R.id.status);
        textLabel = findViewById(R.id.textLabel);
        pageInput = findViewById(R.id.pageInput);
        btnTheme = findViewById(R.id.btnTheme);
        btnAuto = findViewById(R.id.btnAuto);
        btnPlay = findViewById(R.id.btnPlay);
        btnJuz = findViewById(R.id.btnJuz);
        btnHizb = findViewById(R.id.btnHizb);

        prefs = getSharedPreferences(PREFS, 0);
        theme = prefs.getInt("theme", 0);
        zoom = prefs.getInt("zoom", 22);
        autoRecite = prefs.getBoolean("autoRecite", false);

        try {
            pageText.setTypeface(android.graphics.Typeface.createFromAsset(getAssets(), "fonts/Amiri-Regular.ttf"));
        } catch (Exception e) {
            // keep the system font if the bundled one is unavailable
        }

        btnTheme.setText(THEME_NAMES[theme]);
        btnAuto.setText(autoRecite ? "Auto recite: On" : "Auto recite: Off");

        pageInput.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                if (hasFocus) {
                    if (String.valueOf(current).equals(pageInput.getText().toString())) {
                        pageInput.setText("");
                    }
                    pageInput.selectAll();
                }
            }
        });

        pageInput.setOnEditorActionListener(new TextView.OnEditorActionListener() {
            @Override
            public boolean onEditorAction(TextView v, int actionId, android.view.KeyEvent event) {
                if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE) {
                    goToTypedPage();
                    return true;
                }
                return false;
            }
        });

        findViewById(R.id.btnBack).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        findViewById(R.id.btnPrev).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadPage(current - 1);
            }
        });
        findViewById(R.id.btnNext).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                loadPage(current + 1);
            }
        });
        findViewById(R.id.btnGo).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                goToTypedPage();
            }
        });
        findViewById(R.id.btnZoomIn).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeZoom(2);
            }
        });
        findViewById(R.id.btnZoomOut).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                changeZoom(-2);
            }
        });
        btnTheme.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                theme = (theme + 1) % THEME_BG.length;
                prefs.edit().putInt("theme", theme).apply();
                applyTheme();
                btnTheme.setText(THEME_NAMES[theme]);
            }
        });
        btnAuto.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                autoRecite = !autoRecite;
                prefs.edit().putBoolean("autoRecite", autoRecite).apply();
                btnAuto.setText(autoRecite ? "Auto recite: On" : "Auto recite: Off");
                if (autoRecite) {
                    handleAudio();
                } else if (player != null) {
                    player.pause();
                    btnPlay.setText("Play");
                }
            }
        });
        btnPlay.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (player == null) {
                    startAudio(pageMeta[current - 1][2], pageMeta[current - 1][3]);
                } else if (player.isPlaying()) {
                    player.pause();
                    btnPlay.setText("Play");
                } else {
                    player.start();
                    btnPlay.setText("Pause");
                }
            }
        });

        btnJuz.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showJuzDialog();
            }
        });
        btnHizb.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                showHizbDialog();
            }
        });

        applyTheme();
        loadData();
    }

    private void loadData() {
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    InputStream is = getAssets().open("quran/quran.json");
                    ByteArrayOutputStream bos = new ByteArrayOutputStream();
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) > 0) {
                        bos.write(buf, 0, n);
                    }
                    is.close();
                    JSONObject root = new JSONObject(bos.toString("UTF-8"));

                    JSONArray s = root.getJSONArray("s");
                    for (int i = 0; i < s.length(); i++) {
                        JSONArray r = s.getJSONArray(i);
                        int idx = r.optInt(0) - 1;
                        surahNameAr[idx] = r.optString(1);
                        surahNameEn[idx] = r.optString(2);
                        ayahCounts[idx] = r.optInt(3);
                    }

                    JSONArray p = root.getJSONArray("p");
                    for (int i = 0; i < p.length(); i++) {
                        JSONArray r = p.getJSONArray(i);
                        int page = r.optInt(0) - 1;
                        pageMeta[page] = new int[]{
                                r.optInt(1), r.optInt(2), r.optInt(3), r.optInt(4), r.optInt(5), r.optInt(6)
                        };
                        pageTexts[page] = r.optString(7);
                    }

                    final String loadedError = null;
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            loadPage(1);
                        }
                    });
                } catch (Exception e) {
                    final String message = "Could not load the Quran data";
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            pageText.setText(message);
                        }
                    });
                }
            }
        }).start();
    }

    private int firstPageForJuz(int juz) {
        for (int i = 0; i < PAGE_COUNT; i++) {
            if (pageMeta[i] != null && pageMeta[i][0] == juz) return i + 1;
        }
        return -1;
    }

    private int firstPageForHizb(int hizb) {
        for (int i = 0; i < PAGE_COUNT; i++) {
            if (pageMeta[i] != null && pageMeta[i][1] == hizb) return i + 1;
        }
        return -1;
    }

    private void showJuzDialog() {
        String[] items = new String[30];
        for (int i = 0; i < 30; i++) items[i] = "Juz " + (i + 1);
        new AlertDialog.Builder(this)
                .setTitle("Jump to juz")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        loadPage(firstPageForJuz(which + 1));
                    }
                })
                .show();
    }

    private void showHizbDialog() {
        String[] items = new String[60];
        for (int i = 0; i < 60; i++) items[i] = "Hizb " + (i + 1);
        new AlertDialog.Builder(this)
                .setTitle("Jump to hizb")
                .setItems(items, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        loadPage(firstPageForHizb(which + 1));
                    }
                })
                .show();
    }

    private void goToTypedPage() {
        String value = pageInput.getText().toString().trim();
        if (value.isEmpty()) return;
        try {
            loadPage(Integer.parseInt(value));
        } catch (NumberFormatException e) {
            // ignore
        }
    }

    private void loadPage(int page) {
        if (page < 1 || page > PAGE_COUNT || pageMeta[page - 1] == null) return;
        current = page;
        final int[] m = pageMeta[page - 1];

        pageText.setText(pageTexts[page - 1]);
        pageText.setTextSize(zoom);
        title.setText("Page " + page);
        pageInput.setText(String.valueOf(page));

        String surahText = surahNameEn[m[2] - 1];
        if (m[4] != m[2]) {
            surahText += "  \u2192  " + surahNameEn[m[4] - 1];
        }
        status.setText("Juz " + m[0] + "   \u2022   Hizb " + m[1] + "   \u2022   " + surahText);

        btnJuz.setText("Juz " + m[0]);
        btnHizb.setText("Hizb " + m[1]);

        if (autoRecite) {
            handleAudio();
        }
    }

    private void changeZoom(int delta) {
        zoom = Math.max(16, Math.min(40, zoom + delta));
        pageText.setTextSize(zoom);
        prefs.edit().putInt("zoom", zoom).apply();
    }

    private void applyTheme() {
        int bg = THEME_BG[theme];
        int panel = THEME_PANEL[theme];
        int text = THEME_TEXT[theme];
        int muted = THEME_MUTED[theme];
        int buttonBg = THEME_BUTTON_BG[theme];

        root.setBackgroundColor(bg);
        toolbar.setBackgroundColor(panel);
        controls.setBackgroundColor(bg);
        pageText.setTextColor(text);
        pageText.setBackgroundColor(THEME_PAGE[theme]);
        title.setTextColor(text);
        status.setTextColor(muted);
        textLabel.setTextColor(muted);
        pageInput.setBackgroundColor(THEME_INPUT[theme]);
        pageInput.setTextColor(text);
        getWindow().setStatusBarColor(panel);
        int vis = getWindow().getDecorView().getSystemUiVisibility();
        if (theme >= 1) {
            vis |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        } else {
            vis &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(vis);

        int[] ids = {
                R.id.btnBack, R.id.btnPrev, R.id.btnGo, R.id.btnNext,
                R.id.btnZoomIn, R.id.btnZoomOut, R.id.btnAuto, R.id.btnPlay,
                R.id.btnJuz, R.id.btnHizb
        };
        for (int id : ids) {
            View v = findViewById(id);
            if (v instanceof Button) {
                Button b = (Button) v;
                b.setTextColor(text);
                b.setBackgroundColor(buttonBg);
            }
        }
        btnTheme.setTextColor(text);
        btnTheme.setBackgroundColor(buttonBg);
    }

    private void handleAudio() {
        if (current < 1 || current > PAGE_COUNT || pageMeta[current - 1] == null) return;
        int[] m = pageMeta[current - 1];
        int surah = m[2];
        if (player != null && audioSurah == surah) {
            if (!player.isPlaying()) {
                player.start();
                btnPlay.setText("Pause");
            }
            return;
        }
        startAudio(surah, m[3]);
    }

    private void startAudio(final int surah, final int startAyah) {
        releaseAudio();
        player = new MediaPlayer();
        player.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build());
        player.setOnPreparedListener(new MediaPlayer.OnPreparedListener() {
            @Override
            public void onPrepared(MediaPlayer mp) {
                if (mp != ReaderActivity.this.player) return;
                int count = ayahCounts[surah - 1];
                int target = (int) (mp.getDuration() * (double) (startAyah - 1) / Math.max(1, count));
                try {
                    mp.seekTo(target);
                } catch (Exception ignored) {
                    // start from the beginning if the seek is not possible
                }
                mp.start();
                btnPlay.setText("Pause");
                status.setText("Reciting " + surahNameEn[surah - 1]);
            }
        });
        player.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
            @Override
            public void onCompletion(MediaPlayer mp) {
                if (mp != ReaderActivity.this.player) return;
                releaseAudio();
                btnPlay.setText("Play");
                status.setText("Recitation finished");
            }
        });
        player.setOnErrorListener(new MediaPlayer.OnErrorListener() {
            @Override
            public boolean onError(MediaPlayer mp, int what, int extra) {
                if (mp != ReaderActivity.this.player) return true;
                final int failedSurah = surah;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        releaseAudio();
                        btnPlay.setText("Play");
                        Toast.makeText(ReaderActivity.this, "Could not play this surah", Toast.LENGTH_SHORT).show();
                        status.setText("Surah " + failedSurah);
                    }
                });
                return true;
            }
        });

        final String url = String.format(Locale.US, AUDIO_BASE, surah);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    player.setDataSource(url);
                    player.prepareAsync();
                } catch (Exception e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            releaseAudio();
                            btnPlay.setText("Play");
                            Toast.makeText(ReaderActivity.this, "Could not play this surah", Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        }).start();
    }

    private void releaseAudio() {
        if (player != null) {
            try {
                player.release();
            } catch (Exception ignored) {
            }
            player = null;
        }
        audioSurah = -1;
    }

    @Override
    protected void onDestroy() {
        releaseAudio();
        super.onDestroy();
    }
}