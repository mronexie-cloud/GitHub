package com.zlc.kabao.nat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.PathInterpolator;

/** Two bars on one scale (income vs spending), or one bar per day for the month chart. */
final class BarsView extends View {
    private double[] vals = new double[0];
    private int[] cols = new int[0];
    private boolean horizontal;
    private float grow = 1;
    private int sel = -1;
    private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
    interface Tap { void onTap(int i); }
    Tap tap;

    BarsView(Context c, boolean horizontal) { super(c); this.horizontal = horizontal; }

    void set(double[] v, int[] c) { vals = v; cols = c; invalidate(); }
    void select(int i) { sel = i; invalidate(); }
    void grow() {
        ValueAnimator a = ValueAnimator.ofFloat(0, 1); a.setDuration(650); a.setInterpolator(new PathInterpolator(.2f, .8f, .2f, 1f));
        a.addUpdateListener(x -> { grow = (float) x.getAnimatedValue(); invalidate(); }); a.start();
    }

    @Override public boolean onTouchEvent(android.view.MotionEvent e) {
        if (horizontal || tap == null || vals.length == 0) return super.onTouchEvent(e);
        if (e.getActionMasked() == android.view.MotionEvent.ACTION_UP) {
            int i = (int) (e.getX() / (getWidth() / (float) vals.length));
            tap.onTap(Math.max(0, Math.min(vals.length - 1, i)));
        }
        return true;
    }

    @Override protected void onDraw(Canvas cv) {
        double mx = 1; for (double v : vals) mx = Math.max(mx, v);
        float W = getWidth(), H = getHeight();
        if (horizontal) {
            float bh = Ui.dp(10), gap = (H - bh * vals.length) / Math.max(1, vals.length - 1);
            for (int i = 0; i < vals.length; i++) {
                float y = i * (bh + gap);
                p.setColor(Ui.well); cv.drawRoundRect(0, y, W, y + bh, bh / 2, bh / 2, p);
                float w = (float) (vals[i] / mx) * W * grow;
                if (w > 0) { p.setColor(cols[i]); cv.drawRoundRect(0, y, Math.max(bh, w), y + bh, bh / 2, bh / 2, p); }
            }
        } else {
            int n = vals.length; if (n == 0) return;
            int lit = sel; if (lit < 0) { double best = 0; for (int i = 0; i < n; i++) if (vals[i] > best) { best = vals[i]; lit = i; } }
            float slot = W / n, bw = Math.max(2, slot * 0.6f);
            for (int i = 0; i < n; i++) {
                float h = (float) (vals[i] / mx) * (H - Ui.dp(4)) * grow;
                float x = i * slot + (slot - bw) / 2, hh = Math.max(Ui.dp(3), h);
                if (i == lit && vals[i] > 0) {
                    p.setShader(null); p.setColor(Ui.accent); p.setAlpha(60);            // soft glow
                    cv.drawRoundRect(x - bw * .5f, H - hh - bw * .3f, x + bw * 1.5f, H, bw, bw, p);
                    p.setAlpha(255);
                    p.setShader(new LinearGradient(0, H - hh, 0, H, Ui.lighten(Ui.accent, .35f), Ui.accent, Shader.TileMode.CLAMP));
                } else { p.setShader(null); p.setColor(Ui.accent); p.setAlpha(vals[i] > 0 ? 72 : 36); }
                cv.drawRoundRect(x, H - hh, x + bw, H, bw / 2, bw / 2, p);
            }
            p.setShader(null);
            p.setAlpha(255);
        }
    }
}
