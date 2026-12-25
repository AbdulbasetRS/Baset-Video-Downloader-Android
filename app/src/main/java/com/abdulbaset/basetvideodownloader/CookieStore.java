package com.abdulbaset.basetvideodownloader;

import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Locale;

/**
 * The cookies.txt a site that asks for a login needs. Kept in the app's files dir;
 * imported, checked and cleared from Settings.
 */
public final class CookieStore {

    private static final String PREFS = "bvd_prefs";
    private static final String KEY_SOURCE = "cookies_source";
    private static final long MAX_BYTES = 8L * 1024 * 1024;

    private CookieStore() {
    }

    public static File file(Context context) {
        return new File(context.getFilesDir(), "cookies.txt");
    }

    public static boolean loaded(Context context) {
        File f = file(context);
        return f.isFile() && f.length() > 0;
    }

    public static String sourceName(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY_SOURCE, "cookies.txt");
    }

    /** One line for the Settings row: whether a file is loaded, and which one. */
    public static String statusLine(Context context) {
        File f = file(context);
        if (!(f.isFile() && f.length() > 0)) {
            return context.getString(R.string.cookies_line_none);
        }
        return context.getString(R.string.cookies_line_loaded,
                sourceName(context) + " • " + formatBytes(f.length()));
    }

    /** Copies the picked document in and keeps it only when it looks like a cookies.txt. */
    public static boolean importFrom(Context context, Uri uri, String displayName) {
        File temp = new File(context.getCacheDir(), "cookies_import.txt");
        try (InputStream in = context.getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(temp)) {
            if (in == null) throw new Exception("no stream");
            byte[] buffer = new byte[16 * 1024];
            int read;
            long total = 0;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                total += read;
                if (total > MAX_BYTES) break;
            }
            out.flush();
        } catch (Exception e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
        if (!looksLikeCookies(temp)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return false;
        }
        File target = file(context);
        try {
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            if (!temp.renameTo(target)) {
                copy(temp, target);
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putString(KEY_SOURCE, displayName == null ? "cookies.txt" : displayName).apply();
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    public static boolean clear(Context context) {
        File f = file(context);
        return !f.exists() || f.delete();
    }

    public static String displayName(Context context, Uri uri) {
        try (Cursor cursor = context.getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static boolean looksLikeCookies(File file) {
        try (InputStream in = new FileInputStream(file)) {
            byte[] head = new byte[512];
            int read = in.read(head);
            if (read <= 0) return false;
            String text = new String(head, 0, read, "UTF-8");
            String lower = text.toLowerCase(Locale.US);
            return lower.contains("netscape") || lower.contains("http cookie file") || text.contains("\t");
        } catch (Exception e) {
            return false;
        }
    }

    private static void copy(File source, File target) throws Exception {
        try (InputStream in = new FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }

    static String formatBytes(long bytes) {
        if (bytes <= 0) return "";
        String[] units = {"B", "KB", "MB", "GB"};
        double value = bytes;
        int unit = 0;
        while (value >= 1024 && unit < units.length - 1) {
            value /= 1024;
            unit++;
        }
        return String.format(Locale.US, unit == 0 ? "%.0f %s" : "%.1f %s", value, units[unit]);
    }
}
