package com.abdulbaset.basetvideodownloader;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ListView;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;

import java.io.File;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity implements Downloader.Listener {

    private static final int REQ_WRITE = 1001;

    private EditText urlInput;
    private Spinner qualitySpinner;
    private Button downloadButton;
    private Button clearButton;
    private ProgressBar progressBar;
    private TextView statusText;
    private TextView emptyHistory;
    private ListView historyList;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final List<HistoryStore.Item> historyItems = new ArrayList<>();
    private ArrayAdapter<String> historyAdapter;

    private volatile boolean busy = false;
    private String pendingUrl;
    private int pendingQuality;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        urlInput = findViewById(R.id.urlInput);
        qualitySpinner = findViewById(R.id.qualitySpinner);
        downloadButton = findViewById(R.id.downloadButton);
        clearButton = findViewById(R.id.clearButton);
        progressBar = findViewById(R.id.progressBar);
        statusText = findViewById(R.id.statusText);
        emptyHistory = findViewById(R.id.emptyHistory);
        historyList = findViewById(R.id.historyList);

        ArrayAdapter<CharSequence> qualityAdapter = ArrayAdapter.createFromResource(
                this, R.array.quality_options, android.R.layout.simple_spinner_item);
        qualityAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        qualitySpinner.setAdapter(qualityAdapter);

        downloadButton.setOnClickListener(v -> onDownloadClicked());
        clearButton.setOnClickListener(v -> {
            HistoryStore.clear(this);
            refreshHistory();
        });
        historyList.setOnItemClickListener((parent, view, position, id) -> openItem(position));

        refreshHistory();
        handleIncomingIntent(getIntent());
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

    private void onDownloadClicked() {
        String url = urlInput.getText().toString().trim();
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            Toast.makeText(this, R.string.err_bad_url, Toast.LENGTH_SHORT).show();
            return;
        }
        if (busy) {
            Toast.makeText(this, R.string.err_busy, Toast.LENGTH_SHORT).show();
            return;
        }
        int quality = qualitySpinner.getSelectedItemPosition();

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q
                && ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            pendingUrl = url;
            pendingQuality = quality;
            ActivityCompat.requestPermissions(this,
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, REQ_WRITE);
            return;
        }
        startDownload(url, quality);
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
            Toast.makeText(this, R.string.err_permission, Toast.LENGTH_LONG).show();
        }
        pendingUrl = null;
    }

    private void startDownload(final String url, final int quality) {
        busy = true;
        downloadButton.setEnabled(false);
        progressBar.setIndeterminate(true);
        progressBar.setProgress(0);
        statusText.setText(R.string.status_preparing);

        executor.execute(() -> {
            Downloader downloader = new Downloader(MainActivity.this, MainActivity.this);
            downloader.download(url, quality);
        });
    }

    // ---- Downloader.Listener (called from the worker thread) ----

    @Override
    public void onStage(final String stage) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            if ("prep".equals(stage)) {
                progressBar.setIndeterminate(true);
                statusText.setText(R.string.status_preparing);
            } else if ("download".equals(stage)) {
                progressBar.setIndeterminate(false);
                progressBar.setProgress(0);
                statusText.setText(R.string.status_downloading);
            } else if ("processing".equals(stage)) {
                progressBar.setIndeterminate(true);
                statusText.setText(R.string.status_processing);
            } else if ("saving".equals(stage)) {
                progressBar.setIndeterminate(true);
                statusText.setText(R.string.status_saving);
            }
        });
    }

    @Override
    public void onProgress(final float percent, final long etaSeconds) {
        runOnUiThread(() -> {
            if (isFinishing()) return;
            int value = (int) Math.max(0, Math.min(100, percent));
            progressBar.setIndeterminate(false);
            progressBar.setProgress(value);
            String text = getString(R.string.status_downloading) + " " + value + "%";
            if (etaSeconds > 0) {
                text += " • " + formatEta(etaSeconds);
            }
            statusText.setText(text);
        });
    }

    @Override
    public void onFinished(final String fileName, final Uri uri, final String quality) {
        runOnUiThread(() -> {
            busy = false;
            downloadButton.setEnabled(true);
            progressBar.setIndeterminate(false);
            progressBar.setProgress(100);
            statusText.setText(getString(R.string.status_done, fileName));
            HistoryStore.add(MainActivity.this,
                    new HistoryStore.Item(fileName, uri.toString(), quality, System.currentTimeMillis()));
            urlInput.setText("");
            refreshHistory();
            Toast.makeText(MainActivity.this, R.string.toast_saved, Toast.LENGTH_SHORT).show();
        });
    }

    @Override
    public void onFailed(final String message) {
        runOnUiThread(() -> {
            busy = false;
            downloadButton.setEnabled(true);
            progressBar.setIndeterminate(false);
            progressBar.setProgress(0);
            statusText.setText(getString(R.string.status_failed, message));
        });
    }

    // ---- history ----

    private void refreshHistory() {
        historyItems.clear();
        historyItems.addAll(HistoryStore.load(this));

        List<String> rows = new ArrayList<>();
        DateFormat format = DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT);
        for (HistoryStore.Item item : historyItems) {
            String when = item.time > 0 ? format.format(new Date(item.time)) : "";
            rows.add(item.name + "\n" + item.quality + (when.isEmpty() ? "" : " • " + when));
        }
        historyAdapter = new ArrayAdapter<>(this, android.R.layout.simple_list_item_1, rows);
        historyList.setAdapter(historyAdapter);
        emptyHistory.setVisibility(rows.isEmpty() ? View.VISIBLE : View.GONE);
        historyList.setVisibility(rows.isEmpty() ? View.GONE : View.VISIBLE);
    }

    private void openItem(int position) {
        if (position < 0 || position >= historyItems.size()) return;
        HistoryStore.Item item = historyItems.get(position);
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
            Toast.makeText(this, R.string.err_open, Toast.LENGTH_SHORT).show();
        }
    }

    private static String formatEta(long seconds) {
        if (seconds <= 0) return "";
        long minutes = seconds / 60;
        long rest = seconds % 60;
        return String.format(Locale.US, "%02d:%02d", minutes, rest);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
