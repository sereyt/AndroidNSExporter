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

import java.util.LinkedHashSet;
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
        if (!store.getLoadError().isEmpty()) {
            DiagLog.warn("Scheduled export: sync skipped because profile store failed to load");
            return;
        }
        Set<Integer> oldIds = readIds(context);
        Set<Integer> newIds = new LinkedHashSet<>();
        DiagLog.info("Scheduled export pending jobs before sync: " + pendingSummary(scheduler));
        int kept = 0;
        int scheduled = 0;
        if (store.getLoadError().isEmpty()) {
            for (Profile profile : store.getProfiles()) {
                if (profile == null || profile.id == null || profile.id.trim().isEmpty()
                        || !profile.scheduleEnabled) {
                    continue;
                }
                int interval = Math.max(Profile.MIN_SCHEDULE_INTERVAL_MIN,
                        Math.min(Profile.MAX_SCHEDULE_INTERVAL_MIN, profile.scheduleIntervalMin));
                int jobId = jobId(profile.id);
                long intervalMs = interval * 60_000L;
                JobInfo existing = scheduler.getPendingJob(jobId);
                boolean sameJob = existing != null
                        && existing.getIntervalMillis() == intervalMs
                        && existing.getExtras() != null
                        && profile.id.equals(existing.getExtras().getString(KEY_PROFILE_ID));
                if (sameJob) {
                    newIds.add(jobId);
                    kept++;
                    continue;
                }
                DiagLog.info("Scheduled export job reschedule: profile=" + profile.id
                        + ", jobId=" + jobId + ", reason="
                        + mismatchReason(existing, intervalMs, profile.id));
                if (existing != null) {
                    scheduler.cancel(jobId);
                }
                PersistableBundle extras = new PersistableBundle();
                extras.putString(KEY_PROFILE_ID, profile.id);
                JobInfo job = new JobInfo.Builder(jobId,
                        new ComponentName(context, ScheduledExportJobService.class))
                        .setPeriodic(intervalMs)
                        .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                        .setPersisted(true)
                        .setExtras(extras)
                        .build();
                try {
                    if (scheduler.schedule(job) == JobScheduler.RESULT_SUCCESS) {
                        newIds.add(jobId);
                        scheduled++;
                    } else {
                        DiagLog.error("Scheduled export: could not schedule profile " + profile.id);
                    }
                } catch (Throwable e) {
                    DiagLog.error("Scheduled export: schedule failed", e);
                }
            }
        }
        for (int id : oldIds) {
            if (!newIds.contains(id)) {
                scheduler.cancel(id);
            }
        }
        // Also remove any stale jobs owned by our service that are not in the
        // current desired set (for example, a job left behind by an older build).
        int removedStale = 0;
        for (JobInfo pending : scheduler.getAllPendingJobs()) {
            if (pending == null || pending.getService() == null) {
                continue;
            }
            if (ScheduledExportJobService.class.getName()
                    .equals(pending.getService().getClassName())
                    && !newIds.contains(pending.getId())) {
                scheduler.cancel(pending.getId());
                removedStale++;
            }
        }
        writeIds(context, newIds);
        DiagLog.info("Scheduled export jobs synced: " + newIds.size()
                + " (kept=" + kept + ", scheduled=" + scheduled
                + ", stale_removed=" + removedStale + ")");
    }

    private static String mismatchReason(JobInfo existing, long intervalMs, String profileId) {
        if (existing == null) {
            return "not_pending";
        }
        if (existing.getIntervalMillis() != intervalMs) {
            return "interval " + existing.getIntervalMillis() + " -> " + intervalMs;
        }
        if (existing.getExtras() == null) {
            return "extras_missing";
        }
        String existingProfile = existing.getExtras().getString(KEY_PROFILE_ID);
        if (!profileId.equals(existingProfile)) {
            return "profile_mismatch";
        }
        return "unknown";
    }

    private static String pendingSummary(JobScheduler scheduler) {
        StringBuilder out = new StringBuilder();
        for (JobInfo info : scheduler.getAllPendingJobs()) {
            if (info == null || info.getService() == null) {
                continue;
            }
            if (!ScheduledExportJobService.class.getName()
                    .equals(info.getService().getClassName())) {
                continue;
            }
            if (out.length() > 0) {
                out.append("; ");
            }
            out.append("id=").append(info.getId())
                    .append(",interval_ms=").append(info.getIntervalMillis());
            PersistableBundle extras = info.getExtras();
            if (extras != null) {
                out.append(",profile=").append(extras.getString(KEY_PROFILE_ID));
            }
        }
        return out.length() == 0 ? "none" : out.toString();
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
