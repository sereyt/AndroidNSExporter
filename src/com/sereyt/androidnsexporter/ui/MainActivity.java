package com.sereyt.androidnsexporter.ui;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.DatePicker;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.TimePicker;

import com.sereyt.androidnsexporter.R;
import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.ExportEngine;
import com.sereyt.androidnsexporter.core.ExportException;
import com.sereyt.androidnsexporter.core.TimeUtil;
import com.sereyt.androidnsexporter.data.DeviceInfo;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;

import java.io.IOException;
import java.net.URI;
import java.text.NumberFormat;
import java.util.Calendar;
import java.util.List;

public class MainActivity extends ThemedActivity {

    private static final String PREFS = "ui";
    private static final String PREF_PROMPT_SHOWN = "initial_prompt_shown";
    private static final String PREF_NOTIFICATION_ASKED = "notification_permission_asked";
    private static final int REQUEST_NOTIFICATIONS = 2001;

    private ProfileStore store;
    private Profile current;
    private String shownProfileId = "";
    private boolean datesInitialized = false;
    private boolean exporting = false;
    private int shownExportSerial = 0;
    private boolean pendingExportAfterNotification = false;
    private boolean loadErrorShown = false;
    private static final String STATE_PENDING_EXPORT = "pending_export_after_notification";
    private final ExportController.Listener exportListener =
            new ExportController.Listener() {
                @Override
                public void onExportState(ExportController.State state) {
                    applyExportState(state);
                }
            };

    private Calendar fromCal;
    private Calendar toCal;

    private ImageView settingsIcon;
    private LinearLayout emptyCard;
    private LinearLayout profileContainer;
    private LinearLayout profileSelectorCard;
    private TextView profileNameView;
    private TextView nsValueView;
    private TextView lvValueView;
    private LinearLayout fromBox;
    private LinearLayout toBox;
    private TextView fromValueView;
    private TextView toValueView;
    private Button exportButton;
    private LinearLayout statusCard;
    private TextView statusText;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            pendingExportAfterNotification = savedInstanceState.getBoolean(
                    STATE_PENDING_EXPORT, false);
        }
        LinearLayout root = buildRoot();
        setContentView(root);
        Ui.edgeToEdge(this, root);
        store = new ProfileStore(this);
        refresh();
        try {
            ScheduledExportScheduler.sync(this);
        } catch (Throwable e) {
            DiagLog.error("Could not restore scheduled export jobs", e);
        }
        if (!maybeShowLanguagePromptIfNeeded()) {
            maybeShowInitialPrompt();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ensureChrome()) {
            return;
        }
        ExportController.get().addListener(exportListener);
        store = new ProfileStore(this);
        refresh();
        applyExportState(ExportController.get().snapshot());
    }

    @Override
    protected void onPause() {
        ExportController.get().removeListener(exportListener);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        ExportController.get().removeListener(exportListener);
        super.onDestroy();
    }

    private LinearLayout buildRoot() {
        final LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.attr.colorBackground));

        settingsIcon = Ui.iconButton(this, R.drawable.ic_settings,
                getString(R.string.common_settings),
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        if (exporting) {
                            Ui.toast(MainActivity.this, getString(R.string.main_busy_export));
                            return;
                        }
                        startActivity(new Intent(MainActivity.this, SettingsActivity.class));
                    }
                });

        LinearLayout header = Ui.appBar(this, getString(R.string.app_name),
                getString(R.string.main_subtitle), false, null, settingsIcon);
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

        buildEmptyCard(content);
        buildProfileContent(content);
        return root;
    }

    private void buildEmptyCard(LinearLayout content) {
        emptyCard = Ui.addCard(content, 16);

        TextView title = Ui.text(this, getString(R.string.main_profile_missing_title), 18f,
                R.attr.colorOnSurface, Ui.semibold(this));
        emptyCard.addView(title);

        TextView body = Ui.text(this, getString(R.string.main_empty_body),
                14f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        body.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams bodyLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        bodyLp.topMargin = Ui.dp(this, 8);
        emptyCard.addView(body, bodyLp);

        Button create = Ui.button(this, getString(R.string.main_create_profile), true);
        create.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNewProfile();
            }
        });
        LinearLayout.LayoutParams buttonLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        buttonLp.topMargin = Ui.dp(this, 16);
        emptyCard.addView(create, buttonLp);

        Button importButton = Ui.button(this, getString(R.string.main_import_settings), false);
        importButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openNewProfileWithImport();
            }
        });
        LinearLayout.LayoutParams importLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        importLp.topMargin = Ui.dp(this, 8);
        emptyCard.addView(importButton, importLp);
    }

    private void buildProfileContent(LinearLayout content) {
        profileContainer = new LinearLayout(this);
        profileContainer.setOrientation(LinearLayout.VERTICAL);
        content.addView(profileContainer, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        // Current profile selector
        profileSelectorCard = Ui.section(profileContainer,
                getString(R.string.main_section_current_profile));
        profileSelectorCard.setBackgroundResource(R.drawable.bg_card_ripple);
        profileSelectorCard.setClickable(true);
        profileSelectorCard.setFocusable(true);
        profileSelectorCard.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (exporting) {
                    Ui.toast(MainActivity.this, getString(R.string.main_busy_export));
                    return;
                }
                showProfilePicker();
            }
        });

        LinearLayout selectorRow = new LinearLayout(this);
        selectorRow.setOrientation(LinearLayout.HORIZONTAL);
        selectorRow.setGravity(Gravity.CENTER_VERTICAL);

        LinearLayout selectorTexts = new LinearLayout(this);
        selectorTexts.setOrientation(LinearLayout.VERTICAL);
        profileNameView = Ui.text(this, "—", 18f, R.attr.colorOnSurface, Ui.semibold(this));
        profileNameView.setSingleLine(true);
        profileNameView.setEllipsize(TextUtils.TruncateAt.END);
        selectorTexts.addView(profileNameView);

        TextView hint = Ui.text(this, getString(R.string.main_profile_hint), 12f,
                R.attr.colorOnSurfaceVariant, Ui.regular(this));
        hint.setPadding(0, Ui.dp(this, 2), 0, 0);
        selectorTexts.addView(hint);
        selectorRow.addView(selectorTexts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView chevron = new ImageView(this);
        chevron.setImageResource(R.drawable.ic_chevron_down);
        chevron.setColorFilter(Ui.color(this, R.attr.colorOnSurfaceVariant));
        LinearLayout.LayoutParams chevronLp = new LinearLayout.LayoutParams(
                Ui.dp(this, 24), Ui.dp(this, 24));
        chevronLp.leftMargin = Ui.dp(this, 8);
        selectorRow.addView(chevron, chevronLp);
        profileSelectorCard.addView(selectorRow);

        // Connection summary
        LinearLayout infoCard = Ui.section(profileContainer,
                getString(R.string.main_section_connections));
        nsValueView = addInfoRow(infoCard, "NS", getString(R.string.main_nightscout_title));
        infoCard.addView(Ui.divider(this));
        lvValueView = addInfoRow(infoCard, "LV", getString(R.string.main_libreview_title));

        // Date range
        LinearLayout datesCard = Ui.section(profileContainer,
                getString(R.string.main_section_period));
        LinearLayout dateRow = new LinearLayout(this);
        dateRow.setOrientation(LinearLayout.HORIZONTAL);
        fromBox = buildDateBox(getString(R.string.main_date_from), true);
        toBox = buildDateBox(getString(R.string.main_date_to), false);
        LinearLayout.LayoutParams fromLp = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        fromLp.rightMargin = Ui.dp(this, 8);
        dateRow.addView(fromBox, fromLp);
        dateRow.addView(toBox, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        datesCard.addView(dateRow);

        TextView dateHint = Ui.text(this, getString(R.string.main_period_hint),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        dateHint.setLineSpacing(0f, 1.1f);
        LinearLayout.LayoutParams hintLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        hintLp.topMargin = Ui.dp(this, 12);
        datesCard.addView(dateHint, hintLp);

        // Export action
        exportButton = Ui.button(this, getString(R.string.main_export), true);
        exportButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                startExport();
            }
        });
        LinearLayout.LayoutParams exportLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        exportLp.topMargin = Ui.dp(this, 20);
        profileContainer.addView(exportButton, exportLp);

        // Status card
        statusCard = Ui.card(this);
        statusText = Ui.text(this, "", 14f, R.attr.colorOnSurface, Ui.regular(this));
        statusText.setLineSpacing(0f, 1.15f);
        statusCard.addView(statusText);

        progressBar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        progressBar.setIndeterminate(true);
        progressBar.setProgressTintList(ColorStateList.valueOf(Ui.color(this, R.attr.colorPrimary)));
        progressBar.setIndeterminateTintList(ColorStateList.valueOf(Ui.color(this, R.attr.colorPrimary)));
        progressBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams progressLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(this, 4));
        progressLp.topMargin = Ui.dp(this, 12);
        statusCard.addView(progressBar, progressLp);
        statusCard.setVisibility(View.GONE);
        LinearLayout.LayoutParams statusLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        statusLp.topMargin = Ui.dp(this, 16);
        profileContainer.addView(statusCard, statusLp);

        TextView note = Ui.text(this, getString(R.string.main_note),
                12f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        note.setPadding(0, Ui.dp(this, 24), 0, 0);
        profileContainer.addView(note);
    }

    private TextView addInfoRow(LinearLayout card, String tile, String title) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        row.addView(Ui.letterTile(this, tile));

        LinearLayout texts = new LinearLayout(this);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.setPadding(Ui.dp(this, 12), 0, 0, 0);
        texts.addView(Ui.text(this, title, 12f, R.attr.colorOnSurfaceVariant, Ui.regular(this)));

        TextView value = Ui.text(this, "—", 14f, R.attr.colorOnSurface, Ui.regular(this));
        value.setLineSpacing(0f, 1.1f);
        value.setMaxLines(3);
        value.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams valueLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        valueLp.topMargin = Ui.dp(this, 2);
        texts.addView(value, valueLp);
        row.addView(texts, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return value;
    }

    private LinearLayout buildDateBox(String label, final boolean isFrom) {
        final LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setBackgroundResource(R.drawable.bg_input_ripple);
        box.setPadding(Ui.dp(this, 12), Ui.dp(this, 10), Ui.dp(this, 12), Ui.dp(this, 10));
        box.setMinimumHeight(Ui.dp(this, 64));
        box.setClickable(true);
        box.setFocusable(true);
        box.setGravity(Gravity.CENTER_VERTICAL);

        box.addView(Ui.text(this, label, 12f, R.attr.colorOnSurfaceVariant, Ui.regular(this)));
        TextView value = Ui.text(this, "", 15f, R.attr.colorOnSurface, Ui.medium(this));
        value.setPadding(0, Ui.dp(this, 4), 0, 0);
        box.addView(value);
        if (isFrom) {
            fromValueView = value;
        } else {
            toValueView = value;
        }
        box.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                openDateTimePicker(isFrom);
            }
        });
        return box;
    }

    private void refresh() {
        Profile p = store == null ? null : store.getCurrent();
        boolean hasProfile = p != null;
        emptyCard.setVisibility(hasProfile ? View.GONE : View.VISIBLE);
        profileContainer.setVisibility(hasProfile ? View.VISIBLE : View.GONE);

        if (!hasProfile) {
            current = null;
            shownProfileId = "";
            datesInitialized = false;
            statusCard.setVisibility(View.GONE);
            if (!store.getLoadError().isEmpty() && !loadErrorShown) {
                loadErrorShown = true;
                Ui.dialog(this, getString(R.string.common_error), store.getLoadError());
            }
            return;
        }

        current = p;
        // hardwareDescriptor always reflects the phone this app is running on.
        DeviceInfo.fill(p);

        String name = p.name == null ? "" : p.name.trim();
        if (name.isEmpty()) {
            name = getString(R.string.common_unnamed_profile);
        }
        profileNameView.setText(name);
        profileSelectorCard.setContentDescription(
                getString(R.string.main_selector_desc, name));

        setInfoValue(nsValueView, p.nsUrl, getString(R.string.common_not_set));
        setInfoValue(lvValueView, p.lvUsername, getString(R.string.common_not_set));

        if (!datesInitialized || !p.id.equals(shownProfileId)) {
            initDates(p);
            datesInitialized = true;
            shownProfileId = p.id;
            statusCard.setVisibility(View.GONE);
        } else {
            shownProfileId = p.id;
        }
        updateDateViews();
    }

    private void setInfoValue(TextView view, String value, String placeholder) {
        String v = value == null ? "" : value.trim();
        if (v.isEmpty()) {
            view.setText(placeholder);
            view.setTextColor(Ui.color(this, R.attr.colorOnSurfaceVariant));
        } else {
            view.setText(v);
            view.setTextColor(Ui.color(this, R.attr.colorOnSurface));
        }
    }

    private void initDates(Profile p) {
        Calendar now = Calendar.getInstance();
        now.set(Calendar.SECOND, 0);
        now.set(Calendar.MILLISECOND, 0);
        toCal = (Calendar) now.clone();

        if (p.lastExportToMillis > 0) {
            // The period is inclusive: a record exactly at the previous To may be
            // sent again. This is intentional; the Go reference uses a strict cursor.
            fromCal = Calendar.getInstance();
            fromCal.setTimeInMillis(p.lastExportToMillis);
            fromCal.set(Calendar.SECOND, 0);
            fromCal.set(Calendar.MILLISECOND, 0);
        } else {
            fromCal = (Calendar) now.clone();
            fromCal.add(Calendar.MONTH, -1);
            fromCal.set(Calendar.SECOND, 0);
            fromCal.set(Calendar.MILLISECOND, 0);
        }
        if (!toCal.after(fromCal)) {
            // Guard the rare case where the previous export ended in the same
            // minute the screen is opened again: keep the range non-empty.
            toCal = (Calendar) fromCal.clone();
            toCal.add(Calendar.MINUTE, 1);
        }
    }

    private void updateDateViews() {
        if (fromCal == null || toCal == null) {
            return;
        }
        String from = TimeUtil.display(fromCal.getTimeInMillis());
        String to = TimeUtil.display(toCal.getTimeInMillis());
        if (fromValueView != null) {
            fromValueView.setText(from);
        }
        if (toValueView != null) {
            toValueView.setText(to);
        }
        if (fromBox != null) {
            fromBox.setContentDescription(getString(R.string.main_date_from_desc, from));
        }
        if (toBox != null) {
            toBox.setContentDescription(getString(R.string.main_date_to_desc, to));
        }
    }

    private void openDateTimePicker(final boolean isFrom) {
        final Calendar target = isFrom ? fromCal : toCal;
        if (target == null) {
            return;
        }
        DatePickerDialog dateDialog = new DatePickerDialog(this,
                new DatePickerDialog.OnDateSetListener() {
                    @Override
                    public void onDateSet(DatePicker view, int year, int month, int dayOfMonth) {
                        final Calendar chosen = (Calendar) target.clone();
                        chosen.set(Calendar.YEAR, year);
                        chosen.set(Calendar.MONTH, month);
                        chosen.set(Calendar.DAY_OF_MONTH, dayOfMonth);
                        TimePickerDialog timeDialog = new TimePickerDialog(MainActivity.this,
                                new TimePickerDialog.OnTimeSetListener() {
                                    @Override
                                    public void onTimeSet(TimePicker view, int hourOfDay, int minute) {
                                        chosen.set(Calendar.HOUR_OF_DAY, hourOfDay);
                                        chosen.set(Calendar.MINUTE, minute);
                                        chosen.set(Calendar.SECOND, 0);
                                        chosen.set(Calendar.MILLISECOND, 0);
                                        target.setTimeInMillis(chosen.getTimeInMillis());
                                        updateDateViews();
                                    }
                                },
                                chosen.get(Calendar.HOUR_OF_DAY),
                                chosen.get(Calendar.MINUTE),
                                true);
                        timeDialog.show();
                    }
                },
                target.get(Calendar.YEAR),
                target.get(Calendar.MONTH),
                target.get(Calendar.DAY_OF_MONTH));
        dateDialog.show();
    }

    private void showProfilePicker() {
        final List<Profile> profiles = store.getProfiles();
        if (profiles.isEmpty()) {
            return;
        }
        String[] names = new String[profiles.size()];
        int checked = -1;
        Profile active = store.getCurrent();
        for (int i = 0; i < profiles.size(); i++) {
            Profile p = profiles.get(i);
            String name = p.name == null || p.name.trim().isEmpty()
                    ? getString(R.string.common_unnamed_profile) : p.name.trim();
            names[i] = name;
            if (active != null && active.id.equals(p.id)) {
                checked = i;
            }
        }
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.main_choose_profile))
                .setSingleChoiceItems(names, checked, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        dialog.dismiss();
                        Profile selected = profiles.get(which);
                        if (store.getCurrentId().equals(selected.id)) {
                            return;
                        }
                        try {
                            store.setCurrent(selected.id);
                        } catch (IOException e) {
                            DiagLog.error("Profile switch failed", e);
                            Ui.dialog(MainActivity.this, getString(R.string.common_error),
                                    getString(R.string.main_switch_failed, e.getMessage()));
                            return;
                        }
                        shownProfileId = "";
                        datesInitialized = false;
                        statusCard.setVisibility(View.GONE);
                        refresh();
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putBoolean(STATE_PENDING_EXPORT, pendingExportAfterNotification);
    }

    private void startExport() {
        if (exporting || current == null) {
            return;
        }
        if (!toCal.after(fromCal)) {
            Ui.dialog(this, getString(R.string.main_check_period_title),
                    getString(R.string.main_check_period_body));
            return;
        }
        if (ExportController.get().isRunning()) {
            Ui.toast(this, getString(R.string.main_busy_export));
            return;
        }
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
                && !getSharedPreferences(PREFS, MODE_PRIVATE)
                .getBoolean(PREF_NOTIFICATION_ASKED, false)) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                    .putBoolean(PREF_NOTIFICATION_ASKED, true).apply();
            pendingExportAfterNotification = true;
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},
                    REQUEST_NOTIFICATIONS);
            return;
        }
        startExportNow();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == REQUEST_NOTIFICATIONS && pendingExportAfterNotification) {
            pendingExportAfterNotification = false;
            startExportNow();
        }
    }

    private void startExportNow() {
        if (exporting || current == null) {
            return;
        }
        if (!toCal.after(fromCal)) {
            Ui.dialog(this, getString(R.string.main_check_period_title),
                    getString(R.string.main_check_period_body));
            return;
        }
        if (ExportController.get().isRunning()) {
            Ui.toast(this, getString(R.string.main_busy_export));
            return;
        }

        registerSecrets(current);
        DiagLog.info("Export requested: from=" + TimeUtil.display(fromCal.getTimeInMillis())
                + ", to=" + TimeUtil.display(toCal.getTimeInMillis())
                + ", scheduled=" + current.exportScheduled
                + ", unscheduled=" + current.exportUnscheduled
                + ", insulin=" + current.exportInsulin
                + ", food=" + current.exportFood
                + ", setDevice=" + current.setDevice
                + ", nsAuth=" + nsAuthMode(current)
                + ", nsHost=" + hostOf(current.nsUrl)
                + ", lvHost=" + hostOf(current.lvEndpoint)
                + ", timeouts=" + current.nsTimeoutSec + "/" + current.lvTimeoutSec
                + ", scanFrequency=" + current.scanFrequencyMin
                + ", minInterval=" + current.minIntervalSec);

        DeviceInfo.fill(current);
        final long fromMs = fromCal.getTimeInMillis();
        final long toMs = toCal.getTimeInMillis();
        final Profile exportProfile = current;
        final Context appContext = getApplicationContext();
        if (!ExportController.get().start(appContext, exportProfile, fromMs, toMs)) {
            Ui.toast(this, getString(R.string.main_busy_export));
            return;
        }
        setExporting(true);
        showStatus(R.drawable.bg_card, R.attr.colorOnSurface,
                getString(R.string.main_export_started), true);
    }

    private void applyExportState(ExportController.State state) {
        if (state == null || state.serial <= shownExportSerial) {
            return;
        }
        shownExportSerial = state.serial;
        if (state.running) {
            setExporting(true);
            String message = state.progress == null || state.progress.trim().isEmpty()
                    ? getString(R.string.main_export_started) : state.progress;
            showStatus(R.drawable.bg_card, R.attr.colorOnSurface, message, true);
        } else if (state.result != null) {
            onExportFinished(state.result, state.profileId, state.toMs, state.cursorError);
            ExportController.get().consumeResult(state.serial);
        } else {
            setExporting(false);
        }
    }

    private void onExportFinished(ExportEngine.Result result, String profileId,
                                  long exportedTo, String cursorError) {
        setExporting(false);

        if (result.success) {
            if (current != null && current.id.equals(profileId)) {
                current.lastExportToMillis = exportedTo;

                Calendar now = Calendar.getInstance();
                now.set(Calendar.SECOND, 0);
                now.set(Calendar.MILLISECOND, 0);
                fromCal = Calendar.getInstance();
                fromCal.setTimeInMillis(exportedTo);
                fromCal.set(Calendar.SECOND, 0);
                fromCal.set(Calendar.MILLISECOND, 0);
                toCal = now;
                if (!toCal.after(fromCal)) {
                    toCal = (Calendar) fromCal.clone();
                    toCal.add(Calendar.MINUTE, 1);
                }
                updateDateViews();
            }

            StringBuilder sb = new StringBuilder(getString(R.string.main_export_success_title));
            int glucose = result.scheduled + result.unscheduled;
            if (glucose > 0) {
                sb.append("\n").append(getString(R.string.main_export_success_glucose,
                        formatCount(glucose),
                        formatCount(result.scheduled),
                        formatCount(result.unscheduled)));
            }
            if (result.insulin > 0) {
                sb.append("\n").append(getString(R.string.main_export_success_insulin,
                        formatCount(result.insulin)));
            }
            if (result.food > 0) {
                sb.append("\n").append(getString(R.string.main_export_success_food,
                        formatCount(result.food)));
            }
            if (result.lvResponse != null) {
                if (result.lvResponse.totalCount != null && result.lvResponse.totalCount > 0) {
                    sb.append("\n").append(getString(R.string.main_export_success_lv_counts,
                            formatCount(result.lvResponse.totalCount)));
                } else {
                    sb.append("\n").append(getString(R.string.main_export_success_lv_status));
                }
            }
            appendWarnings(sb, result.warnings);
            if (cursorError != null && !cursorError.isEmpty()) {
                sb.append("\n").append(getString(R.string.common_warning, cursorError));
            }
            showStatus(R.drawable.bg_status_success, R.attr.colorOnSuccessContainer,
                    sb.toString(), false);
        } else if (result.empty) {
            StringBuilder sb = new StringBuilder(result.message == null
                    ? getString(R.string.core_export_no_data) : result.message);
            if (current != null && current.id.equals(profileId)) {
                sb.append("\n").append(getString(R.string.main_export_empty_from_unchanged));
            }
            appendWarnings(sb, result.warnings);
            showStatus(R.drawable.bg_card, R.attr.colorOnSurface, sb.toString(), false);
        } else {
            String message = result.message == null || result.message.trim().isEmpty()
                    ? getString(R.string.main_export_error_unknown) : result.message;
            StringBuilder sb = new StringBuilder(message);
            ExportException failure = result.failure;
            ExportException.Source source = failure == null
                    ? ExportException.Source.APP : failure.getSource();
            ExportException.Kind kind = failure == null
                    ? ExportException.Kind.OTHER : failure.getKind();
            int httpCode = failure == null ? 0 : failure.getHttpCode();
            boolean ns = source == ExportException.Source.NIGHTSCOUT;
            boolean lv = source == ExportException.Source.LIBREVIEW;
            boolean httpAuth = kind == ExportException.Kind.HTTP
                    && (httpCode == 401 || httpCode == 403);
            boolean httpServer = kind == ExportException.Kind.NETWORK
                    || (kind == ExportException.Kind.HTTP
                    && (httpCode == 429 || httpCode >= 500));
            boolean wrongDevice = kind == ExportException.Kind.WRONG_DEVICE
                    && current != null && current.id.equals(profileId) && !current.setDevice;
            if (lv && (kind == ExportException.Kind.AUTH || httpAuth)) {
                sb.append("\n").append(getString(R.string.main_export_error_credentials_hint));
            }
            if (ns && (kind == ExportException.Kind.AUTH || httpAuth)) {
                sb.append("\n").append(getString(R.string.main_export_error_ns_auth_hint));
            }
            if (httpServer) {
                sb.append("\n").append(getString(R.string.main_export_error_server_hint));
            }
            if (wrongDevice) {
                sb.append("\n").append(getString(R.string.main_export_error_wrong_device_hint));
            }
            appendWarnings(sb, result.warnings);
            sb.append("\n").append(getString(R.string.main_export_error_stopped));
            showStatus(R.drawable.bg_status_error, R.attr.colorOnErrorContainer,
                    sb.toString(), false);
            if (wrongDevice) {
                promptEnableSetDevice(profileId);
            }
        }
    }

    private void promptEnableSetDevice(final String profileId) {
        DiagLog.info("LibreView rejected device with SetDevice=false; prompting to enable and retry");
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.wrong_device_title))
                .setMessage(getString(R.string.wrong_device_message))
                .setPositiveButton(getString(R.string.wrong_device_enable_retry),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                enableSetDeviceAndRetry(profileId);
                            }
                        })
                .setNegativeButton(getString(R.string.wrong_device_leave),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                DiagLog.info("User left SetDevice off after wrongDeviceForUser");
                            }
                        })
                .show();
    }

    private void enableSetDeviceAndRetry(String profileId) {
        if (current == null || !current.id.equals(profileId)) {
            DiagLog.warn("SetDevice retry skipped: profile changed");
            return;
        }
        current.setDevice = true;
        DeviceInfo.fill(current);
        try {
            store.addOrUpdate(current);
        } catch (IOException e) {
            current.setDevice = false;
            DiagLog.error("Could not save SetDevice=true before retry", e);
            Ui.dialog(this, getString(R.string.common_error),
                    getString(R.string.edit_save_failed, e.getMessage()));
            return;
        }
        DiagLog.info("SetDevice enabled after wrongDeviceForUser; retrying export");
        startExport();
    }

    private void appendWarnings(StringBuilder sb, List<String> warnings) {
        if (warnings == null) {
            return;
        }
        for (String warning : warnings) {
            if (warning != null && !warning.trim().isEmpty()) {
                sb.append("\n").append(getString(R.string.common_warning, warning.trim()));
            }
        }
    }

    private String formatCount(int value) {
        return NumberFormat.getIntegerInstance().format(value);
    }

    private void showStatus(int backgroundRes, int textColorRes, String message, boolean loading) {
        statusCard.setBackgroundResource(backgroundRes);
        statusText.setTextColor(Ui.color(this, textColorRes));
        statusText.setText(message);
        progressBar.setVisibility(loading ? View.VISIBLE : View.GONE);
        statusCard.setVisibility(View.VISIBLE);
    }

    private void setExporting(boolean value) {
        exporting = value;
        if (exportButton != null) {
            exportButton.setEnabled(!value);
            exportButton.setAlpha(value ? 0.55f : 1f);
            exportButton.setText(value
                    ? getString(R.string.main_exporting)
                    : getString(R.string.main_export));
        }
        if (profileSelectorCard != null) {
            profileSelectorCard.setEnabled(!value);
            profileSelectorCard.setAlpha(value ? 0.6f : 1f);
        }
        if (settingsIcon != null) {
            settingsIcon.setEnabled(!value);
            settingsIcon.setAlpha(value ? 0.4f : 1f);
        }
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

    private static String nsAuthMode(Profile p) {
        if (p.nsApiSecret != null && !p.nsApiSecret.trim().isEmpty()) {
            return "secret";
        }
        if (p.nsApiToken != null && !p.nsApiToken.trim().isEmpty()) {
            return "token";
        }
        return "anonymous";
    }

    private static String hostOf(String url) {
        if (url == null || url.trim().isEmpty()) {
            return "?";
        }
        try {
            URI uri = new URI(url.trim());
            String host = uri.getHost();
            return host == null || host.isEmpty() ? "?" : host;
        } catch (Exception e) {
            return "?";
        }
    }

    /**
     * On a fresh installation with no profile, pick the app language first.
     * The language change recreates the activity; after that the normal
     * "create profile" prompt is shown.
     */
    private boolean maybeShowLanguagePromptIfNeeded() {
        if (store == null || !store.isEmpty()) {
            return false;
        }
        if (!LanguageManager.getLanguage(this).isEmpty()) {
            return false;
        }
        final String[] codes = LanguageManager.getLanguageCodes();
        AlertDialog.Builder builder = new AlertDialog.Builder(this);
        builder.setTitle(getString(R.string.language_picker_title));
        builder.setItems(LanguageManager.getLanguageNames(),
                new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        LanguageManager.setLanguage(MainActivity.this, codes[which]);
                        getSharedPreferences(PREFS, MODE_PRIVATE)
                                .edit()
                                .remove(PREF_PROMPT_SHOWN)
                                .apply();
                        recreate();
                    }
                });
        AlertDialog dialog = builder.create();
        dialog.setCancelable(false);
        dialog.show();
        return true;
    }

    private void maybeShowInitialPrompt() {
        if (store != null && !store.isEmpty()) {
            return;
        }
        SharedPreferences prefs = getSharedPreferences(PREFS, MODE_PRIVATE);
        if (prefs.getBoolean(PREF_PROMPT_SHOWN, false)) {
            return;
        }
        prefs.edit().putBoolean(PREF_PROMPT_SHOWN, true).apply();
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.main_profile_missing_title))
                .setMessage(getString(R.string.main_first_run_body))
                .setPositiveButton(getString(R.string.main_first_run_create),
                        new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        openNewProfile();
                    }
                })
                .setNeutralButton(getString(R.string.main_first_run_import),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                openNewProfileWithImport();
                            }
                        })
                .setNegativeButton(getString(R.string.main_first_run_later), null)
                .show();
    }

    private void openNewProfile() {
        startActivity(new Intent(this, ProfileEditActivity.class));
    }

    private void openNewProfileWithImport() {
        Intent intent = new Intent(this, ProfileEditActivity.class);
        intent.putExtra(ProfileEditActivity.EXTRA_AUTO_IMPORT, true);
        startActivity(intent);
    }
}
