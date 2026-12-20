package com.sereyt.androidnsexporter.ui;

import android.content.Context;
import android.view.View;
import android.widget.EditText;

/**
 * Editable secret field with text selection and clipboard actions disabled.
 *
 * The value still scrolls horizontally and can be edited, but neither the
 * context menu nor hardware-key shortcuts may copy or cut it.
 */
class SecretEditText extends EditText {

    SecretEditText(Context context) {
        super(context);
        init();
    }

    private void init() {
        setTextIsSelectable(false);
        setLongClickable(false);
        setSelectAllOnFocus(false);
        setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
        // setTextIsSelectable(false) can clear focusability; keep the field editable.
        setFocusable(true);
        setFocusableInTouchMode(true);
    }

    @Override
    public boolean onTextContextMenuItem(int id) {
        if (id == android.R.id.copy || id == android.R.id.cut
                || id == android.R.id.selectAll) {
            return true;
        }
        return super.onTextContextMenuItem(id);
    }
}
