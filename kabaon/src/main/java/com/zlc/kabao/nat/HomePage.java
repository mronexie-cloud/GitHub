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
        body = Ui.col(a); body.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(150));
        view.addView(body);
    }

    void refresh(boolean intro) {
        if (builtAt != Store.version) { build(); builtAt = Store.version; }
        if (intro && ring != null) ring.playIntro();
    }

    private void build() {
        Context c = a; body.removeAllViews();
        java.util.Calendar now = java.util.Calendar.getInstance();
        String hsub = (now.get(java.util.Calendar.MONTH) + 1) + "月" + now.get(java.util.Calendar.DAY_OF_MONTH) + "日 · " + Store.cards.size() + " 個賬戶";
        body.addView(a.header("資產", hsub, new String[]{"eye"}, new Runnable[]{a::toggleHide}));
        double[] T = Store.totals();
        // net worth first: the big figure, this month's balance, assets and debt
        double[] M0 = Store.month(Store.ymNow());
        LinearLayout net = Ui.section(c, null, null); net.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(16));
        TextView nk = Ui.text(c, 12, Ui.faint, false); nk.setText("淨資產"); nk.setLetterSpacing(0.04f); net.addView(nk);
        TextView nv = Ui.text(c, 38, Ui.ink, true); nv.setMaxLines(1); nv.setText(Store.money(T[2])); if (android.os.Build.VERSION.SDK_INT >= 26) nv.setAutoSizeTextTypeUniformWithConfiguration(20, 38, 1, android.util.TypedValue.COMPLEX_UNIT_SP); net.addView(nv, Ui.lpm(-1, -2, 0, 6, 0, 0));
        double left0 = M0[0] - M0[1];
        TextView nb = Ui.text(c, 13, left0 >= 0 ? Ui.green : Ui.red, true); nb.setText("本月結餘 " + Store.moneySigned(left0)); net.addView(nb, Ui.lpm(-2, -2, 0, 6, 0, 0));
        body.addView(net, Ui.lpm(-1, -2, 0, 0, 0, 10));
        // three tiles: assets, debt, this month's spending
        LinearLayout tot = Ui.row(c);
        tot.addView(kv2("總資產", Store.money(T[0]), Ui.ink), Ui.lpw(1));
        tot.addView(kv2("總負債", Store.money(-T[1]), Ui.red), new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(Ui.dp(10), 0, 0, 0); }});
        tot.addView(kv2("本月支出", Store.money(M0[1]), Ui.ink), new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(Ui.dp(10), 0, 0, 0); }});
        body.addView(tot, Ui.lpm(-1, -2, 0, 0, 0, 10));
        // the asset ring with its legend beside it
        List<Integer> ks = new ArrayList<>();
        for (int i = 0; i < Kinds.IDS.length; i++) if (Kinds.asset(Kinds.IDS[i]) && T[3 + i] > 0) ks.add(i);
        String[] n = new String[ks.size()]; int[] col = new int[ks.size()]; double[] v = new double[ks.size()];
        for (int i = 0; i < ks.size(); i++) { n[i] = Kinds.NAMES[ks.get(i)]; col[i] = Kinds.COLORS[ks.get(i)]; v[i] = T[3 + ks.get(i)]; }
        LinearLayout rp = Ui.row(c); rp.setBackground(Ui.edged(Ui.glass, 22)); rp.setPadding(Ui.dp(14), Ui.dp(14), Ui.dp(16), Ui.dp(14));
        ring = new RingView(c); ring.setData(n, col, v);
        rp.addView(ring);
        pills = Ui.col(c);
        for (int i = 0; i < n.length; i++) {
            final int k = i;
            LinearLayout r = Ui.row(c); r.setPadding(Ui.dp(8), Ui.dp(7), Ui.dp(8), Ui.dp(7));
            View dot = new View(c); android.graphics.drawable.GradientDrawable dd = new android.graphics.drawable.GradientDrawable(); dd.setShape(android.graphics.drawable.GradientDrawable.OVAL); dd.setColor(col[i]); dot.setBackground(dd);
            r.addView(dot, Ui.lp(Ui.dp(8), Ui.dp(8)));
            TextView nt = Ui.line1(c, 13, Ui.ink, false); nt.setText(n[i]); r.addView(nt, new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(Ui.dp(8), 0, Ui.dp(6), 0); }});
            TextView vt = Ui.text(c, 13, Ui.ink, true); vt.setSingleLine(true); vt.setText(Store.money(v[i])); vt.setGravity(Gravity.END); r.addView(vt, Ui.lp((int) Math.ceil(vt.getPaint().measureText(Store.money(v[i]))) + Ui.dp(4), -2));
            r.setOnClickListener(x -> ring.select(k, true));
            pills.addView(r);
        }
        TextView hint = Ui.text(c, 11.5f, Ui.faint, false); hint.setText(n.length > 1 ? "點圓環或名稱換一類" : ""); hint.setPadding(Ui.dp(8), Ui.dp(4), 0, 0);
        pills.addView(hint);
        rp.addView(pills, new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(Ui.dp(10), 0, 0, 0); }});
        body.addView(rp, Ui.lpm(-1, -2, 0, 0, 0, 12));
        ring.listener = this::paintPills; paintPills(ring.selected());
        // repayments
        List<Card> cr = new ArrayList<>(); for (Card x : Store.cards) if ("credit".equals(x.kind) && x.due > 0) cr.add(x);
        cr.sort(Comparator.comparingInt(x -> Store.daysUntil(x.due)));
        if (!cr.isEmpty()) {
            LinearLayout rep = Ui.section(c, "近期還款", "信用卡");
            for (int i = 0; i < Math.min(4, cr.size()); i++) {
                Card x = cr.get(i); int d = Store.daysUntil(x.due);
                LinearLayout r = Ui.listRow(c, Ui.swatch(c, x, 26), x.title(), (x.last4.isEmpty() ? "" : x.last4 + " · ") + "每月 " + x.due + " 號還款",
                    Store.money(x.bal), Ui.ink, d == 0 ? "今天還款" : "還有 " + d + " 天", d <= 3 ? Ui.red : Ui.sub);
                r.setOnClickListener(vv -> a.openCard(x));
                Ui.addRow(rep, r);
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
        for (int i = 0; i < pills.getChildCount() - 1; i++) {
            View r = pills.getChildAt(i);
            r.setBackground(i == sel ? Ui.round(Ui.well, 12) : null);
        }
    }

    private View kv2(String k, String v, int color) {
        LinearLayout b = Ui.col(a); b.setBackground(Ui.veil(22)); b.setPadding(Ui.dp(12), Ui.dp(12), Ui.dp(10), Ui.dp(12));
        TextView kt = Ui.text(a, 12, Ui.faint, false); kt.setText(k);
        TextView vt = Ui.text(a, 17, color, true); vt.setMaxLines(1); vt.setText(v); if (android.os.Build.VERSION.SDK_INT >= 26) vt.setAutoSizeTextTypeUniformWithConfiguration(10, 17, 1, android.util.TypedValue.COMPLEX_UNIT_SP); else vt.setEllipsize(android.text.TextUtils.TruncateAt.END);
        b.addView(kt); b.addView(vt, Ui.lpm(-1, -2, 0, 5, 0, 0));
        return b;
    }

    private View totalBox(String k, String v, int dot) {
        LinearLayout b = Ui.col(a); b.setBackground(Ui.edged(Ui.glass, 20)); b.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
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
            b.setBackground(on ? Ui.round(Ui.accent, 14) : Ui.panel(0x00000000, 14, true));
            TextView w = Ui.text(a, 11, on ? Ui.onAccent : Ui.sub, false); w.setText(i == 0 ? "今天" : "週" + wk[d.get(Calendar.DAY_OF_WEEK) - 1]);
            TextView dn = Ui.text(a, 17, on ? Ui.onAccent : Ui.ink, true); dn.setText(String.valueOf(day));
            LinearLayout dots = Ui.row(a); dots.setGravity(Gravity.CENTER);
            for (int j = 0; j < Math.min(3, L.size()); j++) {
                View dot = new View(a); dot.setBackground(Ui.round("還款".equals(L.get(j)[1]) ? (on ? 0xFFB23A2C : Ui.red) : (on ? Ui.onAccent : Ui.faint), 3));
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
