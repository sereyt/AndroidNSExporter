package com.sereyt.androidnsexporter.ui;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.PersistableBundle;

import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Keeps one persisted periodic JobScheduler job per scheduled profile. */
final class ScheduledExportScheduler {

    private static final String PREFS = "scheduled_export_jobs";
    private static final String KEY_IDS = "job_ids";
    static final String KEY_PROFILE_ID = "profile_id";

    private ScheduledExportScheduler() {
    }

    static synchronized void sync(Context context) {
        JobScheduler scheduler = context.getSystemService(JobScheduler.class);
        if (scheduler == null) {
            DiagLog.warn("Scheduled export: JobScheduler unavailable");
            return;
        }
        ProfileStore store = new ProfileStore(context);
        Set<Integer> oldIds = readIds(context);
        for (int id : oldIds) {
            scheduler.cancel(id);
        }
        Set<Integer> newIds = new LinkedHashSet<>();
        if (store.getLoadError().isEmpty()) {
            for (Profile profile : store.getProfiles()) {
                if (profile == null || !profile.scheduleEnabled) {
                    continue;
                }
                int interval = Math.max(Profile.MIN_SCHEDULE_INTERVAL_MIN,
                        Math.min(Profile.MAX_SCHEDULE_INTERVAL_MIN, profile.scheduleIntervalMin));
                int jobId = jobId(profile.id);
                PersistableBundle extras = new PersistableBundle();
                extras.putString(KEY_PROFILE_ID, profile.id);
                JobInfo job = new JobInfo.Builder(jobId,
                        new ComponentName(context, ScheduledExportJobService.class))
                        .setPeriodic(interval * 60_000L)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setExtras(extras)
                        .build();
                try {
                    if (scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS) {
                        newIds.add(jobId);
                    } else {
                        DiagLog.error("Scheduled export: could not schedule profile " + profile.id);
                    }
                } catch (Throwable e) {
                    DiagLog.error("Scheduled export: schedule failed", e);
                }
            }
        }
        writeIds(context, newIds);
        DiagLog.info("Scheduled export jobs synced: " + newIds.size());
    }

    static int jobId(String profileId) {
        int hash = profileId == null ? 0 : profileId.hashCode() & 0x7fffffff;
        return hash == 0 ? 1 : hash;
    }

    private static Set<Integer> readIds(Context context) {
        Set<Integer> ids = new LinkedHashSet<>();
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        String raw = prefs.getString(KEY_IDS, "");
        if (raw == null || raw.trim().isEmpty()) {
            return ids;
        }
        for (String part : raw.split(",")) {
            try {
                ids.add(Integer.parseInt(part.trim()));
            } catch (NumberFormatException ignored) {
                // Ignore stale malformed registry values.
            }
        }
        return ids;
    }

    private static void writeIds(Context context, Set<Integer> ids) {
        StringBuilder builder = new StringBuilder();
        for (int id : ids) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(id);
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit().putString(KEY_IDS, builder.toString()).apply();
    }
}
