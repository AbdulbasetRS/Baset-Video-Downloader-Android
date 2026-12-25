package com.abdulbaset.basetvideodownloader;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class AboutActivity extends AppCompatActivity {

    private static final String REPO_API =
            "https://api.github.com/repos/AbdulbasetRS/Baset-Video-Downloader-Android/releases/latest";

    private TextView versionValue;
    private TextView updateResult;
    private MaterialButton checkButton;
    private MaterialButton openReleaseButton;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private String releaseUrl;

    private static final class Link {
        final String label;
        final String url;
        final int icon;

        Link(String label, String url, int icon) {
            this.label = label;
            this.url = url;
            this.icon = icon;
        }
    }

    private static final Link[] FOLLOW_LINKS = {
            new Link("GitHub", "https://github.com/AbdulbasetRS", R.drawable.ic_brand_github),
            new Link("LinkedIn", "https://www.linkedin.com/in/abdulbaset-r-sayed", R.drawable.ic_brand_linkedin),
            new Link("Instagram", "https://www.instagram.com/abdulbaset_rs/", R.drawable.ic_brand_instagram),
            new Link("Facebook", "https://www.facebook.com/AbdulBasetRedaSayed/", R.drawable.ic_brand_facebook),
            new Link("X", "https://x.com/AbdulBasetRS", R.drawable.ic_brand_x),
    };

    private static final Link[] SUPPORT_LINKS = {
            new Link("Buy Me a Coffee", "https://buymeacoffee.com/abdulbaset", R.drawable.ic_brand_buymeacoffee),
            new Link("GitHub Sponsors", "https://github.com/sponsors/AbdulbasetRS", R.drawable.ic_brand_githubsponsors),
            new Link("PayPal", "https://paypal.me/abdulbasetrs", R.drawable.ic_brand_paypal),
    };

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_about);

        MaterialToolbar toolbar = findViewById(R.id.aboutToolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        versionValue = findViewById(R.id.aboutVersion);
        versionValue.setText(getString(R.string.about_version, versionName(), versionCode()));

        updateResult = findViewById(R.id.updateResult);
        checkButton = findViewById(R.id.checkUpdatesButton);
        openReleaseButton = findViewById(R.id.openReleaseButton);

        checkButton.setOnClickListener(v -> checkForUpdates());
        openReleaseButton.setOnClickListener(v -> openUrl(releaseUrl));
        openReleaseButton.setVisibility(View.GONE);

        addLinkRows(findViewById(R.id.followContainer), FOLLOW_LINKS);
        addLinkRows(findViewById(R.id.supportContainer), SUPPORT_LINKS);

        findViewById(R.id.repositoryRow).setOnClickListener(v ->
                openUrl("https://github.com/AbdulbasetRS/Baset-Video-Downloader-Android"));
    }

    private void addLinkRows(LinearLayout container, Link[] links) {
        LayoutInflater inflater = LayoutInflater.from(this);
        for (Link link : links) {
            View row = inflater.inflate(R.layout.item_link, container, false);
            ((ImageView) row.findViewById(R.id.linkIcon)).setImageResource(link.icon);
            ((TextView) row.findViewById(R.id.linkLabel)).setText(link.label);
            ((TextView) row.findViewById(R.id.linkValue)).setText(link.url);
            row.setOnClickListener(v -> openUrl(link.url));
            container.addView(row);
        }
    }

    private String versionName() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            if (info.versionName != null && !info.versionName.trim().isEmpty()) return info.versionName;
        } catch (PackageManager.NameNotFoundException ignored) {
        }
        return BuildConfig.VERSION_NAME;
    }

    private long versionCode() {
        try {
            PackageInfo info = getPackageManager().getPackageInfo(getPackageName(), 0);
            return android.os.Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
        } catch (PackageManager.NameNotFoundException ignored) {
            return BuildConfig.VERSION_CODE;
        }
    }

    private void checkForUpdates() {
        checkButton.setEnabled(false);
        openReleaseButton.setVisibility(View.GONE);
        updateResult.setText(R.string.about_checking);
        final String installed = versionName();

        executor.execute(() -> {
            String latestTag = null;
            String htmlUrl = null;
            String error = null;
            HttpURLConnection connection = null;
            try {
                URL url = new URL(REPO_API);
                connection = (HttpURLConnection) url.openConnection();
                connection.setRequestProperty("Accept", "application/vnd.github+json");
                connection.setRequestProperty("User-Agent", "BasetVideoDownloader");
                connection.setConnectTimeout(10000);
                connection.setReadTimeout(10000);
                int code = connection.getResponseCode();
                if (code != 200) {
                    error = "HTTP " + code;
                } else {
                    StringBuilder body = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(connection.getInputStream(), "UTF-8"))) {
                        String line;
                        while ((line = reader.readLine()) != null) body.append(line);
                    }
                    JSONObject json = new JSONObject(body.toString());
                    latestTag = json.optString("tag_name", null);
                    htmlUrl = json.optString("html_url", null);
                }
            } catch (Exception e) {
                error = e.getClass().getSimpleName();
            } finally {
                if (connection != null) connection.disconnect();
            }

            final String tag = latestTag;
            final String link = htmlUrl;
            final String failure = error;
            runOnUiThread(() -> {
                checkButton.setEnabled(true);
                if (failure != null || tag == null) {
                    updateResult.setText(getString(R.string.about_check_failed,
                            failure == null ? "?" : failure));
                    return;
                }
                releaseUrl = link;
                if (isNewer(tag, installed)) {
                    updateResult.setText(getString(R.string.about_update_available, tag));
                    openReleaseButton.setVisibility(View.VISIBLE);
                } else {
                    updateResult.setText(getString(R.string.about_up_to_date, installed));
                }
            });
        });
    }

    /** Compares dotted version numbers, ignoring a leading v. */
    private static boolean isNewer(String candidate, String installed) {
        String[] a = candidate.replaceFirst("^[vV]", "").split("[.-]");
        String[] b = installed.replaceFirst("^[vV]", "").split("[.-]");
        int count = Math.max(a.length, b.length);
        for (int i = 0; i < count; i++) {
            int left = i < a.length ? parseInt(a[i]) : 0;
            int right = i < b.length ? parseInt(b[i]) : 0;
            if (left != right) return left > right;
        }
        return false;
    }

    private static int parseInt(String value) {
        try {
            return Integer.parseInt(value.replaceAll("[^0-9]", ""));
        } catch (Exception e) {
            return 0;
        }
    }

    private void openUrl(String url) {
        if (url == null) return;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(url));
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this, R.string.err_open, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
