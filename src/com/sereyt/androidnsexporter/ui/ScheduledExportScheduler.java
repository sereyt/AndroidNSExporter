package com.sereyt.androidnsexporter.ui;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.Context;
import android.content.SharedPreferences;

import androidx.work.Constraints;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

/** Keeps one unique periodic WorkManager request per scheduled profile. */
final class ScheduledExportScheduler {

    private static final String PREFS = "scheduled_export_work";
    private static final String KEY_NAMES = "work_names";
    private static final String KEY_INTERVAL_PREFIX = "work_interval_";
    private static final String WORK_PREFIX = "scheduled_export_";
    static final String KEY_PROFILE_ID = "profile_id";

    private ScheduledExportScheduler() {
    }

    static synchronized void sync(Context context) {
        WorkManager workManager = WorkManager.getInstance(context);
        if (workManager == null) {
            DiagLog.warn("Scheduled export: WorkManager unavailable");
            return;
        }
        ProfileStore store = new ProfileStore(context);
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> oldNames = readNames(prefs);
        Set<String> newNames = new LinkedHashSet<>();
        int kept = 0;
        int updated = 0;
        if (store.getLoadError().isEmpty()) {
            for (Profile profile : store.getProfiles()) {
                if (profile == null || profile.id == null || profile.id.trim().isEmpty()
                        || !profile.scheduleEnabled) {
                    continue;
                }
                int interval = Math.max(Profile.MIN_SCHEDULE_INTERVAL_MIN,
                        Math.min(Profile.MAX_SCHEDULE_INTERVAL_MIN, profile.scheduleIntervalMin));
                String name = WORK_PREFIX + jobId(profile.id);
                int previousInterval = prefs.getInt(KEY_INTERVAL_PREFIX + name, -1);
                ExistingPeriodicWorkPolicy policy = previousInterval == interval
                        ? ExistingPeriodicWorkPolicy.KEEP
                        : ExistingPeriodicWorkPolicy.UPDATE;
                Data input = new Data.Builder()
                        .putString(KEY_PROFILE_ID, profile.id)
                        .build();
                Constraints constraints = new Constraints.Builder()
                        .setRequiredNetworkType(NetworkType.CONNECTED)
                        .build();
                PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                        ScheduledExportWorker.class, interval, TimeUnit.MINUTES)
                        .setInputData(input)
                        .setConstraints(constraints)
                        .build();
                try {
                    workManager.enqueueUniquePeriodicWork(name, policy, request);
                    newNames.add(name);
                    prefs.edit().putInt(KEY_INTERVAL_PREFIX + name, interval).apply();
                    if (policy == ExistingPeriodicWorkPolicy.KEEP) {
                        kept++;
                    } else {
                        updated++;
                    }
                    DiagLog.info("Scheduled export work enqueued: profile=" + profile.id
                            + ", name=" + name + ", intervalMin=" + interval
                            + ", policy=" + policy);
                } catch (Throwable e) {
                    DiagLog.error("Scheduled export: WorkManager enqueue failed", e);
                }
            }
        }
        for (String name : oldNames) {
            if (!newNames.contains(name)) {
                try {
                    workManager.cancelUniqueWork(name);
                    prefs.edit().remove(KEY_INTERVAL_PREFIX + name).apply();
                } catch (Throwable e) {
                    DiagLog.error("Scheduled export: WorkManager cancel failed", e);
                }
            }
        }
        writeNames(prefs, newNames);
        int legacyRemoved = cancelLegacyJobSchedulerJobs(context);
        DiagLog.info("Scheduled export work synced: " + newNames.size()
                + " (kept=" + kept + ", updated=" + updated
                + ", legacy_jobs_removed=" + legacyRemoved + ")");
    }

    /** Removes jobs left behind by the previous JobScheduler test build. */
    private static int cancelLegacyJobSchedulerJobs(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) {
            return 0;
        }
        int removed = 0;
        for (JobInfo pending : scheduler.getAllPendingJobs()) {
            if (pending == null || pending.getService() == null) {
                continue;
            }
            if (ScheduledExportJobService.class.getName()
                    .equals(pending.getService().getClassName())) {
                scheduler.cancel(pending.getId());
                removed++;
            }
        }
        return removed;
    }

    static int jobId(String profileId) {
        int hash = profileId == null ? 0 : profileId.hashCode() & 0x7fffffff;
        return hash == 0 ? 1 : hash;
    }

    private static Set<String> readNames(SharedPreferences prefs) {
        Set<String> names = new LinkedHashSet<>();
        String raw = prefs.getString(KEY_NAMES, "");
        if (raw == null || raw.trim().isEmpty()) {
            return names;
        }
        for (String part : raw.split(",")) {
            if (!part.trim().isEmpty()) {
                names.add(part.trim());
            }
        }
        return names;
    }

    private static void writeNames(SharedPreferences prefs, Set<String> names) {
        StringBuilder builder = new StringBuilder();
        for (String name : names) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(name);
        }
        prefs.edit().putString(KEY_NAMES, builder.toString()).apply();
    }
}
