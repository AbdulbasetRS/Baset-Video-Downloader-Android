package com.abdulbaset.basetvideodownloader;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.yausername.youtubedl_android.YoutubeDL;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class SettingsActivity extends AppCompatActivity {

    private static final int REQ_TREE = 3001;
    private static final int REQ_COOKIES = 3002;
    public static final String EXTRA_SCROLL_TO = "scroll_to";
    public static final String SCROLL_COOKIES = "cookies";

    private TextView folderValue;
    private TextView folderNote;
    private MaterialButton chooseFolder;
    private MaterialButton resetFolder;
    private TextView cookiesValue;
    private TextView engineValue;
    private TextView engineNote;
    private EngineManager engine;
    private MaterialButton updateEngine;
    private MaterialButtonToggleGroup languageGroup;
    private MaterialButtonToggleGroup themeGroup;
    private boolean binding = true;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        MaterialToolbar toolbar = findViewById(R.id.settingsToolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        folderValue = findViewById(R.id.folderValue);
        folderNote = findViewById(R.id.folderNote);
        chooseFolder = findViewById(R.id.chooseFolderButton);
        resetFolder = findViewById(R.id.resetFolderButton);
        cookiesValue = findViewById(R.id.cookiesValue);
        engine = new EngineManager(this);
        engineValue = findViewById(R.id.engineValue);
        engineNote = findViewById(R.id.engineNote);
        updateEngine = findViewById(R.id.updateEngineButton);
        languageGroup = findViewById(R.id.languageGroup);
        themeGroup = findViewById(R.id.themeGroup);

        chooseFolder.setOnClickListener(v -> pickFolder());
        resetFolder.setOnClickListener(v -> {
            SaveLocation.clear(this);
            updateFolderUi();
            Toast.makeText(this, R.string.settings_folder_reset, Toast.LENGTH_SHORT).show();
        });
        updateEngine.setOnClickListener(v -> runEngineUpdate());
        findViewById(R.id.importCookiesButton).setOnClickListener(v -> pickCookiesFile());
        findViewById(R.id.clearCookiesButton).setOnClickListener(v -> {
            if (CookieStore.clear(this)) {
                Toast.makeText(this, R.string.cookies_cleared, Toast.LENGTH_SHORT).show();
            }
            updateCookiesUi();
        });

        findViewById(R.id.aboutRow).setOnClickListener(v ->
                startActivity(new Intent(this, AboutActivity.class)));

        languageGroup.check(AppPrefs.LANGUAGE_ENGLISH.equals(AppPrefs.language(this))
                ? R.id.langEnglish : R.id.langArabic);
        String theme = AppPrefs.theme(this);
        if (AppPrefs.THEME_LIGHT.equals(theme)) {
            themeGroup.check(R.id.themeLight);
        } else if (AppPrefs.THEME_DARK.equals(theme)) {
            themeGroup.check(R.id.themeDark);
        } else {
            themeGroup.check(R.id.themeSystem);
        }
        binding = false;

        languageGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (binding || !isChecked) return;
            AppPrefs.applyLanguage(this,
                    checkedId == R.id.langEnglish ? AppPrefs.LANGUAGE_ENGLISH : AppPrefs.LANGUAGE_ARABIC);
        });
        themeGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (binding || !isChecked) return;
            String chosen = checkedId == R.id.themeLight ? AppPrefs.THEME_LIGHT
                    : checkedId == R.id.themeDark ? AppPrefs.THEME_DARK : AppPrefs.THEME_SYSTEM;
            AppPrefs.applyTheme(this, chosen);
        });

        updateFolderUi();
        updateCookiesUi();
        updateEngineUi();

        if (SCROLL_COOKIES.equals(getIntent().getStringExtra(EXTRA_SCROLL_TO))) {
            final androidx.core.widget.NestedScrollView scroll = findViewById(R.id.settingsScroll);
            final View card = findViewById(R.id.cookiesCard);
            if (scroll != null && card != null) {
                scroll.post(() -> scroll.smoothScrollTo(0, card.getTop()));
            }
        }
    }

    private void pickCookiesFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        try {
            startActivityForResult(intent, REQ_COOKIES);
        } catch (Exception e) {
            Toast.makeText(this, R.string.cookies_bad, Toast.LENGTH_LONG).show();
        }
    }

    private void updateCookiesUi() {
        cookiesValue.setText(CookieStore.statusLine(this));
        findViewById(R.id.clearCookiesButton).setVisibility(
                CookieStore.loaded(this) ? View.VISIBLE : View.GONE);
    }

    private void pickFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
                | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQ_TREE);
        } catch (Exception e) {
            Toast.makeText(this, R.string.settings_folder_failed, Toast.LENGTH_LONG).show();
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        if (requestCode == REQ_COOKIES) {
            Uri picked = data.getData();
            boolean ok = CookieStore.importFrom(this, picked, CookieStore.displayName(this, picked));
            Toast.makeText(this, ok ? R.string.cookies_imported : R.string.cookies_bad,
                    ok ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
            updateCookiesUi();
            return;
        }
        if (requestCode != REQ_TREE) {
            return;
        }
        Uri tree = data.getData();
        SaveLocation.takePermission(this, tree);
        SaveLocation.set(this, tree, SaveLocation.queryFolderName(this, tree));
        updateFolderUi();
        Toast.makeText(this, R.string.settings_folder_saved, Toast.LENGTH_SHORT).show();
    }

    private void updateFolderUi() {
        Uri tree = SaveLocation.treeUri(this);
        if (tree == null) {
            folderValue.setText(R.string.settings_folder_default);
            folderNote.setVisibility(View.GONE);
            resetFolder.setVisibility(View.GONE);
        } else {
            String name = SaveLocation.displayName(this);
            folderValue.setText(name == null ? tree.getLastPathSegment() : name);
            folderNote.setVisibility(View.VISIBLE);
            resetFolder.setVisibility(View.VISIBLE);
        }
    }

    private void updateEngineUi() {
        executor.execute(() -> {
            final EngineManager.State state = engine.refresh();
            runOnUiThread(() -> {
                engineValue.setText(state.knowsVersion()
                        ? getString(R.string.engine_label, state.realVersion)
                        : getString(R.string.engine_unknown));
                String note = null;
                if (state.stale && state.lastError != null && !state.lastError.trim().isEmpty()) {
                    note = getString(R.string.engine_banner_error, state.lastError);
                } else if (state.stale) {
                    note = getString(R.string.engine_stale_note);
                }
                engineNote.setText(note == null ? "" : note);
                engineNote.setVisibility(note == null ? View.GONE : View.VISIBLE);
            });
        });
    }

    private void runEngineUpdate() {
        updateEngine.setEnabled(false);
        Toast.makeText(this, R.string.engine_updating, Toast.LENGTH_SHORT).show();
        executor.execute(() -> {
            final EngineManager.State state = engine.ensureCurrent(null);
            runOnUiThread(() -> {
                updateEngine.setEnabled(true);
                updateEngineUi();
                String message = state.stale
                        ? getString(R.string.engine_update_failed,
                            state.lastError == null ? getString(R.string.engine_unknown) : state.lastError)
                        : getString(R.string.engine_uptodate, String.valueOf(state.realVersion));
                Toast.makeText(this, message, Toast.LENGTH_LONG).show();
            });
        });
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        executor.shutdown();
    }
}
