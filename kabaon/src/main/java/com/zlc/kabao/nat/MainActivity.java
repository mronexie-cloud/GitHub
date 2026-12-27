package com.zlc.kabao.nat;

import android.app.Activity;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.os.Bundle;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.*;
import android.widget.*;
import java.util.List;

/** Test build: the card pile and the card wall, native, with sample cards. */
public class MainActivity extends Activity {
    private List<Card> cards;
    private FrameLayout stage;
    private CardPileView pile;
    private CardWallView wall;
    private TextView title, sub, meterText;
    private Button toggle;
    private Meter meter;
    private View detail;
    private boolean dark;
    private int ink, subInk, bg;

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        useHighestRefreshRate();
        dark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        ink = dark ? 0xFFF2F2F2 : 0xFF1C1C1E; subInk = dark ? 0x99F2F2F2 : 0x8A1C1C1E; bg = dark ? 0xFF0B0B0D : 0xFFF6F6F4;
        cards = Card.demo();

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(bg);
        stage = new FrameLayout(this);
        root.addView(stage, new FrameLayout.LayoutParams(-1, -1));

        pile = new CardPileView(this, cards); pile.setId(1);
        wall = new CardWallView(this, cards); wall.setId(2);
        pile.listener = new CardPileView.Listener() {
            public void onCenter(int i) { Card c = cards.get(i); title.setText(c.title()); sub.setText(c.kindName() + (c.last4.isEmpty() ? "" : " · " + c.last4) + " · " + c.money()); }
            public void onOpen(int i) { openDetail(i); }
        };
        wall.listener = this::openDetail;
        stage.addView(pile, new FrameLayout.LayoutParams(-1, -1));

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.VERTICAL);
        title = text(20, ink, true); sub = text(14, subInk, false);
        head.addView(title); head.addView(sub);
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP);
        hp.setMargins(dp(20), dp(16), dp(110), 0);
        root.addView(head, hp);

        toggle = new Button(this);
        toggle.setAllCaps(false); toggle.setText("卡片牆"); toggle.setTextColor(ink); toggle.setTextSize(14);
        GradientDrawable pill = new GradientDrawable(); pill.setCornerRadius(dp(22)); pill.setColor(dark ? 0xFF1E1E22 : 0xFFFFFFFF);
        toggle.setBackground(pill); toggle.setStateListAnimator(null); toggle.setElevation(dp(2));
        toggle.setOnClickListener(v -> switchView());
        FrameLayout.LayoutParams tp = new FrameLayout.LayoutParams(dp(92), dp(44), Gravity.TOP | Gravity.END);
        tp.setMargins(0, dp(16), dp(16), 0);
        root.addView(toggle, tp);

        meterText = text(12, subInk, false);
        meterText.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        mp.setMargins(0, 0, 0, dp(18));
        root.addView(meterText, mp);
        meter = new Meter(meterText, getWindowManager().getDefaultDisplay());
        meter.show();
        meterText.setOnClickListener(v -> meter.reset());

        setContentView(root);
    }

    @Override protected void onResume() { super.onResume(); meter.start(); }
    @Override protected void onPause() { meter.stop(); super.onPause(); }

    private void switchView() {
        boolean toWall = pile.getParent() != null;
        View in = toWall ? wall : pile, out = toWall ? pile : wall;
        if (in.getParent() == null) stage.addView(in, new FrameLayout.LayoutParams(-1, -1));
        in.setAlpha(0f); in.setScaleX(0.96f); in.setScaleY(0.96f);
        in.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(260).withLayer().start();
        out.animate().alpha(0f).setDuration(180).withLayer().withEndAction(() -> { stage.removeView(out); out.setAlpha(1f); }).start();
        toggle.setText(toWall ? "卡堆" : "卡片牆");
        title.animate().alpha(toWall ? 0f : 1f).setDuration(180).start();
        sub.animate().alpha(toWall ? 0f : 1f).setDuration(180).start();
        meter.reset();
    }

    private void openDetail(int i) {
        if (detail != null) return;
        Card c = cards.get(i);
        FrameLayout d = new FrameLayout(this);
        d.setBackgroundColor(bg);
        d.setClickable(true);
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(dp(20), dp(70), dp(20), dp(20));
        ImageView face = new ImageView(this);
        int w = getResources().getDisplayMetrics().widthPixels - dp(40);
        face.setImageBitmap(CardFace.render(c, w, false));
        col.addView(face, new LinearLayout.LayoutParams(-1, -2));
        TextView t = text(22, ink, true); t.setText(c.title()); t.setPadding(0, dp(24), 0, dp(4));
        TextView s = text(15, subInk, false); s.setText(c.kindName() + (c.last4.isEmpty() ? "" : " · 尾號 " + c.last4));
        TextView m = text(30, ink, true); m.setText(c.money()); m.setPadding(0, dp(14), 0, 0);
        TextView note = text(13, subInk, false); note.setText("這是試用版的示範卡，完整功能會在下一步加上。"); note.setPadding(0, dp(18), 0, 0);
        col.addView(t); col.addView(s); col.addView(m); col.addView(note);
        d.addView(col);
        Button back = new Button(this); back.setText("返回"); back.setAllCaps(false); back.setTextColor(ink);
        GradientDrawable pill = new GradientDrawable(); pill.setCornerRadius(dp(22)); pill.setColor(dark ? 0xFF1E1E22 : 0xFFFFFFFF);
        back.setBackground(pill); back.setStateListAnimator(null);
        back.setOnClickListener(v -> closeDetail());
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(dp(88), dp(44), Gravity.TOP | Gravity.START);
        bp.setMargins(dp(16), dp(14), 0, 0);
        d.addView(back, bp);
        ((FrameLayout) getWindow().getDecorView().findViewById(android.R.id.content)).addView(d, new FrameLayout.LayoutParams(-1, -1));
        d.setTranslationY(dp(40)); d.setAlpha(0f);
        d.animate().translationY(0).alpha(1f).setDuration(260).withLayer().start();
        detail = d;
    }

    private void closeDetail() {
        View d = detail; if (d == null) return; detail = null;
        d.animate().translationY(dp(40)).alpha(0f).setDuration(200).withLayer().withEndAction(() -> ((ViewGroup) d.getParent()).removeView(d)).start();
    }

    @Override public void onBackPressed() { if (detail != null) closeDetail(); else super.onBackPressed(); }

    private TextView text(float sp, int color, boolean bold) {
        TextView t = new TextView(this);
        t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        t.setSingleLine(true); t.setEllipsize(TextUtils.TruncateAt.END);
        return t;
    }

    private int dp(float v) { return Math.round(v * getResources().getDisplayMetrics().density); }

    /** ask for the screen's fastest refresh rate (90 / 120 Hz where the phone has it) */
    private void useHighestRefreshRate() {
        try {
            Display d = getWindowManager().getDefaultDisplay();
            Display.Mode cur = d.getMode(), best = cur;
            for (Display.Mode m : d.getSupportedModes())
                if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight() && m.getRefreshRate() > best.getRefreshRate()) best = m;
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = best.getModeId();
            lp.preferredRefreshRate = best.getRefreshRate();
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
    }
}
