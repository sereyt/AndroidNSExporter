package com.sereyt.androidnsexporter.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.view.View;
import android.widget.EditText;
import android.widget.LinearLayout;

import com.sereyt.androidnsexporter.R;

/** Password prompts for encrypted settings export and import. */
public final class PasswordDialog {

    public interface Callback {
        void onPassword(String password);
    }

    private PasswordDialog() {
    }

    public static void showExport(Context context, Callback callback) {
        show(context, true, callback);
    }

    public static void showImport(Context context, Callback callback) {
        show(context, false, callback);
    }

    private static void show(final Context context, final boolean export,
                             final Callback callback) {
        final LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(Ui.dp(context, 24), Ui.dp(context, 8),
                Ui.dp(context, 24), 0);

        final EditText password = Ui.addField(container,
                context.getString(export ? R.string.password_export_label
                        : R.string.password_import_label),
                "", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true);
        final EditText confirm = export ? Ui.addField(container,
                context.getString(R.string.password_export_confirm_label),
                "", "",
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD, true)
                : null;

        String title = context.getString(export ? R.string.export_settings_title
                : R.string.password_import_title);
        String message = context.getString(export ? R.string.password_export_message
                : R.string.password_import_message);
        final AlertDialog dialog = new AlertDialog.Builder(context)
                .setTitle(title)
                .setMessage(message)
                .setView(container)
                .setPositiveButton(context.getString(export
                        ? R.string.export_settings_positive
                        : R.string.import_confirm_positive), null)
                .setNegativeButton(context.getString(R.string.common_cancel), null)
                .create();
        dialog.setOnShowListener(new DialogInterface.OnShowListener() {
            @Override
            public void onShow(DialogInterface d) {
                dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                        .setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        String value = password.getText().toString();
                        if (value.isEmpty()) {
                            password.setError(context.getString(R.string.password_empty));
                            return;
                        }
                        if (export && value.length() < 8) {
                            password.setError(context.getString(R.string.password_min_length));
                            return;
                        }
                        if (confirm != null) {
                            String repeated = confirm.getText().toString();
                            if (!value.equals(repeated)) {
                                confirm.setError(context.getString(R.string.password_mismatch));
                                return;
                            }
                        }
                        dialog.dismiss();
                        callback.onPassword(value);
                    }
                });
            }
        });
        dialog.show();
    }
}
