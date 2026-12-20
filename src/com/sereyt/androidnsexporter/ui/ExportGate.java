package com.sereyt.androidnsexporter.ui;

import java.util.concurrent.atomic.AtomicBoolean;

/** Process-wide mutex shared by manual and scheduled exports. */
final class ExportGate {

    private static final AtomicBoolean BUSY = new AtomicBoolean(false);

    private ExportGate() {
    }

    static boolean tryAcquire() {
        return BUSY.compareAndSet(false, true);
    }

    static void release() {
        BUSY.set(false);
    }
}
