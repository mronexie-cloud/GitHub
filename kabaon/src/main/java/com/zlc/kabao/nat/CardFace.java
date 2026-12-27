package com.zlc.kabao.nat;

import android.graphics.*;
import java.util.HashMap;
import java.util.Map;

/**
 * Draws a card face once into a bitmap (with its soft shadow around it). Moving cards then only moves
 * ready-made pictures, which the graphics chip does almost for free. Our own card designs, no real card art.
 */
final class CardFace {
    /** gradient stops per skin, same colours as the web version */
    private static final Map<String, int[]> SK = new HashMap<>();
    private static final Map<String, float[]> POS = new HashMap<>();
    private static final java.util.Set<String> LIGHT = new java.util.HashSet<>();
    static {
        put("red", new int[]{0xFFC8102E, 0xFF8E0A1F}, null);
        put("gold", new int[]{0xFFE9C46A, 0xFFB8862B, 0xFF7A5410}, new float[]{0, .6f, 1});
        put("black", new int[]{0xFF2B2B30, 0xFF0B0B0D}, new float[]{0, .7f});
        put("diamond", new int[]{0xFF3A3A42, 0xFF121216, 0xFF3B3B44}, new float[]{0, .5f, 1});
        put("silver", new int[]{0xFFF4F4F6, 0xFFC9CBD1, 0xFFE9EAEE}, new float[]{0, .55f, 1}); LIGHT.add("silver");
        put("pearl", new int[]{0xFFFFFFFF, 0xFFE9E4DA}, null); LIGHT.add("pearl");
        put("green", new int[]{0xFF1F8A5B, 0xFF0B4F35}, null);
        put("teal", new int[]{0xFF14B8A6, 0xFF0F5F73}, null);
        put("blue", new int[]{0xFF2563EB, 0xFF102A7A}, null);
        put("navy", new int[]{0xFF1E3A5F, 0xFF0A1628}, null);
        put("purple", new int[]{0xFF7C3AED, 0xFF3B0F82}, null);
        put("rose", new int[]{0xFFF472B6, 0xFF9D174D}, null);
        put("orange", new int[]{0xFFFB923C, 0xFFC2410C}, null);
        put("sun", new int[]{0xFFFDE047, 0xFFF59E0B, 0xFFB45309}, new float[]{0, .6f, 1});
        put("sky", new int[]{0xFF7DD3FC, 0xFF2563EB}, null);
        put("titan", new int[]{0xFF8C9099, 0xFF4B4F57}, null);
        put("ink", new int[]{0xFFE8E8E8, 0xFF9CA3AF, 0xFF1F2937}, new float[]{0, .45f, 1});
        put("night", new int[]{0xFF4338CA, 0xFF0F172A}, new float[]{0, .6f});
    }
    private static void put(String k, int[] c, float[] p) { SK.put(k, c); POS.put(k, p); }

    /** extra room around the face for its shadow, as a share of the width */
    static final float MARGIN = 0.07f;

    static Bitmap render(Card c, int w, boolean shadow) { return render(c, w, shadow, null); }

    static Bitmap render(Card c, int w, boolean shadow, Bitmap photo) {
        int h = Math.round(w / 1.586f);
        int m = shadow ? Math.round(w * MARGIN) : 0;
        Bitmap b = Bitmap.createBitmap(w + 2 * m, h + 2 * m, Bitmap.Config.ARGB_8888);
        Canvas cv = new Canvas(b);
        float r = w * 0.055f;
        RectF rc = new RectF(m, m, m + w, m + h);
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        if (shadow) {
            Paint sp = new Paint(Paint.ANTI_ALIAS_FLAG);
            sp.setColor(Ui.dark ? 0x80000000 : 0x40324A80);
            sp.setMaskFilter(new BlurMaskFilter(m * 0.7f, BlurMaskFilter.Blur.NORMAL));
            RectF s = new RectF(rc); s.offset(0, m * 0.35f); s.inset(w * 0.03f, 0);
            cv.drawRoundRect(s, r, r, sp);
        }
        if (photo != null) {   // the person's own card photo fills the face
            cv.save(); Path pc = new Path(); pc.addRoundRect(rc, r, r, Path.Direction.CW); cv.clipPath(pc);
            float sc = Math.max(rc.width() / photo.getWidth(), rc.height() / photo.getHeight());
            float pw = photo.getWidth() * sc, ph = photo.getHeight() * sc;
            Paint fp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
            cv.drawBitmap(photo, null, new RectF(rc.centerX() - pw / 2, rc.centerY() - ph / 2, rc.centerX() + pw / 2, rc.centerY() + ph / 2), fp);
            cv.restore();
            return b;
        }
        int[] cols = SK.containsKey(c.skin) ? SK.get(c.skin) : SK.get("black");
        p.setShader(new LinearGradient(rc.left, rc.top, rc.right, rc.bottom, cols, POS.get(c.skin), Shader.TileMode.CLAMP));
        cv.drawRoundRect(rc, r, r, p);
        p.setShader(null);
        boolean light = LIGHT.contains(c.skin);
        int ink = light ? 0xFF1C1C1E : 0xFFFFFFFF, sub = light ? 0x991C1C1E : 0xB3FFFFFF;

        cv.save();
        Path clip = new Path(); clip.addRoundRect(rc, r, r, Path.Direction.CW); cv.clipPath(clip);
        // brushed metal: fine slanted lines, drawn once into the picture
        Paint bm = new Paint(Paint.ANTI_ALIAS_FLAG); bm.setStrokeWidth(Math.max(1f, w * 0.0022f));
        float step = Math.max(2f, w * 0.006f), slant = h * 0.18f;
        int k = 0;
        for (float x = rc.left - slant; x < rc.right + slant; x += step, k++) {
            bm.setColor((k & 1) == 0 ? (light ? 0x0DFFFFFF : 0x0CFFFFFF) : (light ? 0x08000000 : 0x0D000000));
            cv.drawLine(x, rc.bottom, x + slant, rc.top, bm);
        }
        // glass sweep: a soft diagonal band of light
        p.setShader(new LinearGradient(rc.left + w * .18f, rc.top, rc.left + w * .78f, rc.bottom,
            new int[]{0x00FFFFFF, light ? 0x55FFFFFF : 0x5CFFFFFF, light ? 0x10FFFFFF : 0x14FFFFFF, 0x00FFFFFF}, new float[]{0.28f, 0.44f, 0.52f, 0.62f}, Shader.TileMode.CLAMP));
        cv.drawRect(rc, p); p.setShader(null);
        // light from the top edge
        p.setShader(new LinearGradient(0, rc.top, 0, rc.top + h * .4f, light ? 0x30FFFFFF : 0x24FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawRect(rc, p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1, w * 0.0025f)); p.setColor(light ? 0x221C1C1E : 0x26FFFFFF);
        for (int i = 0; i < 3; i++) {
            float y0 = rc.top + h * (0.79f + i * 0.08f);
            Path wv = new Path(); wv.moveTo(rc.left, y0);
            wv.quadTo(rc.left + w * .3f, y0 - h * .32f, rc.left + w * .6f, y0 - h * .08f);
            wv.quadTo(rc.left + w * .85f, y0 + h * .12f, rc.right, y0 - h * .24f);
            cv.drawPath(wv, p);
        }
        p.setStyle(Paint.Style.FILL);
        cv.restore();
        // thin bright rim, like the edge of a metal card
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG); rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(Math.max(1f, w * 0.004f));
        rim.setShader(new LinearGradient(0, rc.top, 0, rc.bottom, light ? 0x99FFFFFF : 0x73FFFFFF, light ? 0x14000000 : 0x26000000, Shader.TileMode.CLAMP));
        RectF ri = new RectF(rc); ri.inset(rim.getStrokeWidth() / 2, rim.getStrokeWidth() / 2);
        cv.drawRoundRect(ri, r, r, rim);

        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        float px = rc.left + w * 0.07f;
        t.setColor(ink); t.setTextSize(w * 0.064f); t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        cv.drawText(c.bank, px, rc.top + h * 0.155f, t);
        t.setTypeface(Typeface.DEFAULT); t.setTextSize(w * 0.04f); t.setColor(sub);
        if (c.prod != null) cv.drawText(c.prod, px, rc.top + h * 0.232f, t);
        if (!c.last4.isEmpty()) {
            t.setColor(ink); t.setTextSize(w * 0.05f); t.setLetterSpacing(0.12f); t.setTextAlign(Paint.Align.RIGHT);
            cv.drawText("•••• " + c.last4, rc.right - w * 0.07f, rc.top + h * 0.155f, t);
            t.setTextAlign(Paint.Align.LEFT);
        }
        // chip (solid gold: reset the paint so the stroke colour's transparency doesn't carry over)
        p.setColor(0xFFFFFFFF); p.setAlpha(255);
        RectF chip = new RectF(px, rc.top + h * 0.42f, px + w * 0.12f, rc.top + h * 0.42f + w * 0.09f);
        p.setShader(new LinearGradient(chip.left, chip.top, chip.right, chip.bottom, new int[]{0xFFF3D98B, 0xFFC9A14A, 0xFFE8C76E}, null, Shader.TileMode.CLAMP));
        cv.drawRoundRect(chip, w * .016f, w * .016f, p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setColor(0x55704A10); p.setStrokeWidth(Math.max(1, w * .003f));
        RectF ci = new RectF(chip); ci.inset(chip.width() * .3f, chip.height() * .26f);
        cv.drawRoundRect(ci, w * .008f, w * .008f, p);
        // contactless waves
        p.setColor(sub); p.setStrokeWidth(w * 0.006f); p.setStrokeCap(Paint.Cap.ROUND);
        float nx = chip.right + w * 0.05f, ny = chip.centerY();
        for (int i = 1; i <= 3; i++) { float rr = w * 0.014f * i; cv.drawArc(new RectF(nx - rr, ny - rr, nx + rr, ny + rr), -50, 100, false, p); }
        p.setStyle(Paint.Style.FILL);
        // number (masked) and footer
        t.setColor(ink); t.setTextSize(w * 0.058f); t.setLetterSpacing(0.14f);
        cv.drawText("•••• •••• •••• " + (c.last4.isEmpty() ? "····" : c.last4), px, rc.top + h * 0.74f, t);
        t.setLetterSpacing(0); t.setTextSize(w * 0.04f); t.setColor(sub);
        cv.drawText(c.kindName(), px, rc.top + h * 0.9f, t);
        if (c.net != null && !c.net.isEmpty()) {
            t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)); t.setTextSize(w * 0.045f); t.setColor(ink);
            float tw = t.measureText(c.net), bx = rc.right - w * 0.07f - tw;
            p.setColor(light ? 0x141C1C1E : 0x22FFFFFF);
            cv.drawRoundRect(new RectF(bx - w * .025f, rc.top + h * .9f - w * .05f, rc.right - w * .045f, rc.top + h * .9f + w * .018f), w * .02f, w * .02f, p);
            cv.drawText(c.net, bx, rc.top + h * 0.9f, t);
        }
        return b;
    }
}
