# Prayer Times (Android)

A small offline-capable prayer app: location (GPS/network or manual coordinates),
the five daily prayers, an adhan at each prayer, a full Qur'an recitation
browser, and a page-by-page Quran reader. Built with the Android SDK
build-tools directly (no Gradle).

## Features

- **Location** — GPS/network fix or manual decimal-degree coordinates, stored in
  the app. Falls back to the last known location.
- **Prayer times** — Fajr, sunrise, Dhuhr, Asr, sunset, Maghrib, Isha, calculated
  on-device with the PrayTimes algorithm (no network needed). Calculation method,
  Asr rule (Standard/Hanafi), high-latitude rule and Imsak offset are configurable.
- **Adhan** — one bundled recording per prayer (`assets/athan/fajr.mp3` … `isha.mp3`)
  played from a foreground service at the scheduled time, with a persistent
  notification and a Stop action.
- **Qur'an after the adhan** — optional; plays Surah al-Fatihah streamed from
  `server13.mp3quran.net/jhn` (Abdullah Al-Johany) when the adhan ends.
- **Qur'an recitation** — browse all 114 surahs and stream them (Abdullah
  Al-Johany) with play/pause and a seek bar, or tap "Full Quran" to play all
  114 surahs in order, moving to the next one automatically. Internet is used
  only for this audio.
- **Quran reader** — read all 604 mushaf pages page by page (Uthmani text in
  Amiri), with zoom, Juz/Hizb jump menus, three colour themes, a page-number
  jump, and optional auto recitation of the current surah. The text is bundled
  offline; recitation is streamed from mp3quran.net (Abdullah Al-Johany).
- **Scheduling** — exact alarms when the OS allows them, otherwise allow-while-idle
  alarms; re-armed on app open, settings change and device boot. Exact-alarm
  settings can be enabled from Settings → app notification/alarm settings.
- **Adhan preview** — play the next prayer's recording from the main screen.

## Build

Requirements: JDK 17+ (built with 25), Android SDK platform 34 and build-tools 35.0.0.

```bash
cd prayer-app
export ANDROID_HOME=/path/to/android-sdk
./build.sh
```

Output: `dist/prayer-times.apk` (about 9 MB, signed with a generated debug key).
The build script creates `debug.keystore` on first run; keep it if you want
rebuilds to keep the same signature (otherwise uninstall before installing a
new build).

If the SDK lives elsewhere, pass it explicitly:

```bash
ANDROID_HOME=$HOME/Android/Sdk ./build.sh
```

The build uses `aapt2 compile/link`, `javac`, `d8`, `zipalign` and `apksigner`.

## Install / test

```bash
adb install -r dist/prayer-times.apk
```

The APK is minSdk 26, targetSdk 34. On Android 13+ grant notifications; on
Android 12+ you can allow exact alarms (Settings → Apps → Prayer Times →
Alarms & reminders → Allow) for on-time adhan.

On first run choose “Use my location” or “Enter location manually”.

## Audio credits

The five adhan recordings are from **“Adhan Recordings from Doha, Qatar”**
(Internet Archive, item `adhan.recordings.from.doha.qatar`), released under
**Public Domain Mark 1.0**. They were converted to mono 96 kb/s MP3 for the app.

Qur'an recitation is streamed from `server13.mp3quran.net/jhn` (Abdullah
Al-Johany); no audio files are bundled for it. The app does not use the internet
for prayer times.

Reader text and metadata are derived from the **Quran Core Dataset** by
Mirza Iqbal (CC BY 4.0, https://github.com/mjmirza/quran-dataset), which is
built on Tanzil Uthmani text and structure (CC BY 3.0, https://tanzil.net);
see `assets/quran/NOTICE.txt`. The reader font is **Amiri Regular** (SIL Open
Font License 1.1, https://github.com/aliftype/amiri).

## Verification

The Java calculation was cross-checked against the `praytimes` Python package
2.3.2 for four methods (MWL, ISNA, Egypt, Karachi) × three high-latitude modes
× three locations (Cairo, London, Makkah) and three dates; all 96 time sets match
to 0.0001 hours. The APK was built and verified with `aapt2` (package, SDK levels,
permissions, launch activity) and `apksigner` (v2/v3 signature).

Exercise on an emulator (API 34, final APK): installed and launched; entered a
manual location (Makkah) and saw the five times and next-prayer card; previewed
an adhan (bundled MP3 started); opened the Qur'an screen and streamed Surah
al-Fatihah (seek bar advanced). Finally set the emulator clock to just before
Isha: the exact alarm fired, `AlarmReceiver` started `PrayerService`, the service
went foreground (type 2 / mediaPlayback) with an "Adhan — Isha" notification,
and after the recording finished the notification changed to "Qur'an / Surah
al-Fatihah". This is what covers the alarm → receiver → service → notification
path; the remaining untested part is audio output on physical hardware (the
emulator's audio was not listened to). The Qur'an screen was exercised with
this build: "Full Quran" started al-Faatiha, advanced automatically to
al-Baqara (2/114) with the reciter label and the per-surah timer, and played.
The reader was exercised too: page 1 (al-Faatiha) → Next (al-Baqara) → typed
page 582 (al-Naba, Juz 30 / Hizb 59), the "Juz 30" jump, auto recite switching
to the current surah ("Reciting The Announcement"), zoom, and the
Night/Sepia/Light themes (status-bar icons adapt to light themes).
