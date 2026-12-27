package com.zlc.vdl;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The Cream Float pieces shared by the two in-app browser screens: cream top row, flat capsules. */
final class Look {
    private Look() {
    }

    static int dp(Context c, float v) {
        return Math.round(v * c.getResources().getDisplayMetrics().density);
    }

    static TextView text(Context c, String s, int color, float sp, boolean semi) {
        TextView t = new TextView(c);
        t.setText(s);
        t.setTextColor(c.getColor(color));
        t.setTextSize(sp);
        if (semi) t.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return t;
    }

    static GradientDrawable round(int color, float radius) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(radius);
        return g;
    }

    /** A flat capsule button; the primary one is ultramarine. */
    static TextView capsule(Context c, String s, boolean primary) {
        TextView t = text(c, s, primary ? android.R.color.white : R.color.accent, 16, true);
        t.setGravity(Gravity.CENTER);
        t.setMinHeight(dp(c, 46));
        t.setMinWidth(dp(c, 84));
        t.setPadding(dp(c, 20), 0, dp(c, 20), 0);
        t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22808080),
                round(c.getColor(primary ? R.color.hero : R.color.surface), dp(c, 23)), null));
        t.setClickable(true);
        t.setFocusable(true);
        t.setAccessibilityDelegate(new android.view.View.AccessibilityDelegate() {
            @Override
            public void onInitializeAccessibilityNodeInfo(android.view.View host, android.view.accessibility.AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setClassName("android.widget.Button");
            }
        });
        return t;
    }

    /** The cream row on top: title (and a small second line) on the left, one capsule on the right. */
    static LinearLayout bar(Context c, TextView title, TextView sub, TextView button) {
        LinearLayout bar = new LinearLayout(c);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackgroundColor(c.getColor(R.color.bg));
        bar.setPadding(dp(c, 20), dp(c, 10), dp(c, 16), dp(c, 12));
        LinearLayout texts = new LinearLayout(c);
        texts.setOrientation(LinearLayout.VERTICAL);
        texts.addView(title);
        if (sub != null) texts.addView(sub);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        lp.setMarginEnd(dp(c, 12));
        bar.addView(texts, lp);
        bar.addView(button);
        return bar;
    }
}
