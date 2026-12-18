package com.sereyt.androidnsexporter.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Insets;
import android.graphics.Typeface;
import android.os.Build;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.PasswordTransformationMethod;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.sereyt.androidnsexporter.R;

/** Small composition helpers for the programmatic Material-style UI. */
public final class Ui {

    private Ui() {
    }

    public static int dp(Context c, float value) {
        return Math.round(value * c.getResources().getDisplayMetrics().density);
    }

    public static int color(Context c, int attrRes) {
        TypedValue tv = new TypedValue();
        if (c.getTheme().resolveAttribute(attrRes, tv, true)) {
            if (tv.resourceId != 0) {
                return c.getColor(tv.resourceId);
            }
            return tv.data;
        }
        return Color.MAGENTA;
    }

    public static Typeface regular(Context c) {
        return c.getResources().getFont(R.font.ibm_plex_sans_regular);
    }

    public static Typeface medium(Context c) {
        return c.getResources().getFont(R.font.ibm_plex_sans_medium);
    }

    public static Typeface semibold(Context c) {
        return c.getResources().getFont(R.font.ibm_plex_sans_semibold);
    }

    public static Typeface bold(Context c) {
        return c.getResources().getFont(R.font.ibm_plex_sans_bold);
    }

    public static TextView text(Context c, CharSequence value, float sp, int colorRes, Typeface tf) {
        TextView t = new TextView(c);
        t.setText(value);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color(c, colorRes));
        t.setTypeface(tf);
        return t;
    }

    public static TextView sectionLabel(Context c, String label) {
        TextView t = text(c, label, 12f, R.attr.colorOnSurfaceVariant, medium(c));
        t.setLetterSpacing(0.08f);
        t.setAllCaps(true);
        return t;
    }

    public static LinearLayout card(Context c) {
        LinearLayout card = new LinearLayout(c);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackgroundResource(R.drawable.bg_card);
        card.setPadding(dp(c, 16), dp(c, 16), dp(c, 16), dp(c, 16));
        return card;
    }

    /** Adds a section label and returns the card under it. */
    public static LinearLayout section(LinearLayout parent, String title) {
        Context c = parent.getContext();
        TextView label = sectionLabel(c, title);
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = dp(c, 20);
        labelLp.bottomMargin = dp(c, 8);
        parent.addView(label, labelLp);

        LinearLayout card = card(c);
        LinearLayout.LayoutParams cardLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        parent.addView(card, cardLp);
        return card;
    }

    public static LinearLayout addCard(LinearLayout parent, int topDp) {
        Context c = parent.getContext();
        LinearLayout card = card(c);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(c, topDp);
        parent.addView(card, lp);
        return card;
    }

    public static EditText addField(LinearLayout card, String label, String value, String hint,
                                    int inputType, boolean password) {
        Context c = card.getContext();
        boolean first = card.getChildCount() == 0;

        TextView labelView = text(c, label, 12f, R.attr.colorOnSurfaceVariant, regular(c));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = first ? 0 : dp(c, 12);
        labelLp.bottomMargin = dp(c, 6);
        card.addView(labelView, labelLp);

        EditText field = new EditText(c);
        field.setText(value == null ? "" : value);
        field.setHint(hint == null ? "" : hint);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        field.setTextColor(color(c, R.attr.colorOnSurface));
        field.setHintTextColor(color(c, R.attr.colorOutline));
        field.setTypeface(regular(c));
        field.setBackgroundResource(R.drawable.bg_input);
        field.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        field.setSingleLine(true);
        field.setInputType(inputType);
        field.setImeOptions(EditorInfo.IME_ACTION_NEXT);
        field.setContentDescription(label);
        field.setMinHeight(dp(c, 48));
        if (password) {
            field.setTransformationMethod(PasswordTransformationMethod.getInstance());
        }
        card.addView(field, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return field;
    }

    public static EditText addSecretField(LinearLayout card, String label, String value, String hint,
                                           int inputType, String fieldLabel,
                                           SecretRevealController controller) {
        Context c = card.getContext();
        boolean first = card.getChildCount() == 0;

        TextView labelView = text(c, label, 12f, R.attr.colorOnSurfaceVariant, regular(c));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = first ? 0 : dp(c, 12);
        labelLp.bottomMargin = dp(c, 6);
        card.addView(labelView, labelLp);

        LinearLayout row = new LinearLayout(c);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setBackgroundResource(R.drawable.bg_input);
        row.setMinimumHeight(dp(c, 48));
        row.setPadding(dp(c, 4), 0, dp(c, 4), 0);

        SecretEditText field = new SecretEditText(c);
        field.setText(value == null ? "" : value);
        field.setHint(hint == null ? "" : hint);
        field.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        field.setTextColor(color(c, R.attr.colorOnSurface));
        field.setHintTextColor(color(c, R.attr.colorOutline));
        field.setTypeface(regular(c));
        field.setBackground(null);
        field.setPadding(dp(c, 8), dp(c, 8), dp(c, 8), dp(c, 8));
        field.setSingleLine(true);
        field.setHorizontallyScrolling(true);
        field.setInputType(inputType);
        field.setImeOptions(EditorInfo.IME_ACTION_NEXT
                | EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        field.setContentDescription(label);
        field.setMinHeight(dp(c, 48));
        field.setTransformationMethod(PasswordTransformationMethod.getInstance());
        row.addView(field, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        ImageView eye = new ImageView(c);
        eye.setBackgroundResource(R.drawable.bg_icon_ripple);
        eye.setImageResource(R.drawable.ic_visibility_off);
        eye.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        eye.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        eye.setClickable(true);
        eye.setFocusable(true);
        eye.setFocusableInTouchMode(false);
        eye.setMinimumWidth(dp(c, 48));
        eye.setMinimumHeight(dp(c, 48));
        row.addView(eye, new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));

        card.addView(row, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        new SecretField(c, field, eye, fieldLabel, inputType, controller);
        return field;
    }

    public static TextView addReadOnly(LinearLayout card, String label, String value) {
        Context c = card.getContext();
        boolean first = card.getChildCount() == 0;
        TextView labelView = text(c, label, 12f, R.attr.colorOnSurfaceVariant, regular(c));
        LinearLayout.LayoutParams labelLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        labelLp.topMargin = first ? 0 : dp(c, 12);
        labelLp.bottomMargin = dp(c, 4);
        card.addView(labelView, labelLp);

        TextView valueView = text(c, value == null ? "—" : value, 15f, R.attr.colorOnSurface, medium(c));
        valueView.setTextIsSelectable(true);
        card.addView(valueView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return valueView;
    }

    public static CheckBox addCheck(LinearLayout card, String label, boolean checked) {
        Context c = card.getContext();
        CheckBox check = new CheckBox(c);
        check.setText(label);
        check.setChecked(checked);
        check.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        check.setTextColor(color(c, R.attr.colorOnSurface));
        check.setTypeface(regular(c));
        check.setPadding(0, dp(c, 4), 0, dp(c, 4));
        check.setMinHeight(dp(c, 48));
        check.setButtonTintList(ColorStateList.valueOf(color(c, R.attr.colorPrimary)));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = card.getChildCount() == 0 ? 0 : dp(c, 4);
        card.addView(check, lp);
        return check;
    }

    public static Button button(Context c, String text, boolean primary) {
        Button b = new Button(c);
        b.setAllCaps(false);
        b.setText(text);
        b.setTypeface(semibold(c));
        b.setStateListAnimator(null);
        b.setMinHeight(dp(c, primary ? 56 : 48));
        b.setMinimumHeight(dp(c, primary ? 56 : 48));
        b.setMinWidth(0);
        b.setMinimumWidth(0);
        b.setPadding(dp(c, 20), dp(c, 12), dp(c, 20), dp(c, 12));
        b.setGravity(Gravity.CENTER);
        b.setTransformationMethod(null);
        b.setLineSpacing(0f, 1.1f);
        if (primary) {
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f);
            b.setTextColor(color(c, R.attr.colorOnPrimary));
            b.setBackgroundResource(R.drawable.bg_button_ripple);
        } else {
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
            b.setTextColor(color(c, R.attr.colorPrimary));
            b.setBackgroundResource(R.drawable.bg_text_button_ripple);
        }
        return b;
    }

    public static TextView textButton(Context c, String text, int colorRes) {
        TextView b = text(c, text, 14f, colorRes, semibold(c));
        b.setGravity(Gravity.CENTER);
        b.setPadding(dp(c, 16), dp(c, 12), dp(c, 16), dp(c, 12));
        b.setMinHeight(dp(c, 48));
        b.setClickable(true);
        b.setFocusable(true);
        b.setBackgroundResource(R.drawable.bg_text_button_ripple);
        return b;
    }

    public static ImageView iconButton(Context c, int drawableRes, String contentDescription,
                                       View.OnClickListener listener) {
        ImageView iv = new ImageView(c);
        iv.setImageResource(drawableRes);
        iv.setColorFilter(color(c, R.attr.colorOnSurface));
        iv.setBackgroundResource(R.drawable.bg_icon_ripple);
        iv.setPadding(dp(c, 12), dp(c, 12), dp(c, 12), dp(c, 12));
        iv.setContentDescription(contentDescription);
        iv.setClickable(true);
        iv.setFocusable(true);
        iv.setLayoutParams(new LinearLayout.LayoutParams(dp(c, 48), dp(c, 48)));
        iv.setOnClickListener(listener);
        return iv;
    }

    public static TextView letterTile(Context c, String letters) {
        TextView tile = text(c, letters, 13f, R.attr.colorOnPrimaryContainer, semibold(c));
        tile.setGravity(Gravity.CENTER);
        tile.setBackgroundResource(R.drawable.bg_tile);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(c, 36), dp(c, 36));
        tile.setLayoutParams(lp);
        return tile;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(color(c, R.attr.colorOutline));
        v.setAlpha(0.2f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(c, 1));
        lp.topMargin = dp(c, 12);
        lp.bottomMargin = dp(c, 12);
        v.setLayoutParams(lp);
        return v;
    }

    public static LinearLayout appBar(Context c, String title, String subtitle,
                                     boolean showBack, View.OnClickListener backListener,
                                     View rightAction) {
        LinearLayout bar = new LinearLayout(c);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setMinimumHeight(dp(c, 56));
        bar.setPadding(dp(c, 4), 0, dp(c, 4), 0);

        if (showBack) {
            bar.addView(iconButton(c, R.drawable.ic_arrow_back,
                    c.getString(R.string.common_back), backListener));
        }

        LinearLayout titles = new LinearLayout(c);
        titles.setOrientation(LinearLayout.VERTICAL);
        titles.setPadding(showBack ? dp(c, 4) : dp(c, 12), 0, 0, 0);
        titles.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = text(c, title, 20f, R.attr.colorOnSurface, semibold(c));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(titleView);
        if (subtitle != null && !subtitle.isEmpty()) {
            TextView sub = text(c, subtitle, 12f, R.attr.colorOnSurfaceVariant, regular(c));
            sub.setSingleLine(true);
            sub.setEllipsize(TextUtils.TruncateAt.END);
            titles.addView(sub);
        }
        bar.addView(titles, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (rightAction != null) {
            bar.addView(rightAction);
        }
        return bar;
    }

    public static void toast(Context c, String message) {
        Toast.makeText(c, message, Toast.LENGTH_LONG).show();
    }

    public static void dialog(Context c, String title, String message) {
        new AlertDialog.Builder(c)
                .setTitle(title)
                .setMessage(message)
                .setPositiveButton(c.getString(R.string.common_ok), null)
                .show();
    }

    /**
     * Target SDK 35+ always draws edge-to-edge. Move the app bar and content
     * inside the system bars, including the IME inset on form screens.
     *
     * The API 30+ references live in a separate nested class so the class
     * verifier on Android 8-10 never has to resolve them.
     */
    public static void edgeToEdge(Activity activity, final View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            EdgeToEdgeApi30.apply(activity, root);
        }
    }

    private static final class EdgeToEdgeApi30 {
        static void apply(Activity activity, final View root) {
            Window window = activity.getWindow();
            window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS);
            window.setDecorFitsSystemWindows(false);
            window.setStatusBarColor(Color.TRANSPARENT);
            window.setNavigationBarColor(Color.TRANSPARENT);
            root.setOnApplyWindowInsetsListener(new View.OnApplyWindowInsetsListener() {
                @Override
                public WindowInsets onApplyWindowInsets(View v, WindowInsets insets) {
                    Insets bars = insets.getInsets(WindowInsets.Type.systemBars()
                            | WindowInsets.Type.displayCutout());
                    Insets ime = insets.getInsets(WindowInsets.Type.ime());
                    int bottom = Math.max(bars.bottom, ime.bottom);
                    v.setPadding(bars.left, bars.top, bars.right, bottom);
                    return insets;
                }
            });
            root.requestApplyInsets();
        }
    }
}
