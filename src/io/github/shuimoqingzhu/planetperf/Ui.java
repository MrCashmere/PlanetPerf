package io.github.shuimoqingzhu.planetperf;

import android.content.Context;
import android.content.res.Configuration;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Minimal Material 3 helpers, no AndroidX/Material dependency. */
public final class Ui {
    public static int PRIMARY = 0xFF6750A4;
    public static int ON_PRIMARY = 0xFFFFFFFF;
    public static int PRIMARY_CONTAINER = 0xFFEADDFF;
    public static int ON_PRIMARY_CONTAINER = 0xFF21005D;
    public static int SURFACE = 0xFFFFFBFE;
    public static int SURFACE_CONTAINER_LOW = 0xFFF7F2FA;
    public static int SURFACE_CONTAINER = 0xFFF3EDF7;
    public static int SURFACE_CONTAINER_HIGH = 0xFFECE6F0;
    public static int ON_SURFACE = 0xFF1C1B1F;
    public static int ON_SURFACE_VARIANT = 0xFF49454F;
    public static int OUTLINE = 0xFF79747E;
    public static int OUTLINE_VARIANT = 0xFFCAC4D0;
    public static int ERROR = 0xFFB3261E;
    public static int ERROR_CONTAINER = 0xFFF9DEDC;
    public static int ON_ERROR_CONTAINER = 0xFF410E0B;
    public static int SUCCESS = 0xFF2E6B4F;
    public static int SECONDARY_CONTAINER = 0xFFE8DEF8;
    public static int ON_SECONDARY_CONTAINER = 0xFF1D192B;
    public static int WARNING_CONTAINER = 0xFFFFE0B2;
    public static int ON_WARNING_CONTAINER = 0xFF5B3B00;

    private static boolean dark;

    private Ui() {}

    public static boolean isDark() { return dark; }

    public static void init(Context c) {
        dark = (c.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK)
                == Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            PRIMARY = 0xFFD0BCFF;
            ON_PRIMARY = 0xFF381E72;
            PRIMARY_CONTAINER = 0xFF4F378B;
            ON_PRIMARY_CONTAINER = 0xFFEADDFF;
            SURFACE = 0xFF141218;
            SURFACE_CONTAINER_LOW = 0xFF1D1B20;
            SURFACE_CONTAINER = 0xFF211F26;
            SURFACE_CONTAINER_HIGH = 0xFF2B2930;
            ON_SURFACE = 0xFFE6E0E9;
            ON_SURFACE_VARIANT = 0xFFCAC4D0;
            OUTLINE = 0xFF938F99;
            OUTLINE_VARIANT = 0xFF49454F;
            ERROR = 0xFFF2B8B5;
            ERROR_CONTAINER = 0xFF8C1D18;
            ON_ERROR_CONTAINER = 0xFFF9DEDC;
            SUCCESS = 0xFF7DD3A8;
            SECONDARY_CONTAINER = 0xFF4A4458;
            ON_SECONDARY_CONTAINER = 0xFFE8DEF8;
            WARNING_CONTAINER = 0xFF4A3200;
            ON_WARNING_CONTAINER = 0xFFFFDDAF;
        } else {
            PRIMARY = 0xFF6750A4;
            ON_PRIMARY = 0xFFFFFFFF;
            PRIMARY_CONTAINER = 0xFFEADDFF;
            ON_PRIMARY_CONTAINER = 0xFF21005D;
            SURFACE = 0xFFFFFBFE;
            SURFACE_CONTAINER_LOW = 0xFFF7F2FA;
            SURFACE_CONTAINER = 0xFFF3EDF7;
            SURFACE_CONTAINER_HIGH = 0xFFECE6F0;
            ON_SURFACE = 0xFF1C1B1F;
            ON_SURFACE_VARIANT = 0xFF49454F;
            OUTLINE = 0xFF79747E;
            OUTLINE_VARIANT = 0xFFCAC4D0;
            ERROR = 0xFFB3261E;
            ERROR_CONTAINER = 0xFFF9DEDC;
            ON_ERROR_CONTAINER = 0xFF410E0B;
            SUCCESS = 0xFF2E6B4F;
            SECONDARY_CONTAINER = 0xFFE8DEF8;
            ON_SECONDARY_CONTAINER = 0xFF1D192B;
            WARNING_CONTAINER = 0xFFFFE0B2;
            ON_WARNING_CONTAINER = 0xFF5B3B00;
        }
    }

    public static int dp(Context c, float v) {
        return (int) (v * c.getResources().getDisplayMetrics().density + 0.5f);
    }

    public static int statusBarHeight(Context c) {
        int id = c.getResources().getIdentifier("status_bar_height", "dimen", "android");
        return id > 0 ? c.getResources().getDimensionPixelSize(id) : dp(c, 24);
    }

    public static Drawable fill(Context c, int color, float radiusDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(c, radiusDp));
        return d;
    }

    public static Drawable stroke(Context c, int color, float radiusDp, float widthDp) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x00000000);
        d.setCornerRadius(dp(c, radiusDp));
        d.setStroke(dp(c, widthDp), color);
        return d;
    }

    public static Drawable ripple(Context c, Drawable content) {
        int rippleColor = (PRIMARY & 0x00FFFFFF) | 0x33000000;
        return new RippleDrawable(ColorStateList.valueOf(rippleColor), content, null);
    }

    public static TextView text(Context c, CharSequence s, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        t.setTextColor(color);
        if (bold) t.setTypeface(t.getTypeface(), Typeface.BOLD);
        t.setLineSpacing(dp(c, 3), 1f);
        return t;
    }

    public static LinearLayout column(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    public static LinearLayout row(Context c) {
        LinearLayout l = new LinearLayout(c);
        l.setOrientation(LinearLayout.HORIZONTAL);
        l.setGravity(Gravity.CENTER_VERTICAL);
        return l;
    }

    public static LinearLayout card(Context c) {
        LinearLayout l = column(c);
        l.setBackground(fill(c, SURFACE_CONTAINER, 20));
        int p = dp(c, 20);
        l.setPadding(p, p, p, p);
        return l;
    }

    public static Button filled(Context c, String label) {
        Button b = baseButton(c, label, ON_PRIMARY, PRIMARY);
        b.setBackground(ripple(c, fill(c, PRIMARY, 24)));
        return b;
    }

    public static Button outlined(Context c, String label) {
        Button b = baseButton(c, label, PRIMARY, 0);
        b.setBackground(ripple(c, stroke(c, OUTLINE_VARIANT, 24, 1)));
        return b;
    }

    private static Button baseButton(Context c, String label, int textColor, int bgColor) {
        Button b = new Button(c);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        b.setTextColor(textColor);
        b.setMinHeight(dp(c, 52));
        b.setPadding(dp(c, 20), 0, dp(c, 20), 0);
        b.setStateListAnimator(null);
        b.setElevation(0f);
        b.setGravity(Gravity.CENTER);
        return b;
    }

    public static LinearLayout.LayoutParams fullWidth(Context c) {
        return new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
    }

    public static void add(LinearLayout parent, View v, int gapAboveDp, Context c) {
        ViewGroup.LayoutParams existing = v.getLayoutParams();
        int height = ViewGroup.LayoutParams.WRAP_CONTENT;
        if (existing != null && existing.height > 0) height = existing.height;
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, height);
        lp.topMargin = dp(c, gapAboveDp);
        parent.addView(v, lp);
    }

    public static TextView pill(Context c, String s, int bg, int fg) {
        TextView t = text(c, s, 12, fg, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(c, 10), dp(c, 6), dp(c, 10), dp(c, 6));
        t.setBackground(fill(c, bg, 999));
        return t;
    }

    public static LinearLayout field(Context c, View inner) {
        LinearLayout box = column(c);
        box.setBackground(stroke(c, OUTLINE_VARIANT, 14, 1));
        int p = dp(c, 12);
        box.setPadding(p, dp(c, 4), p, dp(c, 4));
        inner.setBackground(null);
        box.addView(inner, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return box;
    }

    public static View divider(Context c) {
        View v = new View(c);
        v.setBackgroundColor(OUTLINE_VARIANT);
        v.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, Math.max(1, dp(c, 0.5f))));
        return v;
    }

    public static void gap(LinearLayout parent, int heightDp) {
        View v = new View(parent.getContext());
        v.setLayoutParams(new LinearLayout.LayoutParams(1, dp(parent.getContext(), heightDp)));
        parent.addView(v);
    }
}
