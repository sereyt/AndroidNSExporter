package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.sereyt.androidnsexporter.R;
import com.sereyt.androidnsexporter.core.DiagLog;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows the private diagnostic log and lets the user share or clear it. */
public class LogActivity extends ThemedActivity {

    private static final int MAX_SHARE_CHARS = 300_000;
    private static final ExecutorService SHARE_EXECUTOR = Executors.newSingleThreadExecutor();

    private TextView logView;
    private Button shareButton;
    private TextView clearButton;
    private int refreshGeneration;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Ui.color(this, R.attr.colorBackground));

        LinearLayout header = Ui.appBar(this, getString(R.string.log_title), null, true,
                new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        finish();
                    }
                }, null);
        root.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        root.addView(scroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(Ui.dp(this, 16), Ui.dp(this, 8), Ui.dp(this, 16), Ui.dp(this, 32));
        scroll.addView(content, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout intro = Ui.addCard(content, 16);
        intro.addView(Ui.text(this, getString(R.string.log_intro_title), 18f,
                R.attr.colorOnSurface, Ui.semibold(this)));
        TextView description = Ui.text(this, getString(R.string.log_intro_body),
                14f, R.attr.colorOnSurfaceVariant, Ui.regular(this));
        description.setLineSpacing(0f, 1.15f);
        LinearLayout.LayoutParams descLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        descLp.topMargin = Ui.dp(this, 8);
        intro.addView(description, descLp);

        LinearLayout logCard = Ui.section(content, getString(R.string.log_section));
        logView = Ui.text(this, "", 12f, R.attr.colorOnSurface, Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        logView.setLineSpacing(0f, 1.1f);
        logCard.addView(logView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        shareButton = Ui.button(this, getString(R.string.log_share), true);
        shareButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                shareLog();
            }
        });
        LinearLayout.LayoutParams shareLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        shareLp.topMargin = Ui.dp(this, 20);
        content.addView(shareButton, shareLp);

        clearButton = Ui.textButton(this, getString(R.string.log_clear), R.attr.colorError);
        clearButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                confirmClear();
            }
        });
        LinearLayout.LayoutParams clearLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        clearLp.topMargin = Ui.dp(this, 8);
        content.addView(clearButton, clearLp);

        setContentView(root);
        Ui.edgeToEdge(this, root);
        refresh();
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (ensureChrome()) {
            return;
        }
        refresh();
    }

    private void refresh() {
        final int generation = ++refreshGeneration;
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String text = DiagLog.readForShare(MAX_SHARE_CHARS);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()
                                || generation != refreshGeneration) {
                            return;
                        }
                        boolean empty = text.trim().isEmpty();
                        logView.setText(empty ? getString(R.string.log_empty_view) : text);
                        shareButton.setEnabled(!empty);
                        shareButton.setAlpha(empty ? 0.55f : 1f);
                        clearButton.setEnabled(!empty);
                        clearButton.setAlpha(empty ? 0.55f : 1f);
                    }
                });
            }
        }).start();
    }

    private void shareLog() {
        final File shareFile = new File(getCacheDir(), LogShareProvider.FILE_NAME);
        final String prefix = getString(R.string.log_share_prefix);
        final String emptyToast = getString(R.string.log_empty_toast);
        shareButton.setEnabled(false);
        shareButton.setAlpha(0.55f);
        SHARE_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                String text = DiagLog.readForShare(MAX_SHARE_CHARS);
                if (text.trim().isEmpty()) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            restoreShareButton();
                            Ui.toast(LogActivity.this, emptyToast);
                        }
                    });
                    return;
                }
                try {
                    FileOutputStream out = new FileOutputStream(shareFile);
                    try {
                        out.write((prefix + text).getBytes(StandardCharsets.UTF_8));
                        out.flush();
                        out.getFD().sync();
                    } finally {
                        out.close();
                    }
                } catch (final IOException e) {
                    runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (isFinishing() || isDestroyed()) {
                                return;
                            }
                            restoreShareButton();
                            Ui.dialog(LogActivity.this, getString(R.string.common_error),
                                    e.getMessage());
                        }
                    });
                    return;
                }
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing() || isDestroyed()) {
                            return;
                        }
                        restoreShareButton();
                        Uri uri = LogShareProvider.shareUri();
                        Intent send = new Intent(Intent.ACTION_SEND);
                        send.setType("text/plain");
                        send.putExtra(Intent.EXTRA_SUBJECT,
                                getString(R.string.log_share_subject));
                        send.putExtra(Intent.EXTRA_STREAM, uri);
                        send.setClipData(ClipData.newUri(getContentResolver(),
                                getString(R.string.log_share_subject), uri));
                        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
                        startActivity(Intent.createChooser(send,
                                getString(R.string.log_share_chooser)));
                    }
                });
            }
        });
    }

    private void restoreShareButton() {
        if (isFinishing() || isDestroyed() || shareButton == null) {
            return;
        }
        shareButton.setEnabled(true);
        shareButton.setAlpha(1f);
    }

    private void confirmClear() {
        new AlertDialog.Builder(this)
                .setTitle(getString(R.string.log_clear_title))
                .setMessage(getString(R.string.log_clear_message))
                .setPositiveButton(getString(R.string.log_clear_positive),
                        new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        DiagLog.clear();
                        refresh();
                    }
                })
                .setNegativeButton(getString(R.string.common_cancel), null)
                .show();
    }
}
