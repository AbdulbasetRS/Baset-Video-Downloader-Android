package com.abdulbaset.basetvideodownloader;

import android.content.ContentValues;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

import kotlin.Unit;
import kotlin.jvm.functions.Function3;

/**
 * Wraps yt-dlp (youtubedl-android) plus ffmpeg: downloads one link into a temp
 * file, then copies it into the public Downloads folder.
 */
public class Downloader {

    public interface Listener {
        void onStage(String stage);

        void onProgress(float percent, long etaSeconds);

        void onFinished(String fileName, Uri uri, String quality, long sizeBytes, String saveRoute);

        void onFailed(String message, String fullLog);
    }

    public static final String SUBFOLDER = "Baset Video Downloader";

    public static final class Published {
        public final Uri uri;
        public final String route;

        Published(Uri uri, String route) {
            this.uri = uri;
            this.route = route;
        }
    }

    private final Context app;
    private final Listener listener;

    public Downloader(Context context, Listener listener) {
        this.app = context.getApplicationContext();
        this.listener = listener;
    }

    private String qualityLabel(int index) {
        switch (index) {
            case 1: return app.getString(R.string.quality_mp4_1080);
            case 2: return app.getString(R.string.quality_mp4_720);
            case 3: return app.getString(R.string.quality_mp4_480);
            case 4: return app.getString(R.string.quality_mp4_360);
            case 5: return app.getString(R.string.quality_mp3);
            default: return app.getString(R.string.quality_mp4_best);
        }
    }

    private static String videoFormat(int index) {
        switch (index) {
            case 1: return "bv*[height<=1080]+ba/b[height<=1080]/b";
            case 2: return "bv*[height<=720]+ba/b[height<=720]/b";
            case 3: return "bv*[height<=480]+ba/b[height<=480]/b";
            case 4: return "bv*[height<=360]+ba/b[height<=360]/b";
            default: return "bv*+ba/b";
        }
    }

    /** Blocking. Call from a worker thread. */
    public void download(String url, int qualityIndex, File cookiesFile, Uri saveTree) {
        File workDir = null;
        boolean saveVerified = false;
        String fullLog = "";
        try {
            listener.onStage("prep");
            YoutubeDL.getInstance().init(app);
            FFmpeg.getInstance().init(app);

            // a fresh folder per run: a leftover file from an earlier download of the same
            // video can otherwise be picked up as this run's output, or block the merge
            File workRoot = new File(app.getExternalFilesDir(null), "work");
            sweepOldRuns(workRoot);
            workDir = new File(workRoot, "run-" + System.currentTimeMillis());
            if (!workDir.mkdirs() && !workDir.exists()) {
                throw new IOException(app.getString(R.string.err_temp_dir));
            }

            YoutubeDLRequest request = new YoutubeDLRequest(url);
            request.addOption("--no-playlist");
            request.addOption("--no-mtime");
            request.addOption("--no-part");
            request.addOption("-o", new File(workDir, "bvd_%(title).80s.%(ext)s").getAbsolutePath());
            if (cookiesFile != null && cookiesFile.isFile() && cookiesFile.length() > 0) {
                request.addOption("--cookies", cookiesFile.getAbsolutePath());
            }

            if (qualityIndex == 5) {
                request.addOption("-f", "ba/b");
                request.addOption("-x");
                request.addOption("--audio-format", "mp3");
                request.addOption("--audio-quality", "0");
            } else {
                request.addOption("-f", videoFormat(qualityIndex));
                request.addOption("--merge-output-format", "mp4");
            }

            listener.onStage("download");
            final long startedAt = System.currentTimeMillis() - 1000L;
            Function3<Float, Long, String, Unit> callback = new Function3<Float, Long, String, Unit>() {
                @Override
                public Unit invoke(Float percent, Long eta, String line) {
                    listener.onProgress(percent == null ? 0f : percent, eta == null ? 0L : eta);
                    return Unit.INSTANCE;
                }
            };

            YoutubeDLResponse response = YoutubeDL.getInstance().execute(request, null, callback);
            fullLog = buildLog(response);
            if (response.getExitCode() != 0) {
                listener.onFailed(lastErrorLine(response), fullLog);
                return;
            }

            listener.onStage("processing");
            File produced = OutputFinder.find(workDir, startedAt);
            if (produced == null || produced.length() == 0L) {
                listener.onFailed(app.getString(R.string.err_no_file),
                        fullLog + "\n\n--- work folder after the run ---\n" + listWorkDir(workDir));
                return;
            }

            final String fileName = OutputFinder.displayName(produced);
            final long size = produced.length();

            // The save is a separate step from the download: if it fails, say so and show why,
            // instead of reporting the (successful) yt-dlp log as if the download had failed.
            try {
                listener.onStage("saving");
                Published published = publish(produced, fileName, saveTree);
                saveVerified = true;
                listener.onFinished(fileName, published.uri, qualityLabel(qualityIndex), size, published.route);
            } catch (Exception saveError) {
                // the work folder is deliberately kept: it still holds the only copy of the file
                listener.onFailed(app.getString(R.string.err_save_failed, describe(saveError)),
                        fullLog + "\n\n--- save step failed ---\n" + stackTrace(saveError)
                                + "\n\n--- file kept for inspection ---\n" + workDir.getAbsolutePath());
            }
        } catch (Exception e) {
            listener.onFailed(describe(e),
                    fullLog.isEmpty() ? stackTrace(e) : fullLog + "\n\n--- app error ---\n" + stackTrace(e));
        } finally {
            if (workDir != null && saveVerified) {
                deleteChildren(workDir);
                File parent = workDir.getParentFile();
                //noinspection ResultOfMethodCallIgnored
                workDir.delete();
                if (parent != null) {
                    String[] rest = parent.list();
                    if (rest != null && rest.length == 0) {
                        //noinspection ResultOfMethodCallIgnored
                        parent.delete();
                    }
                }
            }
        }
    }

    private static String buildLog(YoutubeDLResponse response) {
        StringBuilder sb = new StringBuilder();
        sb.append("exit code: ").append(response.getExitCode()).append('\n');
        sb.append("command: ").append(joinCommand(response)).append("\n\n");
        String err = response.getErr();
        String out = response.getOut();
        if (err != null && !err.trim().isEmpty()) {
            sb.append("--- stderr ---\n").append(err.trim()).append('\n');
        }
        if (out != null && !out.trim().isEmpty()) {
            sb.append("\n--- stdout ---\n").append(out.trim()).append('\n');
        }
        return sb.toString();
    }

    private static String joinCommand(YoutubeDLResponse response) {
        StringBuilder sb = new StringBuilder();
        if (response.getCommand() != null) {
            for (Object part : response.getCommand()) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(part);
            }
        }
        return sb.toString();
    }

    private static String lastErrorLine(YoutubeDLResponse response) {
        String err = response.getErr();
        if (err == null || err.trim().isEmpty()) {
            return "exit code " + response.getExitCode();
        }
        String last = "";
        for (String line : err.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("ERROR:")) {
                last = trimmed.substring(6).trim();
            }
        }
        if (last.isEmpty()) {
            String[] lines = err.trim().split("\n");
            last = lines[lines.length - 1].trim();
        }
        if (last.length() > 300) last = last.substring(0, 300);
        return last;
    }

    private Published publish(File source, String fileName, Uri saveTree) throws IOException {
        String mime = mimeFor(fileName);
        if (saveTree != null) {
            Uri document = publishToTree(source, fileName, mime, saveTree);
            return new Published(document, app.getString(R.string.route_custom_folder));
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ContentValues values = new ContentValues();
            values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
            values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
            // Video and Audio rows belong under Movies and Music; a Video row pointing into
            // Download/ is not something every OEM MediaProvider keeps.
            String relativePath;
            if (mime.startsWith("video/")) {
                relativePath = Environment.DIRECTORY_MOVIES + "/" + SUBFOLDER;
            } else if (mime.startsWith("audio/")) {
                relativePath = Environment.DIRECTORY_MUSIC + "/" + SUBFOLDER;
            } else {
                relativePath = Environment.DIRECTORY_DOWNLOADS + "/" + SUBFOLDER;
            }
            values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
            values.put(MediaStore.MediaColumns.IS_PENDING, 1);
            // Insert into the collection that matches the media type. A row in the Downloads
            // collection has no media type, so gallery apps never index it as a video or a
            // track: they only see the file when the system scanner happens to add its own row
            // for the same path, and MediaProvider then reconciles the two rows and the entry
            // drops out of the gallery again. Video/Audio rows are stable.
            Uri collection;
            if (mime.startsWith("video/")) {
                collection = MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else if (mime.startsWith("audio/")) {
                collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            } else {
                collection = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
            }
            // a deleted file can leave a trashed row at the same path, and the insert then
            // fails or is ignored; clear the way first
            deleteRowsAt(collection, relativePath, fileName);
            Uri target = app.getContentResolver().insert(collection, values);
            if (target == null) {
                throw new IOException(app.getString(R.string.err_media_insert));
            }
            try {
                OutputStream out = app.getContentResolver().openOutputStream(target);
                if (out == null) {
                    throw new IOException(app.getString(R.string.err_media_write));
                }
                try (InputStream in = new FileInputStream(source)) {
                    copy(in, out);
                } finally {
                    out.close();
                }
                ContentValues done = new ContentValues();
                done.put(MediaStore.MediaColumns.IS_PENDING, 0);
                app.getContentResolver().update(target, done, null, null);

                // read the row back and confirm the file really is where the row says it is
                if (rowIsUsable(target, source.length())) {
                    return new Published(target, app.getString(R.string.route_media_store, relativePath));
                }
                // the provider accepted the row but not the file: drop the row, write plainly
                try {
                    app.getContentResolver().delete(target, null, null);
                } catch (Exception ignored) {
                }
                return publishLegacy(source, fileName, mime);
            } catch (IOException e) {
                // do not leave a half-written row behind in the Downloads collection
                try {
                    app.getContentResolver().delete(target, null, null);
                } catch (Exception ignored) {
                }
                throw e;
            }
        }

        return publishLegacy(source, fileName, mime);
    }

    /** Plain file write into the public Download folder, then ask the scanner to index it. */
    private Published publishLegacy(File source, String fileName, String mime) throws IOException {
        File dir = new File(Environment.getExternalStoragePublicDirectory(
                Environment.DIRECTORY_DOWNLOADS), SUBFOLDER);
        if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
            throw new IOException(app.getString(R.string.err_downloads_dir));
        }
        File dest = new File(dir, fileName);
        if (dest.exists() && !dest.delete()) {
            throw new IOException(app.getString(R.string.err_media_write));
        }
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            copy(in, out);
        }
        android.media.MediaScannerConnection.scanFile(app,
                new String[]{dest.getAbsolutePath()}, new String[]{mime}, null);
        if (!dest.exists() || dest.length() != source.length()) {
            throw new IOException(app.getString(R.string.err_media_write));
        }
        return new Published(Uri.fromFile(dest), app.getString(R.string.route_file_scan));
    }

    /** True when the row resolves to a file of the expected size. */
    private boolean rowIsUsable(Uri row, long expectedSize) {
        try (android.database.Cursor cursor = app.getContentResolver().query(row,
                new String[]{MediaStore.MediaColumns.DATA, MediaStore.MediaColumns.SIZE,
                        MediaStore.MediaColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor == null || !cursor.moveToFirst()) return false;
            String path = cursor.getString(0);
            long size = cursor.getLong(1);
            if (path == null || path.isEmpty()) return false;
            File file = new File(path);
            if (!file.exists()) return false;
            if (expectedSize > 0 && file.length() != expectedSize) return false;
            return size <= 0 || size == file.length();
        } catch (Exception e) {
            return false;
        }
    }

    /** Removes run folders left behind by earlier attempts, so they cannot pile up. */
    private static void sweepOldRuns(File workRoot) {
        File[] runs = workRoot == null ? null : workRoot.listFiles();
        if (runs == null) return;
        long cutoff = System.currentTimeMillis() - 24L * 3600L * 1000L;
        for (File run : runs) {
            if (run.isDirectory() && run.lastModified() < cutoff) {
                deleteChildren(run);
                //noinspection ResultOfMethodCallIgnored
                run.delete();
            }
        }
    }

    /**
     * Removes any MediaStore row already sitting at the same relative path and display name.
     * Deleting a file from the gallery can leave a trashed row behind, and an insert for the
     * same name then fails or is silently ignored.
     */
    private void deleteRowsAt(Uri collection, String relativePath, String displayName) {
        try {
            String selection = MediaStore.MediaColumns.RELATIVE_PATH + "=? AND "
                    + MediaStore.MediaColumns.DISPLAY_NAME + "=?";
            String[] args = new String[]{relativePath, displayName};
            java.util.List<Long> ids = new java.util.ArrayList<>();
            try (android.database.Cursor cursor = app.getContentResolver().query(
                    collection, new String[]{MediaStore.MediaColumns._ID}, selection, args, null)) {
                if (cursor != null) {
                    while (cursor.moveToNext()) ids.add(cursor.getLong(0));
                }
            }
            for (Long id : ids) {
                app.getContentResolver().delete(
                        android.content.ContentUris.withAppendedId(collection, id), null, null);
            }
        } catch (Exception ignored) {
            // if this fails the insert below still runs and its own error is reported
        }
    }

    /** Writes the finished file into the folder the user picked with the system picker. */
    private Uri publishToTree(File source, String fileName, String mime, Uri tree) throws IOException {
        Uri document = SaveLocation.createDocument(app, tree, mime, fileName);
        OutputStream out = app.getContentResolver().openOutputStream(document);
        if (out == null) {
            throw new IOException(app.getString(R.string.err_tree_write));
        }
        try (InputStream in = new FileInputStream(source)) {
            copy(in, out);
        } catch (IOException e) {
            try {
                android.provider.DocumentsContract.deleteDocument(app.getContentResolver(), document);
            } catch (Exception ignored) {
            }
            throw e;
        } finally {
            out.close();
        }
        return document;
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = in.read(buffer)) != -1) {
            out.write(buffer, 0, read);
        }
        out.flush();
    }

    private static String mimeFor(String fileName) {
        String lower = fileName.toLowerCase(Locale.US);
        if (lower.endsWith(".mp3")) return "audio/mpeg";
        if (lower.endsWith(".m4a")) return "audio/mp4";
        if (lower.endsWith(".mp4")) return "video/mp4";
        if (lower.endsWith(".webm")) return "video/webm";
        if (lower.endsWith(".mkv")) return "video/x-matroska";
        if (lower.endsWith(".opus")) return "audio/opus";
        return "application/octet-stream";
    }

    private static String listWorkDir(File dir) {
        StringBuilder sb = new StringBuilder();
        File[] files = dir == null ? null : dir.listFiles();
        if (files == null || files.length == 0) {
            return "(empty or unreadable: " + (dir == null ? "null" : dir.getAbsolutePath()) + ")";
        }
        for (File f : files) {
            sb.append(f.getName()).append("  ").append(f.length()).append(" bytes\n");
        }
        return sb.toString();
    }

    private static void deleteChildren(File dir) {
        File[] files = dir.listFiles();
        if (files == null) return;
        for (File f : files) {
            if (f.isDirectory()) {
                deleteChildren(f);
            }
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
    }

    private static String describe(Exception e) {
        String message = e.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = e.getClass().getSimpleName();
        }
        if (message.length() > 300) message = message.substring(0, 300);
        return message;
    }

    private static String stackTrace(Exception e) {
        java.io.StringWriter sw = new java.io.StringWriter();
        e.printStackTrace(new java.io.PrintWriter(sw));
        return sw.toString();
    }
}
