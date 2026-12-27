package com.abdulbaset.basetvideodownloader;

import static org.junit.Assert.assertNotNull;
import static org.robolectric.Shadows.shadowOf;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;

@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = 34, qualifiers = "ar-rEG-w411dp-h891dp-xxhdpi")
public class ScreenshotTest {

    private static int width(Activity activity) {
        return activity.getResources().getDisplayMetrics().widthPixels;
    }

    private static int height(Activity activity) {
        return activity.getResources().getDisplayMetrics().heightPixels;
    }
    private static final String OUT_DIR = "/workspace/bvd/shots";

    @Before
    public void setUp() {
        new File(OUT_DIR).mkdirs();
    }

    private MainActivity launch() {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true).apply();
        ActivityController<MainActivity> controller = Robolectric.buildActivity(MainActivity.class).setup();
        return controller.get();
    }

    private void capture(Activity activity, String name) throws Exception {
        // let label float, progress and card animations settle before drawing
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(3));
        final int w = width(activity);
        final int h = height(activity);
        View decor = activity.getWindow().getDecorView();
        decor.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY));
        decor.layout(0, 0, w, h);
        decor.getViewTreeObserver().dispatchOnGlobalLayout();
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2));
        Bitmap bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        decor.draw(canvas);
        File out = new File(OUT_DIR, name);
        try (OutputStream os = new FileOutputStream(out)) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, os);
        }
        System.out.println("WROTE " + out.getAbsolutePath() + " " + out.length() + " bytes");
    }

    @Test
    public void home_empty() throws Exception {
        MainActivity activity = launch();
        capture(activity, "shot_1_home.png");
    }

    @Test
    public void downloading_progress() throws Exception {
        MainActivity activity = launch();
        com.google.android.material.textfield.TextInputEditText url = activity.findViewById(R.id.urlInput);
        url.setText("https://www.youtube.com/watch?v=aqz-KE-bpKQ");
        activity.onStage("download");
        activity.onProgress(42f, 95L);
        capture(activity, "shot_2_progress.png");
    }

    @Test
    public void converting_stage() throws Exception {
        MainActivity activity = launch();
        com.google.android.material.textfield.TextInputEditText url = activity.findViewById(R.id.urlInput);
        url.setText("https://www.instagram.com/p/DhDdbM6Rbt3/");
        activity.onStage("converting");
        activity.onProgress(37f, -1L);
        capture(activity, "shot_13_converting.png");
    }

    @Test
    public void error_full_log() throws Exception {
        MainActivity activity = launch();
        com.google.android.material.textfield.TextInputEditText url = activity.findViewById(R.id.urlInput);
        url.setText("https://www.instagram.com/p/DhDdbM6Rbt3/");
        String log = "exit code: 1\n"
                + "command: --no-playlist --no-mtime --no-part -o /data/user/0/com.abdulbaset.basetvideodownloader/files/work/bvd_%(title).80s.%(ext)s -f bv*+ba/b --merge-output-format mp4 https://www.instagram.com/p/DhDdbM6Rbt3/\n\n"
                + "--- stderr ---\n"
                + "WARNING: Your yt-dlp version (2025.11.12) is older than 90 days!\n"
                + "WARNING: [Instagram] DhDdbM6Rbt3: General metadata extraction failed (some metadata might be missing).\n"
                + "WARNING: [Instagram] Main webpage is locked behind the login page. Retrying with embed webpage (some metadata might be missing).\n"
                + "ERROR: [Instagram] DhDdbM6Rbt3: Requested content is not available, rate-limit reached or login required. Use --cookies-from-browser or --cookies for the authentication. See https://github.com/yt-dlp/yt-dlp/wiki/FAQ#how-do-i-pass-cookies-to-yt-dlp for how to manually pass cookies\n";
        activity.onFailed("Requested content is not available, rate-limit reached or login required.", log, false);
        capture(activity, "shot_3_error.png");
    }

    @Test
    @Config(sdk = 34, qualifiers = "ar-rEG-w411dp-h891dp-night-xxhdpi")
    public void history_dark() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        long now = System.currentTimeMillis();
        HistoryStore.clear(app);
        HistoryStore.add(app, new HistoryStore.Item(
                "Baset Video Downloader - شرح البرنامج.mp4", "content://media/external/downloads/1",
                "1080p MP4", "1080p", 48L * 1024 * 1024, now - 3600_000L));
        HistoryStore.add(app, new HistoryStore.Item(
                "أغنية هادية.mp3", "content://media/external/downloads/2",
                "MP3 audio", "mp3", 4L * 1024 * 1024 + 512 * 1024, now - 26 * 3600_000L));
        HistoryStore.add(app, new HistoryStore.Item(
                "instagram_reel.mp4", "content://media/external/downloads/3",
                "best MP4", "best", 12L * 1024 * 1024, now - 50 * 3600_000L));
        MainActivity activity = launch();
        capture(activity, "shot_4_history_dark.png");
    }

    @Test
    public void settings_screen() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true).apply();
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        capture(controller.get(), "shot_5_settings.png");
    }

    @Test
    public void settings_with_cookies() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true)
                .putString("cookies_source", "instagram-cookies.txt").apply();
        java.io.File file = CookieStore.file(app);
        try (java.io.OutputStream out = new java.io.FileOutputStream(file)) {
            out.write(("# Netscape HTTP Cookie File\n.instagram.com\tTRUE\t/\tTRUE\t1800000000\tsessionid\tabc\n").getBytes("UTF-8"));
        }
        ActivityController<SettingsActivity> controller = Robolectric.buildActivity(SettingsActivity.class).setup();
        capture(controller.get(), "shot_12_settings_cookies.png");
    }

    @Test
    public void engine_banner_old_version() throws Exception {
        MainActivity activity = launch();
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(4));
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putString("engine_real_version", "2025.11.12")
                .putString("engine_installed_version", "2026.12.12")
                .remove("engine_last_error").apply();
        activity.renderEngineBanner();
        capture(activity, "shot_14_engine_banner.png");
    }

    @Test
    public void instagram_blocked_error() throws Exception {
        MainActivity activity = launch();
        com.google.android.material.textfield.TextInputEditText url = activity.findViewById(R.id.urlInput);
        url.setText("https://www.instagram.com/p/DhDdbM6Rbt3/");
        String log = "WARNING: [Instagram] Main webpage is locked behind the login page. Retrying with embed webpage\n"
                + "ERROR: [Instagram] DhDdbM6Rbt3: Requested content is not available, rate-limit reached or login required. Use --cookies-from-browser or --cookies for the authentication.";
        activity.onFailed(activity.getString(R.string.err_instagram_blocked), log, true);
        capture(activity, "shot_15_instagram_blocked.png");
    }

    @Test
    public void history_row_expanded() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        long now = System.currentTimeMillis();
        HistoryStore.clear(app);
        HistoryStore.add(app, new HistoryStore.Item(
                "Baset Video Downloader - شرح البرنامج.mp4", "content://media/external/video/media/1",
                "1080p MP4", 48L * 1024 * 1024, now - 3600_000L,
                125_000L, 1080, 1920, "gallery_video", "Baset Video Downloader", "1080p"));
        HistoryStore.add(app, new HistoryStore.Item(
                "أغنية هادية.mp3", "content://media/external/audio/media/2",
                "MP3 audio", "mp3", 4L * 1024 * 1024, now - 26 * 3600_000L));
        MainActivity activity = launch();
        android.widget.LinearLayout container = activity.findViewById(R.id.historyContainer);
        View detailed = container.getChildAt(1);
        assertNotNull(detailed);
        detailed.performClick();
        capture(activity, "shot_16_history_expanded.png");
    }

    @Test
    public void history_paged() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        HistoryStore.clear(app);
        long now = System.currentTimeMillis();
        String[] qualities = {"1080p MP4", "MP3 audio", "best MP4"};
        String[] codes = {"1080p", "mp3", "best"};
        for (int i = 1; i <= 23; i++) {
            HistoryStore.add(app, new HistoryStore.Item(
                    "video_" + i + ".mp4", "content://media/external/downloads/" + i,
                    qualities[i % 3], (i * 7L) * 1024 * 1024, now - i * 3600_000L,
                    0L, 0, 0, "", "", codes[i % 3]));
        }
        MainActivity activity = launch();
        capture(activity, "shot_6_history_paged.png");
    }

    @Test
    public void download_finished() throws Exception {
        MainActivity activity = launch();
        com.google.android.material.textfield.TextInputEditText url = activity.findViewById(R.id.urlInput);
        url.setText("https://www.instagram.com/p/DhDdbM6Rbt3/");
        activity.onStage("saving");
        activity.onFinished("DhDdbM6Rbt3.mp4", android.net.Uri.parse("content://media/external/video/media/42"),
                "أفضل جودة MP4", "best", 5_703_424L,
                "في معرض الصور — مجلد Baset Video Downloader",
                "gallery_video", "Baset Video Downloader", null, 29_250L, 1080, 1920);
        capture(activity, "shot_7_done.png");
    }

    @Test
    public void about_arabic() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true).apply();
        ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class).setup();
        capture(controller.get(), "shot_8_about_ar.png");
    }

    @Test
    @Config(sdk = 34, qualifiers = "en-rUS-w411dp-h891dp-xxhdpi")
    public void about_english() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true).apply();
        ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class).setup();
        capture(controller.get(), "shot_9_about_en.png");
    }

    @Test
    public void about_update_check_result() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true).apply();
        ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class).setup();
        AboutActivity activity = controller.get();
        android.widget.TextView result = activity.findViewById(R.id.updateResult);
        result.setText(activity.getString(R.string.about_update_available, "v1.4.0"));
        activity.findViewById(R.id.openReleaseButton).setVisibility(View.VISIBLE);
        capture(activity, "shot_10_update_check.png");
    }

    @Test
    public void about_links_scrolled() throws Exception {
        Context app = androidx.test.core.app.ApplicationProvider.getApplicationContext();
        app.getSharedPreferences("bvd_prefs", Context.MODE_PRIVATE).edit()
                .putBoolean("engine_first_update", true).apply();
        ActivityController<AboutActivity> controller = Robolectric.buildActivity(AboutActivity.class).setup();
        AboutActivity activity = controller.get();
        final androidx.core.widget.NestedScrollView scroll = activity.findViewById(R.id.aboutScroll);
        scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        shadowOf(android.os.Looper.getMainLooper()).idle();
        capture(activity, "shot_11_links.png");
    }
}
