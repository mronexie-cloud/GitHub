package com.zlc.kabao.nat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;

/**
 * The asset ring: 150 fine ticks, one colour per account kind. Tapping moves the highlight to the next
 * kind: its ticks grow inward and brighten, the old kind's fade back, and the middle shows that kind.
 */
final class RingView extends View {
    private static final int N = 150;
    private String[] names = new String[0];
    private int[] colors = new int[0];
    private double[] values = new double[0];
    private double sum = 1;
    private int sel = 0;
    private float[] hl = new float[0];         // highlight 0..1 per kind
    private float intro = 1;
    private final Paint tp = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private ValueAnimator anim;
    private float shownAmt, fromAmt, toAmt;
    interface Listener { void onSelect(int i); }
    Listener listener;

    RingView(Context c) {
        super(c);
        tp.setStrokeCap(Paint.Cap.ROUND);
        setOnClickListener(v -> { if (names.length > 0) select((sel + 1) % names.length, true); });
    }

    void setData(String[] n, int[] c, double[] v) {
        names = n; colors = c; values = v; sum = 0; for (double x : v) sum += x; if (sum <= 0) sum = 1;
        if (sel >= n.length) sel = 0;
        hl = new float[n.length]; if (n.length > 0) hl[sel] = 1;
        shownAmt = toAmt = n.length > 0 ? (float) v[sel] : 0;
        invalidate();
    }

    void playIntro() {
        ValueAnimator a = ValueAnimator.ofFloat(0, 1); a.setDuration(800); a.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
        a.addUpdateListener(x -> { intro = (float) x.getAnimatedValue(); invalidate(); }); a.start();
    }

    int selected() { return sel; }

    void select(int i, boolean fromTap) {
        if (i == sel || i >= names.length) return;
        final float[] start = hl.clone(); final int to = i;
        fromAmt = shownAmt; toAmt = (float) values[i]; sel = i;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0, 1); anim.setDuration(420); anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(x -> {
            float f = (float) x.getAnimatedValue();
            for (int k = 0; k < hl.length; k++) hl[k] = start[k] + ((k == to ? 1 : 0) - start[k]) * f;
            shownAmt = fromAmt + (toAmt - fromAmt) * f;
            invalidate();
        });
        anim.start();
        if (fromTap) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (listener != null) listener.onSelect(i);
    }

    @Override protected void onMeasure(int w, int h) { int s = MeasureSpec.getSize(w); setMeasuredDimension(s, Math.round(s * 0.86f)); }

    @Override protected void onDraw(Canvas cv) {
        float W = getWidth(), H = getHeight(), cx = W / 2, cy = H / 2;
        float r2 = Math.min(W, H) * 0.47f, r1 = r2 * 0.786f, rm = r2 - (r2 - r1) * 0.55f;
        float stroke = Math.max(1.5f, r2 * 0.012f);
        // bounds of each kind around the ring
        double acc = 0; double[] bounds = new double[values.length];
        for (int i = 0; i < values.length; i++) { acc += values[i] / sum; bounds[i] = acc; }
        int seg = 0;
        int shown = Math.round(N * intro);
        for (int i = 0; i < shown; i++) {
            double p = (i + .5) / N; while (seg < bounds.length - 1 && p > bounds[seg]) seg++;
            double a = -Math.PI / 2 + p * Math.PI * 2; float c = (float) Math.cos(a), s = (float) Math.sin(a);
            int col = colors.length > 0 ? colors[seg] : 0xFFD6D6D2;
            float h = hl.length > 0 ? hl[seg] : 0;
            float inner = rm - (rm - r1) * h;
            tp.setColor(col); tp.setAlpha(Math.round(255 * (0.3f + 0.7f * h)));
            tp.setStrokeWidth(stroke * (1 + 0.5f * h));
            cv.drawLine(cx + c * inner, cy + s * inner, cx + c * r2, cy + s * r2, tp);
        }
        if (names.length == 0) return;
        // middle: kind, amount, share
        txt.setTextAlign(Paint.Align.CENTER);
        txt.setColor(Ui.sub); txt.setTextSize(r2 * 0.1f); txt.setTypeface(Typeface.DEFAULT_BOLD);
        cv.drawText(names[sel], cx, cy - r2 * 0.2f, txt);
        String amt = Store.money(shownAmt);
        txt.setColor(Ui.ink); txt.setTextSize(r2 * 0.21f);
        float tw = txt.measureText(amt), max = r1 * 1.6f;
        if (tw > max) txt.setTextSize(txt.getTextSize() * max / tw);
        cv.drawText(amt, cx, cy + r2 * 0.07f, txt);
        float pct = (float) (values[sel] / sum * 100);
        txt.setColor(colors[sel]); txt.setTextSize(r2 * 0.095f);
        cv.drawText(String.format(java.util.Locale.US, "%.1f%%", pct), cx, cy + r2 * 0.27f, txt);
    }
}
