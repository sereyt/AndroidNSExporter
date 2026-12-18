package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.Window;
import android.view.WindowManager;

/** Owns the single revealed secret and the 10-second inactivity timeout. */
final class SecretRevealController {

    private static final long AUTO_HIDE_MILLIS = 10_000L;

    private final Activity activity;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable autoHide = new Runnable() {
        @Override
        public void run() {
            hideActive();
        }
    };

    private SecretField active;

    SecretRevealController(Activity activity) {
        this.activity = activity;
    }

    void toggle(SecretField field) {
        if (field == active) {
            hideActive();
        } else {
            show(field);
        }
    }

    private void show(SecretField field) {
        if (active != null && active != field) {
            active.setRevealed(false);
        }
        active = field;
        field.setRevealed(true);
        setSecure(true);
        scheduleAutoHide();
    }

    void hideActive() {
        handler.removeCallbacks(autoHide);
        if (active != null) {
            SecretField field = active;
            active = null;
            field.setRevealed(false);
        }
        setSecure(false);
    }

    void onInteraction(SecretField field) {
        if (field == active) {
            scheduleAutoHide();
        }
    }

    void onPause() {
        hideActive();
    }

    void onWindowFocusChanged(boolean hasFocus) {
        if (!hasFocus) {
            hideActive();
        }
    }

    void onDestroy() {
        hideActive();
    }

    private void scheduleAutoHide() {
        handler.removeCallbacks(autoHide);
        if (active != null) {
            handler.postDelayed(autoHide, AUTO_HIDE_MILLIS);
        }
    }

    private void setSecure(boolean secure) {
        Window window = activity.getWindow();
        if (window == null) {
            return;
        }
        if (secure) {
            window.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
        }
    }
}
