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
    static int bg, glass, well, ink, sub, faint, tint, red, green, line, accent, accentText, edge;
    static float density = 1;

    static void init(Context c, boolean d) {
        dark = d; density = c.getResources().getDisplayMetrics().density;
        // 2.1 deep blue look. Text colours checked for contrast: on the dark panel (#0F1832) white 17.5:1,
        // sub #A9B4CC 8.4:1, faint #8E9AB8 6.2:1, green 11:1, red 7.7:1, blue text #7FA8FF 7.5:1;
        // on white: sub #5A6782 5.7:1, green #167A4C 5.4:1, red #B83A2E 5.7:1, blue #2457D6 6.2:1.
        bg = d ? 0xFF070A16 : 0xFFEEF2FA;
        glass = d ? 0xFF0F1832 : 0xFFFFFFFF;          // panels
        well = d ? 0xFF132042 : 0xFFE3E9F5;           // buttons, wells
        ink = d ? 0xFFFFFFFF : 0xFF121A2E;
        sub = d ? 0xFFA9B4CC : 0xFF5A6782;
        faint = d ? 0xFF8E9AB8 : 0xFF6B7891;
        accent = d ? 0xFF3B7BFF : 0xFF2F6BF0;         // fills (white text on it)
        accentText = d ? 0xFF7FA8FF : 0xFF2457D6;     // blue text
        tint = accentText;
        red = d ? 0xFFFF8A7A : 0xFFB83A2E;
        green = d ? 0xFF6FE3A5 : 0xFF167A4C;
        line = d ? 0x2982A5FF : 0x14121A2E;
        edge = d ? 0x2982A5FF : 0xFFDCE3F0;           // thin panel edge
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
    static GradientDrawable edged(int color, float radiusDp) {
        GradientDrawable g = round(color, radiusDp); g.setStroke(Math.max(1, dp(1)), edge); return g;
    }

    /** the page background: deep navy with a soft blue glow at the top (drawn once, never per frame) */
    static int navInset;   // height of the gesture / navigation bar, set from window insets

    static Drawable pageBg() {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            dark ? new int[]{0xFF0B1126, 0xFF070A16, 0xFF05070E} : new int[]{0xFFEEF2FA, 0xFFE9EEF8, 0xFFE6EBF6});
        GradientDrawable glow = new GradientDrawable();
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setColors(dark ? new int[]{0x734078FF, 0x004078FF} : new int[]{0x385082FF, 0x005082FF});
        glow.setGradientRadius(dp(330)); glow.setGradientCenter(0.85f, 0.0f);
        GradientDrawable glow2 = new GradientDrawable();
        glow2.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow2.setColors(dark ? new int[]{0x382850C8, 0x002850C8} : new int[]{0x00000000, 0x00000000});
        glow2.setGradientRadius(dp(300)); glow2.setGradientCenter(0.0f, 0.62f);
        return new LayerDrawable(new Drawable[]{base, glow, glow2});
    }

    static Drawable panel(int color, float radiusDp, boolean pressable) {
        GradientDrawable g = color == glass ? edged(color, radiusDp) : round(color, radiusDp);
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
        s.setBackground(edged(glass, 22));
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
        if (card.isCard()) g.setCornerRadius(dp(sizeDp * 0.22f)); else g.setShape(GradientDrawable.OVAL);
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
