package com.zlc.kabao.nat;

import android.content.Context;
import android.graphics.Typeface;
import android.view.*;
import android.widget.*;
import java.util.*;

/** 資產: the ring, totals, repayments, this month's income and spending, the next 7 days, all accounts. */
final class HomePage {
    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout body;
    private int builtAt = -1, wsel = 0;
    private final Set<String> fold = new HashSet<>();
    private RingView ring;
    private LinearLayout pills, weekBox, groupBox;

    HomePage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a); view.setVerticalScrollBarEnabled(false); view.setOverScrollMode(View.OVER_SCROLL_IF_CONTENT_SCROLLS);
        body = Ui.col(a); body.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(120));
        view.addView(body);
    }

    void refresh(boolean intro) {
        if (builtAt != Store.version) { build(); builtAt = Store.version; }
        if (intro && ring != null) ring.playIntro();
    }

    private void build() {
        Context c = a; body.removeAllViews();
        body.addView(a.header("資產", new String[]{"eye", "gear"}, new Runnable[]{a::toggleHide, a::openSettings}));
        double[] T = Store.totals();
        // ring of asset kinds
        List<Integer> ks = new ArrayList<>();
        for (int i = 0; i < Kinds.IDS.length; i++) if (Kinds.asset(Kinds.IDS[i]) && T[3 + i] > 0) ks.add(i);
        String[] n = new String[ks.size()]; int[] col = new int[ks.size()]; double[] v = new double[ks.size()]; double sum = 0;
        for (int i = 0; i < ks.size(); i++) { n[i] = Kinds.NAMES[ks.get(i)]; col[i] = Kinds.COLORS[ks.get(i)]; v[i] = T[3 + ks.get(i)]; sum += v[i]; }
        ring = new RingView(c); ring.setData(n, col, v);
        body.addView(ring, Ui.lpm(-1, -2, 0, 4, 0, 8));
        // totals
        LinearLayout tot = Ui.row(c);
        tot.addView(totalBox("總資產", Store.money(T[0]), Ui.ink), Ui.lpw(1));
        View gap = new View(c); tot.addView(gap, Ui.lp(Ui.dp(10), 1));
        tot.addView(totalBox("總負債", Store.money(-T[1]), Ui.red), Ui.lpw(1));
        body.addView(tot, Ui.lpm(-1, -2, 0, 0, 0, 10));
        // kind pills
        HorizontalScrollView hs = new HorizontalScrollView(c); hs.setHorizontalScrollBarEnabled(false);
        pills = Ui.row(c);
        final double fs = sum <= 0 ? 1 : sum;
        for (int i = 0; i < n.length; i++) {
            final int k = i;
            TextView p = Ui.text(c, 13, Ui.ink, false);
            p.setText("● " + n[i] + " " + String.format(Locale.US, "%.1f%%", v[i] / fs * 100));
            p.setPadding(Ui.dp(12), Ui.dp(8), Ui.dp(12), Ui.dp(8));
            p.setOnClickListener(x -> ring.select(k, true));
            pills.addView(p, Ui.lpm(-2, -2, 0, 0, 8, 0));
        }
        hs.addView(pills); body.addView(hs, Ui.lpm(-1, -2, 0, 0, 0, 12));
        ring.listener = this::paintPills; paintPills(ring.selected());
        // net worth
        LinearLayout net = Ui.section(c, "淨資產", Store.cards.size() + " 張卡 / 賬戶");
        TextView nv = Ui.text(c, 28, Ui.ink, true); nv.setText(Store.money(T[2])); net.addView(nv);
        TextView nh = Ui.text(c, 12, Ui.sub, false); nh.setText("淨資產 = 總資產 − 信用卡欠款"); net.addView(nh, Ui.lpm(-2, -2, 0, 6, 0, 0));
        body.addView(net, Ui.lpm(-1, -2, 0, 0, 0, 12));
        // repayments
        List<Card> cr = new ArrayList<>(); for (Card x : Store.cards) if ("credit".equals(x.kind) && x.due > 0) cr.add(x);
        cr.sort(Comparator.comparingInt(x -> Store.daysUntil(x.due)));
        if (!cr.isEmpty()) {
            LinearLayout rep = Ui.section(c, "近期還款", "信用卡");
            for (int i = 0; i < Math.min(4, cr.size()); i++) {
                Card x = cr.get(i); int d = Store.daysUntil(x.due);
                LinearLayout r = Ui.listRow(c, Ui.swatch(c, x, 26), x.title(), (x.last4.isEmpty() ? "" : x.last4 + " · ") + "每月 " + x.due + " 號還款",
                    Store.money(x.bal), Ui.ink, d == 0 ? "今天還款" : "還有 " + d + " 天", d <= 3 ? Ui.red : d <= 7 ? 0xFFC98B2E : Ui.sub);
                r.setOnClickListener(vv -> a.openCard(x));
                rep.addView(r);
            }
            body.addView(rep, Ui.lpm(-1, -2, 0, 0, 0, 12));
        }
        // this month
        double[] M = Store.month(Store.ymNow());
        LinearLayout io = Ui.section(c, "本月收支", "查看賬單 ›");
        io.addView(ioLine("收入", Store.money(M[0]), Ui.green));
        io.addView(ioLine("支出", Store.money(M[1]), Ui.red));
        BarsView bars = new BarsView(c, true); bars.set(new double[]{M[0], M[1]}, new int[]{Ui.green, Ui.red});
        io.addView(bars, Ui.lpm(-1, Ui.dp(30), 0, 8, 0, 8)); bars.grow();
        double left = M[0] - M[1];
        TextView lt = Ui.text(c, 13, Ui.sub, false);
        lt.setText("結餘 " + Store.money(left) + (M[0] > 0 ? "　·　存下收入的 " + Math.round(Math.max(0, left) / M[0] * 100) + "%" : ""));
        io.addView(lt);
        io.setOnClickListener(x -> a.go(2));
        body.addView(io, Ui.lpm(-1, -2, 0, 0, 0, 12));
        // next 7 days
        weekBox = Ui.col(c); body.addView(weekBox, Ui.lpm(-1, -2, 0, 0, 0, 12)); drawWeek();
        // all accounts
        LinearLayout grp = Ui.section(c, "賬戶明細", Store.cards.size() + " 個");
        groupBox = Ui.col(c); grp.addView(groupBox); body.addView(grp, Ui.lpm(-1, -2, 0, 0, 0, 12)); drawGroups();
    }

    private void paintPills(int sel) {
        for (int i = 0; i < pills.getChildCount(); i++) {
            TextView p = (TextView) pills.getChildAt(i);
            boolean on = i == sel;
            p.setBackground(Ui.round(on ? Ui.glass : Ui.well, 16));
            p.setTypeface(on ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            p.setTextColor(on ? Ui.ink : Ui.sub);
        }
    }

    private View totalBox(String k, String v, int dot) {
        LinearLayout b = Ui.col(a); b.setBackground(Ui.panel(Ui.glass, 20, false)); b.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
        TextView kt = Ui.text(a, 13, Ui.sub, false); kt.setText("● " + k); kt.setTextColor(Ui.sub);
        TextView vt = Ui.line1(a, 19, dot == Ui.red ? Ui.red : Ui.ink, true); vt.setText(v);
        b.addView(kt); b.addView(vt, Ui.lpm(-1, -2, 0, 8, 0, 0));
        return b;
    }

    private View ioLine(String k, String v, int color) {
        LinearLayout r = Ui.row(a);
        TextView kt = Ui.text(a, 14, Ui.sub, false); kt.setText("● " + k);
        kt.setTextColor(Ui.sub); r.addView(kt, Ui.lpw(1));
        TextView vt = Ui.text(a, 15, color, true); vt.setText(v); r.addView(vt);
        r.setPadding(0, Ui.dp(3), 0, Ui.dp(3));
        return r;
    }

    private void drawWeek() {
        weekBox.removeAllViews();
        LinearLayout s = Ui.section(a, "未來 7 天", "● 還款　● 出賬");
        LinearLayout days = Ui.row(a);
        Calendar base = Calendar.getInstance();
        String[] wk = {"日", "一", "二", "三", "四", "五", "六"};
        List<List<Object[]>> evs = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            Calendar d = (Calendar) base.clone(); d.add(Calendar.DAY_OF_MONTH, i);
            int day = d.get(Calendar.DAY_OF_MONTH), last = Store.daysInMonth(d.get(Calendar.YEAR), d.get(Calendar.MONTH));
            List<Object[]> L = new ArrayList<>();
            for (Card c : Store.cards) { if (!"credit".equals(c.kind)) continue;
                if (c.due > 0 && Math.min(c.due, last) == day) L.add(new Object[]{c, "還款"});
                if (c.bill > 0 && Math.min(c.bill, last) == day) L.add(new Object[]{c, "出賬"}); }
            evs.add(L);
            final int k = i;
            LinearLayout b = Ui.col(a); b.setGravity(Gravity.CENTER);
            b.setPadding(0, Ui.dp(8), 0, Ui.dp(8));
            boolean on = i == wsel;
            b.setBackground(Ui.panel(on ? Ui.ink : 0x00000000, 14, true));
            TextView w = Ui.text(a, 11, on ? Ui.bg : Ui.sub, false); w.setText(i == 0 ? "今天" : "週" + wk[d.get(Calendar.DAY_OF_WEEK) - 1]);
            TextView dn = Ui.text(a, 17, on ? Ui.bg : Ui.ink, true); dn.setText(String.valueOf(day));
            LinearLayout dots = Ui.row(a); dots.setGravity(Gravity.CENTER);
            for (int j = 0; j < Math.min(3, L.size()); j++) {
                View dot = new View(a); dot.setBackground(Ui.round("還款".equals(L.get(j)[1]) ? Ui.red : 0xFF8A8A92, 3));
                dots.addView(dot, Ui.lpm(Ui.dp(5), Ui.dp(5), 1, 0, 1, 0));
            }
            b.addView(w); b.addView(dn, Ui.lpm(-2, -2, 0, 5, 0, 4)); b.addView(dots, Ui.lp(-2, Ui.dp(5)));
            b.setOnClickListener(x -> { wsel = k; b.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); drawWeek(); });
            days.addView(b, Ui.lpw(1));
        }
        s.addView(days);
        Calendar d0 = (Calendar) base.clone(); d0.add(Calendar.DAY_OF_MONTH, wsel);
        List<Object[]> sel = evs.get(wsel);
        if (sel.isEmpty()) {
            TextView h = Ui.text(a, 13, Ui.sub, false);
            h.setText((d0.get(Calendar.MONTH) + 1) + "月" + d0.get(Calendar.DAY_OF_MONTH) + "日 沒有要還款或出賬的卡");
            s.addView(h, Ui.lpm(-1, -2, 2, 12, 0, 2));
        } else for (Object[] e : sel) {
            Card c = (Card) e[0]; boolean pay = "還款".equals(e[1]);
            LinearLayout r = Ui.listRow(a, Ui.swatch(a, c, 26), c.title(), (pay ? "要還款" : "出賬單") + (c.last4.isEmpty() ? "" : " · " + c.last4), pay ? Store.money(c.bal) : null, Ui.ink, null, 0);
            r.setOnClickListener(x -> a.openCard(c));
            s.addView(r);
        }
        weekBox.addView(s);
    }

    private void drawGroups() {
        groupBox.removeAllViews();
        for (int i = 0; i < Kinds.IDS.length; i++) {
            final String k = Kinds.IDS[i];
            List<Card> L = new ArrayList<>(); double sum = 0;
            for (Card c : Store.cards) if (c.kind.equals(k)) { L.add(c); sum += c.bal; }
            if (L.isEmpty()) continue;
            boolean open = !fold.contains(k);
            LinearLayout h = Ui.row(a); h.setPadding(Ui.dp(2), Ui.dp(12), Ui.dp(2), Ui.dp(8));
            h.setBackground(Ui.panel(0x00000000, 10, true));
            TextView t = Ui.text(a, 14, Ui.sub, true); t.setText(Kinds.NAMES[i] + "  " + L.size() + (open ? " ▾" : " ▸")); h.addView(t, Ui.lpw(1));
            TextView s = Ui.text(a, 14, Ui.sub, true); s.setText(Store.money(Kinds.asset(k) ? sum : -sum)); h.addView(s);
            h.setOnClickListener(x -> { if (fold.contains(k)) fold.remove(k); else fold.add(k); drawGroups(); });
            groupBox.addView(h);
            if (open) for (Card c : L) {
                String t2 = c.kindName() + (c.isCard() && !c.last4.isEmpty() ? " · " + c.last4 : "");
                if ("credit".equals(c.kind) && c.due > 0) { int d = Store.daysUntil(c.due); Calendar dt = Calendar.getInstance(); dt.add(Calendar.DAY_OF_MONTH, d);
                    t2 = (c.last4.isEmpty() ? "" : c.last4 + " · ") + (dt.get(Calendar.MONTH) + 1) + "月" + dt.get(Calendar.DAY_OF_MONTH) + "日還款" + (c.limit > 0 ? " · 額度 " + Store.money(c.limit) : ""); }
                LinearLayout r = Ui.listRow(a, Ui.swatch(a, c, 26), c.title(), t2, c.money(), c.shown() < 0 ? Ui.red : Ui.ink, null, 0);
                r.setOnClickListener(x -> a.openCard(c));
                groupBox.addView(r);
            }
        }
    }
}
