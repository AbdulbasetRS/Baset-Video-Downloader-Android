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
    private static final String KEY_LAST_INSTAGRAM = "last_instagram_start";

    private TextInputLayout linkField;
    private TextInputEditText urlInput;
    private MaterialAutoCompleteTextView qualityInput;
    private MaterialButton downloadButton;
    private MaterialButton copyErrorButton;
    private MaterialButton hideErrorButton;
    private MaterialCardView progressCard;
    private MaterialCardView errorCard;
    private LinearProgressIndicator progressBar;
    private TextView stageText;
    private TextView percentText;
    private TextView etaText;
    private TextView doneText;
    private TextView errorText;
    private TextView errorMessage;
    private TextView emptyHistory;
    private LinearLayout historyContainer;
    private LinearLayout pager;
    private TextView pageIndicator;
    private MaterialButton prevPageButton;
    private MaterialButton nextPageButton;
    private MaterialToolbar toolbar;
    private MaterialCardView engineBanner;
    private TextView engineBannerText;
    private MaterialButton engineRetryButton;
    private MaterialButton openCookiesButton;
    private EngineManager engine;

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
        engine = new EngineManager(this);
        engineBanner = findViewById(R.id.engineBanner);
        engineBannerText = findViewById(R.id.engineBannerText);
        engineRetryButton = findViewById(R.id.engineRetryButton);
        openCookiesButton = findViewById(R.id.openCookiesButton);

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
        errorMessage = findViewById(R.id.errorMessage);
        copyErrorButton = findViewById(R.id.copyErrorButton);
        hideErrorButton = findViewById(R.id.hideErrorButton);
        emptyHistory = findViewById(R.id.emptyHistory);
        historyContainer = findViewById(R.id.historyContainer);
        pager = findViewById(R.id.pager);
        pageIndicator = findViewById(R.id.pageIndicator);
        prevPageButton = findViewById(R.id.prevPageButton);
        nextPageButton = findViewById(R.id.nextPageButton);

        String[] rawQualityOptions = getResources().getStringArray(R.array.quality_options);
        qualityOptions = new String[rawQualityOptions.length];
        for (int i = 0; i < rawQualityOptions.length; i++) {
            qualityOptions[i] = isolateLtr(rawQualityOptions[i]);
        }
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
        openCookiesButton.setOnClickListener(v -> openCookiesSettings());
        engineRetryButton.setOnClickListener(v -> runEngineEnsure());

        updateEngineLabel();
        refreshHistory();
        handleIncomingIntent(getIntent());

        updateEngineBanner(engine.state());
        checkEngineAsync();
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
            runEngineEnsure();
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
        EngineManager.State state = engine.state();
        String version = state.knowsVersion() ? state.realVersion : null;
        if (toolbar != null) {
            if (version == null || version.trim().isEmpty()) {
                toolbar.setSubtitle(null);
            } else {
                toolbar.setSubtitle(getString(R.string.engine_label, version));
            }
        }
    }

    /** Reads the engine's real version and shows or hides the banner. Never guesses. */
    private void checkEngineAsync() {
        executor.execute(() -> {
            final EngineManager.State state = engine.refresh();
            runOnUiThread(() -> {
                updateEngineLabel();
                updateEngineBanner(state);
            });
        });
    }

    /** Re-renders the banner from what is stored, without touching the engine. */
    public void renderEngineBanner() {
        updateEngineBanner(engine.state());
    }

    private void updateEngineBanner(EngineManager.State state) {
        if (engineBanner == null) return;
        boolean hasError = state.lastError != null && !state.lastError.trim().isEmpty();
        // nothing to say when the version could not be read and no attempt has failed yet:
        // the first download tries the engine and records a real error if it cannot be fixed
        if (!state.stale || (!state.knowsVersion() && !hasError)) {
            engineBanner.setVisibility(View.GONE);
            return;
        }
        String text = state.knowsVersion()
                ? getString(R.string.engine_banner_old, state.realVersion)
                : getString(R.string.engine_banner_unknown);
        if (hasError) {
            text = text + "\n" + getString(R.string.engine_banner_error, state.lastError);
        }
        engineBannerText.setText(text);
        engineBanner.setVisibility(View.VISIBLE);
    }

    private void runEngineEnsure() {
        toast(getString(R.string.engine_updating));
        engineRetryButton.setEnabled(false);
        executor.execute(() -> {
            final EngineManager.State state = engine.ensureCurrent(MainActivity.this::onStage);
            runOnUiThread(() -> {
                engineRetryButton.setEnabled(true);
                updateEngineLabel();
                updateEngineBanner(state);
                toast(state.stale
                        ? getString(R.string.engine_update_failed,
                            state.lastError == null ? getString(R.string.engine_unknown) : state.lastError)
                        : getString(R.string.engine_uptodate, String.valueOf(state.realVersion)));
            });
        });
    }

    private void openCookiesSettings() {
        Intent intent = new Intent(this, SettingsActivity.class);
        intent.putExtra(SettingsActivity.EXTRA_SCROLL_TO, SettingsActivity.SCROLL_COOKIES);
        startActivity(intent);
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
        if (UrlRules.isInstagram(url) && instagramCooldownLeft() > 0) {
            stageText.setText(R.string.status_failed);
            errorMessage.setText(getString(R.string.err_instagram_cooldown, instagramCooldownLeft()));
            errorMessage.setVisibility(View.VISIBLE);
            errorText.setText("");
            errorText.setVisibility(View.GONE);
            openCookiesButton.setVisibility(View.GONE);
            errorCard.setVisibility(View.VISIBLE);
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

    /** Instagram rate-limits repeated links; keep a minute between them. */
    private long instagramCooldownLeft() {
        long last = getSharedPreferences(PREFS, MODE_PRIVATE).getLong(KEY_LAST_INSTAGRAM, 0L);
        long left = 60_000L - (System.currentTimeMillis() - last);
        return left > 0 ? (left + 999L) / 1000L : 0L;
    }

    private void startDownload(final String url, final int quality) {
        if (UrlRules.isInstagram(url)) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putLong(KEY_LAST_INSTAGRAM, System.currentTimeMillis()).apply();
        }
        busy = true;
        downloadButton.setEnabled(false);
        errorCard.setVisibility(View.GONE);
        progressCard.setVisibility(View.VISIBLE);
        doneText.setVisibility(View.GONE);
        etaText.setText("");
        percentText.setText(getString(R.string.percent_format, 0));
        progressBar.setIndeterminate(true);
        stageText.setText(R.string.stage_preparing);

        final File cookies = CookieStore.loaded(this) ? CookieStore.file(this) : null;
        final Uri saveTree = SaveLocation.treeUri(this);
        executor.execute(() -> {
            // the engine is brought up to date before the first download, not beside it
            final EngineManager.State state = engine.ensureCurrent(MainActivity.this::onStage);
            runOnUiThread(() -> {
                updateEngineLabel();
                updateEngineBanner(state);
            });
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
            } else if ("retrying".equals(stage)) {
                progressBar.setIndeterminate(true);
                stageText.setText(R.string.stage_retrying);
            } else if ("converting".equals(stage)) {
                progressBar.setIndeterminate(false);
                progressBar.setProgressCompat(0, false);
                stageText.setText(R.string.stage_converting);
                percentText.setText(getString(R.string.percent_format, 0));
                etaText.setText("");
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
                           final String qualityCode, final long sizeBytes, final String saveRoute,
                           final String routeCode, final String folder, final String note,
                           final long durationMs, final int width, final int height) {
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
            String doneLine = saveRoute == null || saveRoute.isEmpty()
                    ? fileName : fileName + "\n" + saveRoute;
            if (note != null && !note.trim().isEmpty()) {
                doneLine = doneLine + "\n" + note;
            }
            doneText.setText(doneLine);
            HistoryStore.add(MainActivity.this, new HistoryStore.Item(
                    fileName, uri.toString(), quality, sizeBytes, System.currentTimeMillis(),
                    durationMs, width, height,
                    routeCode == null ? "" : routeCode, folder == null ? "" : folder,
                    qualityCode == null ? "" : qualityCode));
            urlInput.setText("");
            page = 0;
            refreshHistory();
            toast(getString(R.string.toast_saved));
        });
    }

    @Override
    public void onFailed(final String message, final String fullLog, final boolean instagramBlocked) {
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
            // the explanation stands on its own; the box below keeps only yt-dlp's raw output
            boolean hasMessage = message != null && !message.trim().isEmpty();
            errorMessage.setText(hasMessage ? message : "");
            errorMessage.setVisibility(hasMessage ? View.VISIBLE : View.GONE);
            errorText.setText(fullLog == null ? "" : fullLog.trim());
            errorText.setVisibility(fullLog == null || fullLog.trim().isEmpty() ? View.GONE : View.VISIBLE);
            openCookiesButton.setVisibility(instagramBlocked ? View.VISIBLE : View.GONE);
            errorCard.setVisibility(View.VISIBLE);
        });
    }

    private void copyErrorToClipboard() {
        ClipboardManager clipboard = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) return;
        clipboard.setPrimaryClip(ClipData.newPlainText("yt-dlp", errorText.getText()));
        toast(getString(R.string.error_copied));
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

            // two short values only here: a third one made the line long enough for the
            // ellipsis to land inside a value. The full date lives in the expanded panel.
            StringBuilder metaText = new StringBuilder();
            String qualityText = qualityText(item);
            if (!qualityText.isEmpty()) {
                metaText.append(qualityText);
            }
            if (item.size > 0) {
                if (metaText.length() > 0) metaText.append(" • ");
                metaText.append(isolate(formatBytes(item.size)));
            }
            meta.setText(metaText.toString());

            final View details = row.findViewById(R.id.itemDetails);
            bindDetails(row, item, format);
            row.setOnClickListener(v -> {
                boolean opening = details.getVisibility() != View.VISIBLE;
                details.setVisibility(opening ? View.VISIBLE : View.GONE);
                if (opening) refreshFilePresence(row, item);
            });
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

    /** Fills the expanded panel from what the entry actually recorded; nothing is invented. */
    private void bindDetails(View row, HistoryStore.Item item, DateFormat format) {
        TextView name = row.findViewById(R.id.detailName);
        TextView size = row.findViewById(R.id.detailSize);
        TextView duration = row.findViewById(R.id.detailDuration);
        TextView resolution = row.findViewById(R.id.detailResolution);
        TextView quality = row.findViewById(R.id.detailQuality);
        TextView location = row.findViewById(R.id.detailLocation);
        TextView date = row.findViewById(R.id.detailDate);

        setDetail(name, getString(R.string.detail_name, isolate(item.name)));
        setDetail(size, item.size > 0
                ? getString(R.string.detail_size, isolate(formatBytes(item.size))) : null);
        setDetail(duration, item.durationMs > 0
                ? getString(R.string.detail_duration, isolate(formatDuration(item.durationMs))) : null);
        setDetail(resolution, item.width > 0 && item.height > 0
                ? getString(R.string.detail_resolution, isolate(item.width + "\u00D7" + item.height)) : null);
        String qualityLine = qualityText(item);
        setDetail(quality, qualityLine.isEmpty() ? null
                : getString(R.string.detail_quality, qualityLine));
        if (location != null) {
            String where = routeText(item.routeCode, item.folder);
            location.setText(where == null
                    ? getString(R.string.detail_location_unknown)
                    : getString(R.string.detail_location, where));
        }
        setDetail(date, item.time > 0
                ? getString(R.string.detail_date, isolate(format.format(new Date(item.time)))) : null);
    }

    /** The quality in the app's current language; old entries keep the text they were saved with. */
    private String qualityText(HistoryStore.Item item) {
        String code = item.qualityCode == null ? "" : item.qualityCode.trim();
        if (code.isEmpty()) code = codeFromLegacyLabel(item.quality);
        int res;
        switch (code) {
            case "1080p": res = R.string.quality_mp4_1080; break;
            case "720p": res = R.string.quality_mp4_720; break;
            case "480p": res = R.string.quality_mp4_480; break;
            case "360p": res = R.string.quality_mp4_360; break;
            case "mp3": res = R.string.quality_mp3; break;
            case "best": res = R.string.quality_mp4_best; break;
            default: res = 0; break;
        }
        if (res != 0) return isolateLtr(getString(res));
        return item.quality == null ? "" : isolateLtr(item.quality);
    }

    /**
     * Where a saved file actually is, in words a person would use. The route code is internal
     * and never shown; a folder name keeps its own direction inside the Arabic sentence.
     */
    private String routeText(String code, String folder) {
        if (code == null || code.trim().isEmpty()) return null;
        String name = folder == null || folder.trim().isEmpty() ? null : isolate(folder);
        switch (code) {
            case "gallery_video":
                return name == null ? getString(R.string.route_gallery_video_plain)
                        : getString(R.string.route_gallery_video, name);
            case "gallery_audio":
                return name == null ? getString(R.string.route_gallery_audio_plain)
                        : getString(R.string.route_gallery_audio, name);
            case "app_folder":
                return name == null ? getString(R.string.route_app_folder_plain)
                        : getString(R.string.route_app_folder, name);
            case "public_folder":
                return name == null ? getString(R.string.route_downloads_plain)
                        : getString(R.string.route_downloads, name);
            case "custom":
                return name == null ? getString(R.string.route_custom_folder_plain)
                        : getString(R.string.route_custom_folder, name);
            default:
                return null;
        }
    }

    /**
     * Entries saved before the app kept a code only carry their label text. Recover the code
     * from it so an older entry reads the same way as a new one.
     */
    static String codeFromLegacyLabel(String label) {
        if (label == null) return "";
        String text = label.trim();
        if (text.isEmpty()) return "";
        if (text.contains("MP3")) return "mp3";
        if (text.contains("1080")) return "1080p";
        if (text.contains("720")) return "720p";
        if (text.contains("480")) return "480p";
        if (text.contains("360")) return "360p";
        return "best";
    }

    /**
     * A short label that keeps the order it was written in, whatever the paragraph direction.
     * The quality label is authored "the words, then the format", and this keeps it that way
     * on screen instead of letting the bidi algorithm swap the two around.
     */
    static String isolateLtr(String text) {
        if (text == null) return "";
        return "\u2066" + text + "\u2069";
    }

    /** Keeps a Latin or numeric run in its own direction inside an Arabic sentence. */
    static String isolate(String text) {
        if (text == null) return "";
        return "\u2068" + text + "\u2069";
    }

    private void setDetail(TextView view, String text) {
        if (view == null) return;
        if (text == null || text.trim().isEmpty()) {
            view.setVisibility(View.GONE);
        } else {
            view.setText(text);
            view.setVisibility(View.VISIBLE);
        }
    }

    /** A recorded location can still be wrong if the file was removed outside the app. */
    private void refreshFilePresence(View row, HistoryStore.Item item) {
        final TextView location = row.findViewById(R.id.detailLocation);
        if (location == null) return;
        final String recorded = location.getText().toString();
        executor.execute(() -> {
            if (fileStillThere(item)) return;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                location.setText(getString(R.string.detail_location_missing, recorded));
            });
        });
    }

    private boolean fileStillThere(HistoryStore.Item item) {
        try {
            Uri uri = Uri.parse(item.uri);
            if ("file".equals(uri.getScheme())) {
                String path = uri.getPath();
                return path != null && new File(path).isFile();
            }
            try (android.os.ParcelFileDescriptor pfd = getContentResolver().openFileDescriptor(uri, "r")) {
                return pfd != null;
            }
        } catch (Exception e) {
            return false;
        }
    }

    static String formatDuration(long millis) {
        long totalSeconds = Math.max(0L, millis / 1000L);
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        if (hours > 0) {
            return String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds);
        }
        return String.format(Locale.US, "%d:%02d", minutes, seconds);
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
