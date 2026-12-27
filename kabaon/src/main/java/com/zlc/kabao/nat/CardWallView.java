package com.zlc.kabao.nat;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.OverScroller;
import java.util.List;

/**
 * Card wall drawn natively: an endless tilted grid of ready-made card pictures that pans in any direction
 * with momentum. Cards near the middle of the screen are larger and shrink smoothly towards the edges.
 */
final class CardWallView extends View {
    interface Listener { void onOpen(int i); }

    private static final float ANG = -14f;
    private static final int COLS = 5;
    private final List<Card> cards;
    private Bitmap[] faces;
    private float tw, th, gap, stepX, stepY;
    private float ox, oy;            // plane position at the screen middle
    private final OverScroller scroller;
    private VelocityTracker vt;
    private float lastX, lastY, downX, downY;
    private boolean dragging;
    private final int slop, minFling, maxFling;
    private final Matrix mx = new Matrix();
    private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final float cos = (float) Math.cos(Math.toRadians(ANG)), sin = (float) Math.sin(Math.toRadians(ANG));
    private int pressR = Integer.MIN_VALUE, pressC;
    Listener listener;

    CardWallView(Context c, List<Card> cards) {
        super(c);
        this.cards = cards;
        scroller = new OverScroller(c);
        scroller.setFriction(ViewConfiguration.getScrollFriction() * 0.7f);
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop(); minFling = vc.getScaledMinimumFlingVelocity(); maxFling = vc.getScaledMaximumFlingVelocity();
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float dp = getResources().getDisplayMetrics().density;
        int fw = Math.round(Math.min(w * 0.5f, 260 * dp));
        Faces.get(cards, fw, true, b -> { faces = b; invalidate(); });
        tw = fw; th = fw / 1.586f; gap = fw * 0.12f; stepX = tw + gap; stepY = th + gap;
    }

    static int faceWidth(int w, float dp) { return Math.round(Math.min(w * 0.5f, 260 * dp)); }

    private int cardAt(int r, int c) { int n = cards.size(); return (((r * COLS + c) % n) + n) % n; }

    @Override protected void onDraw(Canvas cv) {
        if (faces == null) return;
        if (scroller.computeScrollOffset()) { ox = scroller.getCurrX(); oy = scroller.getCurrY(); postInvalidateOnAnimation(); }
        else Meter.busy(this, dragging);
        float W = getWidth(), H = getHeight(), cx = W / 2, cy = H / 2;
        float R = (float) Math.hypot(W, H) / 2 + tw;
        float fall = Math.max(W, H) * 0.55f;
        int r0 = (int) Math.floor((oy - R) / stepY), r1 = (int) Math.ceil((oy + R) / stepY);
        for (int r = r0; r <= r1; r++) {
            float shift = (r & 1) != 0 ? stepX / 2 : 0;
            int c0 = (int) Math.floor((ox - R - shift) / stepX), c1 = (int) Math.ceil((ox + R - shift) / stepX);
            for (int c = c0; c <= c1; c++) {
                // tile centre in plane coordinates relative to the middle of the screen, then turned onto the screen
                float px = c * stepX + shift + tw / 2 - ox, py = r * stepY + th / 2 - oy;
                float sx = cx + px * cos - py * sin, sy = cy + px * sin + py * cos;
                if (sx < -tw || sx > W + tw || sy < -tw || sy > H + tw) continue;
                float dist = (float) Math.hypot(sx - cx, sy - cy);
                float q = Math.min(1f, dist / fall); float sc = 1.10f - 0.40f * q * (2 - q);   // biggest in the middle, smaller towards the edges
                if (r == pressR && c == pressC) sc *= 0.95f;
                Bitmap b = faces[cardAt(r, c)];
                mx.reset();
                mx.setTranslate(-b.getWidth() / 2f, -b.getHeight() / 2f);
                mx.postScale(sc, sc);
                mx.postRotate(ANG);
                mx.postTranslate(sx, sy);
                cv.drawBitmap(b, mx, bp);
            }
        }
    }

    /** screen point -> plane cell, or null */
    private int[] cellAt(float x, float y) {
        float dx = x - getWidth() / 2f, dy = y - getHeight() / 2f;
        float px = dx * cos + dy * sin + ox, py = -dx * sin + dy * cos + oy;   // turn back by the tilt
        int r = (int) Math.floor(py / stepY);
        float shift = (r & 1) != 0 ? stepX / 2 : 0;
        int c = (int) Math.floor((px - shift) / stepX);
        float lx = px - shift - c * stepX, ly = py - r * stepY;
        if (lx > tw || ly > th) return null;
        return new int[]{r, c};
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: {
                scroller.forceFinished(true);
                lastX = downX = e.getX(); lastY = downY = e.getY(); dragging = false;
                int[] cell = cellAt(e.getX(), e.getY());
                if (cell != null) { pressR = cell[0]; pressC = cell[1]; } else pressR = Integer.MIN_VALUE;
                Meter.busy(this, true); invalidate();
                return true;
            }
            case MotionEvent.ACTION_MOVE: {
                if (!dragging && Math.hypot(e.getX() - downX, e.getY() - downY) > slop) { dragging = true; pressR = Integer.MIN_VALUE; lastX = e.getX(); lastY = e.getY(); }
                if (dragging) {
                    float dx = e.getX() - lastX, dy = e.getY() - lastY;
                    ox -= dx * cos + dy * sin; oy -= -dx * sin + dy * cos;
                    lastX = e.getX(); lastY = e.getY(); postInvalidateOnAnimation();
                }
                return true;
            }
            case MotionEvent.ACTION_UP: {
                if (!dragging) {
                    int[] cell = cellAt(e.getX(), e.getY());
                    pressR = Integer.MIN_VALUE; invalidate();
                    if (cell != null && listener != null) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); listener.onOpen(cardAt(cell[0], cell[1])); }
                } else {
                    vt.computeCurrentVelocity(1000, maxFling);
                    float vx = vt.getXVelocity(), vy = vt.getYVelocity();
                    if (Math.hypot(vx, vy) > minFling) {
                        float pvx = -(vx * cos + vy * sin), pvy = -(-vx * sin + vy * cos);
                        int B = 1 << 28;
                        scroller.fling(Math.round(ox), Math.round(oy), Math.round(pvx), Math.round(pvy), -B, B, -B, B);
                        postInvalidateOnAnimation();
                    }
                }
                dragging = false; vt.recycle(); vt = null;
                return true;
            }
            case MotionEvent.ACTION_CANCEL:
                dragging = false; pressR = Integer.MIN_VALUE; invalidate(); if (vt != null) { vt.recycle(); vt = null; }
                return true;
        }
        return super.onTouchEvent(e);
    }
}
