package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.util.TypedValue;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;

import com.sereyt.androidnsexporter.R;
import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;
import com.sereyt.androidnsexporter.data.SettingsTransfer;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;

/** Profile management: list, tap to edit, create new. */
public class SettingsActivity extends ThemedActivity {

    private static final int REQUEST_IMPORT_SETTINGS = 4001;
    private static final int REQUEST_EXPORT_SETTINGS = 4002;

    private ScrollView scroll;
    private LinearLayout content;
    private ProfileStore store;
    private String pendingExportJson;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProfileStore(this);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.attr.colorBackground));

        LinearLayout header = Ui.appBar(this, getString(R.string.settings_title), null, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        finish();
                    }
                }, null);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 32));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        setContentView(root);
        Ui.edgeToEdge(this, root);
        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ensureChrome()) {
            return;
        }
        store = new ProfileStore(this);
        render();
    }

    private void render() {
        content.removeAllViews();
        List<Profile> profiles = store.getProfiles();
        String currentId = store.getCurrentId();

        if (profiles.isEmpty()) {
            LinearLayout card = Ui.addCard(content, 16);
            card.addView(Ui.text(this, getString(R.string.settings_profiles_empty_title), 18f,
                    R.attr.colorOnSurface, Ui.semibold(this)));
            TextView body = Ui.text(this, getString(R.string.settings_profiles_empty_body),
                    14f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
            body.setLineSpacing(0f, 1.15f);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = Ui.dp(this, 8);
            card.addView(body, lp);
        } else {
            TextView label = Ui.sectionLabel(this, getString(R.string.settings_profiles_section));
            LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            labelLp.topMargin = Ui.dp(this, 20);
            labelLp.bottomMargin = Ui.dp(this, 4);
            content.addView(label, labelLp);

            TextView hint = Ui.text(this, getString(R.string.settings_profiles_hint),
                    12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
            LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            hintLp.bottomMargin = Ui.dp(this, 8);
            content.addView(hint, hintLp);

            for (int i = 0; i < profiles.size(); i++) {
                Profile p = profiles.get(i);
                content.addView(profileCard(p, p.id.equals(currentId), i == 0));
            }
        }

        Button create = Ui.button(this, getString(R.string.settings_create_profile), true);
        create.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(SettingsActivity.this, ProfileEditActivity.class);
                startActivity(intent);
            }
        });
        LinearLayout.LayoutParams createLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        createLp.topMargin = Ui.dp(this, 20);
        content.addView(create, createLp);

        // Appearance: light / dark / follow system.
        TextView appearanceLabel = Ui.sectionLabel(this, getString(R.string.settings_appearance_section));
        LinearLayout.LayoutParams appearanceLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        appearanceLabelLp.topMargin = Ui.dp(this, 28);
        appearanceLabelLp.bottomMargin = Ui.dp(this, 8);
        content.addView(appearanceLabel, appearanceLabelLp);

        LinearLayout appearanceCard = Ui.card(this);
        RadioGroup themeGroup = new RadioGroup(this);
        themeGroup.setOrientation(RadioGroup.VERTICAL);
        final int idSystem = 1001;
        final int idLight = 1002;
        final int idDark = 1003;
        String currentMode = ThemeManager.getMode(this);
        themeGroup.addView(radioOption(getString(R.string.settings_theme_system), idSystem,
                ThemeManager.SYSTEM.equals(currentMode)));
        themeGroup.addView(radioOption(getString(R.string.settings_theme_light), idLight,
                ThemeManager.LIGHT.equals(currentMode)));
        themeGroup.addView(radioOption(getString(R.string.settings_theme_dark), idDark,
                ThemeManager.DARK.equals(currentMode)));
        themeGroup.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                String selected;
                if (checkedId == idSystem) {
                    selected = ThemeManager.SYSTEM;
                } else if (checkedId == idLight) {
                    selected = ThemeManager.LIGHT;
                } else {
                    selected = ThemeManager.DARK;
                }
                if (!selected.equals(ThemeManager.getMode(SettingsActivity.this))) {
                    ThemeManager.setMode(SettingsActivity.this, selected);
                    SettingsActivity.this.recreate();
                }
            }
        });
        appearanceCard.addView(themeGroup);
        TextView themeHint = Ui.text(this, getString(R.string.settings_theme_hint),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        themeHint.setLineSpacing(0f, 1.1f);
        LinearLayout.LayoutParams themeHintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        themeHintLp.topMargin = Ui.dp(this, 4);
        appearanceCard.addView(themeHint, themeHintLp);
        content.addView(appearanceCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Language.
        TextView languageLabel = Ui.sectionLabel(this, getString(R.string.settings_language_section));
        LinearLayout.LayoutParams languageLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        languageLabelLp.topMargin = Ui.dp(this, 28);
        languageLabelLp.bottomMargin = Ui.dp(this, 8);
        content.addView(languageLabel, languageLabelLp);

        LinearLayout languageCard = Ui.card(this);
        languageCard.setBackgroundResource(R.drawable.bg_card_ripple);
        languageCard.setClickable(true);
        languageCard.setFocusable(true);
        final String[] languageCodes = LanguageManager.getLanguageCodes();
        final String[] languageNames = LanguageManager.getLanguageNames();
        String currentLanguage = LanguageManager.getEffectiveLanguage(this);
        int currentIndex = 0;
        for (int i = 0; i < languageCodes.length; i++) {
            if (languageCodes[i].equals(currentLanguage)) {
                currentIndex = i;
                break;
            }
        }
        final int initialLanguageIndex = currentIndex;
        languageCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(SettingsActivity.this)
                        .setTitle(getString(R.string.language_picker_title))
                        .setSingleChoiceItems(languageNames, initialLanguageIndex,
                                new DialogInterface.OnClickListener() {
                                    @Override
                                    public void onClick(DialogInterface dialog, int which) {
                                        dialog.dismiss();
                                        String selected = languageCodes[which];
                                        if (!selected.equals(
                                                LanguageManager.getLanguage(SettingsActivity.this))) {
                                            LanguageManager.setLanguage(SettingsActivity.this,
                                                    selected);
                                            SettingsActivity.this.recreate();
                                        }
                                    }
                                })
                        .setNegativeButton(getString(R.string.common_cancel), null)
                        .show();
            }
        });

        LinearLayout languageRow = new LinearLayout(this);
        languageRow.setOrientation(LinearLayout.HORIZONTAL);
        languageRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView languageValue = Ui.text(this,
                LanguageManager.getLanguageName(currentLanguage), 16f,
                R.attr.colorOnSurface, Ui.semibold(this));
        languageRow.addView(languageValue, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView languageChevron = new ImageView(this);
        languageChevron.setImageResource(R.drawable.ic_chevron_down);
        languageChevron.setRotation(-90f);
        languageChevron.setColorFilter(Ui.color(this, R.attr.colorOnSurfaceVariant));
        languageRow.addView(languageChevron, new LinearLayout.LayoutParams(
                Ui.dp(this, 20), Ui.dp(this, 20)));
        languageCard.addView(languageRow);
        languageCard.setContentDescription(getString(R.string.settings_language_section)
                + ": " + LanguageManager.getLanguageName(currentLanguage));

        TextView languageHint = Ui.text(this, getString(R.string.settings_language_hint),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        LinearLayout.LayoutParams languageHintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        languageHintLp.topMargin = Ui.dp(this, 4);
        languageCard.addView(languageHint, languageHintLp);
        content.addView(languageCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView diagLabel = Ui.sectionLabel(this, getString(R.string.settings_diagnostics_section));
        LinearLayout.LayoutParams diagLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        diagLabelLp.topMargin = Ui.dp(this, 28);
        diagLabelLp.bottomMargin = Ui.dp(this, 8);
        content.addView(diagLabel, diagLabelLp);

        LinearLayout diagCard = Ui.card(this);
        diagCard.setBackgroundResource(R.drawable.bg_card_ripple);
        diagCard.setClickable(true);
        diagCard.setFocusable(true);
        diagCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startActivity(new Intent(SettingsActivity.this, LogActivity.class));
            }
        });

        LinearLayout diagRow = new LinearLayout(this);
        diagRow.setOrientation(LinearLayout.HORIZONTAL);
        diagRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
        LinearLayout diagTexts = new LinearLayout(this);
        diagTexts.setOrientation(LinearLayout.VERTICAL);
        diagTexts.addView(Ui.text(this, getString(R.string.settings_logs_title), 16f,
                R.attr.colorOnSurface, Ui.semibold(this)));
        TextView diagSub = Ui.text(this, getString(R.string.settings_logs_subtitle), 12f,
                R.attr.colorOnSurfaceVariant, Ui.regular(this));
        diagSub.setLineSpacing(0f, 1.1f);
        LinearLayout.LayoutParams diagSubLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        diagSubLp.topMargin = Ui.dp(this, 4);
        diagTexts.addView(diagSub, diagSubLp);
        diagRow.addView(diagTexts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView diagChevron = new ImageView(this);
        diagChevron.setImageResource(R.drawable.ic_chevron_down);
        diagChevron.setRotation(-90f);
        diagChevron.setColorFilter(Ui.color(this, R.attr.colorOnSurfaceVariant));
        diagRow.addView(diagChevron, new LinearLayout.LayoutParams(
                Ui.dp(this, 20), Ui.dp(this, 20)));
        diagCard.addView(diagRow);
        LinearLayout.LayoutParams diagCardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        content.addView(diagCard, diagCardLp);

        TextView dataLabel = Ui.sectionLabel(this, getString(R.string.settings_data_section));
        LinearLayout.LayoutParams dataLabelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dataLabelLp.topMargin = Ui.dp(this, 28);
        dataLabelLp.bottomMargin = Ui.dp(this, 8);
        content.addView(dataLabel, dataLabelLp);

        LinearLayout dataCard = Ui.card(this);
        Button exportAll = Ui.button(this, getString(R.string.settings_export_all), false);
        exportAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startExportAll();
            }
        });
        dataCard.addView(exportAll);
        Button importAll = Ui.button(this, getString(R.string.settings_import_all), false);
        importAll.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startImportAll();
            }
        });
        LinearLayout.LayoutParams importAllLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        importAllLp.topMargin = Ui.dp(this, 8);
        dataCard.addView(importAll, importAllLp);

        TextView dataNote = Ui.text(this, getString(R.string.settings_data_note),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        dataNote.setLineSpacing(0f, 1.1f);
        LinearLayout.LayoutParams dataNoteLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        dataNoteLp.topMargin = Ui.dp(this, 12);
        dataCard.addView(dataNote, dataNoteLp);
        content.addView(dataCard, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView note = Ui.text(this, getString(R.string.settings_storage_note),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        note.setLineSpacing(0f, 1.1f);
        note.setPadding(0, Ui.dp(this, 24), 0, 0);
        content.addView(note);
    }

    private void startExportAll() {
        if (store.isEmpty()) {
            Ui.toast(this, getString(R.string.settings_export_no_profiles));
            return;
        }
        final List<Profile> profiles = store.getProfiles();
        final String currentId = store.getCurrentId();
        PasswordDialog.showExport(this, new PasswordDialog.Callback() {
            @Override
            public void onPassword(final String password) {
                CryptoTask.run(SettingsActivity.this, getString(R.string.crypto_encrypting),
                        new Callable<String>() {
                            @Override
                            public String call() {
                                return SettingsTransfer.exportEncrypted(
                                        profiles, currentId, password);
                            }
                        },
                        new CryptoTask.Callback<String>() {
                            @Override
                            public void onSuccess(String value) {
                                pendingExportJson = value;
                                startExportDocument();
                            }

                            @Override
                            public void onError(Exception error) {
                                Ui.dialog(SettingsActivity.this, getString(R.string.common_error),
                                        error.getMessage());
                            }
                        });
            }
        });
    }

    private void startExportDocument() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "androidnsexporter-settings.json");
        startActivityForResult(intent, REQUEST_EXPORT_SETTINGS);
    }

    private void startImportAll() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_IMPORT_SETTINGS);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMPORT_SETTINGS) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri uri = data.getData();
                try {
                    final String text = SettingsFileIo.read(getContentResolver(), uri);
                    PasswordDialog.showImport(this, new PasswordDialog.Callback() {
                        @Override
                        public void onPassword(final String password) {
                            CryptoTask.run(SettingsActivity.this,
                                    getString(R.string.crypto_decrypting),
                                    new Callable<SettingsTransfer.ImportData>() {
                                        @Override
                                        public SettingsTransfer.ImportData call() {
                                            return SettingsTransfer.parseEncrypted(text, password);
                                        }
                                    },
                                    new CryptoTask.Callback<SettingsTransfer.ImportData>() {
                                        @Override
                                        public void onSuccess(SettingsTransfer.ImportData imported) {
                                            showImportConfirm(imported);
                                        }

                                        @Override
                                        public void onError(Exception error) {
                                            Ui.dialog(SettingsActivity.this,
                                                    getString(R.string.common_error),
                                                    error.getMessage());
                                        }
                                    });
                        }
                    });
                } catch (Exception e) {
                    Ui.dialog(this, getString(R.string.common_error), e.getMessage());
                }
            }
            return;
        }
        if (requestCode == REQUEST_EXPORT_SETTINGS) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && pendingExportJson != null) {
                try {
                    SettingsFileIo.write(getContentResolver(), data.getData(), pendingExportJson);
                    Ui.toast(this, getString(R.string.export_success_settings));
                } catch (Exception e) {
                    Ui.dialog(this, getString(R.string.common_error), e.getMessage());
                }
            }
            pendingExportJson = null;
        }
    }

    private void showImportConfirm(final SettingsTransfer.ImportData imported) {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.import_confirm_title))
                .setMessage(getString(R.string.import_confirm_message,
                        imported.profiles.size()))
                .setPositiveButton(getString(R.string.import_confirm_positive),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                importAll(imported);
                            }
                        })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private void importAll(SettingsTransfer.ImportData data) {
        boolean wasEmpty = store.isEmpty();
        String newCurrentId = null;
        int importedCount = 0;
        for (Profile source : data.profiles) {
            String sourceId = source.id;
            source.id = UUID.randomUUID().toString();
            source.scheduleFailureCount = 0;
            source.name = uniqueImportedName(source.name);
            try {
                store.addOrUpdate(source);
                importedCount++;
            } catch (Exception e) {
                render();
                Ui.dialog(this, getString(R.string.common_error), e.getMessage());
                return;
            }
            if (sourceId != null && sourceId.equals(data.currentProfileId)) {
                newCurrentId = source.id;
            }
        }
        if (wasEmpty && newCurrentId != null) {
            try {
                store.setCurrent(newCurrentId);
            } catch (Exception e) {
                Ui.dialog(this, getString(R.string.common_error), e.getMessage());
            }
        }
        try {
            ScheduledExportScheduler.sync(this);
        } catch (Throwable e) {
            DiagLog.error("Could not sync scheduled export after settings import", e);
        }
        render();
        DiagLog.info("Settings imported: " + importedCount + " profile(s)");
        Ui.dialog(this, getString(R.string.import_result_title),
                getString(R.string.import_result, importedCount));
    }

    private String uniqueImportedName(String base) {
        String name = base == null ? "" : base.trim();
        if (name.isEmpty()) {
            name = getString(R.string.common_unnamed_profile);
        }
        String candidate = name;
        int suffix = 2;
        while (store.nameTaken(candidate, null)) {
            candidate = name + " (" + suffix + ")";
            suffix++;
        }
        return candidate;
    }

    private RadioButton radioOption(String label, int id, boolean checked) {
        RadioButton button = new RadioButton(this);
        button.setId(id);
        button.setText(label);
        button.setChecked(checked);
        button.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        button.setTextColor(Ui.color(this, R.attr.colorOnSurface));
        button.setTypeface(Ui.regular(this));
        button.setPadding(0, Ui.dp(this, 4), 0, Ui.dp(this, 4));
        button.setMinHeight(Ui.dp(this, 48));
        return button;
    }

    private LinearLayout profileCard(final Profile p, boolean isCurrent, boolean first) {
        LinearLayout card = Ui.card(this);
        card.setBackgroundResource(R.drawable.bg_card_ripple);
        card.setClickable(true);
        card.setFocusable(true);
        card.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(SettingsActivity.this, ProfileEditActivity.class);
                intent.putExtra(ProfileEditActivity.EXTRA_PROFILE_ID, p.id);
                startActivity(intent);
            }
        });

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(android.view.Gravity.CENTER_VERTICAL);

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        String name = p.name == null || p.name.trim().isEmpty()
                ? getString(R.string.common_unnamed_profile) : p.name.trim();
        texts.addView(Ui.text(this, name, 16f, R.attr.colorOnSurface, Ui.semibold(this)));

        TextView ns = Ui.text(this, getString(R.string.settings_profile_ns,
                        p.nsUrl == null || p.nsUrl.trim().isEmpty()
                                ? getString(R.string.common_not_set) : p.nsUrl.trim()),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        ns.setSingleLine(true);
        ns.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams nsLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        nsLp.topMargin = Ui.dp(this, 4);
        texts.addView(ns, nsLp);

        TextView lv = Ui.text(this, getString(R.string.settings_profile_lv,
                        p.lvUsername == null || p.lvUsername.trim().isEmpty()
                                ? getString(R.string.common_not_set) : p.lvUsername.trim()),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        lv.setSingleLine(true);
        lv.setEllipsize(TextUtils.TruncateAt.END);
        texts.addView(lv);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        LinearLayout right = new LinearLayout(this);
        right.setOrientation(LinearLayout.VERTICAL);
        right.setGravity(android.view.Gravity.CENTER_HORIZONTAL);
        if (isCurrent) {
            TextView chip = Ui.text(this, getString(R.string.settings_current_profile), 11f,
                    R.attr.colorOnPrimaryContainer, Ui.medium(this));
            chip.setBackgroundResource(R.drawable.bg_chip);
            chip.setPadding(Ui.dp(this, 8), Ui.dp(this, 4), Ui.dp(this, 8), Ui.dp(this, 4));
            right.addView(chip);
        }
        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_down);
        chevron.setRotation(-90f);
        chevron.setColorFilter(Ui.color(this, R.attr.colorOnSurfaceVariant));
        LinearLayout.LayoutParams chevronLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 20), Ui.dp(this, 20));
        chevronLp.topMargin = Ui.dp(this, 4);
        right.addView(chevron, chevronLp);
        row.addView(right, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        cardLp.topMargin = first ? 0 : Ui.dp(this, 8);
        card.setLayoutParams(cardLp);
        return card;
    }
}
