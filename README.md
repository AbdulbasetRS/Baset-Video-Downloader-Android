# Baset Video Downloader - Android

Android app that downloads video or audio from a link: YouTube, Instagram, Facebook, TikTok, X/Twitter.
Paste a link, pick MP4 (best / 1080p / 720p / 480p / 360p) or MP3, the file lands in
`Download/Baset Video Downloader/` and shows up in the app history.

- Package `com.abdulbaset.basetvideodownloader`, Android 7.0+ (minSdk 24), arm64-v8a
- Engine: [youtubedl-android](https://github.com/yausername/youtubedl-android) 0.18.1
  (yt-dlp + ffmpeg + quickjs, all bundled in the APK)
- The app updates yt-dlp itself on first launch and from the overflow menu, so a stale
  extractor can be fixed without shipping a new APK
- Optional `cookies.txt` import for sites that demand a login
- Arabic and English UI with per-app locales, RTL, Material 3 with light, dark and system themes
- About screen with the developer, the repository, the licence, an update check and links

## Download

Grab the APK from [Releases](../../releases/latest). Sideload only: not on Google Play.

## Build

JDK 17, Android SDK 35, Gradle 8.9:

```
ANDROID_HOME=<sdk> \
BVD_KS=<keystore.jks> BVD_KS_PASS=<password> \
BVD_KEY_ALIAS=basetvideodownloader BVD_KEY_PASS=<password> \
gradle assembleRelease
```

The release keystore is not in this repo (and never should be). Reuse the same keystore for
every build or Android will refuse to install an update over the installed app.

## Source layout

```
app/src/main/java/com/abdulbaset/basetvideodownloader/
  MainActivity.java   UI, menu, cookies import, history, engine update
  Downloader.java     yt-dlp request, format selection, MediaStore publish
  HistoryStore.java   last 50 downloads in SharedPreferences
app/src/main/res/     Arabic strings, Material 3 theme (light + night), layouts, icons
app/src/test/java/.../ScreenshotTest.java   Robolectric native-graphics screenshots
```

## Tests

`gradle testDebugUnitTest --tests '*ScreenshotTest*'` renders the real screens to PNGs
(no device or emulator needed) into `/workspace/bvd/shots`.
