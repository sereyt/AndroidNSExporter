package com.sereyt.androidnsexporter.ui;

import android.content.Context;
import android.graphics.Typeface;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.text.method.PasswordTransformationMethod;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;

import com.sereyt.androidnsexporter.R;

/** One masked profile value with a Material Symbols visibility toggle. */
final class SecretField {

    private final Context context;
    private final SecretEditText field;
    private final ImageView toggle;
    private final String label;
    private final int hiddenInputType;
    private final Typeface baseTypeface;
    private final SecretRevealController controller;

    private boolean revealed;

    SecretField(Context context, SecretEditText field, ImageView toggle, String label,
                int inputType, SecretRevealController controller) {
        this.context = context;
        this.field = field;
        this.toggle = toggle;
        this.label = label;
        this.hiddenInputType = inputType;
        this.baseTypeface = field.getTypeface();
        this.controller = controller;

        field.setSaveEnabled(false);
        toggle.setSaveEnabled(false);
        field.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                controller.onInteraction(SecretField.this);
            }
        });
        field.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View v, MotionEvent event) {
                controller.onInteraction(SecretField.this);
                return false;
            }
        });
        field.setOnKeyListener(new View.OnKeyListener() {
            @Override
            public boolean onKey(View v, int keyCode, KeyEvent event) {
                controller.onInteraction(SecretField.this);
                return false;
            }
        });
        toggle.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                controller.toggle(SecretField.this);
            }
        });
        applyState();
    }

    EditText editText() {
        return field;
    }

    boolean isRevealed() {
        return revealed;
    }

    void setRevealed(boolean revealed) {
        if (this.revealed == revealed) {
            return;
        }
        this.revealed = revealed;
        applyState();
    }

    private void applyState() {
        int selectionStart = field.getSelectionStart();
        int selectionEnd = field.getSelectionEnd();
        if (revealed) {
            field.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
            field.setTransformationMethod(null);
            field.setTypeface(baseTypeface);
            toggle.setImageResource(R.drawable.ic_visibility);
            setToggleDescription(R.string.secret_hide);
            toggle.setColorFilter(Ui.color(context, R.attr.colorPrimary));
        } else {
            field.setInputType(hiddenInputType);
            field.setTransformationMethod(PasswordTransformationMethod.getInstance());
            field.setTypeface(baseTypeface);
            toggle.setImageResource(R.drawable.ic_visibility_off);
            setToggleDescription(R.string.secret_show);
            toggle.setColorFilter(Ui.color(context, R.attr.colorOnSurfaceVariant));
        }
        field.setImeOptions(EditorInfo.IME_ACTION_NEXT
                | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        if (selectionStart >= 0 && selectionEnd >= 0) {
            int length = field.getText() == null ? 0 : field.getText().length();
            field.setSelection(Math.min(selectionStart, length),
                    Math.min(selectionEnd, length));
        }
    }

    private void setToggleDescription(int stringRes) {
        String description = context.getString(stringRes, label);
        toggle.setContentDescription(description);
        toggle.setTooltipText(description);
    }
}
