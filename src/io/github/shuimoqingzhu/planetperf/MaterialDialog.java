package io.github.shuimoqingzhu.planetperf;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Rounded Material 3 dialog; deliberately avoids the square platform AlertDialog. */
public final class MaterialDialog {
    private final Dialog dialog;
    private final TextView positiveView;

    private MaterialDialog(Dialog dialog, TextView positiveView) {
        this.dialog = dialog;
        this.positiveView = positiveView;
    }

    public TextView positiveView() { return positiveView; }

    public void setPositiveEnabled(boolean enabled) {
        if (positiveView != null) {
            positiveView.setEnabled(enabled);
            positiveView.setAlpha(enabled ? 1f : 0.55f);
        }
    }

    public void setPositiveText(String text) {
        if (positiveView != null) positiveView.setText(text);
    }

    public Dialog show() {
        dialog.show();
        Window w = dialog.getWindow();
        if (w != null) {
            int screenWidth = w.getContext().getResources().getDisplayMetrics().widthPixels;
            int width = Math.min(screenWidth - Ui.dp(w.getContext(), 40), Ui.dp(w.getContext(), 560));
            w.setLayout(width, ViewGroup.LayoutParams.WRAP_CONTENT);
            w.setGravity(Gravity.CENTER);
        }
        return dialog;
    }

    public void dismiss() {
        try { dialog.dismiss(); } catch (Exception ignored) {}
    }

    public boolean isShowing() { return dialog.isShowing(); }

    public static final class Builder {
        private final Context context;
        private String title;
        private String message;
        private View custom;
        private String positive;
        private String negative;
        private String neutral;
        private String left;
        private Runnable onPositive;
        private Runnable onNegative;
        private Runnable onNeutral;
        private Runnable onLeft;
        private boolean cancelable = true;
        private boolean cancelOnTouchOutside = true;
        private TextView positiveView;

        public Builder(Context c) { this.context = c; }

        public Builder title(String s) { title = s; return this; }
        public Builder message(String s) { message = s; return this; }
        public Builder custom(View v) { custom = v; return this; }
        public Builder positive(String s, Runnable r) { positive = s; onPositive = r; return this; }
        public Builder negative(String s, Runnable r) { negative = s; onNegative = r; return this; }
        public Builder neutral(String s, Runnable r) { neutral = s; onNeutral = r; return this; }
        public Builder left(String s, Runnable r) { left = s; onLeft = r; return this; }
        public Builder cancelable(boolean v) { cancelable = v; return this; }
        public Builder cancelOnTouchOutside(boolean v) { cancelOnTouchOutside = v; return this; }

        public MaterialDialog build() {
            final Dialog dialog = new Dialog(context);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            dialog.setCancelable(cancelable);
            dialog.setCanceledOnTouchOutside(cancelOnTouchOutside);

            LinearLayout root = Ui.column(context);
            root.setBackground(Ui.fill(context, Ui.SURFACE_CONTAINER_HIGH, 28));
            int pad = Ui.dp(context, 24);
            root.setPadding(pad, Ui.dp(context, 22), pad, Ui.dp(context, 14));

            if (!TextUtils.isEmpty(title)) {
                TextView t = Ui.text(context, title, 24, Ui.ON_SURFACE, true);
                root.addView(t);
            }
            if (!TextUtils.isEmpty(message)) {
                TextView m = Ui.text(context, message, 15, Ui.ON_SURFACE_VARIANT, false);
                m.setPadding(0, Ui.dp(context, 10), 0, 0);
                if (message.length() > 240) {
                    ScrollView scroll = new ScrollView(context);
                    scroll.setClipToPadding(false);
                    scroll.addView(m);
                    LinearLayout.LayoutParams slp = new LinearLayout.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT, Ui.dp(context, 360));
                    slp.topMargin = Ui.dp(context, 10);
                    root.addView(scroll, slp);
                } else {
                    root.addView(m);
                }
            }
            if (custom != null) {
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
                lp.topMargin = Ui.dp(context, 16);
                root.addView(custom, lp);
            }

            if (!TextUtils.isEmpty(positive) || !TextUtils.isEmpty(negative)
                    || !TextUtils.isEmpty(neutral) || !TextUtils.isEmpty(left)) {
                LinearLayout actions = Ui.row(context);
                actions.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
                actions.setPadding(0, Ui.dp(context, 18), 0, 0);
                if (!TextUtils.isEmpty(left)) {
                    actions.addView(action(left, false, new Runnable() {
                        @Override public void run() { if (onLeft != null) onLeft.run(); dialog.dismiss(); }
                    }));
                    View spacer = new View(context);
                    actions.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
                } else {
                    View spacer = new View(context);
                    actions.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
                }
                if (!TextUtils.isEmpty(negative)) actions.addView(action(negative, false, new Runnable() {
                    @Override public void run() { if (onNegative != null) onNegative.run(); dialog.dismiss(); }
                }));
                if (!TextUtils.isEmpty(neutral)) actions.addView(action(neutral, false, new Runnable() {
                    @Override public void run() { if (onNeutral != null) onNeutral.run(); dialog.dismiss(); }
                }));
                if (!TextUtils.isEmpty(positive)) actions.addView(action(positive, true, new Runnable() {
                    @Override public void run() { if (onPositive != null) onPositive.run(); dialog.dismiss(); }
                }));
                root.addView(actions);
            }

            dialog.setContentView(root);
            Window w = dialog.getWindow();
            if (w != null) {
                w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
                w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
                WindowManager.LayoutParams attrs = w.getAttributes();
                attrs.dimAmount = 0.38f;
                w.setAttributes(attrs);
            }
            return new MaterialDialog(dialog, positiveView);
        }

        private TextView action(String label, boolean primary, final Runnable click) {
            TextView b = Ui.text(context, label, 15,
                    primary ? Ui.ON_PRIMARY : Ui.PRIMARY, true);
            b.setGravity(Gravity.CENTER);
            if (primary) {
                b.setPadding(Ui.dp(context, 20), Ui.dp(context, 11),
                        Ui.dp(context, 20), Ui.dp(context, 11));
                b.setBackground(Ui.ripple(context, Ui.fill(context, Ui.PRIMARY, 999)));
                positiveView = b;
            } else {
                b.setPadding(Ui.dp(context, 14), Ui.dp(context, 11),
                        Ui.dp(context, 14), Ui.dp(context, 11));
                b.setBackground(Ui.ripple(context, Ui.fill(context, 0x00000000, 22)));
            }
            b.setClickable(true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override public void onClick(View v) { click.run(); }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.leftMargin = Ui.dp(context, 4);
            b.setLayoutParams(lp);
            return b;
        }
    }
}
