package com.zlc.kabao.nat;

import android.content.Intent;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/** 設定: look, privacy, currency, backup, sample data, clear all. */
final class SettingsSheet {
    private final MainActivity a;
    private Sheet sh;
    SettingsSheet(MainActivity a) { this.a = a; }

    void show() {
        sh = new Sheet(a, "設定");
        draw();
        sh.show();
    }

    private void draw() {
        LinearLayout b = sh.body; b.removeAllViews();
        group("外觀");
        String th = Store.set.optString("theme", "auto");
        String[] ids = {"auto", "light", "dark"};
        b.addView(Sheet.chips(a, new String[]{"跟隨手機", "淺色", "深色"}, Arrays.asList(ids).indexOf(th), i -> {
            put("theme", ids[i]); Store.save(); a.recreate();
        }));
        group("隱私");
        b.addView(toggle("隱藏金額", Store.hide(), on -> { put("hide", on); Store.save(); a.refreshPages(); }));
        b.addView(toggle("防止截圖和最近任務預覽", Store.set.optBoolean("secure", false), on -> { put("secure", on); Store.save(); a.setSecure(on); a.toast(on ? "已開啟防截圖" : "已關閉防截圖"); }));
        group("貨幣符號");
        String[] curs = {"¥", "$", "RM", "NT$", "HK$", "S$", "฿", "€"};
        b.addView(sh.scrollRow(Sheet.chips(a, curs, Arrays.asList(curs).indexOf(Store.cur()), i -> { put("cur", curs[i]); Store.save(); a.refreshPages(); draw(); })));
        group("備份");
        b.addView(item("匯出備份（存成檔案）", v -> exportFile()));
        b.addView(item("匯出備份（分享或複製）", v -> exportShare()));
        b.addView(item("匯入備份檔案", v -> a.openFile(new String[]{"application/json", "text/plain", "application/octet-stream"}, this::importUri)));
        hint("資料只存在這支手機上。換手機或刪除 App 前，記得先匯出備份。備份裡沒有完整卡號，換手機後要重新填。");
        group("銀行賬單");
        sh.body.addView(item("匯入銀行賬單（CSV、Excel、PDF、截圖）", v -> { sh.close(); a.importBill(null); }));
        group("其他");
        if (!a.getPackageName().endsWith(".preview")) b.addView(item("從舊版找回資料", v -> a.confirm("從舊版找回資料？", "會讀取舊版留在這支手機上的卡片和賬單，取代現在的資料。", "找回", () -> { sh.close(); a.moveOldData(true); })));
        b.addView(item("載入範例資料", v -> a.confirm("載入範例資料？", "現在的卡片和賬單會被範例取代。", "載入", () -> { Store.demo(); Store.save(); Faces.clear(); sh.close(); a.refreshPages(); a.toast("已載入範例"); })));
        TextView wipe = item("清除全部資料", v -> a.confirm("清除全部資料？", "所有卡片和賬單都會被刪除，不能復原。", "清除", () ->
            a.confirm("再確認一次", "真的要清除嗎？", "全部清除", () -> { Store.cards.clear(); Store.recs.clear(); a.vault.clear(); Store.save(); Faces.clear(); sh.close(); a.refreshPages(); a.toast("已清除"); })));
        wipe.setTextColor(Ui.red); b.addView(wipe);
        hint("完整卡號用手機安全晶片加密，要驗證指紋或螢幕鎖才顯示，也不會放進備份。App 不存密碼或 CVV，也不連網。");
        TextView ver = Ui.text(a, 12, Ui.sub, false); ver.setGravity(Gravity.CENTER);
        String vn = "?"; try { vn = a.getPackageManager().getPackageInfo(a.getPackageName(), 0).versionName; } catch (Exception ignored) { }
        ver.setText("卡包記賬 原生版 " + vn + " · " + Store.cards.size() + " 張卡 · " + Store.recs.size() + " 筆賬");
        b.addView(ver, Ui.lpm(-1, -2, 0, 18, 0, 0));
    }

    private void put(String k, Object v) { try { Store.set.put(k, v); } catch (Exception ignored) { } }

    private void group(String s) { TextView t = Ui.text(a, 13, Ui.sub, true); t.setText(s); sh.body.addView(t, Ui.lpm(-1, -2, 4, 18, 0, 8)); }
    private void hint(String s) { TextView t = Ui.text(a, 12, Ui.sub, false); t.setText(s); t.setLineSpacing(0, 1.25f); sh.body.addView(t, Ui.lpm(-1, -2, 4, 8, 4, 0)); }

    private TextView item(String s, View.OnClickListener l) {
        TextView t = Ui.text(a, 15, Ui.ink, false); t.setText(s); t.setPadding(Ui.dp(16), Ui.dp(15), Ui.dp(16), Ui.dp(15));
        t.setBackground(Ui.panel(Ui.glass, 14, true)); t.setOnClickListener(l);
        t.setLayoutParams(Ui.lpm(-1, -2, 0, 0, 0, 8));
        return t;
    }

    private View toggle(String s, boolean on, java.util.function.Consumer<Boolean> f) {
        LinearLayout r = Ui.row(a); r.setBackground(Ui.panel(Ui.glass, 14, false)); r.setPadding(Ui.dp(16), Ui.dp(6), Ui.dp(10), Ui.dp(6));
        TextView t = Ui.text(a, 15, Ui.ink, false); t.setText(s); r.addView(t, Ui.lpw(1));
        Switch sw = new Switch(a); sw.setChecked(on); sw.setOnCheckedChangeListener((v, c) -> f.accept(c)); r.addView(sw);
        r.setLayoutParams(Ui.lpm(-1, -2, 0, 0, 0, 8));
        return r;
    }

    // ---------- backup: same format as the web version ({app, v, at, note, data}) ----------
    static String backupText() {
        try {
            JSONObject o = new JSONObject();
            o.put("app", "kabao"); o.put("v", 1);
            o.put("at", new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US) {{ setTimeZone(TimeZone.getTimeZone("UTC")); }}.format(new Date()));
            o.put("note", "不含完整卡號"); o.put("data", new JSONObject(Store.toJson()));
            return o.toString();
        } catch (Exception e) { return "{}"; }
    }

    private void exportShare() {
        Intent i = new Intent(Intent.ACTION_SEND); i.setType("text/plain");
        i.putExtra(Intent.EXTRA_SUBJECT, "卡包記賬備份 " + RecordSheet.today()); i.putExtra(Intent.EXTRA_TEXT, backupText());
        a.startActivity(Intent.createChooser(i, "匯出備份"));
    }

    private void exportFile() {
        a.saveFile("卡包記賬備份-" + RecordSheet.today() + ".json", uri -> {
            try (OutputStream os = a.getContentResolver().openOutputStream(uri)) { os.write(backupText().getBytes(StandardCharsets.UTF_8)); a.toast("備份已存好"); }
            catch (Exception e) { a.toast("備份沒有存成功"); }
        });
    }

    private void importUri(Uri uri) {
        String txt;
        try (InputStream is = a.getContentResolver().openInputStream(uri)) {
            ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[8192]; int n; long total = 0;
            while ((n = is.read(buf)) > 0) { bo.write(buf, 0, n); total += n; if (total > 20_000_000) throw new IOException("big"); }
            txt = bo.toString("UTF-8").trim();
        } catch (Exception e) { a.toast("檔案讀不出來"); return; }
        importText(a, txt, () -> { sh.close(); a.refreshPages(); });
    }

    /** checks a backup and replaces the data after the person confirms; full numbers are never taken from a backup */
    static void importText(MainActivity a, String txt, Runnable after) {
        JSONObject d;
        try { JSONObject o = new JSONObject(txt); d = o.has("data") ? o.getJSONObject("data") : o; if (!(d.opt("cards") instanceof JSONArray)) throw new Exception(); }
        catch (Exception e) { a.toast("這不是有效的備份"); return; }
        JSONArray cs = d.optJSONArray("cards"), rs = d.optJSONArray("recs");
        a.confirm("匯入 " + cs.length() + " 張卡、" + (rs == null ? 0 : rs.length()) + " 筆賬？", "現在的資料會被取代。", "匯入", () -> {
            try {
                for (int i = 0; i < cs.length(); i++) { JSONObject c = cs.getJSONObject(i); c.remove("num"); c.remove("number"); }
                Set<String> keep = new HashSet<>(); for (int i = 0; i < cs.length(); i++) keep.add(cs.getJSONObject(i).optString("id"));
                for (Card c : Store.cards) if (!keep.contains(c.id)) { a.vault.remove(c.id); a.vault.remove("photo:" + c.id); }
                JSONObject keepSet = Store.set;
                Store.parse(d.toString());
                // keep this phone's look and privacy choices if the backup has none
                for (String k : new String[]{"theme", "secure"}) if (!Store.set.has(k) && keepSet.has(k)) Store.set.put(k, keepSet.get(k));
                Store.save(); Faces.clear(); after.run(); a.toast("匯入完成");
            } catch (Exception e) { a.toast("匯入失敗"); }
        });
    }
}
