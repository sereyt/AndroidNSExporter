package com.sereyt.androidnsexporter.ui;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.content.Context;

import com.sereyt.androidnsexporter.core.DiagLog;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs one profile's scheduled export off the main thread. */
public class ScheduledExportJobService extends JobService {

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    @Override
    public boolean onStartJob(final JobParameters params) {
        final Context context = getApplicationContext();
        final String profileId = params.getExtras() == null
                ? null : params.getExtras().getString(ScheduledExportScheduler.KEY_PROFILE_ID);
        if (profileId == null || profileId.trim().isEmpty()) {
            DiagLog.warn("Scheduled export job without profile id");
            return false;
        }
        DiagLog.info("Scheduled job service start: jobId=" + params.getJobId()
                + ", profile=" + profileId);
        try {
            EXECUTOR.execute(new Runnable() {
                @Override
                public void run() {
                    try {
                        ScheduledExportRunner.run(context, profileId);
                    } catch (Throwable e) {
                        DiagLog.error("Scheduled export job failed", e);
                    } finally {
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
        DiagLog.warn("Scheduled export job stopped by system; will be rescheduled: jobId="
                + params.getJobId());
        return true;
    }
}
