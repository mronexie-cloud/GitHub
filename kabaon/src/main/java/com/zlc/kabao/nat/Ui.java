package com.zlc.kabao.nat;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;

/** Colours and small building blocks shared by all screens. */
final class Ui {
    static boolean dark;
    static int bg, glass, well, ink, sub, faint, tint, red, green, line;
    static float density = 1;

    static void init(Context c, boolean d) {
        dark = d; density = c.getResources().getDisplayMetrics().density;
        bg = d ? 0xFF0B0B0D : 0xFFF6F6F4;
        glass = d ? 0xFF1A1A1D : 0xFFFDFDFC;
        well = d ? 0xFF232327 : 0xFFECECE9;
        ink = d ? 0xFFF2F2F2 : 0xFF1C1C1E;
        sub = d ? 0x99F2F2F2 : 0x8A1C1C1E;
        faint = d ? 0x55F2F2F2 : 0x551C1C1E;
        tint = d ? 0xFFE0A84A : 0xFFB4791F;
        red = d ? 0xFFF07560 : 0xFFC2452D;
        green = d ? 0xFF6FBF94 : 0xFF3F8F64;
        line = d ? 0x1FFFFFFF : 0x14000000;
    }

    static int dp(float v) { return Math.round(v * density); }

    static TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setIncludeFontPadding(false);
        return t;
    }

    static TextView line1(Context c, float sp, int color, boolean bold) {
        TextView t = text(c, sp, color, bold); t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END); return t;
    }

    static GradientDrawable round(int color, float radiusDp) {
        GradientDrawable g = new GradientDrawable(); g.setColor(color); g.setCornerRadius(dp(radiusDp)); return g;
    }

    /** a rounded panel with a soft press highlight */
    static Drawable panel(int color, float radiusDp, boolean pressable) {
        GradientDrawable g = round(color, radiusDp);
        if (!pressable) return g;
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x14000000), g, round(0xFFFFFFFF, radiusDp));
    }

    static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    static LinearLayout.LayoutParams lpw(float weight) { return new LinearLayout.LayoutParams(0, -2, weight); }
    static LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p; }

    /** section panel with a title and a right-side note */
    static LinearLayout section(Context c, String title, String note) {
        LinearLayout s = col(c);
        s.setBackground(panel(glass, 22, false));
        s.setPadding(dp(18), dp(16), dp(18), dp(14));
        if (title != null) {
            LinearLayout h = row(c);
            TextView t = text(c, 16, ink, true); t.setText(title);
            h.addView(t, lpw(1));
            if (note != null) { TextView n = text(c, 13, sub, false); n.setText(note); h.addView(n); }
            s.addView(h, lpm(-1, -2, 0, 0, 0, 10));
        }
        return s;
    }

    /** a small square swatch in the card's colours with its short badge */
    static View swatch(Context c, Card card, int sizeDp) {
        TextView v = new TextView(c);
        int col = Kinds.skinColor(card.skin);
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR, new int[]{lighten(col, 0.12f), col});
        g.setCornerRadius(dp(sizeDp * 0.28f));
        v.setBackground(g);
        v.setGravity(Gravity.CENTER);
        if (!card.isCard()) {
            String b = card.badgeText();
            v.setText(b); v.setTextColor(Kinds.lightSkin(card.skin) ? 0xFF1C1C1E : 0xFFFFFFFF);
            v.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            v.setTextSize(TypedValue.COMPLEX_UNIT_SP, b.length() >= 4 ? 9 : b.length() == 3 ? 10.5f : b.length() == 2 ? 12 : 15);
        }
        v.setLayoutParams(lp(dp(card.isCard() ? sizeDp * 1.3f : sizeDp), dp(sizeDp)));
        return v;
    }

    static int lighten(int c, float f) {
        int r = (c >> 16) & 255, g = (c >> 8) & 255, b = c & 255;
        r += (255 - r) * f; g += (255 - g) * f; b += (255 - b) * f;
        return 0xFF000000 | (r << 16) | (g << 8) | b;
    }

    /** a list row: swatch, title + subtitle, amount (and an optional badge under it) */
    static LinearLayout listRow(Context c, View lead, String t1, String t2, String amt, int amtColor, String badge, int badgeColor) {
        LinearLayout r = row(c);
        r.setPadding(dp(2), dp(10), dp(2), dp(10));
        r.setBackground(panel(0x00000000, 12, true));
        if (lead != null) r.addView(lead);
        LinearLayout mid = col(c);
        TextView a = line1(c, 15, ink, false); a.setText(t1);
        TextView b = line1(c, 12.5f, sub, false); b.setText(t2);
        mid.addView(a); mid.addView(b, lpm(-1, -2, 0, 4, 0, 0));
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(dp(12), 0, dp(8), 0); }});
        LinearLayout right = col(c); right.setGravity(Gravity.END);
        if (amt != null) { TextView m = line1(c, 15, amtColor, true); m.setText(amt); right.addView(m); }
        if (badge != null) {
            TextView bd = text(c, 11, badgeColor, true); bd.setText(badge);
            bd.setPadding(dp(7), dp(3), dp(7), dp(3)); bd.setBackground(round((badgeColor & 0x00FFFFFF) | 0x1F000000, 8));
            right.addView(bd, lpm(-2, -2, 0, 5, 0, 0));
        }
        r.addView(right);
        return r;
    }

    static void press(View v) {
        v.setOnTouchListener((vv, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) vv.animate().scaleX(.96f).scaleY(.96f).setDuration(90).start();
            else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) vv.animate().scaleX(1).scaleY(1).setDuration(160).start();
            return false;
        });
    }
}
