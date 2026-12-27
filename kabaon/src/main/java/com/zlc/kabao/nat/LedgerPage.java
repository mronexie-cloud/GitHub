package com.zlc.kabao.nat;

import android.view.*;
import android.widget.*;
import java.util.*;

/** 記賬: month switcher, income / spending / balance, a bar per day, and the records by day. */
final class LedgerPage {
    final ScrollView view;
    private final MainActivity a;
    private final LinearLayout body;
    private int builtAt = -1;
    private String month = Store.ymNow();
    private int daySel = -1;

    LedgerPage(MainActivity a) {
        this.a = a;
        view = new ScrollView(a); view.setVerticalScrollBarEnabled(false);
        body = Ui.col(a); body.setPadding(Ui.dp(16), 0, Ui.dp(16), Ui.dp(150));
        view.addView(body);
    }

    void refresh() { if (builtAt != Store.version) { build(); builtAt = Store.version; } }

    private void moveMonth(int n) {
        String[] p = month.split("-"); Calendar c = Calendar.getInstance(); c.clear();
        c.set(Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1 + n, 1);
        month = String.format(Locale.US, "%04d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1);
        daySel = -1; view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); build();
    }

    private void build() {
        body.removeAllViews();
        body.addView(a.header("記賬", new String[0], new Runnable[0]));
        String[] p = month.split("-"); int y = Integer.parseInt(p[0]), m = Integer.parseInt(p[1]);
        // month switcher
        LinearLayout ms = Ui.row(a); ms.setGravity(Gravity.CENTER);
        Icon l = new Icon(a, "left", Ui.ink), r = new Icon(a, "right", Ui.ink);
        l.setBackground(Ui.edged(Ui.well, 20)); r.setBackground(Ui.edged(Ui.well, 20));
        l.setPadding(Ui.dp(9), Ui.dp(9), Ui.dp(9), Ui.dp(9)); r.setPadding(Ui.dp(9), Ui.dp(9), Ui.dp(9), Ui.dp(9));
        l.setOnClickListener(v -> moveMonth(-1)); r.setOnClickListener(v -> moveMonth(1));
        TextView mt = Ui.text(a, 17, Ui.ink, true); mt.setText(y + "年" + m + "月"); mt.setGravity(Gravity.CENTER);
        ms.addView(l, Ui.lp(Ui.dp(40), Ui.dp(40))); ms.addView(mt, Ui.lpw(1)); ms.addView(r, Ui.lp(Ui.dp(40), Ui.dp(40)));
        body.addView(ms, Ui.lpm(-1, -2, 0, 0, 0, 12));
        // summary
        double[] M = Store.month(month);
        LinearLayout sum = Ui.row(a); sum.setBackground(Ui.edged(Ui.glass, 22)); sum.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
        sum.addView(stat("收入", Store.money(M[0]), Ui.green), Ui.lpw(1));
        sum.addView(stat("支出", Store.money(M[1]), Ui.red), Ui.lpw(1));
        sum.addView(stat("結餘", Store.money(M[0] - M[1]), Ui.ink), Ui.lpw(1));
        body.addView(sum, Ui.lpm(-1, -2, 0, 0, 0, 12));
        // spending per day
        int days = Store.daysInMonth(y, m - 1);
        double[] per = new double[days];
        List<Rec> L = new ArrayList<>();
        for (Rec x : Store.recs) if (x.date != null && x.date.startsWith(month)) {
            L.add(x);
            if ("expense".equals(x.kind)) { try { int d = Integer.parseInt(x.date.substring(8, 10)); if (d >= 1 && d <= days) per[d - 1] += x.amt; } catch (Exception ignored) { } }
        }
        LinearLayout chart = Ui.section(a, "每日支出", daySel >= 0 ? (m + "月" + (daySel + 1) + "日 " + Store.money(per[daySel])) : "點一天看金額");
        BarsView bars = new BarsView(a, false); bars.set(per, new int[]{Ui.red});
        bars.select(daySel);
        if (daySel < 0) { int mi = -1; double mv = 0; for (int i = 0; i < per.length; i++) if (per[i] > mv) { mv = per[i]; mi = i; }
            if (mi >= 0) ((TextView) ((LinearLayout) chart.getChildAt(0)).getChildAt(1)).setText("最多 " + m + "月" + (mi + 1) + "日 " + Store.money(mv)); }
        bars.tap = i -> { daySel = daySel == i ? -1 : i; bars.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); build(); };
        chart.addView(bars, Ui.lp(-1, Ui.dp(90)));
        body.addView(chart, Ui.lpm(-1, -2, 0, 0, 0, 12));
        if (builtAt != Store.version || daySel < 0) bars.grow();
        // records by day
        L.sort((x1, x2) -> { int c = x2.date.compareTo(x1.date); return c != 0 ? c : Long.compare(x2.ts, x1.ts); });
        if (L.isEmpty()) {
            TextView e = Ui.text(a, 14, Ui.sub, false); e.setText("這個月還沒有記錄"); e.setGravity(Gravity.CENTER);
            body.addView(e, Ui.lpm(-1, -2, 0, 40, 0, 0)); return;
        }
        String day = null; LinearLayout s = null;
        for (Rec x : L) {
            if (daySel >= 0 && !x.date.endsWith(String.format(Locale.US, "-%02d", daySel + 1))) continue;
            if (!x.date.equals(day)) {
                day = x.date;
                s = Ui.section(a, Integer.parseInt(day.substring(5, 7)) + "月" + Integer.parseInt(day.substring(8, 10)) + "日", null);
                body.addView(s, Ui.lpm(-1, -2, 0, 0, 0, 10));
            }
            Card c = Store.card(x.card), to = Store.card(x.to);
            String t1 = "transfer".equals(x.kind) ? (to != null && "credit".equals(to.kind) ? "還款" : "轉賬") : x.cat;
            String t2 = (c != null ? c.bank + (c.last4.isEmpty() ? "" : " " + c.last4) : "") + (to != null ? " → " + to.bank : "") + (x.note.isEmpty() ? "" : " · " + x.note);
            double v = "income".equals(x.kind) ? x.amt : "expense".equals(x.kind) ? -x.amt : 0;
            String amt = "transfer".equals(x.kind) ? Store.money(x.amt) : Store.moneySigned(v);
            TextView dot = new TextView(a); android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable(); dg.setShape(android.graphics.drawable.GradientDrawable.OVAL); dg.setColor(Cats.color(x.kind, x.cat)); dot.setBackground(dg);
            dot.setText(t1.isEmpty() ? "" : t1.substring(0, 1)); dot.setTextColor(0xFFFFFFFF); dot.setGravity(Gravity.CENTER); dot.setTextSize(13);
            dot.setLayoutParams(Ui.lp(Ui.dp(34), Ui.dp(34)));
            LinearLayout row = Ui.listRow(a, dot, t1, t2, amt, v > 0 ? Ui.green : Ui.ink, null, 0);
            final Rec rec = x; row.setOnClickListener(vv -> a.openRecord(rec, null));
            s.addView(row);
        }
    }

    private View stat(String k, String v, int color) {
        LinearLayout b = Ui.col(a);
        TextView kt = Ui.text(a, 12, Ui.sub, false); kt.setText(k);
        TextView vt = Ui.line1(a, 15, color, true); vt.setText(v);
        b.addView(kt); b.addView(vt, Ui.lpm(-1, -2, 0, 6, 0, 0));
        return b;
    }
}
