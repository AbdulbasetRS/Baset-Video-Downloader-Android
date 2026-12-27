package com.abdulbaset.basetvideodownloader;

import android.content.ContentValues;
import android.content.Context;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;

import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import com.yausername.youtubedl_android.YoutubeDLResponse;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.List;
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

        void onFinished(String fileName, Uri uri, String quality, String qualityCode,
                        long sizeBytes, String saveRoute, String routeCode, String folder,
                        String note, long durationMs, int width, int height);

        void onFailed(String message, String fullLog, boolean instagramBlocked);
    }

    public static final String SUBFOLDER = "Baset Video Downloader";

    public static final class Published {
        public final Uri uri;
        /** Where it went, in words a person would use; shown on the finished card. */
        public final String route;
        /** Machine-readable route for the history: gallery_video, gallery_audio, app_folder,
         *  public_folder or custom. Never shown as is. */
        public final String code;
        /** Folder the file sits in, when the route has one. */
        public final String folder;

        Published(Uri uri, String code, String folder, String route) {
            this.uri = uri;
            this.route = route;
            this.code = code;
            this.folder = folder == null ? "" : folder;
        }
    }

    private final Context app;
    private final Listener listener;

    public Downloader(Context context, Listener listener) {
        this.app = context.getApplicationContext();
        this.listener = listener;
    }

    /** Stable code for the chosen quality, so the history can label it in any language. */
    static String qualityCode(int index) {
        switch (index) {
            case 1: return "1080p";
            case 2: return "720p";
            case 3: return "480p";
            case 4: return "360p";
            case 5: return "mp3";
            default: return "best";
        }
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

    /**
     * Instagram gets H.264 + AAC first: that rendition plays everywhere and means the file never
     * needs converting. Every other site gets the best rendition the chosen quality allows,
     * whatever its codec — YouTube serves no H.264 above 1080, and asking for H.264 there would
     * quietly hand back a smaller picture than the site actually offers.
     */
    static String videoFormat(int index, boolean instagram) {
        String cap;
        switch (index) {
            case 1: cap = "[height<=1080]"; break;
            case 2: cap = "[height<=720]"; break;
            case 3: cap = "[height<=480]"; break;
            case 4: cap = "[height<=360]"; break;
            default: cap = ""; break;
        }
        if (instagram) {
            return "bv*[vcodec^=avc1]" + cap + "+ba[acodec^=mp4a]"
                    + "/b[vcodec^=avc1]" + cap
                    + "/bv*" + cap + "+ba"
                    + "/b" + cap
                    + "/b";
        }
        // the same expression that shipped before 1.9.1: best stream, any codec, no sorting
        return "bv*" + cap + "+ba/b" + cap + "/b";
    }

    /** Blocking. Call from a worker thread. */
    public void download(String url, int qualityIndex, File cookiesFile, Uri saveTree) {
        final boolean instagram = UrlRules.isInstagram(url);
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

            YoutubeDLRequest request = buildRequest(url, qualityIndex, workDir, cookiesFile, null);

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

            // YouTube answers a request it does not like by asking for a sign-in. That is its
            // own bot check, not a broken link, and a different extractor client often gets
            // through. A short bounded rotation, only when the first attempt was refused.
            if (response.getExitCode() != 0 && UrlRules.isYouTube(url) && isYouTubeBlock(response.getErr())) {
                final String[] clients = youtubeClients();
                for (int i = 0; i < clients.length; i++) {
                    listener.onStage("retrying");
                    YoutubeDLRequest retry = buildRequest(url, qualityIndex, workDir, cookiesFile, clients[i]);
                    YoutubeDLResponse attempt = YoutubeDL.getInstance().execute(retry, null, callback);
                    fullLog = fullLog + "\n\n=== retry with the " + clients[i] + " client ===\n" + buildLog(attempt);
                    if (attempt.getExitCode() == 0) {
                        response = attempt;
                        break;
                    }
                }
            }

            if (response.getExitCode() != 0) {
                boolean instagramBlocked = isInstagramBlocked(response.getErr());
                boolean youtubeBlocked = UrlRules.isYouTube(url) && isYouTubeBlock(response.getErr());
                boolean youtubeTimeout = UrlRules.isYouTube(url) && isYouTubeTimeout(response.getErr());
                String message;
                if (instagramBlocked) {
                    message = app.getString(R.string.err_instagram_blocked);
                } else if (youtubeBlocked) {
                    message = app.getString(R.string.err_youtube_blocked);
                } else if (youtubeTimeout) {
                    message = app.getString(R.string.err_youtube_timeout);
                } else {
                    message = lastErrorLine(response);
                }
                listener.onFailed(message, fullLog, instagramBlocked || youtubeBlocked);
                return;
            }

            listener.onStage("processing");
            File produced = OutputFinder.find(workDir, startedAt);
            if (produced == null || produced.length() == 0L) {
                listener.onFailed(app.getString(R.string.err_no_file),
                        fullLog + "\n\n--- work folder after the run ---\n" + listWorkDir(workDir), false);
                return;
            }

            // Instagram is the only site that offers nothing but VP9, and VP9 in an mp4 does
            // not play or share on the phone. Every other site keeps exactly what yt-dlp made.
            String finalName = OutputFinder.displayName(produced);
            String note = null;
            File delivered = produced;
            if (instagram && qualityIndex != 5) {
                Playable result = ensurePlayable(produced, workDir, ytdlpCodecs(response.getOut()));
                fullLog = fullLog + "\n\n--- playable output ---\n" + result.log;
                delivered = result.file;
                if (result.converted) {
                    finalName = stripExtension(finalName) + ".mp4";
                }
                if (result.note != null) note = result.note;
            }
            final String fileName = finalName;
            final String deliveredNote = note;
            final long size = delivered.length();

            // The save is a separate step from the download: if it fails, say so and show why,
            // instead of reporting the (successful) yt-dlp log as if the download had failed.
            try {
                listener.onStage("saving");
                Published published = publish(delivered, fileName, saveTree);
                saveVerified = true;
                long[] media = mediaDetails(delivered);
                listener.onFinished(fileName, published.uri, qualityLabel(qualityIndex),
                        qualityCode(qualityIndex), size, published.route, published.code,
                        published.folder, deliveredNote, media[0], (int) media[1], (int) media[2]);
            } catch (Exception saveError) {
                // the work folder is deliberately kept: it still holds the only copy of the file
                listener.onFailed(app.getString(R.string.err_save_failed, describe(saveError)),
                        fullLog + "\n\n--- save step failed ---\n" + stackTrace(saveError)
                                + "\n\n--- file kept for inspection ---\n" + workDir.getAbsolutePath(), false);
            }
        } catch (Exception e) {
            listener.onFailed(describe(e),
                    fullLog.isEmpty() ? stackTrace(e) : fullLog + "\n\n--- app error ---\n" + stackTrace(e), false);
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

    /**
     * The yt-dlp request. {@code client} null means the default extractor client, which is what
     * every download uses; a client name is only passed when a previous attempt was refused.
     */
    private YoutubeDLRequest buildRequest(String url, int qualityIndex, File workDir,
                                          File cookiesFile, String client) {
        final boolean instagram = UrlRules.isInstagram(url);
        YoutubeDLRequest request = new YoutubeDLRequest(url);
        request.addOption("--no-playlist");
        request.addOption("--no-mtime");
        request.addOption("--no-part");
        request.addOption("-o", new File(workDir, "bvd_%(title).80s.%(ext)s").getAbsolutePath());
        if (cookiesFile != null && cookiesFile.isFile() && cookiesFile.length() > 0) {
            request.addOption("--cookies", cookiesFile.getAbsolutePath());
        }
        if (client != null) {
            // one client, one try: the point is to move on quickly, not to hammer YouTube
            request.addOption("--extractor-args", "youtube:player_client=" + client);
            request.addOption("--retries", "1");
            request.addOption("--fragment-retries", "1");
        }
        if (qualityIndex == 5) {
            request.addOption("-f", "ba/b");
            request.addOption("-x");
            request.addOption("--audio-format", "mp3");
            request.addOption("--audio-quality", "0");
        } else {
            request.addOption("-f", videoFormat(qualityIndex, instagram));
            if (instagram) {
                request.addOption("-S", "vcodec:h264,acodec:aac");
            }
            request.addOption("--merge-output-format", "mp4");
            // a second opinion on the codecs, from the tool that produced the file
            request.addOption("--no-simulate");
            request.addOption("--print", "after_move:BVDCODECS|%(vcodec)s|%(acodec)s");
        }
        return request;
    }

    /**
     * The clients tried, in order, when YouTube refuses the default one. Kept short on purpose:
     * the bundle ships quickjs (the library already passes it as the JS runtime) but no PO token
     * provider, so the clients that need a PO token are not on this list.
     */
    static String[] youtubeClients() {
        return new String[]{"tv", "android_vr", "ios"};
    }

    /** YouTube's own "prove you are not a robot" answer. */
    public static boolean isYouTubeBlock(String stderr) {
        if (stderr == null) return false;
        String text = stderr.toLowerCase(Locale.US);
        boolean youtube = text.contains("[youtube]") || text.contains("youtube.com");
        if (!youtube) return false;
        return text.contains("sign in to confirm")
                || text.contains("not a bot")
                || text.contains("confirm you\u2019re not a bot")
                || text.contains("please sign in");
    }

    /** The request never got an answer at all. */
    public static boolean isYouTubeTimeout(String stderr) {
        if (stderr == null) return false;
        String text = stderr.toLowerCase(Locale.US);
        boolean youtube = text.contains("[youtube]") || text.contains("youtube.com");
        if (!youtube) return false;
        return text.contains("timed out") || text.contains("transporterror")
                || text.contains("connection reset") || text.contains("unable to download webpage");
    }

    // ---------------- playable output ----------------

    /**
     * Instagram hands out VP9 in an mp4 container. Nothing on the phone plays that: the gallery
     * entry drops and WhatsApp refuses to share the file. For an Instagram link the file is
     * converted to H.264/AAC with the bundled ffmpeg unless the evidence positively says it is
     * already H.264/AAC. Every other site is left exactly as yt-dlp made it.
     */
    private static final class Playable {
        final File file;
        final boolean converted;
        final String note;
        final String log;

        Playable(File file, boolean converted, String note, String log) {
            this.file = file;
            this.converted = converted;
            this.note = note;
            this.log = log;
        }
    }

    /** The codecs yt-dlp reported for the file it produced: {video, audio} or null. */
    static String[] ytdlpCodecs(String stdout) {
        if (stdout == null) return null;
        for (String line : stdout.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.startsWith("BVDCODECS|")) continue;
            String[] parts = trimmed.split("\\|");
            if (parts.length < 3) continue;
            return new String[]{parts[1].trim(), parts[2].trim()};
        }
        return null;
    }

    private Playable ensurePlayable(File source, File workDir, String[] reported) {
        Mp4Codecs.Result header = Mp4Codecs.read(source);
        String ytVideo = reported == null ? null : reported[0];
        String ytAudio = reported == null ? null : reported[1];
        boolean convert = ConversionDecision.shouldConvert(true, header, ytVideo, ytAudio);
        String decision = "instagram=yes header=" + (header.parsed ? header.video + "/" + header.audio : "unreadable(" + header.reason + ")")
                + " ytdlp=" + (reported == null ? "none" : ytVideo + "/" + ytAudio)
                + " -> " + (convert ? "converting" : "left as downloaded");
        if (!convert) {
            return new Playable(source, false, null, decision);
        }
        listener.onStage("converting");
        File target = new File(workDir, "playable_" + System.currentTimeMillis() + ".mp4");
        boolean copyVideo = ConversionDecision.isAvc(header.video);
        boolean copyAudio = ConversionDecision.isAac(header.audio);
        // software encoder first; the phone's own H.264 encoder second, in case this build of
        // ffmpeg has no usable libx264 at runtime
        String failure = transcode(source, target, copyVideo, copyAudio, "libx264");
        if (failure != null || target.length() <= 0) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            String first = failure == null ? "empty output" : failure;
            String second = copyVideo ? first
                    : transcode(source, target, false, copyAudio, "h264_mediacodec");
            if (second == null && target.length() > 0) {
                //noinspection ResultOfMethodCallIgnored
                source.delete();
                return new Playable(target, true, null,
                        decision + "\nconverted with the device encoder after: " + first);
            }
            //noinspection ResultOfMethodCallIgnored
            target.delete();
            String reason = copyVideo ? first : first + " | then " + (second == null ? "empty output" : second);
            return new Playable(source, false, app.getString(R.string.note_convert_failed),
                    decision + "\nconversion failed: " + reason);
        }
        //noinspection ResultOfMethodCallIgnored
        source.delete();
        return new Playable(target, true, null, decision + "\nconverted: h264/aac");
    }

    /**
     * Runs the bundled ffmpeg. Returns null on success, or a one-line reason on failure.
     */
    private String transcode(File source, File target, boolean copyVideo, boolean copyAudio,
                             String videoEncoder) {
        File binDir = new File(app.getApplicationInfo().nativeLibraryDir);
        File ffmpeg = new File(binDir, "libffmpeg.so");
        if (!ffmpeg.isFile()) {
            return "ffmpeg binary missing at " + ffmpeg.getAbsolutePath();
        }
        File ffmpegDir = new File(new File(new File(app.getNoBackupFilesDir(), "youtubedl-android"), "packages"), "ffmpeg");
        File libDir = new File(ffmpegDir, "usr/lib");
        if (!libDir.isDirectory()) {
            return "ffmpeg libraries missing at " + libDir.getAbsolutePath();
        }

        List<String> command = new ArrayList<>();
        command.add(ffmpeg.getAbsolutePath());
        command.add("-y");
        command.add("-hide_banner");
        command.add("-nostdin");
        command.add("-i");
        command.add(source.getAbsolutePath());
        if (copyVideo) {
            command.add("-c:v");
            command.add("copy");
        } else {
            command.add("-c:v");
            command.add(videoEncoder);
            if ("libx264".equals(videoEncoder)) {
                command.add("-preset");
                command.add("medium");
                command.add("-crf");
                command.add("20");
                command.add("-profile:v");
                command.add("high");
            } else {
                command.add("-b:v");
                command.add("6M");
            }
            command.add("-pix_fmt");
            command.add("yuv420p");
        }
        if (copyAudio) {
            command.add("-c:a");
            command.add("copy");
        } else {
            command.add("-c:a");
            command.add("aac");
            command.add("-b:a");
            command.add("192k");
        }
        command.add("-movflags");
        command.add("+faststart");
        command.add("-progress");
        command.add("pipe:1");
        command.add("-nostats");
        command.add(target.getAbsolutePath());

        Process process = null;
        StringBuilder output = new StringBuilder();
        try {
            ProcessBuilder builder = new ProcessBuilder(command);
            builder.redirectErrorStream(true);
            builder.environment().put("LD_LIBRARY_PATH", libDir.getAbsolutePath());
            builder.environment().put("PATH",
                    System.getenv("PATH") + ":" + binDir.getAbsolutePath());
            builder.environment().put("TMPDIR", app.getCacheDir().getAbsolutePath());
            process = builder.start();

            final Process running = process;
            Thread watchdog = new Thread(() -> {
                try {
                    Thread.sleep(20L * 60L * 1000L);
                    running.destroy();
                } catch (InterruptedException ignored) {
                }
            });
            watchdog.setDaemon(true);
            watchdog.start();

            long durationMs = durationMillis(source);
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    // progress keys would fill the buffer and push the real error out of it
                    if (!line.matches("[a-z_]+=.*") && output.length() < 4000) {
                        output.append(line).append('\n');
                    }
                    if (durationMs <= 0 || !line.startsWith("out_time_us=")) continue;
                    String value = line.substring("out_time_us=".length()).trim();
                    try {
                        long microseconds = Long.parseLong(value);
                        if (microseconds > 0) {
                            float percent = Math.min(99f, (microseconds / 1000f) * 100f / durationMs);
                            listener.onProgress(percent, -1L);
                        }
                    } catch (NumberFormatException ignored) {
                    }
                }
            }
            int exitCode = process.waitFor();
            watchdog.interrupt();
            if (exitCode == 0) return null;
            String tail = lastLines(output.toString(), 3);
            return "ffmpeg exit " + exitCode + (tail.isEmpty() ? "" : ": " + tail);
        } catch (Exception e) {
            String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            return message;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    /** The last few lines ffmpeg actually said, skipping its key=value progress output. */
    static String lastLines(String text, int count) {
        if (text == null) return "";
        String[] lines = text.trim().split("\n");
        StringBuilder sb = new StringBuilder();
        int kept = 0;
        for (int i = lines.length - 1; i >= 0 && kept < count; i--) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;
            // progress keys look like "frame=  12" / "out_time_us=40000"; errors do not
            if (line.matches("[a-z_]+=.*")) continue;
            sb.insert(0, kept == 0 ? line : line + " | ");
            kept++;
        }
        return sb.toString();
    }

    /** {durationMs, width, height} from the file we still have; zeros when it cannot be read. */
    private static long[] mediaDetails(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        long duration = 0L;
        int width = 0;
        int height = 0;
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (value != null) duration = Long.parseLong(value);
            String w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH);
            String h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT);
            if (w != null) width = Integer.parseInt(w);
            if (h != null) height = Integer.parseInt(h);
            String rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION);
            if (rotation != null && width > height) {
                int degrees = Integer.parseInt(rotation);
                if (degrees == 90 || degrees == 270) {
                    int swap = width;
                    width = height;
                    height = swap;
                }
            }
        } catch (Exception ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
        return new long[]{duration, width, height};
    }

    private static long durationMillis(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            return value == null ? 0L : Long.parseLong(value);
        } catch (Exception e) {
            return 0L;
        } finally {
            try {
                retriever.release();
            } catch (Exception ignored) {
            }
        }
    }

    /** Keeps a Latin or numeric run in its own direction inside an Arabic sentence. */
    static String isolate(String text) {
        return text == null ? "" : "\u2068" + text + "\u2069";
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }

    /**
     * yt-dlp's own words for "Instagram is refusing this": rate limit or login wall. It is the
     * site blocking the request, not the app, and a cookies file is the way through.
     */
    public static boolean isInstagramBlocked(String stderr) {
        if (stderr == null) return false;
        String text = stderr.toLowerCase(Locale.US);
        boolean instagram = text.contains("[instagram]") || text.contains("instagram.com");
        if (!instagram) return false;
        return text.contains("rate-limit reached or login required")
                || text.contains("login required")
                || text.contains("main webpage is locked behind the login page")
                || text.contains("requested content is not available");
    }

    private Published publish(File source, String fileName, Uri saveTree) throws IOException {
        String mime = mimeFor(fileName);
        if (saveTree != null) {
            Uri document = publishToTree(source, fileName, mime, saveTree);
            String folder = SaveLocation.displayName(app);
            if (folder == null || folder.trim().isEmpty()) folder = SUBFOLDER;
            return new Published(document, "custom", folder,
                    app.getString(R.string.route_custom_folder, isolate(folder)));
        }

        StringBuilder failures = new StringBuilder();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            // 1. the media collection that matches the type: gallery and music apps see these
            try {
                return publishToMediaCollection(source, fileName, mime, mediaCollection(mime), mediaPath(mime));
            } catch (Exception e) {
                failures.append("\nmedia: ").append(describe(e));
            }
            // 2. the Downloads collection, which is more permissive on some OEM builds
            try {
                return publishToMediaCollection(source, fileName, mime,
                        MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
                        Environment.DIRECTORY_DOWNLOADS + "/" + SUBFOLDER);
            } catch (Exception e) {
                failures.append("\ndownloads: ").append(describe(e));
            }
        }
        // 3. the app's own external folder: no permission needed, and the scanner indexes it
        try {
            return publishToAppDir(source, fileName, mime);
        } catch (Exception e) {
            failures.append("\napp folder: ").append(describe(e));
        }
        // 4. a plain write into the public folder, for devices where that is still allowed
        try {
            return publishLegacy(source, fileName, mime);
        } catch (Exception e) {
            failures.append("\npublic folder: ").append(describe(e));
        }
        throw new IOException(app.getString(R.string.err_save_routes, failures.toString().trim()));
    }

    private Uri mediaCollection(String mime) {
        if (mime.startsWith("video/")) {
            return MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        if (mime.startsWith("audio/")) {
            return MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        }
        return MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
    }

    /** Video and Audio rows belong under Movies and Music; a Video row pointing into Download/
     *  is not something every OEM MediaProvider keeps. */
    private String mediaPath(String mime) {
        if (mime.startsWith("video/")) return Environment.DIRECTORY_MOVIES + "/" + SUBFOLDER;
        if (mime.startsWith("audio/")) return Environment.DIRECTORY_MUSIC + "/" + SUBFOLDER;
        return Environment.DIRECTORY_DOWNLOADS + "/" + SUBFOLDER;
    }

    /** Writes one row into a MediaStore collection and verifies the file behind it. */
    private Published publishToMediaCollection(File source, String fileName, String mime,
                                               Uri collection, String relativePath) throws IOException {
        ContentValues values = new ContentValues();
        values.put(MediaStore.MediaColumns.DISPLAY_NAME, fileName);
        values.put(MediaStore.MediaColumns.MIME_TYPE, mime);
        values.put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath);
        values.put(MediaStore.MediaColumns.IS_PENDING, 1);
        // a deleted file can leave a trashed row at the same path, and the insert then fails
        // or is ignored; clear the way first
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
            if (rowIsUsable(target, source.length())) {
                String folder = relativePath.contains("/")
                        ? relativePath.substring(relativePath.indexOf('/') + 1) : relativePath;
                String code = mime.startsWith("audio/") ? "gallery_audio" : "gallery_video";
                return new Published(target, code, folder,
                        app.getString("gallery_audio".equals(code)
                                ? R.string.route_gallery_audio : R.string.route_gallery_video,
                                isolate(folder)));
            }
            // the provider accepted the row but not the file: drop the row and let the caller
            // try the next route
            try {
                app.getContentResolver().delete(target, null, null);
            } catch (Exception ignored) {
            }
            throw new IOException(app.getString(R.string.err_media_write));
        } catch (IOException e) {
            try {
                app.getContentResolver().delete(target, null, null);
            } catch (Exception ignored) {
            }
            throw e;
        }
    }

    /** The app's own external folder plus a scan: no storage permission involved. */
    private Published publishToAppDir(File source, String fileName, String mime) throws IOException {
        File base = app.getExternalFilesDir(mime.startsWith("audio/")
                ? Environment.DIRECTORY_MUSIC : Environment.DIRECTORY_MOVIES);
        if (base == null) base = app.getExternalFilesDir(null);
        if (base == null) throw new IOException(app.getString(R.string.err_downloads_dir));
        File dir = new File(base, SUBFOLDER);
        if (!dir.exists() && !dir.mkdirs() && !dir.exists()) {
            throw new IOException(app.getString(R.string.err_downloads_dir));
        }
        File dest = new File(dir, fileName);
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(dest)) {
            copy(in, out);
        }
        android.media.MediaScannerConnection.scanFile(app,
                new String[]{dest.getAbsolutePath()}, new String[]{mime}, null);
        if (!dest.exists() || dest.length() != source.length()) {
            throw new IOException(app.getString(R.string.err_media_write));
        }
        return new Published(Uri.fromFile(dest), "app_folder", SUBFOLDER,
                app.getString(R.string.route_app_folder, isolate(SUBFOLDER)));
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
        return new Published(Uri.fromFile(dest), "public_folder", SUBFOLDER,
                app.getString(R.string.route_downloads, isolate(SUBFOLDER)));
    }

    /**
     * True when the row really holds a file of the expected size. The DATA column is not used:
     * on modern Android it is often unreadable for the app's own rows, and treating that as a
     * failed save sent the file down a fallback route that could only fail too.
     */
    private boolean rowIsUsable(Uri row, long expectedSize) {
        try (android.database.Cursor cursor = app.getContentResolver().query(row,
                new String[]{MediaStore.MediaColumns.SIZE}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) {
                long size = cursor.getLong(0);
                if (expectedSize > 0 && size == expectedSize) return true;
            }
        } catch (Exception ignored) {
        }
        try (android.os.ParcelFileDescriptor pfd =
                     app.getContentResolver().openFileDescriptor(row, "r")) {
            if (pfd == null) return false;
            long size = pfd.getStatSize();
            return expectedSize <= 0 || size == expectedSize;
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
