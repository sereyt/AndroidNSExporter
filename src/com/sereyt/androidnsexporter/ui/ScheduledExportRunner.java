package com.sereyt.androidnsexporter.ui;

import android.content.Context;

import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.ExportEngine;
import com.sereyt.androidnsexporter.core.ExportException;
import com.sereyt.androidnsexporter.core.TimeUtil;
import com.sereyt.androidnsexporter.data.DeviceInfo;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;

/** One headless export run, using the same core engine as the manual button. */
final class ScheduledExportRunner {

    private static final long SAFETY_LAG_MS = 10L * 60L * 1000L;
    private static final long INITIAL_LOOKBACK_MS = 24L * 60L * 60L * 1000L;
    private static final int MAX_FAILURES = 3;
    private static final long MIN_WINDOW_MS = 60_000L;

    private ScheduledExportRunner() {
    }

    static void run(Context context, String profileId) {
        run(context, profileId, null);
    }

    static void run(Context context, String profileId, ExportEngine.Cancellation cancellation) {
        if (!ExportGate.tryAcquire()) {
            DiagLog.info("Scheduled export skipped: another export is running");
            return;
        }
        try {
            runLocked(context, profileId, cancellation);
        } catch (Throwable e) {
            DiagLog.error("Scheduled export crashed", e);
            ScheduledExportNotifier.notifyError(context, profileId, null,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage());
        } finally {
            ExportGate.release();
        }
    }

    private static void runLocked(Context context, String profileId,
                                  ExportEngine.Cancellation cancellation) {
        if (profileId == null || profileId.trim().isEmpty()) {
            return;
        }
        if (cancellation != null && cancellation.isCancelled()) {
            DiagLog.info("Scheduled export cancelled before start");
            return;
        }
        ProfileStore store = new ProfileStore(context);
        Profile profile = store.findById(profileId);
        if (profile == null || !profile.scheduleEnabled) {
            DiagLog.info("Scheduled export skipped: profile missing or schedule disabled");
            return;
        }
        DeviceInfo.fill(profile);
        registerSecrets(profile);

        long to = System.currentTimeMillis() - SAFETY_LAG_MS;
        long from = profile.lastExportToMillis > 0L
                ? profile.lastExportToMillis
                : Math.max(0L, to - INITIAL_LOOKBACK_MS);
        if (from >= to || to - from < MIN_WINDOW_MS) {
            DiagLog.info("Scheduled export skipped: interval shorter than 1 minute for profile "
                    + profileId);
            return;
        }
        DiagLog.info("Scheduled export start: profile=" + profileId
                + ", from=" + TimeUtil.display(from) + ", to=" + TimeUtil.display(to));
        ExportEngine.Result result = ExportEngine.run(profile, from, to, null, cancellation);
        if (result.cancelled) {
            DiagLog.info("Scheduled export cancelled; schedule remains active");
            return;
        }
        if (result.empty) {
            DiagLog.info("Scheduled export: no data for period");
            clearFailures(context, profileId);
            ScheduledExportNotifier.clear(context, profileId);
            return;
        }
        if (result.success) {
            ProfileStore latestStore = new ProfileStore(context);
            Profile latest = latestStore.findById(profileId);
            if (latest != null) {
                latest.lastExportToMillis = to;
                latest.scheduleFailureCount = 0;
                try {
                    latestStore.addOrUpdate(latest);
                    ScheduledExportNotifier.clear(context, profileId);
                    DiagLog.info("Scheduled export success; cursor=" + to);
                } catch (Exception e) {
                    DiagLog.error("Scheduled export cursor save failed", e);
                    ScheduledExportNotifier.notifyError(context, profileId, latest.name,
                            "Could not save export cursor");
                }
            }
            return;
        }
        if (isTransient(result.failure)) {
            DiagLog.warn("Scheduled export transient failure; schedule remains active: "
                    + result.message);
            ScheduledExportNotifier.notifyError(context, profileId, profile.name, result.message);
            return;
        }
        recordFailure(context, profileId, result.message);
    }

    private static boolean isTransient(ExportException failure) {
        if (failure == null) {
            return false;
        }
        switch (failure.getKind()) {
            case NETWORK:
            case INVALID_RESPONSE:
            case SERVICE:
                return true;
            case HTTP:
                int code = failure.getHttpCode();
                return code == 408 || code == 429 || code >= 500;
            case OTHER:
                // LibreView "other" failures are request/transport errors; Nightscout
                // and app-level "other" failures indicate a configuration/build problem.
                return failure.getSource() == ExportException.Source.LIBREVIEW;
            case VALIDATION:
            case AUTH:
            case WRONG_DEVICE:
            default:
                return false;
        }
    }

    private static void clearFailures(Context context, String profileId) {
        ProfileStore store = new ProfileStore(context);
        Profile latest = store.findById(profileId);
        if (latest == null || latest.scheduleFailureCount == 0) {
            return;
        }
        latest.scheduleFailureCount = 0;
        try {
            store.addOrUpdate(latest);
        } catch (Exception e) {
            DiagLog.error("Scheduled export failure count save failed", e);
        }
    }

    private static void recordFailure(Context context, String profileId, String message) {
        ProfileStore store = new ProfileStore(context);
        Profile latest = store.findById(profileId);
        if (latest == null || !latest.scheduleEnabled) {
            return;
        }
        latest.scheduleFailureCount++;
        if (latest.scheduleFailureCount >= MAX_FAILURES) {
            latest.scheduleEnabled = false;
            latest.scheduleFailureCount = 0;
            try {
                store.addOrUpdate(latest);
            } catch (Exception e) {
                DiagLog.error("Scheduled export pause save failed", e);
            }
            DiagLog.error("Scheduled export paused after " + MAX_FAILURES + " failures: " + message);
            ScheduledExportScheduler.sync(context);
            ScheduledExportNotifier.notifyPaused(context, profileId, latest.name, message);
            return;
        }
        try {
            store.addOrUpdate(latest);
        } catch (Exception e) {
            DiagLog.error("Scheduled export failure count save failed", e);
        }
        ScheduledExportNotifier.notifyError(context, profileId, latest.name, message);
    }

    private static void registerSecrets(Profile p) {
        DiagLog.registerSecret(p.nsApiToken);
        DiagLog.registerSecret(p.nsApiSecret);
        DiagLog.registerSecret(p.lvUsername);
        DiagLog.registerSecret(p.lvPassword);
        DiagLog.registerSecret(p.uniqueIdentifier);
    }
}
