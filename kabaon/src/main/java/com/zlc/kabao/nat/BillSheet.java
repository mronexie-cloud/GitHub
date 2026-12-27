package com.zlc.kabao.nat;

import android.app.AlertDialog;
import android.net.Uri;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Import a bank statement: read the files, check the rows, pick the card, save them as records. */
final class BillSheet {
    static final class Row { String date, kind, desc, cat; double amt; boolean on = true, dup, touched; }

    private final MainActivity a;
    private final String want;
    private Sheet sh;
    private Engine engine;
    private final List<Row> rows = new ArrayList<>();
    private final List<String> notes = new ArrayList<>();
    private String card, l4;
    private boolean matched, flip, upd;
    private TextView status;

    BillSheet(MainActivity a, String cardId) { this.a = a; this.want = cardId; }

    void start() {
        if (Store.cards.isEmpty()) { a.toast("先新增一張卡吧"); new CardForm(a, null, false).show(); return; }
        a.openFiles(new String[]{"text/*", "text/csv", "text/comma-separated-values", "application/vnd.ms-excel",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", "application/pdf", "image/*", "application/octet-stream"}, this::read);
    }

    private void read(List<Uri> uris) {
        sh = new Sheet(a, "匯入銀行賬單");
        status = Ui.text(a, 15, Ui.sub, false); status.setText("正在讀取檔案…"); status.setGravity(Gravity.CENTER);
        sh.body.addView(status, Ui.lpm(-1, -2, 0, 60, 0, 60));
        sh.onClose = () -> { if (engine != null) { engine.destroy(); engine = null; } };
        sh.show();
        engine = new Engine(a, a.hostForEngine());
        engine.read(uris, new Engine.Listener() {
            public void progress(String m) { if (status != null) status.setText(m); }
            public void done(JSONObject r) { got(r); }
        });
    }

    private void got(JSONObject r) {
        if (r == null) { sh.close(); return; }
        if (r.optBoolean("cancel")) { sh.close(); return; }
        JSONArray a1 = r.optJSONArray("rows"), n1 = r.optJSONArray("notes");
        if (a1 != null) for (int i = 0; i < a1.length(); i++) {
            JSONObject o = a1.optJSONObject(i); if (o == null) continue;
            Row x = new Row(); x.date = o.optString("date"); x.kind = o.optString("kind", "expense"); x.desc = o.optString("desc"); x.cat = o.optString("cat", "其他"); x.amt = o.optDouble("amt", 0);
            if (x.amt > 0 && x.date.length() == 10) rows.add(x);
        }
        if (n1 != null) for (int i = 0; i < n1.length(); i++) notes.add(n1.optString(i));
        l4 = r.isNull("l4") ? null : r.optString("l4", null);
        Card byL4 = null; if (l4 != null) for (Card c : Store.cards) if (l4.equals(c.last4)) { byL4 = c; break; }
        matched = byL4 != null;
        card = byL4 != null ? byL4.id : (want != null ? want : Store.cards.get(0).id);
        markDups(); draw();
    }

    private void markDups() {
        Map<String, Integer> have = new HashMap<>();
        for (Rec r : Store.recs) { if (!card.equals(r.card) || "transfer".equals(r.kind)) continue; have.merge(key(r.date, r.amt, r.kind), 1, Integer::sum); }
        for (Row x : rows) {
            String k = key(x.date, x.amt, x.kind); Integer n = have.get(k);
            if (n != null && n > 0) { x.dup = true; have.put(k, n - 1); } else x.dup = false;
            if (!x.touched) x.on = !x.dup;
        }
    }
    private String key(String d, double amt, String kind) { return card + "|" + d + "|" + String.format(Locale.US, "%.2f", amt) + "|" + kind; }

    private void draw() {
        LinearLayout b = sh.body; b.removeAllViews();
        if (rows.isEmpty()) {
            TextView e = Ui.text(a, 14, Ui.sub, false); e.setGravity(Gravity.CENTER);
            e.setText("沒有找到可以匯入的賬單。\n可以試試銀行 App 匯出的 Excel、CSV 或 PDF，或賬單頁面的截圖。");
            e.setLineSpacing(0, 1.3f); b.addView(e, Ui.lpm(-1, -2, 0, 40, 0, 10));
            for (String n : notes) { TextView t = Ui.text(a, 12, 0xFFC2410C, false); t.setText(n); b.addView(t, Ui.lpm(-1, -2, 0, 6, 0, 0)); }
            return;
        }
        int on = 0, dups = 0; double inc = 0, exp = 0;
        for (Row x : rows) { if (x.dup) dups++; if (!x.on) continue; on++; if ("income".equals(x.kind)) inc += x.amt; else exp += x.amt; }
        LinearLayout top = Ui.section(a, "找到 " + rows.size() + " 筆，已勾選 " + on + " 筆", null);
        TextView s1 = Ui.text(a, 13, Ui.sub, false);
        s1.setText("收入 " + Store.money(inc) + " · 支出 " + Store.money(exp) + (dups > 0 ? " · " + dups + " 筆可能已經記過，沒有勾選" : "")
            + (l4 != null ? "\n賬單裡的卡號尾號：" + l4 + (matched ? "，已自動選好這張卡" : "，卡包裡沒有這張卡") : ""));
        s1.setLineSpacing(0, 1.3f); top.addView(s1);
        for (String n : notes) { TextView t = Ui.text(a, 12, 0xFFC2410C, false); t.setText(n); top.addView(t, Ui.lpm(-1, -2, 0, 6, 0, 0)); }
        b.addView(top);
        sh.label("記到哪張卡或賬戶");
        LinearLayout pick = Ui.row(a);
        for (Card c : Store.cards) {
            boolean sel = c.id.equals(card);
            LinearLayout chip = Ui.row(a); chip.setPadding(Ui.dp(8), Ui.dp(7), Ui.dp(12), Ui.dp(7));
            chip.setBackground(sel ? Ui.round(Ui.accent, 16) : Ui.panel(Ui.glass, 16, true));
            chip.addView(Ui.swatch(a, c, 18));
            TextView t = Ui.text(a, 13, sel ? 0xFFFFFFFF : Ui.ink, sel); t.setText(c.bank + (c.isCard() && !c.last4.isEmpty() ? " " + c.last4 : "")); chip.addView(t, Ui.lpm(-2, -2, 7, 0, 0, 0));
            chip.setOnClickListener(v -> { card = c.id; markDups(); draw(); });
            pick.addView(chip, Ui.lpm(-2, -2, 0, 0, 8, 0));
        }
        b.addView(sh.scrollRow(pick));
        Card c = Store.card(card);
        b.addView(sw("收入和支出顛倒了", flip, v -> { flip = v; for (Row x : rows) { x.kind = "income".equals(x.kind) ? "expense" : "income"; final Row xx = x; engine.cat(x.desc, x.kind, cat -> xx.cat = cat); } markDups(); sh.body.postDelayed(this::draw, 120); }));
        b.addView(sw("同時更新「" + (c != null ? c.bank + (c.last4.isEmpty() ? "" : " " + c.last4) : "") + "」的餘額", upd, v -> { upd = v; draw(); }));
        TextView h = Ui.text(a, 12, Ui.sub, false);
        h.setText((upd ? "匯入後卡片餘額會跟著這些賬單加減。" : "預設不改餘額：舊賬單通常已經算在你填的餘額裡了。") + " 點一筆可以修改。");
        b.addView(h, Ui.lpm(-1, -2, 4, 6, 4, 0));
        LinearLayout all = Ui.row(a);
        all.addView(small("全選", v -> { for (Row x : rows) { x.on = true; x.touched = true; } draw(); }));
        all.addView(small("全不選", v -> { for (Row x : rows) { x.on = false; x.touched = true; } draw(); }), Ui.lpm(-2, -2, 8, 0, 0, 0));
        b.addView(all, Ui.lpm(-1, -2, 0, 12, 0, 8));
        LinearLayout list = Ui.section(a, null, null);
        for (int i = 0; i < Math.min(500, rows.size()); i++) {
            Row x = rows.get(i);
            TextView ck = Ui.text(a, 14, 0xFFFFFFFF, true); ck.setGravity(Gravity.CENTER); ck.setText(x.on ? "✓" : "");
            ck.setBackground(Ui.round(x.on ? Ui.accent : Ui.well, 13)); ck.setLayoutParams(Ui.lp(Ui.dp(26), Ui.dp(26)));
            ck.setOnClickListener(v -> { x.on = !x.on; x.touched = true; v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); draw(); });
            boolean in = "income".equals(x.kind);
            LinearLayout r = Ui.listRow(a, ck, x.desc.isEmpty() ? x.cat : x.desc, x.date + " · " + x.cat + (x.dup ? " · 可能已經記過" : ""),
                in ? "+" + Store.cur() + Card.fmt(x.amt) : "-" + Store.cur() + Card.fmt(x.amt), in ? Ui.green : Ui.ink, null, 0);
            r.setOnClickListener(v -> editRow(x));
            list.addView(r);
        }
        b.addView(list);
        if (rows.size() > 500) { TextView m = Ui.text(a, 12, Ui.sub, false); m.setText("只顯示前 500 筆，其餘 " + (rows.size() - 500) + " 筆也會照勾選狀態匯入。"); b.addView(m, Ui.lpm(-1, -2, 4, 8, 0, 0)); }
        sh.button("匯入 " + on + " 筆", true, v -> save());
    }

    private View sw(String s, boolean on, java.util.function.Consumer<Boolean> f) {
        LinearLayout r = Ui.row(a); r.setBackground(Ui.edged(Ui.glass, 14)); r.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(10), Ui.dp(6));
        TextView t = Ui.text(a, 14, Ui.ink, false); t.setText(s); r.addView(t, Ui.lpw(1));
        Switch w = new Switch(a); w.setChecked(on); w.setOnCheckedChangeListener((v, c) -> f.accept(c)); r.addView(w);
        r.setLayoutParams(Ui.lpm(-1, -2, 0, 10, 0, 0));
        return r;
    }

    private TextView small(String s, View.OnClickListener l) {
        TextView t = Ui.text(a, 13, Ui.ink, false); t.setText(s); t.setPadding(Ui.dp(14), Ui.dp(8), Ui.dp(14), Ui.dp(8));
        t.setBackground(Ui.panel(Ui.glass, 14, true)); t.setOnClickListener(l); return t;
    }

    private void editRow(Row x) {
        LinearLayout box = Ui.col(a); box.setPadding(Ui.dp(22), Ui.dp(4), Ui.dp(22), 0);
        EditText date = new EditText(a); date.setHint("日期 例如 2026-12-27"); date.setText(x.date); box.addView(date);
        EditText amt = new EditText(a); amt.setHint("金額"); amt.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL); amt.setText(Card.fmt(x.amt).replace(",", "")); box.addView(amt);
        EditText desc = new EditText(a); desc.setHint("說明"); desc.setText(x.desc); box.addView(desc);
        final String[] kind = {x.kind}; final String[] cat = {x.cat};
        Spinner kindSp = new Spinner(a); kindSp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, new String[]{"支出", "收入"}));
        kindSp.setSelection("income".equals(x.kind) ? 1 : 0); box.addView(kindSp);
        Spinner catSp = new Spinner(a); String[] cats = "income".equals(x.kind) ? Cats.INC : Cats.EXP;
        catSp.setAdapter(new ArrayAdapter<>(a, android.R.layout.simple_spinner_dropdown_item, cats)); catSp.setSelection(Math.max(0, Arrays.asList(cats).indexOf(x.cat))); box.addView(catSp);
        new AlertDialog.Builder(a, Ui.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle("修改這筆").setView(box)
            .setNeutralButton("刪除這筆", (d, w) -> { rows.remove(x); draw(); })
            .setNegativeButton("取消", null)
            .setPositiveButton("好", (d, w) -> {
                try { double v = Math.round(Double.parseDouble(amt.getText().toString().trim()) * 100) / 100.0; if (v > 0) x.amt = v; } catch (Exception ignored) { }
                String dd = date.getText().toString().trim(); if (dd.matches("\\d{4}-\\d{2}-\\d{2}")) x.date = dd;
                x.desc = desc.getText().toString().trim();
                String k = kindSp.getSelectedItemPosition() == 1 ? "income" : "expense";
                if (!k.equals(x.kind)) { x.kind = k; engine.cat(x.desc, k, c -> { x.cat = c; markDups(); x.on = true; draw(); }); }
                else x.cat = (String) catSp.getSelectedItem();
                x.touched = true; markDups(); x.on = true; draw();
            }).show();
    }

    private void save() {
        List<Row> on = new ArrayList<>(); for (Row x : rows) if (x.on) on.add(x);
        if (on.isEmpty()) { a.toast("沒有勾選任何一筆"); return; }
        long now = System.currentTimeMillis(); int i = 0;
        for (Row x : on) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", Store.uid() + i); o.put("ts", now + i); o.put("kind", x.kind); o.put("amt", x.amt); o.put("cat", x.cat); o.put("card", card);
                o.put("to", ""); o.put("date", x.date); o.put("note", x.desc); o.put("src", "import"); o.put("nobal", !upd);
                Rec r = new Rec(o); RecordSheet.apply(r, 1); Store.recs.add(r); i++;
            } catch (Exception ignored) { }
        }
        Store.save(); sh.close(); a.refreshPages(); a.toast("已匯入 " + on.size() + " 筆");
    }
}
