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
        put("red", new int[]{0xFFD7263D, 0xFF9E0F25, 0xFF6E0718}, new float[]{0, .6f, 1});
        put("gold", new int[]{0xFFF0D68A, 0xFFC9973A, 0xFF8A5E16}, new float[]{0, .55f, 1}); LIGHT.add("gold");
        put("black", new int[]{0xFF34343B, 0xFF141417, 0xFF0B0B0D}, new float[]{0, .7f, 1});
        put("diamond", new int[]{0xFF4A4A55, 0xFF17171C, 0xFF3E3E4A}, new float[]{0, .5f, 1});
        put("silver", new int[]{0xFFF7F7F9, 0xFFCDD0D6, 0xFFEDEEF2}, new float[]{0, .55f, 1}); LIGHT.add("silver");
        put("pearl", new int[]{0xFFFFFFFF, 0xFFECE6DA}, null); LIGHT.add("pearl");
        put("green", new int[]{0xFF27A06A, 0xFF0E5C3D, 0xFF09402B}, new float[]{0, .65f, 1});
        put("teal", new int[]{0xFF19C2AE, 0xFF0F6170}, null); LIGHT.add("teal");
        put("blue", new int[]{0xFF2F6FF0, 0xFF12307F}, null);
        put("navy", new int[]{0xFF24456E, 0xFF0A1628}, null);
        put("purple", new int[]{0xFF8A4BF0, 0xFF3B0F82}, null);
        put("rose", new int[]{0xFFF37DBA, 0xFF9D174D}, null);
        put("orange", new int[]{0xFFFB9B4A, 0xFFC2410C}, null); LIGHT.add("orange");
        put("sun", new int[]{0xFFFFE45C, 0xFFF7A81B, 0xFFD9780A}, new float[]{0, .55f, 1}); LIGHT.add("sun");
        put("sky", new int[]{0xFF86D7FC, 0xFF2563EB}, null); LIGHT.add("sky");
        put("titan", new int[]{0xFF9A9EA7, 0xFF5A5E66, 0xFF3C3F45}, new float[]{0, .6f, 1}); LIGHT.add("titan");
        put("ink", new int[]{0xFFE8E8E8, 0xFF9CA3AF, 0xFF1F2937}, new float[]{0, .45f, 1}); LIGHT.add("ink");
        put("night", new int[]{0xFF4B40D8, 0xFF0F172A}, new float[]{0, .65f});
    }
    /** which original pattern each colour gets (never a bank's real card art) */
    private static String motif(String skin) {
        switch (skin == null ? "" : skin) {
            case "red": return "rosette";
            case "orange": case "sun": case "gold": return "rays";
            case "silver": case "pearl": case "titan": return "contour";
            case "night": return "stars";
            case "blue": case "navy": case "sky": case "teal": return "waves";
            case "green": return "hills";
            case "purple": case "rose": return "petals";
            case "ink": return "weave";
            default: return "facets";
        }
    }
    /** premium cards get a thin inner frame and a small emblem */
    private static String tier(String prod) {
        if (prod == null) return "";
        if (prod.contains("鑽石") || prod.contains("钻石")) return "diamond";
        if (prod.contains("黑金") || prod.contains("百夫長") || prod.contains("無限")) return "black";
        if (prod.contains("白金") || prod.contains("鉑金")) return "platinum";
        if (prod.contains("私人") || prod.contains("財富") || prod.contains("卓越") || prod.contains("尊享")) return "private";
        if (prod.contains("金")) return "gold";
        return "";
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
        int ink = light ? 0xFF2A1E08 : 0xFFFFFFFF, sub = light ? 0xCC2A1E08 : 0xDBFFFFFF;
        int fg = light ? 0x00281E0A : 0x00FFFFFF;     // pattern colour without alpha

        cv.save();
        Path clip = new Path(); clip.addRoundRect(rc, r, r, Path.Direction.CW); cv.clipPath(clip);
        drawMotif(cv, c, rc, w, h, fg, light);
        // brushed metal: fine slanted lines, drawn once into the picture
        Paint bm = new Paint(Paint.ANTI_ALIAS_FLAG); bm.setStrokeWidth(Math.max(1f, w * 0.0022f));
        float step = Math.max(2f, w * 0.006f), slant = h * 0.18f;
        int k = 0;
        for (float x = rc.left - slant; x < rc.right + slant; x += step, k++) {
            bm.setColor((k & 1) == 0 ? 0x09FFFFFF : 0x09000000);
            cv.drawLine(x, rc.bottom, x + slant, rc.top, bm);
        }
        // glass sweep: a soft diagonal band of light
        p.setShader(new LinearGradient(rc.left + w * .18f, rc.top, rc.left + w * .78f, rc.bottom,
            new int[]{0x00FFFFFF, 0x52FFFFFF, 0x12FFFFFF, 0x00FFFFFF}, new float[]{0.28f, 0.44f, 0.52f, 0.62f}, Shader.TileMode.CLAMP));
        cv.drawRect(rc, p); p.setShader(null);
        // light from the top edge
        p.setShader(new LinearGradient(0, rc.top, 0, rc.top + h * .4f, 0x29FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        cv.drawRect(rc, p); p.setShader(null);
        cv.restore();
        // thin bright rim, like the edge of a metal card
        Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG); rim.setStyle(Paint.Style.STROKE); rim.setStrokeWidth(Math.max(1f, w * 0.004f));
        rim.setShader(new LinearGradient(0, rc.top, 0, rc.bottom, light ? 0xBFFFFFFF : 0x80FFFFFF, 0x2E000000, Shader.TileMode.CLAMP));
        RectF ri = new RectF(rc); ri.inset(rim.getStrokeWidth() / 2, rim.getStrokeWidth() / 2);
        cv.drawRoundRect(ri, r, r, rim);
        String ti = tier(c.prod);
        if (!ti.isEmpty()) {      // inner frame for premium cards
            Paint fr = new Paint(Paint.ANTI_ALIAS_FLAG); fr.setStyle(Paint.Style.STROKE); fr.setStrokeWidth(Math.max(1f, w * 0.0025f));
            fr.setColor("diamond".equals(ti) ? 0x8CD2EBFF : "black".equals(ti) ? 0x66DCDCE6 : "platinum".equals(ti) ? 0x8CEBF0F8 : "private".equals(ti) ? 0x8CFFECBE : 0x99FFE296);
            float in = w * 0.022f; RectF fi = new RectF(rc); fi.inset(in, in);
            cv.drawRoundRect(fi, r * .7f, r * .7f, fr);
        }

        Paint t = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        float px = rc.left + w * 0.07f;
        t.setShadowLayer(w * 0.008f, 0, w * 0.002f, light ? 0x59FFFFFF : 0x47000000);
        // long names shrink to fit beside the last four digits instead of running into them
        float l4w = 0; if (!c.last4.isEmpty()) { t.setTextSize(w * 0.05f); t.setLetterSpacing(0.12f); l4w = t.measureText("•••• " + c.last4); t.setLetterSpacing(0); }
        float nameMax = rc.right - w * 0.07f - l4w - w * 0.04f - px;
        t.setColor(ink); t.setTextSize(w * 0.064f); t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        String bank = c.bank == null ? "" : c.bank;
        if (t.measureText(bank) > nameMax) t.setTextSize(Math.max(w * 0.038f, w * 0.064f * nameMax / t.measureText(bank)));
        cv.drawText(fit(bank, t, nameMax), px, rc.top + h * 0.155f, t);
        t.setTypeface(Typeface.DEFAULT); t.setTextSize(w * 0.04f); t.setColor(sub);
        if (c.prod != null) cv.drawText(fit(c.prod, t, nameMax), px, rc.top + h * 0.232f, t);
        if (!c.last4.isEmpty()) {
            t.setColor(ink); t.setTextSize(w * 0.05f); t.setLetterSpacing(0.12f); t.setTextAlign(Paint.Align.RIGHT);
            cv.drawText("•••• " + c.last4, rc.right - w * 0.07f, rc.top + h * 0.155f, t);
            t.setTextAlign(Paint.Align.LEFT);
        }
        t.clearShadowLayer();
        if (!ti.isEmpty()) drawEmblem(cv, ti, rc.left + w * .885f, rc.top + h * .53f, w * .03f, ink, w);
        // chip (solid gold: reset the paint so the stroke colour's transparency doesn't carry over)
        p.setColor(0xFFFFFFFF); p.setAlpha(255);
        RectF chip = new RectF(px, rc.top + h * 0.42f, px + w * 0.12f, rc.top + h * 0.42f + w * 0.09f);
        p.setShader(new LinearGradient(chip.left, chip.top, chip.right, chip.bottom, new int[]{0xFFF3D98B, 0xFFC9A14A, 0xFFE8C76E}, null, Shader.TileMode.CLAMP));
        cv.drawRoundRect(chip, w * .016f, w * .016f, p); p.setShader(null);
        p.setStyle(Paint.Style.STROKE); p.setColor(0x59704A10); p.setStrokeWidth(Math.max(1, w * .003f));
        cv.drawLine(chip.left + chip.width() * .33f, chip.top, chip.left + chip.width() * .33f, chip.bottom, p);
        cv.drawLine(chip.left + chip.width() * .67f, chip.top, chip.left + chip.width() * .67f, chip.bottom, p);
        cv.drawLine(chip.left, chip.centerY(), chip.right, chip.centerY(), p);
        // contactless waves
        p.setColor(sub); p.setStrokeWidth(w * 0.006f); p.setStrokeCap(Paint.Cap.ROUND);
        float nx = chip.right + w * 0.05f, ny = chip.centerY();
        for (int i = 1; i <= 3; i++) { float rr = w * 0.014f * i; cv.drawArc(new RectF(nx - rr, ny - rr, nx + rr, ny + rr), -50, 100, false, p); }
        p.setStyle(Paint.Style.FILL);
        // number (masked) and footer
        t.setShadowLayer(w * 0.006f, 0, 0, light ? 0x4DFFFFFF : 0x40000000);
        t.setColor(ink); t.setTextSize(w * 0.058f); t.setLetterSpacing(0.14f);
        cv.drawText("•••• •••• •••• " + (c.last4.isEmpty() ? "····" : c.last4), px, rc.top + h * 0.74f, t);
        t.clearShadowLayer();
        t.setLetterSpacing(0); t.setTextSize(w * 0.04f); t.setColor(sub);
        cv.drawText(c.kindName(), px, rc.top + h * 0.9f, t);
        if (c.net != null && !c.net.isEmpty()) {
            t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD_ITALIC)); t.setTextSize(w * 0.045f); t.setColor(ink);
            float tw = t.measureText(c.net), bx = rc.right - w * 0.07f - tw;
            p.setColor(light ? 0x14281E08 : 0x24FFFFFF);
            cv.drawRoundRect(new RectF(bx - w * .025f, rc.top + h * .9f - w * .05f, rc.right - w * .045f, rc.top + h * .9f + w * .018f), w * .02f, w * .02f, p);
            cv.drawText(c.net, bx, rc.top + h * 0.9f, t);
        }
        return b;
    }

    private static String fit(String s, Paint t, float max) {
        if (t.measureText(s) <= max) return s;
        while (s.length() > 1 && t.measureText(s + "…") > max) s = s.substring(0, s.length() - 1);
        return s + "…";
    }

    private static int a(int rgb, float alpha) { return (Math.round(alpha * 255) << 24) | (rgb & 0xFFFFFF); }

    /** the card's pattern, drawn once into the bitmap */
    private static void drawMotif(Canvas cv, Card c, RectF rc, int w, int h, int fg, boolean light) {
        float L = rc.left, T = rc.top;
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, w * 0.0022f));
        java.util.Random R = new java.util.Random(((c.bank == null ? "" : c.bank) + (c.prod == null ? "" : c.prod)).hashCode());
        switch (motif(c.skin)) {
            case "rosette": {   // guilloche rosette on the right
                float cx = L + w * .78f, cy = T + h * .58f;
                p.setColor(a(fg, .13f));
                for (int i = 0; i < 46; i++) { double an = i / 46.0 * Math.PI * 2; cv.drawCircle(cx + (float) Math.cos(an) * h * .2f, cy + (float) Math.sin(an) * h * .2f, h * .27f, p); }
                p.setColor(a(fg, .10f)); for (int k = 0; k < 3; k++) cv.drawCircle(cx, cy, h * (.56f + k * .05f), p);
                p.setColor(a(fg, .14f)); for (int k = 1; k <= 4; k++) cv.drawCircle(cx, cy, h * .018f * k, p);
                break; }
            case "rays": {      // sunburst from the top right corner
                float cx = L + w * 1.02f, cy = T - h * .1f; Paint f = new Paint(Paint.ANTI_ALIAS_FLAG); f.setColor(a(fg, .11f));
                double span = Math.PI * .62, d = span / 40;
                for (int i = 1; i < 40; i += 2) { double an = Math.PI * .5 + i * d; Path tr = new Path(); tr.moveTo(cx, cy);
                    tr.lineTo(cx + (float) Math.cos(an) * w * 1.6f, cy + (float) Math.sin(an) * w * 1.6f);
                    tr.lineTo(cx + (float) Math.cos(an + d) * w * 1.6f, cy + (float) Math.sin(an + d) * w * 1.6f); tr.close(); cv.drawPath(tr, f); }
                p.setColor(a(fg, .12f)); for (int k = 1; k <= 4; k++) cv.drawCircle(cx, cy, h * .32f * k, p);
                break; }
            case "contour": {   // topographic lines
                p.setColor(a(fg, light ? .12f : .14f)); float cx = L + w * .72f, cy = T + h * .62f;
                for (int k = 0; k < 16; k++) { Path pa = new Path(); boolean first = true;
                    for (double an = 0; an <= Math.PI * 2 + .01; an += .08) {
                        double rad = h * (.08 + k * .045) * (1 + .18 * Math.sin(an * 3 + k * .4) + .08 * Math.cos(an * 5));
                        float x = cx + (float) (Math.cos(an) * rad * 1.4), y = cy + (float) (Math.sin(an) * rad);
                        if (first) { pa.moveTo(x, y); first = false; } else pa.lineTo(x, y); }
                    cv.drawPath(pa, p); }
                break; }
            case "stars": { Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int i = 0; i < 70; i++) { f.setColor(a(0xFFFFFF, .15f + R.nextFloat() * .5f)); cv.drawCircle(L + R.nextFloat() * w, T + R.nextFloat() * h, w * (.002f + R.nextFloat() * .004f), f); }
                break; }
            case "waves": { Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int k = 0; k < 5; k++) { float y0 = T + h * (.55f + k * .1f); f.setColor(a(fg, .05f + k * .015f)); Path pa = new Path();
                    pa.moveTo(L, T + h); pa.lineTo(L, y0); pa.cubicTo(L + w * .3f, y0 - h * .18f, L + w * .55f, y0 + h * .14f, L + w, y0 - h * .1f); pa.lineTo(L + w, T + h); pa.close(); cv.drawPath(pa, f); }
                break; }
            case "hills": { Paint f = new Paint(Paint.ANTI_ALIAS_FLAG);
                for (int k = 0; k < 4; k++) { float y0 = T + h * (.5f + k * .12f); f.setColor(a(fg, .05f + k * .02f)); Path pa = new Path();
                    pa.moveTo(L, T + h); pa.lineTo(L, y0 + h * .1f); pa.quadTo(L + w * (.25f + k * .1f), y0 - h * .22f, L + w * (.6f + k * .05f), y0);
                    pa.quadTo(L + w * .85f, y0 + h * .1f, L + w, y0 - h * .05f); pa.lineTo(L + w, T + h); pa.close(); cv.drawPath(pa, f); }
                break; }
            case "petals": { float cx = L + w * .8f, cy = T + h * .5f; p.setColor(a(fg, .16f));
                for (int i = 0; i < 12; i++) { double an = i / 12.0 * Math.PI * 2; float ex = cx + (float) Math.cos(an) * h * .18f, ey = cy + (float) Math.sin(an) * h * .18f;
                    cv.save(); cv.rotate((float) Math.toDegrees(an), ex, ey); cv.drawOval(new RectF(ex - h * .22f, ey - h * .09f, ex + h * .22f, ey + h * .09f), p); cv.restore(); }
                break; }
            case "weave": { Paint f = new Paint(); float s = w * .03f;
                for (float y = T; y < T + h; y += s) for (float x = L; x < L + w; x += s) {
                    f.setColor(((int) ((x - L) / s) + (int) ((y - T) / s)) % 2 == 0 ? 0x0DFFFFFF : 0x0F000000); cv.drawRect(x, y, x + s, y + s / 2, f); }
                break; }
            default: {          // faceted, like a cut stone
                int cols = 7, rows = 5; float[][][] pt = new float[rows + 1][cols + 1][2];
                for (int j = 0; j <= rows; j++) for (int i = 0; i <= cols; i++) {
                    pt[j][i][0] = L + w * i / (float) cols + (i % cols != 0 ? (R.nextFloat() - .5f) * w / cols * .6f : 0);
                    pt[j][i][1] = T + h * j / (float) rows + (j % rows != 0 ? (R.nextFloat() - .5f) * h / rows * .6f : 0); }
                Paint f = new Paint(Paint.ANTI_ALIAS_FLAG); Paint e = new Paint(Paint.ANTI_ALIAS_FLAG); e.setStyle(Paint.Style.STROKE); e.setStrokeWidth(Math.max(1f, w * .0022f)); e.setColor(0x0DFFFFFF);
                for (int j = 0; j < rows; j++) for (int i = 0; i < cols; i++) {
                    float[][][] tris = {{pt[j][i], pt[j][i + 1], pt[j + 1][i + 1]}, {pt[j][i], pt[j + 1][i + 1], pt[j + 1][i]}};
                    for (float[][] t : tris) { float v = R.nextFloat();
                        f.setColor(v > .5f ? a(0xFFFFFF, (v - .5f) * .16f) : a(0x000000, (.5f - v) * .3f));
                        Path pa = new Path(); pa.moveTo(t[0][0], t[0][1]); pa.lineTo(t[1][0], t[1][1]); pa.lineTo(t[2][0], t[2][1]); pa.close();
                        cv.drawPath(pa, f); cv.drawPath(pa, e); } }
            }
        }
    }

    /** small emblem: diamond, crown or star */
    private static void drawEmblem(Canvas cv, String ti, float ex, float ey, float s, int ink, int w) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG); p.setStyle(Paint.Style.STROKE); p.setStrokeWidth(Math.max(1f, w * .004f));
        p.setStrokeJoin(Paint.Join.ROUND); p.setColor(ink); p.setAlpha(217);
        Path pa = new Path();
        if ("diamond".equals(ti)) {
            pa.moveTo(ex - s, ey - s * .3f); pa.lineTo(ex - s * .5f, ey - s * .8f); pa.lineTo(ex + s * .5f, ey - s * .8f); pa.lineTo(ex + s, ey - s * .3f); pa.lineTo(ex, ey + s * .9f); pa.close();
            pa.moveTo(ex - s, ey - s * .3f); pa.lineTo(ex + s, ey - s * .3f);
        } else if ("private".equals(ti) || "black".equals(ti)) {
            pa.moveTo(ex - s, ey + s * .6f); pa.lineTo(ex - s, ey - s * .4f); pa.lineTo(ex - s * .5f, ey); pa.lineTo(ex, ey - s * .8f);
            pa.lineTo(ex + s * .5f, ey); pa.lineTo(ex + s, ey - s * .4f); pa.lineTo(ex + s, ey + s * .6f); pa.close();
        } else {
            for (int i = 0; i < 5; i++) { double an = -Math.PI / 2 + i * Math.PI * 2 / 5, a2 = an + Math.PI / 5;
                float x1 = ex + (float) Math.cos(an) * s, y1 = ey + (float) Math.sin(an) * s;
                if (i == 0) pa.moveTo(x1, y1); else pa.lineTo(x1, y1);
                pa.lineTo(ex + (float) Math.cos(a2) * s * .45f, ey + (float) Math.sin(a2) * s * .45f); }
            pa.close();
        }
        cv.drawPath(pa, p);
    }
}
