package com.zlc.kabao.nat;

import android.view.*;
import android.widget.*;

/** A panel that slides up from the bottom over a dimmed screen. */
final class Sheet {
    final FrameLayout layer;
    final LinearLayout body;
    private final View mask, panel;
    private final MainActivity a;
    Runnable onClose;

    Sheet(MainActivity a, String title) {
        this.a = a;
        layer = new FrameLayout(a);
        mask = new View(a); mask.setBackgroundColor(0x66000000); mask.setOnClickListener(v -> close());
        layer.addView(mask, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout p = Ui.col(a);
        android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable();
        g.setColor(Ui.dark ? 0xFF0B1228 : 0xFFF4F7FC); g.setStroke(Math.max(1, Ui.dp(1)), Ui.edge); float r = Ui.dp(26); g.setCornerRadii(new float[]{r, r, r, r, 0, 0, 0, 0});
        p.setBackground(g); p.setClickable(true);
        View grab = new View(a); grab.setBackground(Ui.round(Ui.faint, 3));
        LinearLayout.LayoutParams gp = Ui.lpm(Ui.dp(38), Ui.dp(5), 0, 8, 0, 4); gp.gravity = Gravity.CENTER_HORIZONTAL; p.addView(grab, gp);
        LinearLayout head = Ui.row(a); head.setPadding(Ui.dp(20), Ui.dp(6), Ui.dp(12), Ui.dp(6));
        TextView t = Ui.text(a, 18, Ui.ink, true); t.setText(title); head.addView(t, Ui.lpw(1));
        Icon x = new Icon(a, "close", Ui.sub); x.setPadding(Ui.dp(9), Ui.dp(9), Ui.dp(9), Ui.dp(9)); x.setBackground(Ui.edged(Ui.well, 18));
        x.setOnClickListener(v -> close()); head.addView(x, Ui.lp(Ui.dp(36), Ui.dp(36)));
        p.addView(head);
        ScrollView sv = new ScrollView(a); sv.setVerticalScrollBarEnabled(false);
        body = Ui.col(a); body.setPadding(Ui.dp(18), Ui.dp(6), Ui.dp(18), Ui.dp(28));
        sv.addView(body); p.addView(sv, new LinearLayout.LayoutParams(-1, -2));
        int maxH = Math.round(a.getResources().getDisplayMetrics().heightPixels * 0.92f);
        FrameLayout.LayoutParams pp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        layer.addView(p, pp);
        p.post(() -> { if (p.getHeight() > maxH) { pp.height = maxH; p.setLayoutParams(pp); } });
        panel = p;
    }

    void show() {
        body.setPadding(body.getPaddingLeft(), body.getPaddingTop(), body.getPaddingRight(), Ui.dp(28) + Ui.navInset);
        a.addLayer(layer, this);
        mask.setAlpha(0); mask.animate().alpha(1).setDuration(220).start();
        panel.setTranslationY(a.getResources().getDisplayMetrics().heightPixels * 0.6f);
        panel.animate().translationY(0).setDuration(320).setInterpolator(MainActivity.EASE).start();
    }

    void close() {
        View f = a.getCurrentFocus();
        if (f != null) ((android.view.inputmethod.InputMethodManager) a.getSystemService(android.content.Context.INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(f.getWindowToken(), 0);
        mask.animate().alpha(0).setDuration(200).start();
        panel.animate().translationY(panel.getHeight()).setDuration(240).setInterpolator(MainActivity.EASE).withEndAction(() -> a.removeLayer(layer)).start();
        if (onClose != null) onClose.run();
    }

    // ---- form helpers ----
    TextView label(String s) { TextView t = Ui.text(a, 13, Ui.sub, true); t.setText(s); body.addView(t, Ui.lpm(-1, -2, 4, 14, 0, 6)); return t; }

    EditText field(String hint, int inputType, String value) {
        EditText e = new EditText(a); e.setHint(hint); e.setHintTextColor(Ui.faint); e.setTextColor(Ui.ink); e.setTextSize(16);
        e.setBackground(Ui.edged(Ui.glass, 14)); e.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12)); e.setSingleLine(true);
        if (inputType != 0) e.setInputType(inputType);
        if (value != null) e.setText(value);
        body.addView(e, Ui.lp(-1, -2));
        return e;
    }

    /** a row of choices; returns the row so the caller can redraw it */
    static LinearLayout chips(MainActivity a, String[] labels, int sel, java.util.function.IntConsumer pick) {
        LinearLayout r = Ui.row(a);
        for (int i = 0; i < labels.length; i++) {
            final int k = i; boolean on = i == sel;
            TextView c = Ui.text(a, 14, on ? 0xFFFFFFFF : Ui.ink, on);
            c.setText(labels[i]); c.setGravity(Gravity.CENTER); c.setPadding(Ui.dp(14), Ui.dp(9), Ui.dp(14), Ui.dp(9));
            c.setBackground(on ? Ui.round(Ui.accent, 16) : Ui.panel(Ui.glass, 16, true));
            c.setOnClickListener(v -> { v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); pick.accept(k); });
            r.addView(c, Ui.lpm(-2, -2, 0, 0, 8, 0));
        }
        return r;
    }

    View scrollRow(View inner) {
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false); hs.addView(inner); return hs;
    }

    TextView button(String s, boolean primary, View.OnClickListener l) {
        TextView b = Ui.text(a, 16, primary ? 0xFFFFFFFF : Ui.ink, true); b.setText(s); b.setGravity(Gravity.CENTER);
        b.setBackground(primary ? Ui.round(Ui.accent, 18) : Ui.panel(Ui.glass, 18, true)); b.setOnClickListener(l); Ui.press(b);
        body.addView(b, Ui.lpm(-1, Ui.dp(52), 0, 18, 0, 0));
        return b;
    }
}
