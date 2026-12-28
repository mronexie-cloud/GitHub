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
    static int bg, glass, well, ink, sub, faint, tint, red, green, line, accent, accentText, edge, onAccent, edgeTop, edgeBottom;
    static float density = 1;
    static final android.graphics.Typeface MEDIUM = android.graphics.Typeface.create("sans-serif-medium", android.graphics.Typeface.NORMAL);

    static void init(Context c, boolean d) {
        dark = d; density = c.getResources().getDisplayMetrics().density;
        // 2.2 "Fathom Veil" deep-sea blue: see-through white panels with a fading 1 dp edge, white text in three strengths.
        // Contrast on a panel at the brightest spot (top left, under the glow): white 5.7:1, 90% 5.0:1, 84% 4.7:1,
        // green #A6FFD0 4.8:1, red #FFD3CB 4.5:1. Light: navy #12305F 12:1, sub #3D557D 7.2:1, faint #4E6488 5.7:1,
        // green #137A4A 5.1:1, red #B23A2C 5.7:1, link #1F5A9E 6.0:1.
        bg = d ? 0xFF17488A : 0xFFE1ECF8;
        glass = d ? 0x1AFFFFFF : 0xB8FFFFFF;          // panels (veils)
        well = d ? 0x1FFFFFFF : 0xC0FFFFFF;           // round buttons
        ink = d ? 0xFFFFFFFF : 0xFF12305F;
        sub = d ? 0xE6FFFFFF : 0xFF3D557D;
        faint = d ? 0xD6FFFFFF : 0xFF4E6488;
        accent = d ? 0xFFFFFFFF : 0xFF12305F;         // the one picked thing: a white capsule (navy in light mode)
        onAccent = d ? 0xFF12305F : 0xFFFFFFFF;       // text and icons on it
        accentText = d ? 0xFFFFFFFF : 0xFF1F5A9E;
        tint = accentText;
        red = d ? 0xFFFFD3CB : 0xFFB23A2C;
        green = d ? 0xFFA6FFD0 : 0xFF137A4A;
        line = d ? 0x1FFFFFFF : 0x1A12305F;
        edge = d ? 0x42FFFFFF : 0x2912305F;           // outline of round buttons and chips
        edgeTop = d ? 0x4DFFFFFF : 0xFFFFFFFF;        // panel edge fades from this ...
        edgeBottom = d ? 0x12FFFFFF : 0x1A12305F;     // ... to this
    }

    /** a see-through panel whose 1 dp edge fades from top to bottom; drawn only when the view redraws */
    static final class Veil extends Drawable {
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF r = new RectF(); private final float rad; private final int top, bottom;
        Veil(int color, float radiusPx, int top, int bottom) {
            fill.setColor(color); rad = radiusPx; this.top = top; this.bottom = bottom;
            stroke.setStyle(Paint.Style.STROKE); stroke.setStrokeWidth(Math.max(1, dp(1)));
        }
        @Override protected void onBoundsChange(Rect b) {
            stroke.setShader(new LinearGradient(0, b.top, 0, b.bottom, top, bottom, Shader.TileMode.CLAMP));
        }
        @Override public void draw(Canvas c) {
            float h = stroke.getStrokeWidth() / 2; r.set(getBounds()); r.inset(h, h);
            float rr = Math.min(rad, Math.min(r.width(), r.height()) / 2);
            c.drawRoundRect(r, rr, rr, fill); c.drawRoundRect(r, rr, rr, stroke);
        }
        @Override public void getOutline(Outline o) { o.setRoundRect(getBounds(), Math.min(rad, Math.min(getBounds().width(), getBounds().height()) / 2f)); }
        @Override public void setAlpha(int a) { }
        @Override public void setColorFilter(ColorFilter f) { }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    static Drawable veil(float radiusDp) { return new Veil(glass, dp(radiusDp), edgeTop, edgeBottom); }
    /** a round glass button: white 12% with a white 26% outline */
    static GradientDrawable glassCircle() { GradientDrawable g = new GradientDrawable(); g.setShape(GradientDrawable.OVAL); g.setColor(well); g.setStroke(Math.max(1, dp(1)), edge); return g; }
    /** an outlined capsule (chips) */
    static GradientDrawable outline(float radiusDp) { GradientDrawable g = round(0x00000000, radiusDp); g.setStroke(Math.max(1, dp(1)), dark ? 0x47FFFFFF : 0x3812305F); return g; }

    static int dp(float v) { return Math.round(v * density); }

    static TextView text(Context c, float sp, int color, boolean bold) {
        TextView t = new TextView(c);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        if (bold) t.setTypeface(MEDIUM);            // the style uses regular and medium weights only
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
    static Drawable edged(int color, float radiusDp) {
        if (color == glass) return veil(radiusDp);
        GradientDrawable g = round(color, radiusDp); g.setStroke(Math.max(1, dp(1)), edge); return g;
    }

    /** the page background: deep navy with a soft blue glow at the top (drawn once, never per frame) */
    static int navInset;   // height of the gesture / navigation bar, set from window insets

    static Drawable pageBg() {
        GradientDrawable base = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
            dark ? new int[]{0xFF13517F, 0xFF17488A, 0xFF1F3E7C} : new int[]{0xFFEAF4FC, 0xFFE1ECF8, 0xFFD9E4F4});
        GradientDrawable glow = new GradientDrawable();       // soft light, top left
        glow.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        glow.setColors(dark ? new int[]{0x3D3C8FC4, 0x003C8FC4} : new int[]{0x7378BEEB, 0x0078BEEB});
        glow.setGradientRadius(dp(430)); glow.setGradientCenter(0f, 0f);
        GradientDrawable shade = new GradientDrawable();      // darker, bottom right
        shade.setGradientType(GradientDrawable.RADIAL_GRADIENT);
        shade.setColors(dark ? new int[]{0x8C1C3379, 0x001C3379} : new int[]{0x00000000, 0x00000000});
        shade.setGradientRadius(dp(470)); shade.setGradientCenter(1f, 1f);
        return new LayerDrawable(new Drawable[]{base, glow, shade});
    }

    static Drawable panel(int color, float radiusDp, boolean pressable) {
        Drawable g = color == glass ? veil(radiusDp) : round(color, radiusDp);
        if (!pressable) return g;
        return new RippleDrawable(android.content.res.ColorStateList.valueOf(dark ? 0x22FFFFFF : 0x1412305F), g, round(0xFFFFFFFF, radiusDp));
    }

    static LinearLayout col(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.VERTICAL); return l; }
    static LinearLayout row(Context c) { LinearLayout l = new LinearLayout(c); l.setOrientation(LinearLayout.HORIZONTAL); l.setGravity(Gravity.CENTER_VERTICAL); return l; }

    static LinearLayout.LayoutParams lp(int w, int h) { return new LinearLayout.LayoutParams(w, h); }
    static LinearLayout.LayoutParams lpw(float weight) { return new LinearLayout.LayoutParams(0, -2, weight); }
    static LinearLayout.LayoutParams lpm(int w, int h, int l, int t, int r, int b) { LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h); p.setMargins(dp(l), dp(t), dp(r), dp(b)); return p; }

    /** section panel with a title and a right-side note */
    static LinearLayout section(Context c, String title, String note) {
        LinearLayout s = col(c);
        s.setBackground(veil(24));
        s.setPadding(dp(16), dp(16), dp(16), dp(14));
        if (title != null) {
            LinearLayout h = row(c);
            TextView t = text(c, 13, faint, false); t.setText(title); t.setLetterSpacing(0.04f);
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
        r.setPadding(dp(2), dp(11), dp(2), dp(11));
        r.setBackground(panel(0x00000000, 12, true));
        if (lead != null) r.addView(lead);
        LinearLayout mid = col(c);
        TextView a = line1(c, 15, ink, false); a.setText(t1);
        TextView b = line1(c, 12.5f, sub, false); b.setText(t2);
        mid.addView(a); mid.addView(b, lpm(-1, -2, 0, 4, 0, 0));
        r.addView(mid, new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(dp(12), 0, dp(8), 0); }});
        LinearLayout right = col(c); right.setGravity(Gravity.END);
        int rw = 0;   // the right column gets an exact width, so the amount is never cut; the title shortens instead
        if (amt != null) { TextView m = text(c, 15, amtColor, true); m.setSingleLine(true); m.setText(amt); m.setGravity(Gravity.END);
            rw = (int) Math.ceil(m.getPaint().measureText(amt)) + dp(4); right.addView(m, lp(-1, -2)); }
        if (badge != null) {
            TextView bd = text(c, 11, badgeColor, true); bd.setText(badge);
            bd.setPadding(dp(7), dp(2), dp(7), dp(2)); GradientDrawable bg2 = round(0x00000000, 9); bg2.setStroke(Math.max(1, dp(1)), (badgeColor & 0x00FFFFFF) | 0x99000000); bd.setBackground(bg2);
            right.addView(bd, lpm(-2, -2, 0, 5, 0, 0));
            rw = Math.max(rw, (int) Math.ceil(bd.getPaint().measureText(badge)) + dp(18));
        }
        r.addView(right, rw > 0 ? lp(rw, -2) : lp(-2, -2));
        return r;
    }

    /** adds a row to a list panel, with a hairline between rows */
    static void addRow(LinearLayout panel, View row) {
        int n = panel.getChildCount();
        if (n > 0 && "row".equals(panel.getChildAt(n - 1).getTag())) {
            View d = new View(panel.getContext()); d.setBackgroundColor(line);
            panel.addView(d, new LinearLayout.LayoutParams(-1, Math.max(1, dp(1))));
        }
        row.setTag("row"); panel.addView(row);
    }

    /** a round glass dot with the category's line icon (16 dp in 36 dp), for record rows */
    static View catDot(Context c, String name) {
        Icon dot = new Icon(c, Cats.icon(name), ink); dot.setBackground(glassCircle());
        dot.setPadding(dp(10), dp(10), dp(10), dp(10)); dot.setLayoutParams(lp(dp(36), dp(36)));
        return dot;
    }

    static void press(View v) {
        v.setOnTouchListener((vv, e) -> {
            if (e.getActionMasked() == MotionEvent.ACTION_DOWN) vv.animate().scaleX(.96f).scaleY(.96f).setDuration(90).start();
            else if (e.getActionMasked() == MotionEvent.ACTION_UP || e.getActionMasked() == MotionEvent.ACTION_CANCEL) vv.animate().scaleX(1).scaleY(1).setDuration(160).start();
            return false;
        });
    }
}
