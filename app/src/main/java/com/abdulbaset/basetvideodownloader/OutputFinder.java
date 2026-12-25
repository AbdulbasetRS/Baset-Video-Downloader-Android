package com.abdulbaset.basetvideodownloader;

import java.io.File;
import java.util.Locale;

/**
 * Finds the file a single yt-dlp run produced inside its work folder.
 *
 * <p>Deliberately does not rebuild the name from the title: titles carry spaces, dots,
 * Arabic and truncation, and the extension can change (mp4, mkv, webm, m4a, mp3).
 * Instead it looks at what is actually on disk and keeps only files this run could have
 * written.</p>
 */
public final class OutputFinder {

    private OutputFinder() {
    }

    public static File find(File workDir, long startedAtMillis) {
        File[] files = workDir == null ? null : workDir.listFiles();
        if (files == null) return null;

        File largest = null;
        File newest = null;
        for (File file : files) {
            if (!file.isFile() || file.length() <= 0L) continue;
            if (isTransient(file.getName())) continue;
            // a small tolerance: some filesystems stamp mtime a moment before we recorded the start
            if (file.lastModified() + 2000L < startedAtMillis) continue;
            if (largest == null || file.length() > largest.length()) largest = file;
            if (newest == null || file.lastModified() > newest.lastModified()) newest = file;
        }
        // the merged or converted output is the biggest thing this run left behind;
        // fall back to the newest if sizes tie or only one candidate survived
        return largest != null ? largest : newest;
    }

    static boolean isTransient(String name) {
        if (name == null) return true;
        String lower = name.toLowerCase(Locale.US);
        if (lower.endsWith(".part") || lower.endsWith(".ytdl") || lower.endsWith(".temp")) return true;
        // yt-dlp intermediate streams, e.g. clip.f137.mp4 or clip.f140.m4a
        int lastDot = lower.lastIndexOf('.');
        int secondDot = lastDot > 0 ? lower.lastIndexOf('.', lastDot - 1) : -1;
        if (secondDot > 0 && lastDot > secondDot + 1) {
            String middle = lower.substring(secondDot + 1, lastDot);
            if (middle.length() > 1 && middle.charAt(0) == 'f') {
                boolean digits = true;
                for (int i = 1; i < middle.length(); i++) {
                    if (!Character.isDigit(middle.charAt(i))) {
                        digits = false;
                        break;
                    }
                }
                if (digits) return true;
            }
        }
        return false;
    }

    /** Strips the app's own prefix from the output template. */
    public static String displayName(File file) {
        String name = file.getName();
        return name.startsWith("bvd_") ? name.substring(4) : name;
    }
}
