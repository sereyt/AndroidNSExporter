package com.sereyt.androidnsexporter.ui;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import com.sereyt.androidnsexporter.R;
import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.ExportEngine;
import com.sereyt.androidnsexporter.core.ExportException;
import com.sereyt.androidnsexporter.data.Profile;
import com.sereyt.androidnsexporter.data.ProfileStore;

import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Application-scoped export state so a recreated Activity can observe progress and result. */
public final class ExportController {

    public interface Listener {
        void onExportState(State state);
    }

    public static final class State {
        public boolean running;
        public String progress = "";
        public ExportEngine.Result result;
        public String profileId = "";
        public long fromMs;
        public long toMs;
        public String cursorError = "";
        public int serial;
    }

    private static final ExportController INSTANCE = new ExportController();

    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final CopyOnWriteArrayList<Listener> listeners = new CopyOnWriteArrayList<>();
    private final Object lock = new Object();

    private boolean running;
    private String progress = "";
    private ExportEngine.Result result;
    private String profileId = "";
    private long fromMs;
    private long toMs;
    private String cursorError = "";
    private int serial;

    private ExportController() {
    }

    public static ExportController get() {
        return INSTANCE;
    }

    public void addListener(Listener listener) {
        if (listener != null && !listeners.contains(listener)) {
            listeners.add(listener);
        }
    }

    public void removeListener(Listener listener) {
        if (listener != null) {
            listeners.remove(listener);
        }
    }

    public boolean isRunning() {
        synchronized (lock) {
            return running;
        }
    }

    public State snapshot() {
        State state = new State();
        synchronized (lock) {
            state.running = running;
            state.progress = progress;
            state.result = result;
            state.profileId = profileId;
            state.fromMs = fromMs;
            state.toMs = toMs;
            state.cursorError = cursorError;
            state.serial = serial;
        }
        return state;
    }

    public boolean start(final Context context, final Profile profile,
                         final long exportFrom, final long exportTo) {
        if (profile == null) {
            return false;
        }
        if (!ExportGate.tryAcquire()) {
            return false;
        }
        synchronized (lock) {
            if (running) {
                ExportGate.release();
                return false;
            }
            running = true;
            progress = "";
            result = null;
            profileId = profile.id == null ? "" : profile.id;
            fromMs = exportFrom;
            toMs = exportTo;
            cursorError = "";
            serial++;
        }
        notifyChanged();
        try {
            ExportService.start(context);
        } catch (Throwable e) {
            DiagLog.error("Could not start export foreground service", e);
        }
        try {
            executor.execute(new Runnable() {
                @Override
                public void run() {
                    runExport(context, profile, exportFrom, exportTo);
                }
            });
        } catch (Throwable e) {
            DiagLog.error("Could not start export", e);
            finish(context, internalFailure(e), "");
        }
        return true;
    }

    private void runExport(Context context, Profile profile, long exportFrom, long exportTo) {
        ExportEngine.Result exportResult = null;
        String error = "";
        try {
            try {
                new ProfileStore(context).addOrUpdate(profile);
            } catch (Exception e) {
                DiagLog.error("Could not persist device fields before export", e);
            }
            exportResult = ExportEngine.run(profile, exportFrom, exportTo,
                    new ExportEngine.Listener() {
                        @Override
                        public void onProgress(String message) {
                            updateProgress(message);
                        }
                    });
            if (exportResult.success) {
                try {
                    ProfileStore appStore = new ProfileStore(context);
                    Profile latest = appStore.findById(profile.id);
                    if (latest != null) {
                        latest.lastExportToMillis = exportTo;
                        appStore.addOrUpdate(latest);
                        DiagLog.info("Export cursor saved for profile " + profile.id);
                    }
                } catch (Exception e) {
                    error = context.getString(R.string.main_cursor_save_failed);
                    DiagLog.error("Cursor save failed", e);
                }
            }
        } catch (Throwable e) {
            exportResult = internalFailure(e);
        } finally {
            if (exportResult == null) {
                exportResult = internalFailure(new RuntimeException("export worker failed"));
            }
            finish(context, exportResult, error);
        }
    }

    private static ExportEngine.Result internalFailure(Throwable e) {
        ExportEngine.Result result = new ExportEngine.Result();
        result.success = false;
        result.message = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
        result.failure = e instanceof ExportException
                ? (ExportException) e
                : new ExportException(ExportException.Source.APP,
                        ExportException.Kind.OTHER, 0, result.message, e);
        return result;
    }

    private void updateProgress(String message) {
        synchronized (lock) {
            progress = message == null ? "" : message;
            serial++;
        }
        notifyChanged();
    }

    private void finish(Context context, ExportEngine.Result exportResult, String error) {
        try {
            try {
                ExportService.stop(context);
            } catch (RuntimeException e) {
                DiagLog.warn("Could not stop export foreground service");
            }
        } finally {
            synchronized (lock) {
                running = false;
                progress = "";
                result = exportResult;
                cursorError = error == null ? "" : error;
                serial++;
            }
            notifyChanged();
        }
        ExportGate.release();
    }

    public void consumeResult(int stateSerial) {
        synchronized (lock) {
            if (!running && result != null && serial == stateSerial) {
                result = null;
            }
        }
    }

    private void notifyChanged() {
        mainHandler.post(new Runnable() {
            @Override
            public void run() {
                State state = snapshot();
                for (Listener listener : listeners) {
                    listener.onExportState(state);
                }
            }
        });
    }
}
