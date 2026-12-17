package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.sereyt.androidnsexporter.R;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs PBKDF2/AES work off the UI thread with a small blocking progress dialog. */
public final class CryptoTask {

    public interface Callback<T> {
        void onSuccess(T value);

        void onError(Exception error);
    }

    private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor();

    private CryptoTask() {
    }

    public static <T> void run(final Activity activity, String message,
                               final Callable<T> work, final Callback<T> callback) {
        final LinearLayout container = new LinearLayout(activity);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setGravity(Gravity.CENTER_HORIZONTAL);
        container.setPadding(Ui.dp(activity, 32), Ui.dp(activity, 24),
                Ui.dp(activity, 32), Ui.dp(activity, 24));

        ProgressBar progress = new ProgressBar(activity);
        progress.setIndeterminate(true);
        progress.setIndeterminateTintList(
                ColorStateList.valueOf(Ui.color(activity, R.attr.colorPrimary)));
        container.addView(progress, new LinearLayout.LayoutParams(
                Ui.dp(activity, 40), Ui.dp(activity, 40)));

        TextView text = Ui.text(activity, message, 14f, R.attr.colorOnSurface,
                Ui.regular(activity));
        text.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        textLp.topMargin = Ui.dp(activity, 12);
        container.addView(text, textLp);

        final AlertDialog dialog = new AlertDialog.Builder(activity)
                .setView(container)
                .setCancelable(false)
                .create();
        dialog.show();

        EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                try {
                    final T value = work.call();
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            dismiss(dialog);
                            callback.onSuccess(value);
                        }
                    });
                } catch (final Exception e) {
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (activity.isFinishing() || activity.isDestroyed()) {
                                return;
                            }
                            dismiss(dialog);
                            callback.onError(e);
                        }
                    });
                }
            }
        });
    }

    private static void dismiss(AlertDialog dialog) {
        try {
            dialog.dismiss();
        } catch (Exception ignored) {
        }
    }
}
