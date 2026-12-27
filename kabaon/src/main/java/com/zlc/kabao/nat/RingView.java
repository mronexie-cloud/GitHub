package com.zlc.kabao.nat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import java.util.Locale;

/**
 * The asset ring (2.1 look): one rounded arc per account kind with small gaps. Tapping moves the
 * highlight to the next kind: its arc thickens, the others dim, and the middle shows its share.
 */
final class RingView extends View {
    private String[] names = new String[0];
    private int[] colors = new int[0];
    private double[] values = new double[0];
    private double sum = 1;
    private int sel = 0;
    private float[] hl = new float[0];
    private float intro = 1;
    private final Paint ap = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint txt = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
    private final RectF oval = new RectF();
    private ValueAnimator anim;
    interface Listener { void onSelect(int i); }
    Listener listener;

    RingView(Context c) {
        super(c);
        ap.setStyle(Paint.Style.STROKE); ap.setStrokeCap(Paint.Cap.ROUND);
        setOnClickListener(v -> { if (names.length > 0) select((sel + 1) % names.length, true); });
    }

    void setData(String[] n, int[] c, double[] v) {
        names = n; colors = c; values = v; sum = 0; for (double x : v) sum += x; if (sum <= 0) sum = 1;
        if (sel >= n.length) sel = 0;
        hl = new float[n.length]; if (n.length > 0) hl[sel] = 1;
        invalidate();
    }

    void playIntro() {
        ValueAnimator a = ValueAnimator.ofFloat(0, 1); a.setDuration(800); a.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
        a.addUpdateListener(x -> { intro = (float) x.getAnimatedValue(); invalidate(); }); a.start();
    }

    int selected() { return sel; }

    void select(int i, boolean fromTap) {
        if (i == sel || i >= names.length) return;
        final float[] start = hl.clone(); final int to = i; sel = i;
        if (anim != null) anim.cancel();
        anim = ValueAnimator.ofFloat(0, 1); anim.setDuration(380); anim.setInterpolator(new DecelerateInterpolator(1.6f));
        anim.addUpdateListener(x -> { float f = (float) x.getAnimatedValue();
            for (int k = 0; k < hl.length; k++) hl[k] = start[k] + ((k == to ? 1 : 0) - start[k]) * f; invalidate(); });
        anim.start();
        if (fromTap) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        if (listener != null) listener.onSelect(i);
    }

    @Override protected void onMeasure(int w, int h) { int s = Ui.dp(136); setMeasuredDimension(s, s); }

    @Override protected void onDraw(Canvas cv) {
        float W = getWidth(), cx = W / 2, cy = getHeight() / 2f;
        float thick = W * 0.1f, r = W / 2 - thick * 0.75f;
        oval.set(cx - r, cy - r, cx + r, cy + r);
        if (names.length == 0) { ap.setColor(Ui.well); ap.setStrokeWidth(thick); cv.drawCircle(cx, cy, r, ap); return; }
        float gap = names.length > 1 ? 10f : 0f, start = -90f, total = 360f * intro;
        for (int i = 0; i < values.length; i++) {
            float sweep = (float) (values[i] / sum * 360.0);
            float s0 = start, sw = Math.max(0.5f, sweep - gap);
            if (s0 - (-90f) >= total) break;
            sw = Math.min(sw, total - (s0 + 90f));
            float h = hl.length > i ? hl[i] : 0;
            ap.setColor(colors[i]); ap.setAlpha(Math.round(255 * (0.45f + 0.55f * h)));
            ap.setStrokeWidth(thick * (0.8f + 0.3f * h));
            if (sw > 0) cv.drawArc(oval, s0 + gap / 2, sw, false, ap);
            start += sweep;
        }
        txt.setTextAlign(Paint.Align.CENTER);
        txt.setColor(Ui.sub); txt.setTextSize(W * 0.085f); txt.setTypeface(Typeface.DEFAULT);
        cv.drawText(names[sel], cx, cy - W * 0.03f, txt);
        txt.setColor(Ui.ink); txt.setTextSize(W * 0.13f); txt.setTypeface(Typeface.DEFAULT_BOLD);
        cv.drawText(String.format(Locale.US, "%.1f%%", values[sel] / sum * 100), cx, cy + W * 0.11f, txt);
    }
}
