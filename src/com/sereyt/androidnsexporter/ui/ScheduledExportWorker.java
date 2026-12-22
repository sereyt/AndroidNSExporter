package com.sereyt.androidnsexporter.ui;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.sereyt.androidnsexporter.core.DiagLog;

/** Runs one profile's scheduled export as a periodic WorkManager worker. */
public class ScheduledExportWorker extends Worker {

    public ScheduledExportWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        String profileId = getInputData().getString(ScheduledExportScheduler.KEY_PROFILE_ID);
        if (profileId == null || profileId.trim().isEmpty()) {
            DiagLog.warn("Scheduled export worker without profile id");
            return Result.success();
        }
        try {
            ScheduledExportRunner.run(getApplicationContext(), profileId);
        } catch (Throwable e) {
            DiagLog.error("Scheduled export worker failed", e);
        }
        return Result.success();
    }
}
