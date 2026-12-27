package com.zlc.kabao.nat;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.Scroller;
import java.util.List;

/**
 * Card pile drawn natively. Each card is a ready-made bitmap; a frame only moves and tilts those pictures,
 * from the middle card outwards drawn last-on-top, so cards can never cut through each other.
 * A flick keeps its momentum and lands softly on the nearest card.
 */
final class CardPileView extends View {
    interface Listener { void onCenter(int i); void onOpen(int i); }

    private final List<Card> cards;
    private Bitmap[] faces;
    private int faceW, faceH, margin;
    private float unit = 1;
    private float posPx;              // scroll position in px (card i is centred at i*unit)
    private final Scroller scroller;
    private VelocityTracker vt;
    private float lastY, downX, downY;
    private boolean dragging;
    private int center = -1;
    private final int slop, minFling, maxFling;
    private final Camera cam = new Camera();
    private final Matrix mx = new Matrix();
    private final Paint bp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final RectF[] hit;
    Listener listener;

    CardPileView(Context c, List<Card> cards) {
        super(c);
        this.cards = cards;
        hit = new RectF[cards.size()];
        for (int i = 0; i < hit.length; i++) hit[i] = new RectF();
        scroller = new Scroller(c, null, true);
        scroller.setFriction(ViewConfiguration.getScrollFriction() * 0.55f);   // longer glide
        ViewConfiguration vc = ViewConfiguration.get(c);
        slop = vc.getScaledTouchSlop(); minFling = vc.getScaledMinimumFlingVelocity(); maxFling = vc.getScaledMaximumFlingVelocity();
        setLayerType(LAYER_TYPE_NONE, null);
    }

    @Override protected void onSizeChanged(int w, int h, int ow, int oh) {
        float dp = getResources().getDisplayMetrics().density;
        faceW = Math.round(Math.min(w * 0.84f, 420 * dp));
        faceH = Math.round(faceW / 1.586f);
        margin = Math.round(faceW * CardFace.MARGIN);
        unit = faceH * 0.55f;
        faces = new Bitmap[cards.size()];
        for (int i = 0; i < faces.length; i++) { faces[i] = CardFace.render(cards.get(i), faceW, true); faces[i].prepareToDraw(); }
        posPx = Math.max(0, Math.min(center < 0 ? 0 : center, cards.size() - 1)) * unit;
        notifyCenter();
    }

    private float maxPx() { return (cards.size() - 1) * unit; }

    /** where card offset d (in cards from the middle) sits, how big it is, how far it leans, how visible */
    private static final float[] shape = new float[4];
    private void shape(float d) {
        float a = Math.abs(d), s = d < 0 ? -1 : 1, H = faceH;
        float off = H * (0.64f * Math.min(a, 1) + (a > 1 ? (float) (1 - Math.exp(-(a - 1) * 0.9)) * (d > 0 ? 0.5f : 0.62f) : 0));
        float sc = 1 - 0.1f * Math.min(a, 1) - (a > 1 ? (float) (1 - Math.exp(-(a - 1) * 0.7)) * 0.22f : 0);
        float rx = Math.max(-14, Math.min(14, -d * 6));
        float op = a > 2.9f ? Math.max(0, 1 - (a - 2.9f) * 1.1f) : 1;
        shape[0] = s * off; shape[1] = sc; shape[2] = rx; shape[3] = op;
    }

    @Override protected void onDraw(Canvas cv) {
        if (faces == null) return;
        if (scroller.computeScrollOffset()) { posPx = scroller.getCurrY(); notifyCenter(); postInvalidateOnAnimation(); }
        else Meter.busy(this, dragging);
        float pos = posPx / unit, cx = getWidth() / 2f, cy = getHeight() * 0.5f;
        int n = cards.size();
        int lo = Math.max(0, (int) Math.floor(pos - 4)), hi = Math.min(n - 1, (int) Math.ceil(pos + 4));
        int mid = Math.round(pos);
        for (RectF r : hit) r.setEmpty();
        // far cards first, the middle card last (on top)
        for (int k = Math.max(mid - lo, hi - mid); k >= 0; k--) {
            drawCard(cv, mid - k, pos, cx, cy, lo, hi);
            if (k > 0) drawCard(cv, mid + k, pos, cx, cy, lo, hi);
        }
    }

    private void drawCard(Canvas cv, int i, float pos, float cx, float cy, int lo, int hi) {
        if (i < lo || i > hi) { if (i >= 0 && i < hit.length) hit[i].setEmpty(); return; }
        float d = i - pos;
        shape(d);
        if (shape[3] <= 0.01f) { hit[i].setEmpty(); return; }
        Bitmap b = faces[i];
        float y = cy + shape[0], sc = shape[1];
        mx.reset();
        cam.save(); cam.setLocation(0, 0, -faceW * 2.4f / 72f); cam.rotateX(shape[2]); cam.getMatrix(mx); cam.restore();
        mx.preTranslate(-b.getWidth() / 2f, -b.getHeight() / 2f);
        mx.postScale(sc, sc);
        mx.postTranslate(cx, y);
        bp.setAlpha(Math.round(255 * shape[3]));
        cv.drawBitmap(b, mx, bp);
        hit[i].set(cx - faceW * sc / 2, y - faceH * sc / 2, cx + faceW * sc / 2, y + faceH * sc / 2);
    }

    private void notifyCenter() {
        int c = Math.max(0, Math.min(cards.size() - 1, Math.round(posPx / unit)));
        if (c != center) {
            boolean first = center < 0; center = c;
            if (!first) performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            if (listener != null) listener.onCenter(c);
        }
    }

    private void settle(float vy) {
        int start = Math.round(posPx);
        if (Math.abs(vy) > minFling) {
            scroller.fling(0, start, 0, Math.round(-vy), 0, 0, 0, Math.round(maxPx()));
            int f = scroller.getFinalY();
            int snap = Math.round(Math.max(0, Math.min(maxPx(), Math.round(f / unit) * unit)));
            scroller.setFinalY(snap);
        } else {
            int snap = Math.round(Math.max(0, Math.min(maxPx(), Math.round(posPx / unit) * unit)));
            scroller.startScroll(0, start, 0, snap - start, 320);
        }
        postInvalidateOnAnimation();
    }

    void goTo(int i) {
        scroller.forceFinished(true);
        int start = Math.round(posPx), to = Math.round(i * unit);
        scroller.startScroll(0, start, 0, to - start, Math.min(700, 260 + 60 * Math.abs(i - center)));
        postInvalidateOnAnimation();
    }

    @Override public boolean onTouchEvent(MotionEvent e) {
        if (vt == null) vt = VelocityTracker.obtain();
        vt.addMovement(e);
        switch (e.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                scroller.forceFinished(true);
                lastY = downY = e.getY(); downX = e.getX(); dragging = false;
                Meter.busy(this, true);
                return true;
            case MotionEvent.ACTION_MOVE: {
                float dy = e.getY() - lastY;
                if (!dragging && Math.abs(e.getY() - downY) > slop) { dragging = true; dy = e.getY() - downY > 0 ? dy - slop : dy + slop; getParent().requestDisallowInterceptTouchEvent(true); }
                if (dragging) {
                    float np = posPx - dy;
                    if (np < 0) np = posPx - dy * 0.35f; else if (np > maxPx()) np = posPx - dy * 0.35f;   // gentle edge resistance
                    posPx = np; lastY = e.getY(); notifyCenter(); postInvalidateOnAnimation();
                }
                return true;
            }
            case MotionEvent.ACTION_UP:
                if (!dragging) tap(e.getX(), e.getY());
                else { vt.computeCurrentVelocity(1000, maxFling); settle(vt.getYVelocity()); }
                dragging = false; vt.recycle(); vt = null;
                return true;
            case MotionEvent.ACTION_CANCEL:
                dragging = false; settle(0); if (vt != null) { vt.recycle(); vt = null; }
                return true;
        }
        return super.onTouchEvent(e);
    }

    private void tap(float x, float y) {
        // the card drawn on top wins: check from the middle outwards
        for (int k = 0; k < cards.size(); k++) {
            for (int i : new int[]{center - k, center + k}) {
                if (i < 0 || i >= hit.length || (k == 0 && i != center) ) continue;
                if (hit[i].contains(x, y)) {
                    if (i == center) { performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY); if (listener != null) listener.onOpen(i); }
                    else goTo(i);
                    return;
                }
            }
        }
        settle(0);
    }
}
