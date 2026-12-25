package com.sereyt.androidnsexporter.ui;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

import com.sereyt.androidnsexporter.core.DiagLog;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/** Runs one profile's scheduled export off the main thread. */
public class ScheduledExportJobService extends JobService {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();
    private final ConcurrentHashMap<Integer, AtomicBoolean> cancelledJobs =
            new ConcurrentHashMap<>();

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context context = getApplicationContext();
        final String profileId = params.getExtras() == null
                ? null : params.getExtras().getString(ScheduledExportScheduler.KEY_PROFILE_ID);
        if (profileId == null || profileId.trim().isEmpty()) {
            DiagLog.warn("Scheduled export job without profile id");
            return false;
        }
        final int jobId = params.getJobId();
        final AtomicBoolean cancelled = new AtomicBoolean(false);
        cancelledJobs.put(jobId, cancelled);
        DiagLog.info("Scheduled job service start: jobId=" + jobId
                + ", profile=" + profileId);
        try {
            EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        ScheduledExportRunner.run(context, profileId,
                                new com.sereyt.androidnsexporter.core.ExportEngine.Cancellation() {
                                    @Override
                                    public boolean isCancelled() {
                                        return cancelled.get();
                                    }
                                });
                    } catch (Throwable e) {
                        DiagLog.error("Scheduled export job failed", e);
                    } finally {
                        cancelledJobs.remove(jobId, cancelled);
                        jobFinished(params, false);
                    }
                }
            });
        } catch (Throwable e) {
            DiagLog.error("Could not queue scheduled export", e);
            return false;
        }
        return true;
    }

    @Override
    public boolean onStopJob(JobParameters params) {
        // Returning true asks JobScheduler to keep the periodic work when the
        // system stops it (for example, because a constraint was lost).
        AtomicBoolean cancelled = cancelledJobs.get(params.getJobId());
        if (cancelled != null) {
            cancelled.set(true);
        }
        DiagLog.warn("Scheduled export job stopped by system; cancellation requested: jobId="
                + params.getJobId());
        return true;
    }
}
