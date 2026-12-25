package com.abdulbaset.basetvideodownloader;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.provider.DocumentsContract;

import java.io.IOException;

/** Remembers the folder the user picked with the system folder picker (SAF tree). */
public final class SaveLocation {

    private static final String PREFS = "bvd_prefs";
    private static final String KEY_TREE = "save_tree_uri";
    private static final String KEY_NAME = "save_tree_name";

    private SaveLocation() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static Uri treeUri(Context context) {
        String value = prefs(context).getString(KEY_TREE, null);
        if (value == null) return null;
        try {
            return Uri.parse(value);
        } catch (Exception e) {
            return null;
        }
    }

    public static String displayName(Context context) {
        return prefs(context).getString(KEY_NAME, null);
    }

    public static void set(Context context, Uri treeUri, String name) {
        prefs(context).edit()
                .putString(KEY_TREE, treeUri.toString())
                .putString(KEY_NAME, name)
                .apply();
    }

    public static void clear(Context context) {
        prefs(context).edit().remove(KEY_TREE).remove(KEY_NAME).apply();
    }

    /** Creates the document inside the picked folder and returns a Uri the app can write to. */
    static Uri createDocument(Context context, Uri treeUri, String mime, String fileName) throws IOException {
        try {
            String treeId = DocumentsContract.getTreeDocumentId(treeUri);
            Uri parent = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeId);
            Uri document = DocumentsContract.createDocument(
                    context.getContentResolver(), parent, mime, fileName);
            if (document == null) {
                throw new IOException(context.getString(R.string.err_tree_create));
            }
            return document;
        } catch (IOException e) {
            throw e;
        } catch (Exception e) {
            throw new IOException(context.getString(R.string.err_tree_write), e);
        }
    }

    /** Reads the display name of the folder the user picked. */
    public static String queryFolderName(Context context, Uri treeUri) {
        try (android.database.Cursor cursor = context.getContentResolver().query(
                DocumentsContract.buildDocumentUriUsingTree(treeUri,
                        DocumentsContract.getTreeDocumentId(treeUri)),
                new String[]{DocumentsContract.Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) return name;
            }
        } catch (Exception ignored) {
        }
        String last = treeUri.getLastPathSegment();
        if (last != null && last.contains(":")) {
            last = last.substring(last.indexOf(':') + 1);
        }
        return last == null || last.isEmpty() ? context.getString(R.string.folder_fallback_name) : last;
    }

    static void takePermission(Context context, Uri treeUri) {
        try {
            context.getContentResolver().takePersistableUriPermission(treeUri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
        } catch (Exception ignored) {
        }
    }
}
