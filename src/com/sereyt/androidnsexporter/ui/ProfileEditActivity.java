package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.sereyt.androidnsexporter.R;
import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.TimeUtil;
import com.sereyt.androidnsexporter.data.DeviceInfo;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;
import com.sereyt.androidnsexporter.data.SettingsTransfer;

import java.io.IOException;
import java.net.MalformedURLException;
import java.net.URL;
import java.util.Collections;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.Callable;

/** Transactional editor for one profile (all settings and credentials). */
public class ProfileEditActivity extends ThemedActivity {

    public static final String EXTRA_PROFILE_ID = "profile_id";
    public static final String EXTRA_AUTO_IMPORT = "auto_import";

    private static final int REQUEST_IMPORT = 3001;
    private static final int REQUEST_EXPORT = 3002;

    private ProfileStore store;
    private Profile profile;
    private boolean isNew;
    private SecretRevealController secretReveal;

    private EditText nameField;
    private EditText nsUrlField;
    private EditText nsTokenField;
    private EditText nsSecretField;
    private EditText nsTimeoutField;

    private EditText lvUsernameField;
    private EditText lvPasswordField;
    private EditText lvEndpointField;
    private EditText lvTimeoutField;
    private CheckBox setDeviceCheck;

    private TextView osVersionView;
    private EditText uniqueIdField;

    private EditText lvCultureField;
    private EditText lvDomainField;
    private EditText lvGatewayField;
    private EditText lvUomField;
    private EditText firmwareField;
    private EditText modelNameField;
    private EditText selectedLanguageField;
    private EditText selectedTimeFormatField;
    private EditText selectedCarbTypeField;
    private EditText targetLowField;
    private EditText targetHighField;

    private CheckBox exportScheduledCheck;
    private CheckBox exportUnscheduledCheck;
    private CheckBox exportInsulinCheck;
    private CheckBox exportFoodCheck;
    private CheckBox scheduleEnabledCheck;
    private EditText scheduleIntervalField;
    private EditText scanFrequencyField;
    private EditText minIntervalField;

    private TextView hardwareDescriptorView;
    private TextView hardwareNameView;
    private TextView osTypeView;
    private TextView lastExportView;
    private String pendingExportJson;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        store = new ProfileStore(this);

        String id = getIntent().getStringExtra(EXTRA_PROFILE_ID);
        if (id != null && !id.isEmpty()) {
            profile = store.findById(id);
            if (profile == null) {
                Ui.toast(this, getString(R.string.edit_profile_not_found));
                finish();
                return;
            }
            isNew = false;
        } else {
            profile = Profile.newProfile();
            isNew = true;
        }
        DeviceInfo.fill(profile);
        registerSecrets(profile);
        secretReveal = new SecretRevealController(this);

        TextView saveAction = Ui.textButton(this, getString(R.string.common_save),
                R.attr.colorPrimary);
        saveAction.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                saveProfile();
            }
        });

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.attr.colorBackground));

        LinearLayout header = Ui.appBar(this,
                isNew ? getString(R.string.edit_title_new)
                        : getString(R.string.edit_title_existing), null, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        finish();
                    }
                }, saveAction);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 32));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        buildForm(content);
        setContentView(root);
        Ui.edgeToEdge(this, root);
        if (isNew && getIntent().getBooleanExtra(EXTRA_AUTO_IMPORT, false)) {
            startImportPicker();
        }
    }

    @Override
    protected void onPause() {
        if (secretReveal != null) {
            secretReveal.onPause();
        }
        super.onPause();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (!hasFocus && secretReveal != null) {
            secretReveal.onWindowFocusChanged(false);
        }
    }

    @Override
    protected void onDestroy() {
        if (secretReveal != null) {
            secretReveal.onDestroy();
        }
        super.onDestroy();
    }

    private void buildForm(LinearLayout content) {
        // Profile
        LinearLayout profileCard = Ui.section(content,
                getString(R.string.edit_section_profile));
        nameField = Ui.addField(profileCard, getString(R.string.edit_name_label), profile.name,
                getString(R.string.edit_name_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES, false);
        if (isNew) {
            Button importButton = Ui.button(this, getString(R.string.edit_import_settings), false);
            importButton.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startImportPicker();
                }
            });
            LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            importLp.topMargin = Ui.dp(this, 8);
            profileCard.addView(importButton, importLp);
        }

        // Nightscout
        LinearLayout nsCard = Ui.section(content, "NIGHTSCOUT");
        nsUrlField = Ui.addField(nsCard, "URL", profile.nsUrl,
                "https://nightscout.example.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, false);
        nsTokenField = Ui.addSecretField(nsCard, "API token", profile.nsApiToken,
                getString(R.string.edit_token_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                "API token", secretReveal);
        nsSecretField = Ui.addSecretField(nsCard, "API secret", profile.nsApiSecret,
                getString(R.string.edit_secret_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                "API secret", secretReveal);
        nsTimeoutField = Ui.addField(nsCard, getString(R.string.edit_timeout_label),
                String.valueOf(profile.nsTimeoutSec),
                "60", InputType.TYPE_CLASS_NUMBER, false);
        addNote(nsCard, getString(R.string.edit_ns_note));

        // LibreView
        LinearLayout lvCard = Ui.section(content, "LIBREVIEW");
        lvUsernameField = Ui.addField(lvCard, getString(R.string.edit_lv_username_label),
                profile.lvUsername, "you@example.com",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS, false);
        lvPasswordField = Ui.addSecretField(lvCard, getString(R.string.edit_lv_password_label),
                profile.lvPassword, getString(R.string.edit_lv_password_hint),
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                getString(R.string.edit_lv_password_label), secretReveal);
        lvEndpointField = Ui.addField(lvCard, "API endpoint", profile.lvEndpoint,
                "https://api.libreview.ru",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI, false);
        lvTimeoutField = Ui.addField(lvCard, getString(R.string.edit_timeout_label),
                String.valueOf(profile.lvTimeoutSec),
                "60", InputType.TYPE_CLASS_NUMBER, false);
        setDeviceCheck = Ui.addCheck(lvCard, getString(R.string.edit_set_device),
                profile.setDevice);
        addNote(lvCard, getString(R.string.edit_set_device_note));

        // Device
        LinearLayout deviceCard = Ui.section(content, getString(R.string.edit_section_device));
        hardwareDescriptorView = Ui.addReadOnly(deviceCard,
                getString(R.string.edit_hardware_descriptor_label), profile.hardwareDescriptor);
        hardwareNameView = Ui.addReadOnly(deviceCard,
                getString(R.string.edit_hardware_name_label), profile.hardwareName);
        osTypeView = Ui.addReadOnly(deviceCard, "osType", profile.osType);
        osVersionView = Ui.addReadOnly(deviceCard, "osVersion", profile.osVersion);
        uniqueIdField = Ui.addField(deviceCard, "uniqueIdentifier", profile.uniqueIdentifier,
                "UUID", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS, false);
        Button regenUuid = Ui.button(this, getString(R.string.edit_generate_uuid), false);
        regenUuid.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                uniqueIdField.setText(UUID.randomUUID().toString().toUpperCase(Locale.ROOT));
            }
        });
        LinearLayout.LayoutParams regenLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        regenLp.topMargin = Ui.dp(this, 8);
        deviceCard.addView(regenUuid, regenLp);
        addNote(deviceCard, getString(R.string.edit_device_note));

        // LibreView device settings
        LinearLayout lvExtraCard = Ui.section(content,
                getString(R.string.edit_section_lv_extra));
        lvCultureField = Ui.addField(lvExtraCard, "Culture", profile.lvCulture,
                "ru-RU", InputType.TYPE_CLASS_TEXT, false);
        lvDomainField = Ui.addField(lvExtraCard, "Domain", profile.lvDomain,
                "Libreview", InputType.TYPE_CLASS_TEXT, false);
        lvGatewayField = Ui.addField(lvExtraCard, "GatewayType", profile.lvGatewayType,
                "FSLibreLink.Android", InputType.TYPE_CLASS_TEXT, false);
        lvUomField = Ui.addField(lvExtraCard, "UOM", profile.lvUom,
                "mmol/L", InputType.TYPE_CLASS_TEXT, false);
        firmwareField = Ui.addField(lvExtraCard, "firmwareVersion", profile.firmwareVersion,
                "2.10.1", InputType.TYPE_CLASS_TEXT, false);
        modelNameField = Ui.addField(lvExtraCard, "modelName", profile.modelName,
                "com.freestylelibre.app.ru", InputType.TYPE_CLASS_TEXT, false);
        selectedLanguageField = Ui.addField(lvExtraCard, "selectedLanguage", profile.selectedLanguage,
                "ru_RU", InputType.TYPE_CLASS_TEXT, false);
        selectedTimeFormatField = Ui.addField(lvExtraCard, "selectedTimeFormat", profile.selectedTimeFormat,
                "24hr", InputType.TYPE_CLASS_TEXT, false);
        selectedCarbTypeField = Ui.addField(lvExtraCard, "selectedCarbType", profile.selectedCarbType,
                "grams of carbs", InputType.TYPE_CLASS_TEXT, false);
        targetLowField = Ui.addField(lvExtraCard, getString(R.string.edit_target_low_label),
                String.valueOf(profile.targetLow), "71", InputType.TYPE_CLASS_NUMBER, false);
        targetHighField = Ui.addField(lvExtraCard, getString(R.string.edit_target_high_label),
                String.valueOf(profile.targetHigh), "180", InputType.TYPE_CLASS_NUMBER, false);

        // Export parameters
        LinearLayout exportCard = Ui.section(content,
                getString(R.string.edit_section_export));
        exportScheduledCheck = Ui.addCheck(exportCard, getString(R.string.edit_export_scheduled),
                profile.exportScheduled);
        addCheckHint(exportCard, exportScheduledCheck,
                getString(R.string.edit_export_scheduled_hint));
        exportUnscheduledCheck = Ui.addCheck(exportCard,
                getString(R.string.edit_export_unscheduled), profile.exportUnscheduled);
        addCheckHint(exportCard, exportUnscheduledCheck,
                getString(R.string.edit_export_unscheduled_hint));
        exportInsulinCheck = Ui.addCheck(exportCard, getString(R.string.edit_export_insulin),
                profile.exportInsulin);
        addCheckHint(exportCard, exportInsulinCheck,
                getString(R.string.edit_export_insulin_hint));
        exportFoodCheck = Ui.addCheck(exportCard, getString(R.string.edit_export_food),
                profile.exportFood);
        addCheckHint(exportCard, exportFoodCheck,
                getString(R.string.edit_export_food_hint));
        scanFrequencyField = Ui.addField(exportCard, getString(R.string.edit_scan_frequency_label),
                String.valueOf(profile.scanFrequencyMin), "90",
                InputType.TYPE_CLASS_NUMBER, false);
        minIntervalField = Ui.addField(exportCard, getString(R.string.edit_min_interval_label),
                String.valueOf(profile.minIntervalSec), "610",
                InputType.TYPE_CLASS_NUMBER, false);
        String lastExport = profile.lastExportToMillis > 0
                ? TimeUtil.display(profile.lastExportToMillis) : "—";
        lastExportView = Ui.addReadOnly(exportCard, getString(R.string.edit_last_export_label), lastExport);
        addNote(exportCard, getString(R.string.edit_export_note));

        // Scheduled export
        LinearLayout scheduleCard = Ui.section(content,
                getString(R.string.edit_section_schedule));
        scheduleEnabledCheck = Ui.addCheck(scheduleCard, getString(R.string.edit_schedule_enabled),
                profile.scheduleEnabled);
        scheduleIntervalField = Ui.addField(scheduleCard, getString(R.string.edit_schedule_interval),
                String.valueOf(profile.scheduleIntervalMin), "30",
                InputType.TYPE_CLASS_NUMBER, false);
        addNote(scheduleCard, getString(R.string.edit_schedule_note));
        addNote(scheduleCard, getString(R.string.edit_schedule_note_first_run));

        if (!isNew) {
            TextView export = Ui.textButton(this, getString(R.string.edit_export_profile),
                    R.attr.colorPrimary);
            export.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    startExportProfile();
                }
            });
            LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            exportLp.topMargin = Ui.dp(this, 24);
            content.addView(export, exportLp);

            TextView delete = Ui.textButton(this, getString(R.string.edit_delete_profile),
                    R.attr.colorError);
            delete.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    confirmDelete();
                }
            });
            LinearLayout.LayoutParams deleteLp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            deleteLp.topMargin = Ui.dp(this, 8);
            content.addView(delete, deleteLp);
        }
    }

    private void addCheckHint(LinearLayout card, CheckBox check, String hint) {
        check.setContentDescription(check.getText() + ". " + hint);
        TextView view = Ui.text(this, hint, 12f, R.attr.colorOnSurfaceVariant,
                Ui.regular(this));
        view.setLineSpacing(0f, 1.1f);
        view.setPadding(Ui.dp(this, 36), 0, 0, 0);
        view.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = Ui.dp(this, 4);
        card.addView(view, lp);
    }

    private void addNote(LinearLayout card, String text) {
        TextView note = Ui.text(this, text, 12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        note.setLineSpacing(0f, 1.1f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = Ui.dp(this, 12);
        card.addView(note, lp);
    }

    private void startImportPicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        startActivityForResult(intent, REQUEST_IMPORT);
    }

    private void startExportProfile() {
        try {
            readFormIntoProfile();
        } catch (IllegalArgumentException e) {
            Ui.dialog(this, getString(R.string.common_check_data), e.getMessage());
            return;
        }
        DeviceInfo.fill(profile);
        PasswordDialog.showExport(this, new PasswordDialog.Callback() {
            @Override
            public void onPassword(final String password) {
                CryptoTask.run(ProfileEditActivity.this, getString(R.string.crypto_encrypting),
                        new Callable<String>() {
                            @Override
                            public String call() {
                                return SettingsTransfer.exportEncrypted(
                                        Collections.singletonList(profile), profile.id, password);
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
                                Ui.dialog(ProfileEditActivity.this,
                                        getString(R.string.common_error), error.getMessage());
                            }
                        });
            }
        });
    }

    private void startExportDocument() {
        Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("application/json");
        intent.putExtra(Intent.EXTRA_TITLE, "androidnsexporter-profile.json");
        startActivityForResult(intent, REQUEST_EXPORT);
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == REQUEST_IMPORT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null) {
                Uri uri = data.getData();
                try {
                    final String text = SettingsFileIo.read(getContentResolver(), uri);
                    PasswordDialog.showImport(this, new PasswordDialog.Callback() {
                        @Override
                        public void onPassword(final String password) {
                            CryptoTask.run(ProfileEditActivity.this,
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
                                            showImportedProfiles(imported);
                                        }

                                        @Override
                                        public void onError(Exception error) {
                                            Ui.dialog(ProfileEditActivity.this,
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
        if (requestCode == REQUEST_EXPORT) {
            if (resultCode == RESULT_OK && data != null && data.getData() != null
                    && pendingExportJson != null) {
                try {
                    SettingsFileIo.write(getContentResolver(), data.getData(), pendingExportJson);
                    Ui.toast(this, getString(R.string.export_success_profile));
                } catch (Exception e) {
                    Ui.dialog(this, getString(R.string.common_error), e.getMessage());
                }
            }
            pendingExportJson = null;
        }
    }

    private void showImportedProfiles(final SettingsTransfer.ImportData imported) {
        if (imported.profiles.size() == 1) {
            applyImportedProfile(imported.profiles.get(0));
            return;
        }
        String[] names = new String[imported.profiles.size()];
        for (int i = 0; i < imported.profiles.size(); i++) {
            String name = imported.profiles.get(i).name;
            names[i] = name == null || name.trim().isEmpty()
                    ? getString(R.string.common_unnamed_profile) : name.trim();
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.import_choose_profile))
                .setItems(names, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        applyImportedProfile(imported.profiles.get(which));
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private void applyImportedProfile(Profile imported) {
        if (secretReveal != null) {
            secretReveal.hideActive();
        }
        String keepId = profile.id;
        profile = imported;
        profile.id = keepId;
        profile.scheduleFailureCount = 0;
        DeviceInfo.fill(profile);
        registerSecrets(profile);

        nameField.setText(profile.name);
        nsUrlField.setText(profile.nsUrl);
        nsTokenField.setText(profile.nsApiToken);
        nsSecretField.setText(profile.nsApiSecret);
        nsTimeoutField.setText(String.valueOf(profile.nsTimeoutSec));
        lvUsernameField.setText(profile.lvUsername);
        lvPasswordField.setText(profile.lvPassword);
        lvEndpointField.setText(profile.lvEndpoint);
        lvTimeoutField.setText(String.valueOf(profile.lvTimeoutSec));
        setDeviceCheck.setChecked(profile.setDevice);
        osVersionView.setText(profile.osVersion);
        uniqueIdField.setText(profile.uniqueIdentifier);
        lvCultureField.setText(profile.lvCulture);
        lvDomainField.setText(profile.lvDomain);
        lvGatewayField.setText(profile.lvGatewayType);
        lvUomField.setText(profile.lvUom);
        firmwareField.setText(profile.firmwareVersion);
        modelNameField.setText(profile.modelName);
        selectedLanguageField.setText(profile.selectedLanguage);
        selectedTimeFormatField.setText(profile.selectedTimeFormat);
        selectedCarbTypeField.setText(profile.selectedCarbType);
        targetLowField.setText(String.valueOf(profile.targetLow));
        targetHighField.setText(String.valueOf(profile.targetHigh));
        exportScheduledCheck.setChecked(profile.exportScheduled);
        exportUnscheduledCheck.setChecked(profile.exportUnscheduled);
        exportInsulinCheck.setChecked(profile.exportInsulin);
        exportFoodCheck.setChecked(profile.exportFood);
        scheduleEnabledCheck.setChecked(profile.scheduleEnabled);
        scheduleIntervalField.setText(String.valueOf(profile.scheduleIntervalMin));
        scanFrequencyField.setText(String.valueOf(profile.scanFrequencyMin));
        minIntervalField.setText(String.valueOf(profile.minIntervalSec));

        hardwareDescriptorView.setText(profile.hardwareDescriptor);
        hardwareNameView.setText(profile.hardwareName);
        osTypeView.setText(profile.osType);
        lastExportView.setText(profile.lastExportToMillis > 0
                ? TimeUtil.display(profile.lastExportToMillis) : "—");
        Ui.toast(this, getString(R.string.import_success));
    }

    private void saveProfile() {
        try {
            readFormIntoProfile();
        } catch (IllegalArgumentException e) {
            Ui.dialog(this, getString(R.string.common_check_data), e.getMessage());
            return;
        }

        DeviceInfo.fill(profile);
        registerSecrets(profile);
        try {
            store.addOrUpdate(profile);
            if (isNew) {
                store.setCurrent(profile.id);
            }
        } catch (IOException e) {
            DiagLog.error("Profile save failed", e);
            Ui.dialog(this, getString(R.string.common_error),
                    getString(R.string.edit_save_failed, e.getMessage()));
            return;
        }
        try {
            ScheduledExportScheduler.sync(this);
        } catch (Throwable e) {
            DiagLog.error("Could not sync scheduled export after profile save", e);
        }
        DiagLog.info("Profile saved (new=" + isNew + ")");
        setResult(RESULT_OK);
        finish();
    }

    private void readFormIntoProfile() {
        String name = text(nameField);
        if (name.isEmpty()) {
            throw new IllegalArgumentException(getString(R.string.validation_name_required));
        }
        if (store.nameTaken(name, isNew ? null : profile.id)) {
            throw new IllegalArgumentException(getString(R.string.validation_name_taken));
        }
        profile.name = name;

        profile.nsUrl = text(nsUrlField);
        validateHttpUrl(profile.nsUrl, "Nightscout URL");
        profile.nsApiToken = text(nsTokenField);
        profile.nsApiSecret = text(nsSecretField);
        profile.nsTimeoutSec = positiveInt(nsTimeoutField,
                getString(R.string.edit_timeout_ns_label));

        profile.lvUsername = text(lvUsernameField);
        profile.lvPassword = textRaw(lvPasswordField);
        if (profile.lvUsername.isEmpty() || profile.lvPassword.isEmpty()) {
            throw new IllegalArgumentException(getString(R.string.validation_lv_credentials));
        }
        profile.lvEndpoint = text(lvEndpointField);
        validateHttpUrl(profile.lvEndpoint, "LibreView API endpoint");
        profile.lvTimeoutSec = positiveInt(lvTimeoutField,
                getString(R.string.edit_timeout_lv_label));
        if (profile.nsTimeoutSec > Profile.MAX_TIMEOUT_SECONDS
                || profile.lvTimeoutSec > Profile.MAX_TIMEOUT_SECONDS) {
            throw new IllegalArgumentException(getString(R.string.core_export_timeout_range));
        }
        profile.setDevice = setDeviceCheck.isChecked();

        profile.uniqueIdentifier = text(uniqueIdField);
        if (profile.uniqueIdentifier.isEmpty()) {
            throw new IllegalArgumentException(getString(R.string.validation_uuid_required));
        }
        try {
            UUID.fromString(profile.uniqueIdentifier);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(getString(R.string.validation_uuid_format));
        }

        profile.lvCulture = text(lvCultureField);
        profile.lvDomain = text(lvDomainField);
        profile.lvGatewayType = text(lvGatewayField);
        profile.lvUom = text(lvUomField);
        if (profile.lvCulture.isEmpty() || profile.lvDomain.isEmpty()
                || profile.lvGatewayType.isEmpty() || profile.lvUom.isEmpty()) {
            throw new IllegalArgumentException(getString(R.string.validation_lv_extra));
        }
        profile.firmwareVersion = text(firmwareField);
        profile.modelName = text(modelNameField);
        profile.selectedLanguage = text(selectedLanguageField);
        profile.selectedTimeFormat = text(selectedTimeFormatField);
        profile.selectedCarbType = text(selectedCarbTypeField);
        profile.targetLow = intInRange(targetLowField,
                getString(R.string.edit_target_low_label),
                Profile.MIN_TARGET, Profile.MAX_TARGET);
        profile.targetHigh = intInRange(targetHighField,
                getString(R.string.edit_target_high_label),
                Profile.MIN_TARGET, Profile.MAX_TARGET);
        if (profile.targetHigh <= profile.targetLow) {
            throw new IllegalArgumentException(getString(R.string.validation_target_range));
        }

        profile.exportScheduled = exportScheduledCheck.isChecked();
        profile.exportUnscheduled = exportUnscheduledCheck.isChecked();
        profile.exportInsulin = exportInsulinCheck.isChecked();
        profile.exportFood = exportFoodCheck.isChecked();
        profile.scheduleEnabled = scheduleEnabledCheck.isChecked();
        profile.scheduleIntervalMin = intInRange(scheduleIntervalField,
                getString(R.string.edit_schedule_interval),
                Profile.MIN_SCHEDULE_INTERVAL_MIN, Profile.MAX_SCHEDULE_INTERVAL_MIN);
        if (profile.scheduleEnabled) {
            profile.scheduleFailureCount = 0;
        }
        if (!profile.exportScheduled && !profile.exportUnscheduled
                && !profile.exportInsulin && !profile.exportFood) {
            throw new IllegalArgumentException(getString(R.string.validation_export_types));
        }
        profile.scanFrequencyMin = intInRange(scanFrequencyField,
                getString(R.string.edit_scan_frequency_label), 1,
                Profile.MAX_SCAN_FREQUENCY_MIN);
        profile.minIntervalSec = intInRange(minIntervalField,
                getString(R.string.edit_min_interval_label), 1,
                Profile.MAX_MIN_INTERVAL_SEC);
    }

    private void confirmDelete() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.edit_delete_title))
                .setMessage(getString(R.string.edit_delete_message, safeName()))
                .setPositiveButton(getString(R.string.common_delete),
                        new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        try {
                            store.delete(profile.id);
                        } catch (IOException e) {
                            DiagLog.error("Profile delete failed", e);
                            Ui.dialog(ProfileEditActivity.this, getString(R.string.common_error),
                                    getString(R.string.edit_delete_failed, e.getMessage()));
                            return;
                        }
                        try {
                            ScheduledExportScheduler.sync(ProfileEditActivity.this);
                        } catch (Throwable e) {
                            DiagLog.error("Could not sync scheduled export after profile delete", e);
                        }
                        DiagLog.info("Profile deleted");
                        finish();
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    private String safeName() {
        String name = profile.name == null ? "" : profile.name.trim();
        return name.isEmpty() ? getString(R.string.common_unnamed_profile) : name;
    }

    private void registerSecrets(Profile p) {
        if (p == null) {
            return;
        }
        DiagLog.registerSecret(p.name);
        DiagLog.registerSecret(p.nsApiToken);
        DiagLog.registerSecret(p.nsApiSecret);
        DiagLog.registerSecret(p.lvUsername);
        DiagLog.registerSecret(p.lvPassword);
        DiagLog.registerSecret(p.uniqueIdentifier);
    }

    private static String text(EditText field) {
        return field.getText().toString().trim();
    }

    private static String textRaw(EditText field) {
        return field.getText().toString();
    }

    private int positiveInt(EditText field, String label) {
        String value = text(field);
        try {
            int n = Integer.parseInt(value);
            if (n <= 0) {
                throw new IllegalArgumentException(
                        getString(R.string.validation_positive_int, label));
            }
            return n;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(
                    getString(R.string.validation_positive_integer, label));
        }
    }

    private int intInRange(EditText field, String label, int min, int max) {
        int n = positiveInt(field, label);
        if (n < min || n > max) {
            throw new IllegalArgumentException(getString(R.string.edit_value_range,
                    label, min, max));
        }
        return n;
    }

    private void validateHttpUrl(String value, String label) {
        if (value.isEmpty()) {
            throw new IllegalArgumentException(getString(R.string.validation_url_required, label));
        }
        try {
            URL u = new URL(value);
            String protocol = u.getProtocol();
            if (!("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol))
                    || u.getHost() == null || u.getHost().isEmpty()) {
                throw new IllegalArgumentException(
                        getString(R.string.validation_url_scheme, label));
            }
        } catch (MalformedURLException e) {
            throw new IllegalArgumentException(getString(R.string.validation_url_invalid, label));
        }
    }
}
