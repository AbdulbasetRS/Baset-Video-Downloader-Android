[![Total downloads](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fcdn.jsdelivr.net%2Fgh%2FAbdulbasetRS%2FBaset-Video-Downloader-Android%40main%2Fstats.json&query=%24.total_downloads&label=total%20downloads&suffix=%20downloads&color=blue)](https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android/releases)
[![Latest release downloads](https://img.shields.io/badge/dynamic/json?url=https%3A%2F%2Fapi.github.com%2Frepos%2FAbdulbasetRS%2FBaset-Video-Downloader-Android%2Freleases%2Flatest&query=%24.assets%5B0%5D.download_count&label=latest%20release%20downloads&suffix=%20downloads&color=blue)](https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android/releases/latest)
[![Stars](https://img.shields.io/github/stars/AbdulbasetRS/Baset-Video-Downloader-Android)](https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android/stargazers)
[![Forks](https://img.shields.io/github/forks/AbdulbasetRS/Baset-Video-Downloader-Android)](https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android/network/members)
[![Licence](https://img.shields.io/github/license/AbdulbasetRS/Baset-Video-Downloader-Android)](LICENSE)
[![Release](https://img.shields.io/github/v/release/AbdulbasetRS/Baset-Video-Downloader-Android)](https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android/releases/latest)

## الحالة / Status

| الشارة | معناها |
| --- | --- |
| total downloads | مجموع تحميلات كل الإصدارات، متسجّل في `stats.json` وبيتحدّث مع كل إصدار جديد |
| latest release downloads | تحميلات ملفات أحدث إصدار بس، بيتحدث مباشرة من GitHub |
| stars / forks | عدد النجوم والنسخ المتفرعة من الريبو |
| licence | الترخيص اللي المشروع بيستخدمه (MIT) |
| release | رقم أحدث إصدار منشور |

الشارات مباشرة ومش أرقام مكتوبة بإيد: النجوم والفوركس والترخيص والإصدار بيتقروا من GitHub لحظيًا، وإجمالي التحميلات مجموع محسوب في `stats.json` جوه الريبو وبيتحدّث مع كل إصدار جديد.

--- | --- |
| total downloads | مجموع مرات تحميل كل ملفات الإصدارات |
| latest release downloads | مرات تحميل ملفات أحدث إصدار بس |
| stars / forks | عدد اللي عملوا نجمة للريبو وعدد النسخ المتفرعة منه |
| licence | الترخيص اللي المشروع بيستخدمه (MIT) |
| release | رقم أحدث إصدار منشور |

الشارات دي مباشرة من GitHub، بتتحدث لوحدها ومش أرقام مكتوبة بإيد.

---

## بالعربي

تطبيق أندرويد لتحميل الفيديوهات من يوتيوب وإنستجرام وفيسبوك وتيك توك وX. تلصق اللينك، تختار الجودة أو الصوت بس، والملف بيتحفظ في الجاليري على طول.

### التحميل

من صفحة [الإصدارات](../../releases/latest): نزّل ملف `BasetVideoDownloader-1.6.0-arm64.apk`.

### التنصيب

1. نزّل الـAPK على التليفون.
2. افتحه من الإشعار أو من مجلد Download.
3. لو ظهرت رسالة إن التثبيت من مصدر غير معروف ممنوع، اضغط Settings وفعّل السماح للبرنامج اللي بتفتح منه الملف.
4. اضغط Install، وبعدها افتح التطبيق.

التطبيق مش على Google Play، فالتحديثات بتتم بنفس الطريقة، والملف الجديد بيتثبت فوق القديم من غير ما يمسح التطبيق أو السجل. التطبيق لمعمارية arm64 بس.

### البناء

JDK 17، Android SDK 35، Gradle 8.9:

```
ANDROID_HOME=<sdk> \
BVD_KS=<keystore.jks> BVD_KS_PASS=<password> \
BVD_KEY_ALIAS=basetvideodownloader BVD_KEY_PASS=<password> \
gradle assembleRelease
```

**مهم:** لازم تستخدم نفس الـkeystore في كل بناء، وإلا أندرويد هيرفض تثبيت التحديث فوق النسخة المتثبتة. مفتاح التوقيع مش موجود في الريبو ومينفعش يتضاف.

### الترخيص

MIT — شوف [LICENSE](LICENSE).

---

## English

An Android app that downloads video or audio from a link: YouTube, Instagram, Facebook, TikTok and X. Paste a link, pick MP4 (best / 1080p / 720p / 480p / 360p) or MP3, and the file lands in your gallery straight away.

- Package `com.abdulbaset.basetvideodownloader`, Android 7.0+ (minSdk 24), arm64-v8a
- Engine: [youtubedl-android](https://github.com/yausername/youtubedl-android) 0.18.1 (yt-dlp + ffmpeg + quickjs, bundled in the APK)
- The app updates yt-dlp itself on first launch and from settings, so a stale extractor can be fixed without shipping a new APK
- Output prefers H.264 + AAC on every site, Instagram included, so the file usually never needs converting and is left exactly as downloaded; Instagram, which only serves VP9, is converted with the bundled ffmpeg at the same resolution and frame rate so it plays in any gallery or chat app. The decision is made from the codec tags in the file itself plus yt-dlp's own report, and it fails safe: an Instagram file is converted unless both signals confirm H.264 and AAC.
- The engine is checked against the binary that is actually installed, never against a stored version label: a stale or missing engine is refreshed before the first download, and the home screen shows a banner with a retry when it cannot be brought up to date
- Optional `cookies.txt` import (in Settings) for sites that demand a login
- Arabic and English UI with per-app locales, RTL, Material 3 with light, dark and system themes
- Videos save to `Movies/Baset Video Downloader`, audio to `Music/Baset Video Downloader`, or to any folder you pick in settings
- About screen with the developer, the repository, the licence, an update check and links
- History with paging, open and delete per entry

### Download

Grab the APK from [Releases](../../releases/latest). Sideload only: not on Google Play.

### Install

Open the APK, allow install from unknown sources for the app you open it from, then Install. Updates install over the old version and keep your history.

### Build

JDK 17, Android SDK 35, Gradle 8.9:

```
ANDROID_HOME=<sdk> \
BVD_KS=<keystore.jks> BVD_KS_PASS=<password> \
BVD_KEY_ALIAS=basetvideodownloader BVD_KEY_PASS=<password> \
gradle assembleRelease
```

The release keystore is not in this repo and never should be. Reuse the same keystore for every build or Android will refuse to install an update over the installed app.

### Source layout

```
app/src/main/java/com/abdulbaset/basetvideodownloader/
  MainActivity.java   UI, menu, history, paging, delete, engine update
  Downloader.java     yt-dlp request, format selection, H.264/AAC conversion, save + verification
  OutputFinder.java   finds the file a single run produced
  HistoryStore.java   last 50 downloads in SharedPreferences
  CookieStore.java    the imported cookies.txt, shown and managed in Settings
  SettingsActivity.java / AboutActivity.java / SaveLocation.java / AppPrefs.java / BvdApp.java
app/src/main/res/     Arabic + English strings, Material 3 theme (light + night), layouts, icons
app/src/test/java/.../ScreenshotTest.java, OutputFinderTest.java
```

### Tests

`gradle testDebugUnitTest` runs the output-finder unit tests and renders the real screens to PNGs with Robolectric (no device or emulator needed).

### Licence

MIT. See [LICENSE](LICENSE).
