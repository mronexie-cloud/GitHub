package com.zlc.kabao.nat;

import android.view.Choreographer;
import android.view.Display;
import android.view.View;
import android.widget.TextView;
import java.util.Locale;

/**
 * Small on-screen readout for the test build: the screen's refresh rate and how many frames came late
 * while cards were moving. It lets the phone itself say how smooth it is.
 */
final class Meter implements Choreographer.FrameCallback {
    private static Meter I;
    private final TextView out;
    private final Display disp;
    private long last;
    private int frames, slow;
    private static int busyMask;
    private boolean on;

    Meter(TextView out, Display disp) { this.out = out; this.disp = disp; I = this; }
    private float hz() { float h = disp.getRefreshRate(); return h > 1 ? h : 60f; }

    static void busy(View v, boolean b) {
        int bit = 1 << (v.getId() & 7);
        busyMask = b ? (busyMask | bit) : (busyMask & ~bit);
    }

    void start() { if (!on) { on = true; last = 0; Choreographer.getInstance().postFrameCallback(this); } }
    void stop() { on = false; }

    @Override public void doFrame(long t) {
        if (!on) return;
        if (busyMask != 0 && last != 0) {
            long dt = t - last; frames++;
            if (dt > 1.5e9 / hz()) slow++;
            if ((frames & 7) == 0) show();
        }
        last = t;
        Choreographer.getInstance().postFrameCallback(this);
    }

    void show() {
        out.setText(String.format(Locale.US, "畫面 %.0fHz · 移動時慢了的幀 %d / %d（點這裡歸零）", hz(), slow, frames));
    }

    void reset() { frames = 0; slow = 0; show(); }
}
