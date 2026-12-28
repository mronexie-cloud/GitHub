package com.zlc.kabao.nat;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.EditorInfo;
import android.widget.*;
import java.util.*;

/** 卡包: search, the category bar, the cards as a stack, and the other accounts. */
final class CardsPage {
    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout body, list;
    private String type = "all", q = "";
    private int builtAt = -1;
    private final LinearLayout seg;
    private final View ind;
    private final TextView hsub;
    private static final String[][] TYPES = {{"all", "全部"}, {"debit", "儲蓄卡"}, {"credit", "信用卡"}, {"wallet", "錢包"}, {"invest", "投資"}, {"crypto", "加密"}};

    CardsPage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a); view.setVerticalScrollBarEnabled(false);
        body = Ui.col(a); body.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(150));
        view.addView(body);
        View hdr = a.header("卡包", "", new String[]{"stack", "grid"}, new Runnable[]{() -> a.openPile(), () -> a.openWall()});
        hsub = (TextView) ((LinearLayout) ((LinearLayout) hdr).getChildAt(0)).getChildAt(1);
        body.addView(hdr);
        // search
        LinearLayout sb = Ui.row(a); sb.setBackground(Ui.veil(22)); sb.setPadding(Ui.dp(16), 0, Ui.dp(10), 0);
        sb.addView(new Icon(a, "search", Ui.faint), Ui.lp(Ui.dp(16), Ui.dp(16)));
        EditText et = new EditText(a); et.setHint("搜尋銀行、卡名、後四位"); et.setHintTextColor(Ui.faint); et.setTextColor(Ui.ink);
        et.setBackground(null); et.setSingleLine(true); et.setTextSize(15); et.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        et.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            public void onTextChanged(CharSequence s, int st, int b, int c) { }
            public void afterTextChanged(Editable s) { q = s.toString().trim(); drawList(); }
        });
        sb.addView(et, new LinearLayout.LayoutParams(0, Ui.dp(46), 1));
        body.addView(sb, Ui.lpm(-1, -2, 0, 0, 0, 12));
        // category bar with a highlight that slides to the picked one
        HorizontalScrollView hs = new HorizontalScrollView(a); hs.setHorizontalScrollBarEnabled(false);
        hs.setHorizontalFadingEdgeEnabled(true); hs.setFadingEdgeLength(Ui.dp(28)); hs.setOverScrollMode(View.OVER_SCROLL_NEVER);
        FrameLayout segBox = new FrameLayout(a);
        ind = new View(a); ind.setBackground(Ui.round(Ui.accent, 18));      // the one white capsule
        segBox.addView(ind, new FrameLayout.LayoutParams(Ui.dp(60), Ui.dp(36)));
        seg = Ui.row(a); segBox.addView(seg);
        hs.addView(segBox); body.addView(hs, Ui.lpm(-1, -2, 0, 0, 0, 14));
        list = Ui.col(a); body.addView(list);
    }

    void refresh() {
        if (builtAt != Store.version) { drawSeg(); drawList(); builtAt = Store.version; }
    }

    private void drawSeg() {
        seg.removeAllViews(); hsub.setText(Store.cards.size() + " 張卡和賬戶");
        for (String[] t : TYPES) {
            int cnt = 0; for (Card c : Store.cards) if ("all".equals(t[0]) || c.kind.equals(t[0])) cnt++;
            if (cnt == 0 && !"all".equals(t[0])) continue;
            TextView b = Ui.text(a, 14, Ui.ink, false);
            b.setText(t[1] + " " + cnt); b.setGravity(Gravity.CENTER); b.setPadding(Ui.dp(15), 0, Ui.dp(15), 0); b.setTag(t[0]); b.setTextSize(15);
            b.setBackground(Ui.outline(18));
            b.setOnClickListener(v -> pick((String) v.getTag()));
            seg.addView(b, Ui.lpm(-2, Ui.dp(36), 0, 0, 8, 0));
        }
        seg.post(() -> moveInd(false));
    }

    private void pick(String t) {
        if (t.equals(type)) return;
        type = t; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        moveInd(true); drawList();
    }

    private void moveInd(boolean anim) {
        for (int i = 0; i < seg.getChildCount(); i++) {
            TextView b = (TextView) seg.getChildAt(i); boolean on = type.equals(b.getTag());
            b.setTypeface(on ? Ui.MEDIUM : Typeface.DEFAULT); b.setTextColor(on ? Ui.onAccent : Ui.sub);
            if (!on) continue;
            final int x = b.getLeft(), w = b.getWidth();
            if (w == 0) return;
            if (!anim) { ind.setTranslationX(x); ind.getLayoutParams().width = w; ind.requestLayout(); return; }
            // slide with transform; width changes with a scale so nothing is laid out again each frame
            final float x0 = ind.getTranslationX(); final int w0 = ind.getWidth();
            ind.setPivotX(0); ind.getLayoutParams().width = w; ind.requestLayout();
            ValueAnimator va = ValueAnimator.ofFloat(0, 1); va.setDuration(320); va.setInterpolator(new android.view.animation.DecelerateInterpolator(1.6f));
            va.addUpdateListener(v -> { float f = (float) v.getAnimatedValue(); ind.setTranslationX(x0 + (x - x0) * f); ind.setScaleX((w0 + (w - w0) * f) / (float) w); });
            va.start();
        }
    }

    private boolean match(Card c) {
        if (!"all".equals(type) && !c.kind.equals(type)) return false;
        if (q.isEmpty()) return true;
        String s = (c.bank + " " + c.prod + " " + c.last4 + " " + c.note).toLowerCase(Locale.ROOT);
        return s.contains(q.toLowerCase(Locale.ROOT));
    }

    private void drawList() {
        list.removeAllViews();
        List<Card> cards = new ArrayList<>(), other = new ArrayList<>();
        for (Card c : Store.cards) if (match(c)) (c.isCard() ? cards : other).add(c);
        if (cards.isEmpty() && other.isEmpty()) {
            TextView e = Ui.text(a, 14, Ui.sub, false); e.setText("沒有符合的卡"); e.setGravity(Gravity.CENTER);
            list.addView(e, Ui.lpm(-1, -2, 0, 60, 0, 0)); return;
        }
        if (!cards.isEmpty()) {
            final int w = a.getResources().getDisplayMetrics().widthPixels - Ui.dp(32);
            final int h = Math.round(w / 1.586f), peek = Ui.dp(70);
            FrameLayout stack = new FrameLayout(a);
            final ImageView[] iv = new ImageView[cards.size()];
            for (int i = 0; i < cards.size(); i++) {
                ImageView v = new ImageView(a); iv[i] = v;
                v.setBackground(Ui.round(Kinds.skinColor(cards.get(i).skin), 18));
                FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(w, h); p.topMargin = i * peek;
                final Card c = cards.get(i);
                v.setOnClickListener(x -> a.openCard(c));
                Ui.press(v);
                v.setElevation(Ui.dp(1));
                stack.addView(v, p);
            }
            list.addView(stack, Ui.lp(-1, (cards.size() - 1) * peek + h));
            Faces.get(cards, w, false, b -> { for (int i = 0; i < b.length; i++) { iv[i].setBackground(null); iv[i].setImageBitmap(b[i]); } });
        }
        if (!other.isEmpty()) {
            LinearLayout s = Ui.section(a, "其他賬戶", other.size() + " 個");
            for (Card c : other) {
                LinearLayout r = Ui.listRow(a, Ui.swatch(a, c, 30), c.title(), c.kindName(), c.money(), Ui.ink, null, 0);
                r.setOnClickListener(x -> a.openCard(c));
                Ui.addRow(s, r);
            }
            list.addView(s, Ui.lpm(-1, -2, 0, 16, 0, 0));
        }
    }
}
