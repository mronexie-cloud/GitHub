package com.zlc.kabao.nat;

import android.app.DatePickerDialog;
import android.view.*;
import android.widget.*;
import java.util.*;

/** 記一筆: spending, income or a transfer / repayment, with a number pad. Moves card balances like the web version. */
final class RecordSheet {
    private final MainActivity a;
    private final Rec edit;
    private String kind, cat, card, to, amt = "", date;
    private Sheet sh;
    private TextView amtBox, dateBtn, lab1;
    private LinearLayout segBox, catBox, pick1Box, pick2Box, toWrap;
    private EditText note;

    RecordSheet(MainActivity a, Rec edit, String cardId) {
        this.a = a; this.edit = edit;
        if (edit != null) { kind = edit.kind; cat = edit.cat; card = edit.card; to = edit.to; amt = trim(edit.amt); date = edit.date; }
        else { kind = "expense"; cat = "餐飲"; card = cardId != null ? cardId : lastCard(); to = ""; date = today(); }
    }

    static String today() { Calendar c = Calendar.getInstance(); return String.format(Locale.US, "%04d-%02d-%02d", c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1, c.get(Calendar.DAY_OF_MONTH)); }
    private static String trim(double v) { String s = String.format(Locale.US, "%.2f", v); return s.endsWith(".00") ? s.substring(0, s.length() - 3) : s; }
    private static String lastCard() {
        Rec best = null; for (Rec r : Store.recs) if (best == null || r.ts > best.ts) best = r;
        if (best != null && Store.card(best.card) != null) return best.card;
        return Store.cards.isEmpty() ? "" : Store.cards.get(0).id;
    }

    void show() {
        sh = new Sheet(a, edit != null ? "修改這筆" : "記一筆");
        segBox = Ui.col(a); sh.body.addView(segBox); drawSeg();
        amtBox = Ui.text(a, 40, Ui.ink, true); amtBox.setGravity(Gravity.END); amtBox.setPadding(Ui.dp(8), Ui.dp(14), Ui.dp(8), Ui.dp(6));
        sh.body.addView(amtBox, Ui.lp(-1, -2));
        catBox = Ui.col(a); sh.body.addView(catBox);
        lab1 = sh.label("");
        pick1Box = Ui.col(a); sh.body.addView(pick1Box);
        toWrap = Ui.col(a); sh.body.addView(toWrap);
        TextView l2 = Ui.text(a, 13, Ui.sub, true); l2.setText("轉入哪張卡（還信用卡就選信用卡）"); toWrap.addView(l2, Ui.lpm(-1, -2, 4, 14, 0, 6));
        pick2Box = Ui.col(a); toWrap.addView(pick2Box);
        LinearLayout r = Ui.row(a);
        dateBtn = Ui.text(a, 15, Ui.ink, false); dateBtn.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12)); dateBtn.setBackground(Ui.panel(Ui.glass, 14, true));
        dateBtn.setOnClickListener(v -> pickDate());
        r.addView(dateBtn);
        note = new EditText(a); note.setHint("備註"); note.setHintTextColor(Ui.faint); note.setTextColor(Ui.ink); note.setTextSize(15); note.setSingleLine(true);
        note.setBackground(Ui.edged(Ui.glass, 14)); note.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12));
        if (edit != null) note.setText(edit.note);
        r.addView(note, new LinearLayout.LayoutParams(0, -2, 1) {{ setMargins(Ui.dp(10), 0, 0, 0); }});
        sh.body.addView(r, Ui.lpm(-1, -2, 0, 14, 0, 6));
        sh.body.addView(keypad(), Ui.lpm(-1, -2, 0, 8, 0, 0));
        if (edit != null) { TextView del = Ui.text(a, 15, Ui.red, true); del.setText("刪除這筆"); del.setGravity(Gravity.CENTER); del.setPadding(0, Ui.dp(14), 0, Ui.dp(4));
            del.setOnClickListener(v -> a.confirm("刪除這筆記錄？", "卡片餘額會跟著改回來。", "刪除", () -> { apply(edit, -1); Store.recs.remove(edit); Store.save(); sh.close(); a.refreshPages(); a.toast("已刪除"); }));
            sh.body.addView(del); }
        drawAll();
        sh.show();
    }

    private void drawAll() {
        amtBox.setText(amt.isEmpty() ? "0" : amt); amtBox.setTextColor("income".equals(kind) ? Ui.green : Ui.ink);
        dateBtn.setText(date.equals(today()) ? "今天" : date.substring(5).replace('-', '/'));
        drawCats();
        lab1.setText("transfer".equals(kind) ? "從哪張卡轉出" : "income".equals(kind) ? "存入哪張卡或賬戶" : "用哪張卡或賬戶");
        drawPick(pick1Box, true);
        toWrap.setVisibility("transfer".equals(kind) ? View.VISIBLE : View.GONE);
        drawPick(pick2Box, false);
    }

    private void drawSeg() {
        segBox.removeAllViews();
        String[] ids = {"expense", "income", "transfer"}, nm = {"支出", "收入", "轉賬 / 還款"};
        int sel = Arrays.asList(ids).indexOf(kind);
        segBox.addView(Sheet.chips(a, nm, sel, i -> {
            kind = ids[i]; cat = "income".equals(kind) ? "工資" : "expense".equals(kind) ? "餐飲" : "";
            if ("transfer".equals(kind) && (to == null || to.isEmpty())) for (Card c : Store.cards) if (!c.id.equals(card)) { to = c.id; break; }
            drawSeg(); drawAll();
        }));
    }

    private void drawCats() {
        catBox.removeAllViews();
        if ("transfer".equals(kind)) return;
        String[] L = "income".equals(kind) ? Cats.INC : Cats.EXP;
        GridLayout g = new GridLayout(a); g.setColumnCount(5);
        int cw = (a.getResources().getDisplayMetrics().widthPixels - Ui.dp(36)) / 5;
        for (String n : L) {
            boolean on = n.equals(cat);
            LinearLayout b = Ui.col(a); b.setGravity(Gravity.CENTER); b.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
            TextView dot = Ui.text(a, 15, on ? 0xFFFFFFFF : Cats.color(kind, n), true); dot.setText(n.substring(0, 1)); dot.setGravity(Gravity.CENTER);
            int col = Cats.color(kind, n);
            android.graphics.drawable.GradientDrawable dg = new android.graphics.drawable.GradientDrawable(); dg.setShape(android.graphics.drawable.GradientDrawable.OVAL); dg.setColor(on ? col : (col & 0x00FFFFFF) | 0x33000000); dot.setBackground(dg);
            TextView t = Ui.text(a, 12, on ? Ui.ink : Ui.sub, on); t.setText(n);
            b.addView(dot, Ui.lp(Ui.dp(40), Ui.dp(40))); b.addView(t, Ui.lpm(-2, -2, 0, 5, 0, 0));
            b.setOnClickListener(v -> { cat = n; v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); drawCats(); });
            g.addView(b, new GridLayout.LayoutParams() {{ width = cw; }});
        }
        catBox.addView(g, Ui.lpm(-1, -2, 0, 6, 0, 0));
    }

    private void drawPick(LinearLayout box, boolean first) {
        box.removeAllViews();
        LinearLayout r = Ui.row(a);
        String sel = first ? card : to;
        for (Card c : Store.cards) {
            boolean on = c.id.equals(sel);
            LinearLayout chip = Ui.row(a); chip.setPadding(Ui.dp(8), Ui.dp(7), Ui.dp(12), Ui.dp(7));
            chip.setBackground(on ? Ui.round(Ui.accent, 16) : Ui.panel(Ui.glass, 16, true));
            View sw = Ui.swatch(a, c, 18); chip.addView(sw);
            TextView t = Ui.text(a, 13, on ? 0xFFFFFFFF : Ui.ink, on); t.setText(c.bank + (c.isCard() && !c.last4.isEmpty() ? " " + c.last4 : ""));
            chip.addView(t, Ui.lpm(-2, -2, 7, 0, 0, 0));
            chip.setOnClickListener(v -> { if (first) card = c.id; else to = c.id; v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); drawPick(box, first); });
            r.addView(chip, Ui.lpm(-2, -2, 0, 0, 8, 0));
        }
        box.addView(sh.scrollRow(r));
    }

    private View keypad() {
        String[] K = {"1", "2", "3", "⌫", "4", "5", "6", "C", "7", "8", "9", "完成", ".", "0", "00"};
        GridLayout g = new GridLayout(a); g.setColumnCount(4);
        int cw = (a.getResources().getDisplayMetrics().widthPixels - Ui.dp(36)) / 4;
        for (String k : K) {
            TextView b = Ui.text(a, "完成".equals(k) ? 17 : 21, "完成".equals(k) ? 0xFFFFFFFF : Ui.ink, true); b.setText(k); b.setGravity(Gravity.CENTER);
            b.setBackground("完成".equals(k) ? Ui.round(Ui.accent, 14) : Ui.panel(Ui.glass, 14, true));
            GridLayout.LayoutParams p = new GridLayout.LayoutParams(); p.width = cw - Ui.dp(8); p.height = Ui.dp(52); p.setMargins(Ui.dp(4), Ui.dp(4), Ui.dp(4), Ui.dp(4));
            if ("完成".equals(k)) { p.rowSpec = GridLayout.spec(GridLayout.UNDEFINED, 2); p.height = Ui.dp(112); }
            b.setOnClickListener(v -> key(k, v));
            g.addView(b, p);
        }
        return g;
    }

    private void key(String k, View v) {
        if ("完成".equals(k)) { save(); return; }
        v.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
        String s = amt;
        switch (k) {
            case "⌫": s = s.isEmpty() ? s : s.substring(0, s.length() - 1); break;
            case "C": s = ""; break;
            case ".": if (!s.contains(".")) s = (s.isEmpty() ? "0" : s) + "."; break;
            default:
                if (s.contains(".") && s.split("\\.", -1)[1].length() >= 2) return;
                if ("0".equals(s)) s = "";
                if (s.replace(".", "").length() >= 10) return;
                s += k;
        }
        amt = s; amtBox.setText(amt.isEmpty() ? "0" : amt);
    }

    private void pickDate() {
        String[] p = date.split("-");
        new DatePickerDialog(a, (dp, y, m, d) -> { date = String.format(Locale.US, "%04d-%02d-%02d", y, m + 1, d); drawAll(); },
            Integer.parseInt(p[0]), Integer.parseInt(p[1]) - 1, Integer.parseInt(p[2])).show();
    }

    /** move card balances for a record (sign +1 to add, -1 to undo) */
    static void apply(Rec r, int sign) {
        if (r.raw.optBoolean("nobal", false)) return;
        Card f = Store.card(r.card), t = Store.card(r.to); double x = r.amt * sign;
        if ("expense".equals(r.kind)) add(f, f != null && "credit".equals(f.kind) ? x : -x);
        else if ("income".equals(r.kind)) add(f, f != null && "credit".equals(f.kind) ? -x : x);
        else { add(f, f != null && "credit".equals(f.kind) ? x : -x); add(t, t != null && "credit".equals(t.kind) ? -x : x); }
    }
    private static void add(Card c, double v) { if (c != null) c.bal = Math.round((c.bal + v) * 100) / 100.0; }

    private void save() {
        double v; try { v = Math.round(Double.parseDouble(amt) * 100) / 100.0; } catch (Exception e) { v = 0; }
        if (!(v > 0)) { a.toast("請輸入金額"); return; }
        if (card == null || card.isEmpty()) { a.toast("請選一張卡"); return; }
        if ("transfer".equals(kind)) { if (to == null || to.isEmpty()) { a.toast("請選轉入的卡"); return; } if (to.equals(card)) { a.toast("轉出和轉入不能是同一張卡"); return; } }
        Rec r;
        if (edit != null) { apply(edit, -1); r = edit; }
        else { try { r = new Rec(new org.json.JSONObject()); } catch (Exception e) { return; } r.id = Store.uid(); r.ts = System.currentTimeMillis(); Store.recs.add(r); }
        r.kind = kind; r.amt = v; r.card = card; r.date = date; r.note = note.getText().toString().trim();
        if ("transfer".equals(kind)) { Card t = Store.card(to); r.to = to; r.cat = t != null && "credit".equals(t.kind) ? "還款" : "轉賬"; } else { r.to = ""; r.cat = cat; }
        apply(r, 1); Store.save();
        sh.close(); a.refreshPages(); a.toast("記好了");
        amtBox.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }
}
