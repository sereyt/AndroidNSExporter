package com.sereyt.androidnsexporter.ui;

import java.util.concurrent.atomic.AtomicBoolean;

/** Process-wide guard so an Activity recreation cannot start a second export. */
public final class ExportGuard {

    private static final AtomicBoolean RUNNING = new AtomicBoolean(false);

    private ExportGuard() {
    }

    public static boolean begin() {
        return RUNNING.compareAndSet(false, true);
    }

    public static void end() {
        RUNNING.set(false);
    }

    public static boolean isRunning() {
        return RUNNING.get();
    }
}
