package com.abdulbaset.basetvideodownloader;

import android.Manifest;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.OpenableColumns;
import android.view.LayoutInflater;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.yausername.youtubedl_android.YoutubeDL;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements Downloader.Listener {

    private static final int REQ_WRITE = 1001;
    private static final int REQ_COOKIES = 1002;
    private static final String PREFS = "bvd_prefs";
    private static final String KEY_ENGINE_FIRST_UPDATE = "engine_first_update";

    private TextInputLayout linkField;
    private TextInputEditText urlInput;
    private MaterialAutoCompleteTextView qualityInput;
    private MaterialButton downloadButton;
    private MaterialButton copyErrorButton;
    private MaterialButton hideErrorButton;
    private MaterialButton importCookiesButton;
    private MaterialButton clearCookiesButton;
    private MaterialCardView progressCard;
    private MaterialCardView errorCard;
    private LinearProgressIndicator progressBar;
    private TextView stageText;
    private TextView percentText;
    private TextView etaText;
    private TextView doneText;
    private TextView errorText;
    private TextView cookiesStatus;
    private TextView emptyHistory;
    private LinearLayout historyContainer;
    private LinearLayout pager;
    private TextView pageIndicator;
    private MaterialButton prevPageButton;
    private MaterialButton nextPageButton;
    private MaterialToolbar toolbar;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<HistoryStore.Item> historyItems = new ArrayList<>();

    private static final int PAGE_SIZE = 10;
    private int page = 0;

    private volatile boolean busy = false;
    private int selectedQuality = 0;
    private String pendingUrl;
    private int pendingQuality;
    private String[] qualityOptions;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);

        linkField = findViewById(R.id.linkField);
        urlInput = findViewById(R.id.urlInput);
        qualityInput = findViewById(R.id.qualityInput);
        downloadButton = findViewById(R.id.downloadButton);
        progressCard = findViewById(R.id.progressCard);
        errorCard = findViewById(R.id.errorCard);
        progressBar = findViewById(R.id.progressBar);
        stageText = findViewById(R.id.stageText);
        percentText = findViewById(R.id.percentText);
        etaText = findViewById(R.id.etaText);
        doneText = findViewById(R.id.doneText);
        errorText = findViewById(R.id.errorText);
        copyErrorButton = findViewById(R.id.copyErrorButton);
        hideErrorButton = findViewById(R.id.hideErrorButton);
        cookiesStatus = findViewById(R.id.cookiesStatus);
        importCookiesButton = findViewById(R.id.importCookiesButton);
        clearCookiesButton = findViewById(R.id.clearCookiesButton);
        emptyHistory = findViewById(R.id.emptyHistory);
        historyContainer = findViewById(R.id.historyContainer);
        pager = findViewById(R.id.pager);
        pageIndicator = findViewById(R.id.pageIndicator);
        prevPageButton = findViewById(R.id.prevPageButton);
        nextPageButton = findViewById(R.id.nextPageButton);

        qualityOptions = getResources().getStringArray(R.array.quality_options);
        qualityInput.setSimpleItems(qualityOptions);
        qualityInput.setText(qualityOptions[0], false);
        qualityInput.setOnItemClickListener((parent, view, position, id) -> {
            selectedQuality = position;
            qualityInput.clearFocus();
        });

        downloadButton.setOnClickListener(v -> onDownloadClicked());
        prevPageButton.setOnClickListener(v -> {
            if (page > 0) {
                page--;
                refreshHistory();
            }
        });
        nextPageButton.setOnClickListener(v -> {
            page++;
            refreshHistory();
        });
        copyErrorButton.setOnClickListener(v -> copyErrorToClipboard());
        hideErrorButton.setOnClickListener(v -> errorCard.setVisibility(View.GONE));
        importCookiesButton.setOnClickListener(v -> pickCookiesFile());
        clearCookiesButton.setOnClickListener(v -> {
            File f = cookiesFile();
            if (f.exists() && f.delete()) {
                toast(getString(R.string.cookies_cleared));
            }
            updateCookiesStatus();
        });

        updateEngineLabel();
        updateCookiesStatus();
        refreshHistory();
        handleIncomingIntent(getIntent());

        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (!prefs.getBoolean(KEY_ENGINE_FIRST_UPDATE, false)) {
            runEngineUpdate(true);
        }
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_SEND.equals(intent.getAction())) return;
        String text = intent.getStringExtra(Intent.EXTRA_TEXT);
        if (text == null) return;
        String url = firstUrl(text);
        if (url != null) {
            urlInput.setText(url);
            linkField.setError(null);
        }
    }

    private static String firstUrl(String text) {
        String[] parts = text.split("\\s+");
        for (String part : parts) {
            String candidate = part.trim();
            if (candidate.startsWith("http://") || candidate.startsWith("https://")) {
                return candidate;
            }
        }
        return null;
    }

    // ---------------- menu ----------------

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(@NonNull MenuItem item) {
        int id = item.getItemId();
        if (id == R.id.action_settings) {
            startActivity(new Intent(this, SettingsActivity.class));
            return true;
        }
        if (id == R.id.action_update_engine) {
            runEngineUpdate(false);
            return true;
        }
        if (id == R.id.action_import_cookies) {
            pickCookiesFile();
            return true;
        }
        if (id == R.id.action_clear_cookies) {
            File f = cookiesFile();
            if (f.exists() && f.delete()) {
                toast(getString(R.string.cookies_cleared));
            }
            updateCookiesStatus();
            return true;
        }
        if (id == R.id.action_clear_history) {
            HistoryStore.clear(this);
            refreshHistory();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    // ---------------- engine ----------------

    private void updateEngineLabel() {
        String version;
        try {
            version = YoutubeDL.getInstance().version(getApplicationContext());
        } catch (Exception e) {
            version = null;
        }
        if (toolbar != null) {
            if (version == null || version.trim().isEmpty()) {
                toolbar.setSubtitle(null);
            } else {
                toolbar.setSubtitle(getString(R.string.engine_label, version));
            }
        }
    }

    private void runEngineUpdate(final boolean firstRun) {
        toast(getString(firstRun ? R.string.engine_first_run : R.string.engine_updating));
        executor.execute(() -> {
            try {
                YoutubeDL.getInstance().init(getApplicationContext());
                YoutubeDL.UpdateStatus status = YoutubeDL.getInstance()
                        .updateYoutubeDL(getApplicationContext(), YoutubeDL.UpdateChannel._STABLE);
                final String version = YoutubeDL.getInstance().version(getApplicationContext());
                runOnUiThread(() -> {
                    updateEngineLabel();
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                            .putBoolean(KEY_ENGINE_FIRST_UPDATE, true).apply();
                    String message = (status == YoutubeDL.UpdateStatus.DONE)
                            ? getString(R.string.engine_updated, String.valueOf(version))
                            : getString(R.string.engine_uptodate, String.valueOf(version));
                    toast(message);
                });
            } catch (Exception e) {
                final String message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
                runOnUiThread(() -> toast(getString(R.string.engine_update_failed, message)));
            }
        });
    }

    // ---------------- download ----------------

    private void onDownloadClicked() {
        String url = urlInput.getText() == null ? "" : urlInput.getText().toString().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            linkField.setError(getString(R.string.err_bad_url));
            return;
        }
        linkField.setError(null);
        if (busy) {
            toast(getString(R.string.err_busy));
            return;
        }
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingUrl = url;
            pendingQuality = selectedQuality;
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE);
            return;
        }
        startDownload(url, selectedQuality);
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions,
                                           @NonNull int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode != REQ_WRITE) return;
        if (grantResults.length > 0 && grantResults[0] == PackageManager.PERMISSION_GRANTED
                && pendingUrl != null) {
            startDownload(pendingUrl, pendingQuality);
        } else {
            toast(getString(R.string.err_permission));
        }
        pendingUrl = null;
    }

    private void startDownload(final String url, final int quality) {
        busy = true;
        downloadButton.setEnabled(false);
        errorCard.setVisibility(View.GONE);
        progressCard.setVisibility(View.VISIBLE);
        doneText.setVisibility(View.GONE);
        etaText.setText("");
        percentText.setText(getString(R.string.percent_format, 0));
        progressBar.setIndeterminate(true);
        stageText.setText(R.string.stage_preparing);

        final File cookies = cookiesFile().exists() ? cookiesFile() : null;
        final Uri saveTree = SaveLocation.treeUri(this);
        executor.execute(() -> {
            Downloader downloader = new Downloader(MainActivity.this, MainActivity.this);
            downloader.download(url, quality, cookies, saveTree);
        });
    }

    @Override
    public void onStage(final String stage) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            progressCard.setVisibility(View.VISIBLE);
            if ("prep".equals(stage)) {
                progressBar.setIndeterminate(true);
                stageText.setText(R.string.stage_preparing);
            } else if ("download".equals(stage)) {
                progressBar.setIndeterminate(false);
                progressBar.setProgressCompat(0, false);
                stageText.setText(R.string.stage_downloading);
            } else if ("processing".equals(stage)) {
                progressBar.setIndeterminate(true);
                stageText.setText(R.string.stage_processing);
            } else if ("saving".equals(stage)) {
                progressBar.setIndeterminate(true);
                stageText.setText(R.string.stage_saving);
            }
        });
    }

    @Override
    public void onProgress(final float percent, final long etaSeconds) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            int value = (int) Math.max(0, Math.min(100, percent));
            progressBar.setIndeterminate(false);
            progressBar.setProgressCompat(value, true);
            percentText.setText(getString(R.string.percent_format, value));
            etaText.setText(etaSeconds > 0 ? getString(R.string.eta_format, formatEta(etaSeconds)) : "");
        });
    }

    @Override
    public void onFinished(final String fileName, final Uri uri, final String quality,
                           final long sizeBytes, final String saveRoute) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            busy = false;
            downloadButton.setEnabled(true);
            progressBar.setIndeterminate(false);
            progressBar.setProgressCompat(100, true);
            percentText.setText(getString(R.string.percent_format, 100));
            etaText.setText("");
            stageText.setText(R.string.status_done_short);
            doneText.setVisibility(View.VISIBLE);
            doneText.setText(saveRoute == null || saveRoute.isEmpty()
                    ? fileName : fileName + "\n" + saveRoute);
            HistoryStore.add(MainActivity.this,
                    new HistoryStore.Item(fileName, uri.toString(), quality, sizeBytes, System.currentTimeMillis()));
            urlInput.setText("");
            page = 0;
            refreshHistory();
            toast(getString(R.string.toast_saved));
        });
    }

    @Override
    public void onFailed(final String message, final String fullLog) {
        runOnUiThread(() -> {
            if (isFinishing() || isDestroyed()) return;
            busy = false;
            downloadButton.setEnabled(true);
            progressBar.setIndeterminate(false);
            progressBar.setProgressCompat(0, false);
            percentText.setText(getString(R.string.percent_format, 0));
            etaText.setText("");
            progressCard.setVisibility(View.GONE);
            stageText.setText(R.string.status_failed);
            errorText.setText(fullLog == null || fullLog.trim().isEmpty() ? message : fullLog);
            errorCard.setVisibility(View.VISIBLE);
        });
    }

    private void copyErrorToClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("yt-dlp", errorText.getText()));
        toast(getString(R.string.error_copied));
    }

    // ---------------- cookies ----------------

    private File cookiesFile() {
        return new File(getFilesDir(), "cookies.txt");
    }

    private void pickCookiesFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_COOKIES);
        } catch (Exception e) {
            toast(getString(R.string.cookies_bad));
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_COOKIES || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        String displayName = queryDisplayName(uri);
        File target = cookiesFile();
        File temp = new File(getCacheDir(), "cookies_import.txt");
        try (InputStream in = getContentResolver().openInputStream(uri);
             OutputStream out = new FileOutputStream(temp)) {
            if (in == null) throw new Exception("no stream");
            byte[] buffer = new byte[16 * 1024];
            int read;
            long total = 0;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
                total += read;
                if (total > 8L * 1024 * 1024) break;
            }
            out.flush();
        } catch (Exception e) {
            toast(getString(R.string.cookies_bad));
            return;
        }
        if (!looksLikeCookies(temp)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            toast(getString(R.string.cookies_bad));
            return;
        }
        try {
            if (target.exists()) {
                //noinspection ResultOfMethodCallIgnored
                target.delete();
            }
            if (!temp.renameTo(target)) {
                copyFile(temp, target);
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
            }
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putString("cookies_source", displayName == null ? "cookies.txt" : displayName).apply();
            toast(getString(R.string.cookies_imported));
        } catch (Exception e) {
            toast(getString(R.string.cookies_bad));
        }
        updateCookiesStatus();
    }

    private static boolean looksLikeCookies(File file) {
        try (InputStream in = new java.io.FileInputStream(file)) {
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

    private String queryDisplayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri, null, null, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                int index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME);
                if (index >= 0) return cursor.getString(index);
            }
        } catch (Exception ignored) {
        }
        return null;
    }

    private static void copyFile(File source, File target) throws Exception {
        try (InputStream in = new java.io.FileInputStream(source);
             OutputStream out = new FileOutputStream(target)) {
            byte[] buffer = new byte[16 * 1024];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            out.flush();
        }
    }

    private void updateCookiesStatus() {
        File file = cookiesFile();
        if (file.exists() && file.length() > 0) {
            String source = getSharedPreferences(PREFS, MODE_PRIVATE)
                    .getString("cookies_source", "cookies.txt");
            cookiesStatus.setText(getString(R.string.cookies_set, source + " • " + formatBytes(file.length())));
        } else {
            cookiesStatus.setText(R.string.cookies_none);
        }
    }

    // ---------------- history ----------------

    private void refreshHistory() {
        historyItems.clear();
        historyItems.addAll(HistoryStore.load(this));

        int pageCount = Math.max(1, (historyItems.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        if (page > pageCount - 1) page = pageCount - 1;
        if (page < 0) page = 0;

        historyContainer.removeAllViews();
        emptyHistory.setVisibility(historyItems.isEmpty() ? View.VISIBLE : View.GONE);

        int start = page * PAGE_SIZE;
        int end = Math.min(start + PAGE_SIZE, historyItems.size());

        LayoutInflater inflater = LayoutInflater.from(this);
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        for (int index = start; index < end; index++) {
            HistoryStore.Item item = historyItems.get(index);
            View row = inflater.inflate(R.layout.item_history, historyContainer, false);
            TextView name = row.findViewById(R.id.itemName);
            TextView meta = row.findViewById(R.id.itemMeta);
            name.setText(item.name);

            StringBuilder metaText = new StringBuilder();
            if (item.quality != null && !item.quality.isEmpty()) metaText.append(item.quality);
            if (item.size > 0) {
                if (metaText.length() > 0) metaText.append(" • ");
                // keep "12.4 MB" together inside the RTL line
                metaText.append('\u202A').append(formatBytes(item.size)).append('\u202C');
            }
            if (item.time > 0) {
                if (metaText.length() > 0) metaText.append(" • ");
                metaText.append(format.format(new Date(item.time)));
            }
            meta.setText(metaText.toString());
            row.setOnClickListener(v -> openItem(item));
            android.widget.ImageButton open = row.findViewById(R.id.itemOpen);
            if (open != null) {
                open.setOnClickListener(v -> openItem(item));
            }
            android.widget.ImageButton delete = row.findViewById(R.id.itemDelete);
            if (delete != null) {
                delete.setOnClickListener(v -> confirmDelete(item));
            }
            historyContainer.addView(row);
        }

        pager.setVisibility(historyItems.size() > PAGE_SIZE ? View.VISIBLE : View.GONE);
        pageIndicator.setText(getString(R.string.page_indicator, page + 1, pageCount));
        prevPageButton.setEnabled(page > 0);
        nextPageButton.setEnabled(page < pageCount - 1);
    }

    private void confirmDelete(final HistoryStore.Item item) {
        new androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle(R.string.delete_title)
                .setMessage(R.string.delete_message)
                .setNegativeButton(R.string.delete_cancel, null)
                .setPositiveButton(R.string.delete_confirm, (dialog, which) -> deleteEntry(item))
                .show();
    }

    /** Deletes the real file first; the history entry only goes when that worked or it was gone. */
    private void deleteEntry(final HistoryStore.Item item) {
        try {
            DeleteResult result = deleteStoredFile(item);
            if (result.deleted || result.alreadyGone) {
                HistoryStore.remove(this, item);
                refreshHistory();
                toast(getString(result.deleted ? R.string.delete_done : R.string.delete_missing));
            } else {
                toast(getString(R.string.delete_failed, result.reason));
            }
        } catch (Exception e) {
            String reason = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            toast(getString(R.string.delete_failed, reason));
        }
    }

    private static final class DeleteResult {
        final boolean deleted;
        final boolean alreadyGone;
        final String reason;

        DeleteResult(boolean deleted, boolean alreadyGone, String reason) {
            this.deleted = deleted;
            this.alreadyGone = alreadyGone;
            this.reason = reason;
        }
    }

    private DeleteResult deleteStoredFile(HistoryStore.Item item) {
        String uriText = item.uri == null ? "" : item.uri;
        if (uriText.startsWith("content://")) {
            Uri uri = Uri.parse(uriText);
            String authority = uri.getAuthority() == null ? "" : uri.getAuthority();
            boolean document = authority.contains("documents");
            try {
                if (document) {
                    boolean ok = android.provider.DocumentsContract.deleteDocument(getContentResolver(), uri);
                    return ok ? new DeleteResult(true, false, null)
                            : new DeleteResult(false, false, getString(R.string.delete_failed, "refused"));
                }
                int rows = getContentResolver().delete(uri, null, null);
                if (rows > 0) {
                    deleteSameNameRows(item.name);
                    return new DeleteResult(true, false, null);
                }
                return new DeleteResult(false, true, null);
            } catch (SecurityException e) {
                return new DeleteResult(false, false,
                        e.getMessage() == null ? "permission" : e.getMessage());
            } catch (Exception e) {
                return new DeleteResult(false, false,
                        e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
            }
        }
        String path = uriText.startsWith("file://") ? uriText.substring("file://".length()) : uriText;
        File file = new File(path);
        if (!file.exists()) {
            return new DeleteResult(false, true, null);
        }
        boolean ok = file.delete();
        return ok ? new DeleteResult(true, false, null)
                : new DeleteResult(false, false, getString(R.string.delete_failed, file.getName()));
    }

    /** Clears trashed leftovers of the same name so a re-download starts from a clean slate. */
    private void deleteSameNameRows(String displayName) {
        try {
            Uri collection = android.provider.MediaStore.Files.getContentUri(
                    android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY);
            String selection = android.provider.MediaStore.MediaColumns.DISPLAY_NAME + "=?";
            try (Cursor cursor = getContentResolver().query(collection,
                    new String[]{android.provider.MediaStore.MediaColumns._ID}, selection,
                    new String[]{displayName}, null)) {
                if (cursor == null) return;
                java.util.List<Long> ids = new java.util.ArrayList<>();
                while (cursor.moveToNext()) ids.add(cursor.getLong(0));
                for (Long id : ids) {
                    getContentResolver().delete(
                            android.content.ContentUris.withAppendedId(collection, id), null, null);
                }
            }
        } catch (Exception ignored) {
        }
    }

    private void openItem(HistoryStore.Item item) {
        try {
            Uri uri;
            if (item.uri.startsWith("content://")) {
                uri = Uri.parse(item.uri);
            } else {
                String path = item.uri.startsWith("file://")
                        ? item.uri.substring("file://".length()) : item.uri;
                uri = FileProvider.getUriForFile(this,
                        getPackageName() + ".fileprovider", new File(path));
            }
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setDataAndType(uri, item.mime());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            toast(getString(R.string.err_open));
        }
    }

    // ---------------- helpers ----------------

    private static String formatBytes(long bytes) {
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

    private static String formatEta(long seconds) {
        if (seconds <= 0) return "";
        long minutes = seconds / 60;
        long rest = seconds % 60;
        if (minutes >= 60) {
            long hours = minutes / 60;
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes % 60, rest);
        }
        return String.format(Locale.US, "%02d:%02d", minutes, rest);
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
