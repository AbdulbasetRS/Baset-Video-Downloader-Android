package com.abdulbaset.basetvideodownloader;

import android.content.Context;
import android.content.SharedPreferences;

import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;

/**
 * The yt-dlp engine, checked against the file that is really installed.
 *
 * youtubedl-android decides whether to update by comparing the latest GitHub tag with a value
 * it keeps in preferences, and its version() reports that preference too. Neither says anything
 * about the binary on disk: once the installed binary is lost or restored to the bundled one
 * while the preference still holds the latest tag, the library answers "already up to date"
 * forever and the app keeps running the bundled engine while showing the new version.
 * So this class always asks the binary itself.
 */
public final class EngineManager {

    private static final String PREFS = "bvd_prefs";
    private static final String KEY_INSTALLED = "engine_installed_version";
    private static final String KEY_REAL = "engine_real_version";
    private static final String KEY_ERROR = "engine_last_error";
    private static final String LATEST_API =
            "https://api.github.com/repos/yt-dlp/yt-dlp/releases/latest";
    private static final String DOWNLOAD_BASE =
            "https://github.com/yt-dlp/yt-dlp/releases/download/";

    public interface Progress {
        void onStage(String stage);
    }

    /** What the app knows about the engine, without trusting a stored version label. */
    public static final class State {
        public final String realVersion;
        public final String installedVersion;
        public final String lastError;
        public final boolean stale;

        State(String realVersion, String installedVersion, String lastError, boolean stale) {
            this.realVersion = realVersion;
            this.installedVersion = installedVersion;
            this.lastError = lastError;
            this.stale = stale;
        }

        /** True only when a version was actually read from the binary. */
        public boolean knowsVersion() {
            return realVersion != null && !realVersion.trim().isEmpty();
        }
    }

    /** Pure decision, so it can be tested without a device. */
    public static State evaluate(String realVersion, String installedVersion, String lastError) {
        String real = realVersion == null ? null : realVersion.trim();
        if (real != null && real.isEmpty()) real = null;
        String installed = installedVersion == null ? null : installedVersion.trim();
        if (installed != null && installed.isEmpty()) installed = null;
        boolean stale = real == null || installed == null || !real.equals(installed);
        return new State(real, installed, lastError, stale);
    }

    /** The first yt-dlp version line in the output, or null when there is none. */
    public static String pickVersion(String output) {
        if (output == null) return null;
        for (String line : output.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.matches("\\d{4}\\.\\d{2}\\.\\d{2}.*")) {
                return trimmed;
            }
        }
        return null;
    }

    private final Context app;

    public EngineManager(Context context) {
        this.app = context.getApplicationContext();
    }

    private SharedPreferences prefs() {
        return app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public String installedVersion() {
        return prefs().getString(KEY_INSTALLED, null);
    }

    public String lastError() {
        return prefs().getString(KEY_ERROR, null);
    }

    /** The version the binary reports right now, or null when it could not be read. */
    public String probeVersion() {
        try {
            YoutubeDL.getInstance().init(app);
            YoutubeDLRequest request = new YoutubeDLRequest(new ArrayList<String>());
            request.addOption("--version");
            YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, null);
            if (response.getExitCode() != 0) return null;
            return pickVersion(response.getOut());
        } catch (Exception e) {
            return null;
        }
    }

    /** Reads the binary and records what it says. */
    public State refresh() {
        String real = probeVersion();
        State state = evaluate(real, installedVersion(), lastError());
        prefs().edit().putString(KEY_REAL, real).apply();
        return state;
    }

    public State state() {
        return evaluate(prefs().getString(KEY_REAL, null), installedVersion(), lastError());
    }

    /**
     * Makes the installed binary current. Returns the state afterwards; on failure the old
     * engine is left in place and lastError says why.
     */
    public State ensureCurrent(Progress progress) {
        State before = refresh();
        if (!before.stale) return before;
        if (progress != null) progress.onStage("preparing");
        String error = installLatest();
        State after = refresh();
        prefs().edit().putString(KEY_ERROR, error).apply();
        return evaluate(after.realVersion, installedVersion(), error);
    }

    /** Downloads the latest yt-dlp over the installed one and verifies it by running it. */
    private String installLatest() {
        File target = new File(new File(new File(app.getNoBackupFilesDir(), "youtubedl-android"), "yt-dlp"), "yt-dlp");
        File backup = new File(app.getCacheDir(), "yt-dlp.backup");
        File download = new File(app.getCacheDir(), "yt-dlp.new");
        String tag = null;
        try {
            tag = latestTag();
            if (tag == null) return app.getString(R.string.engine_err_no_tag);
            downloadFile(DOWNLOAD_BASE + tag + "/yt-dlp", download);
            if (!download.isFile() || download.length() < 1024L * 1024L) {
                //noinspection ResultOfMethodCallIgnored
                download.delete();
                return app.getString(R.string.engine_err_download);
            }
            File dir = target.getParentFile();
            if (dir != null && !dir.exists() && !dir.mkdirs()) {
                return app.getString(R.string.engine_err_dir);
            }
            if (target.isFile()) {
                copy(target, backup);
            }
            copy(download, target);
            String real = probeVersion();
            if (real != null && real.startsWith(tag)) {
                prefs().edit().putString(KEY_INSTALLED, real).apply();
                //noinspection ResultOfMethodCallIgnored
                backup.delete();
                //noinspection ResultOfMethodCallIgnored
                download.delete();
                return null;
            }
            // the new file did not run: put the old engine back so the app keeps working
            if (backup.isFile()) {
                copy(backup, target);
                //noinspection ResultOfMethodCallIgnored
                backup.delete();
            } else {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
                try {
                    YoutubeDL.getInstance().init(app);
                } catch (Exception ignored) {
                }
            }
            return app.getString(R.string.engine_err_verify, String.valueOf(real), tag);
        } catch (Exception e) {
            if (backup.isFile()) {
                try {
                    copy(backup, target);
                    //noinspection ResultOfMethodCallIgnored
                    backup.delete();
                } catch (Exception ignored) {
                }
            }
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return app.getString(R.string.engine_err_generic, message);
        } finally {
            //noinspection ResultOfMethodCallIgnored
            download.delete();
        }
    }

    private String latestTag() throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(LATEST_API).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(20000);
            connection.setRequestProperty("Accept", "application/vnd.github+json");
            connection.setRequestProperty("User-Agent", "BasetVideoDownloader");
            if (connection.getResponseCode() != 200) return null;
            StringBuilder sb = new StringBuilder();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    sb.append(new String(buffer, 0, read, "UTF-8"));
                    if (sb.length() > 200000) break;
                }
            }
            String tag = new JSONObject(sb.toString()).optString("tag_name", null);
            return tag == null || tag.trim().isEmpty() ? null : tag.trim();
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void downloadFile(String url, File target) throws Exception {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            connection.setInstanceFollowRedirects(true);
            connection.setRequestProperty("User-Agent", "BasetVideoDownloader");
            if (connection.getResponseCode() != 200) {
                throw new Exception("HTTP " + connection.getResponseCode());
            }
            try (InputStream in = connection.getInputStream();
                 OutputStream out = new FileOutputStream(target)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
            }
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    private static void copy(File source, File target) throws Exception {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }
}
