package com.sereyt.androidnsexporter;

import android.app.Application;
import android.os.Build;
import android.os.Process;

import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.Messages;

import java.io.File;

/** Initialises the private diagnostic log and records uncaught crashes. */
public class App extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        Messages.setProvider(new AndroidMessages(this));
        DiagLog.init(new File(getFilesDir(), "logs/diagnostics.log"), 256L * 1024L);

        String version = "?";
        try {
            version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
        } catch (Exception ignored) {
            // keep the placeholder
        }
        DiagLog.info("App started: version=" + version
                + ", Android=" + Build.VERSION.RELEASE + " (SDK " + Build.VERSION.SDK_INT + ")"
                + ", device=" + Build.MANUFACTURER + " " + Build.MODEL
                + ", package=" + getPackageName());

        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
            @Override
            public void uncaughtException(Thread thread, Throwable error) {
                DiagLog.error("Uncaught exception in thread " + thread.getName(), error);
                if (previous != null) {
                    previous.uncaughtException(thread, error);
                } else {
                    Process.killProcess(Process.myPid());
                    System.exit(10);
                }
            }
        });
    }
}
