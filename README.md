Baset Video Downloader - Android app (source + build notes)
===========================================================

APK:      BasetVideoDownloader-1.0.0-arm64.apk
package:  com.abdulbaset.basetvideodownloader
version:  1.0.0 (versionCode 1)
minSdk 24, targetSdk 35, ABI: arm64-v8a only
Engine:   youtubedl-android 0.18.1 (yt-dlp) + ffmpeg module, from Maven Central
          (io.github.junkfood02.youtubedl-android)

SIGNING - IMPORTANT
-------------------
Keystore: keystore/bvd-release.jks   (PKCS12, alias "basetvideodownloader")
Password: keystore/ks_pass.txt  AND  in the Instinct vault as the login
          "Baset Video Downloader - Android release keystore".
Every future build MUST reuse this keystore and alias, otherwise Android
refuses to install the update over the installed app ("app not installed").
Certificate SHA-256: 49674ca4d53f9b45df2c24a0520b22812f49b31ee87471383c8a70df1a971000
Validity: 30 years (until ~2056).

HOW TO REBUILD (linux, no Android Studio needed)
------------------------------------------------
1. JDK 17, Android command-line tools, SDK platform 35 + build-tools 35.0.0,
   Gradle 8.9.
2. Project sources: bvd-android-project.tar.gz (or the /tmp/bvd tree).
3. Env: ANDROID_HOME=<sdk>, BVD_KS=<path to bvd-release.jks>,
   BVD_KS_PASS=<password>, BVD_KEY_ALIAS=basetvideodownloader, BVD_KEY_PASS=<same>
4. gradle assembleRelease
   Output: app/build/outputs/apk/release/app-release.apk

WHAT IS IN THE APK
------------------
lib/arm64-v8a/libpython.zip.so   14.3 MB  python runtime (unzipped on first run)
lib/arm64-v8a/libffmpeg.zip.so   35.6 MB  ffmpeg/ffprobe (unzipped on first run)
lib/arm64-v8a/libqjs.so          0.9 MB   quickjs (yt-dlp js challenge solver)
res/raw/ytdlp                    3.1 MB   yt-dlp python zipapp
classes.dex                      7.3 MB   app + androidx + jackson

APP BEHAVIOUR
-------------
- Paste a link (or Share->Baset Video Downloader from another app).
- Choose MP4 (best / 1080p / 720p / 480p / 360p) or MP3.
- Progress bar + ETA, then the file is copied to
  Download/Baset Video Downloader/ in public storage (MediaStore on Android 10+).
- History list of the last 50 downloads, tap to open.
- Arabic UI.

DOWNLOADS
---------
Release APK (arm64-v8a, Android 7.0+):
  https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android/releases/latest
Sideload only: not on Google Play. Install with "allow install from unknown sources".

SOURCE LAYOUT
-------------
app/src/main/java/com/abdulbaset/basetvideodownloader/
  MainActivity.java   UI, permissions, history list
  Downloader.java     yt-dlp request, format selection, publish to Downloads
  HistoryStore.java   last 50 downloads in SharedPreferences
app/src/main/res/     Arabic strings, layout, launcher icons
