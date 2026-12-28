package com.zlc.kabao.nat;

import android.graphics.Bitmap;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;

/** Add or edit a card (bank cards) or another account (e-wallet, investment, crypto). */
final class CardForm {
    static final String[] BANKS = {"中國銀行", "工商銀行", "建設銀行", "農業銀行", "交通銀行", "招商銀行", "郵儲銀行", "中信銀行", "光大銀行", "民生銀行", "興業銀行", "浦發銀行",
        "廣發銀行", "平安銀行", "華夏銀行", "北京銀行", "上海銀行", "匯豐", "渣打", "花旗", "星展"};
    static final String[] BANK_SKIN = {"red", "red", "blue", "green", "navy", "red", "green", "red", "purple", "teal", "navy", "navy", "red", "orange", "red", "red", "blue", "silver", "teal", "blue", "black"};
    static final String[] WALLETS = {"支付寶", "微信支付", "雲閃付", "PayPal", "Apple Pay", "Google Pay", "PayMe", "八達通", "Touch 'n Go", "GrabPay", "Boost", "ShopeePay"};
    static final String[] INVESTS = {"華泰證券", "中信證券", "東方財富", "富途牛牛", "老虎證券", "盈透證券", "長橋證券", "基金", "保險儲蓄"};
    static final String[] CRYPTOS = {"幣安 Binance", "歐易 OKX", "Bybit", "Bitget", "Gate", "火幣 HTX", "Coinbase", "Kraken", "冷錢包 / 硬體錢包"};
    static final String[] NETS = {"UnionPay", "VISA", "Mastercard", "AMEX", "JCB", ""};
    static final String[] SKINS = {"red", "gold", "black", "diamond", "silver", "pearl", "green", "teal", "blue", "navy", "purple", "rose", "orange", "sun", "sky", "titan", "ink", "night"};

    private final MainActivity a;
    private final Card edit;
    private final boolean acct;
    private String kind, skin, net;
    private Sheet sh;
    private EditText fBank, fProd, fLast4, fBal, fLimit, fBill, fDue, fNote, fNum;
    private ImageView preview;
    private LinearLayout kindBox, skinBox, netBox, creditBox, provBox;
    private boolean numDel;
    private String photoUrl;        // new photo picked in this form (data URL), "" = remove, null = unchanged
    private Bitmap photoBmp;
    private TextView photoBtn, photoDel;
    private final CardVault vault;

    CardForm(MainActivity a, Card edit, boolean acct) {
        this.a = a; this.edit = edit; this.acct = edit != null ? !edit.isCard() : acct;
        vault = new CardVault(a);
        kind = edit != null ? edit.kind : (this.acct ? "wallet" : "debit");
        skin = edit != null ? edit.skin : (this.acct ? "sky" : "black");
        net = edit != null ? edit.net : (this.acct ? "" : "UnionPay");
    }

    void show() {
        sh = new Sheet(a, edit != null ? (acct ? "編輯賬戶" : "編輯卡片") : (acct ? "新增其他賬戶" : "新增卡片"));
        if (!acct) { preview = new ImageView(a); sh.body.addView(preview, Ui.lpm(-1, -2, 0, 4, 0, 6)); }
        sh.label("類型");
        kindBox = Ui.col(a); sh.body.addView(kindBox); drawKinds();
        sh.label(acct ? "名稱" : "銀行");
        fBank = sh.field(acct ? "例如：支付寶" : "例如：招商銀行", 0, edit != null ? edit.bank : "");
        provBox = Ui.col(a); sh.body.addView(provBox, Ui.lpm(-1, -2, 0, 8, 0, 0)); drawProviders();
        sh.label(acct ? "說明" : "卡名");
        fProd = sh.field(acct ? "例如：餘額寶、長期投資" : "例如：鑽石卡、工資卡", 0, edit != null ? edit.prod : "");
        if (!acct) {
            sh.label("卡號後四位");
            fLast4 = sh.field("例如：8821", InputType.TYPE_CLASS_NUMBER, edit != null ? edit.last4 : "");
            fLast4.setFilters(new InputFilter[]{new InputFilter.LengthFilter(4)});
        }
        sh.label("餘額" + (acct ? "" : "（信用卡填欠款）"));
        fBal = sh.field("0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, edit != null && edit.bal != 0 ? trim(edit.bal) : "");
        creditBox = Ui.col(a); sh.body.addView(creditBox);
        if (!acct) {
            TextView l1 = label(creditBox, "信用額度"); fLimit = field(creditBox, "0.00", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL, edit != null && edit.limit > 0 ? trim(edit.limit) : "");
            LinearLayout days = Ui.row(a);
            LinearLayout c1 = Ui.col(a), c2 = Ui.col(a);
            label(c1, "出賬日（每月幾號）"); fBill = field(c1, "1-31", InputType.TYPE_CLASS_NUMBER, edit != null && edit.bill > 0 ? "" + edit.bill : "");
            label(c2, "還款日（每月幾號）"); fDue = field(c2, "1-31", InputType.TYPE_CLASS_NUMBER, edit != null && edit.due > 0 ? "" + edit.due : "");
            days.addView(c1, Ui.lpw(1)); View g = new View(a); days.addView(g, Ui.lp(Ui.dp(10), 1)); days.addView(c2, Ui.lpw(1));
            creditBox.addView(days);
            sh.label("卡組織");
            netBox = Ui.col(a); sh.body.addView(netBox); drawNets();
        }
        if (!acct) {
            sh.label("卡面照片（可不放，加密保存，不會進備份）");
            LinearLayout pr = Ui.row(a);
            photoBtn = Ui.text(a, 14, Ui.ink, true); photoBtn.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11)); photoBtn.setBackground(Ui.panel(Ui.glass, 14, true));
            photoBtn.setOnClickListener(v -> a.openFile(new String[]{"image/*"}, this::pickPhoto));
            photoDel = Ui.text(a, 14, Ui.red, true); photoDel.setText("移除照片"); photoDel.setPadding(Ui.dp(14), Ui.dp(11), Ui.dp(14), Ui.dp(11));
            photoDel.setOnClickListener(v -> { photoUrl = ""; photoBmp = null; drawPhotoRow(); updatePreview(); });
            pr.addView(photoBtn); pr.addView(photoDel, Ui.lpm(-2, -2, 8, 0, 0, 0));
            sh.body.addView(pr);
            if (edit != null && edit.hasPhoto) photoBmp = Faces.photo(edit);
            drawPhotoRow();
        }
        sh.label(acct ? "顏色" : "卡面顏色");
        skinBox = Ui.col(a); sh.body.addView(skinBox); drawSkins();
        if (!acct) {
            sh.label("完整卡號（加密保存，可不填）");
            boolean has = edit != null && vault.has(edit.id);
            if (has) {
                LinearLayout r = Ui.row(a);
                TextView t = Ui.text(a, 14, Ui.ink, false); t.setText("已加密保存 · 尾號 " + edit.last4); r.addView(t, Ui.lpw(1));
                TextView del = Ui.text(a, 14, Ui.red, true); del.setText("刪除"); del.setPadding(Ui.dp(10), Ui.dp(8), Ui.dp(10), Ui.dp(8));
                del.setOnClickListener(v -> a.confirm("刪除這張卡的完整卡號？", "後四位和其他資料會保留。", "刪除", () -> { numDel = true; t.setText("儲存後會刪除完整卡號"); del.setVisibility(View.GONE); }));
                r.addView(del);
                r.setBackground(Ui.edged(Ui.glass, 14)); r.setPadding(Ui.dp(14), Ui.dp(6), Ui.dp(6), Ui.dp(6));
                sh.body.addView(r);
            } else {
                fNum = sh.field("12 到 19 位數字", InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD, "");
                fNum.setFilters(new InputFilter[]{new InputFilter.LengthFilter(23)});
            }
        }
        sh.label("備註");
        fNote = sh.field(acct ? "例如：用途、在哪個 App" : "例如：開戶網點、用途（不要寫完整卡號）", 0, edit != null ? edit.note : "");
        sh.button("儲存", true, v -> save());
        if (edit != null) sh.button(acct ? "刪除這個賬戶" : "刪除這張卡", false, v -> a.confirm(acct ? "刪除這個賬戶？" : "刪除這張卡？", "相關的賬單記錄會保留。", "刪除", () -> {
            Store.cards.remove(edit); vault.remove(edit.id); vault.remove("photo:" + edit.id); Store.save(); sh.close(); a.closeAllLayers(); a.refreshPages(); a.toast("已刪除");
        })).setTextColor(Ui.red);
        TextWatcher tw = new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int st, int c, int af) { }
            public void onTextChanged(CharSequence s, int st, int b, int c) { }
            public void afterTextChanged(Editable s) { updatePreview(); }
        };
        fBank.addTextChangedListener(tw); fProd.addTextChangedListener(tw); if (fLast4 != null) fLast4.addTextChangedListener(tw);
        updateCredit(); updatePreview();
        sh.show();
    }

    private static String trim(double v) { String s = String.format(Locale.US, "%.2f", v); return s.endsWith(".00") ? s.substring(0, s.length() - 3) : s; }
    private TextView label(LinearLayout p, String s) { TextView t = Ui.text(a, 13, Ui.sub, true); t.setText(s); p.addView(t, Ui.lpm(-1, -2, 4, 14, 0, 6)); return t; }
    private EditText field(LinearLayout p, String hint, int type, String v) {
        EditText e = new EditText(a); e.setHint(hint); e.setHintTextColor(Ui.faint); e.setTextColor(Ui.ink); e.setTextSize(16);
        e.setBackground(Ui.edged(Ui.glass, 14)); e.setPadding(Ui.dp(14), Ui.dp(12), Ui.dp(14), Ui.dp(12)); e.setSingleLine(true); e.setInputType(type); e.setText(v);
        p.addView(e, Ui.lp(-1, -2)); return e;
    }

    private void drawKinds() {
        kindBox.removeAllViews();
        String[] ids = acct ? new String[]{"wallet", "invest", "crypto"} : new String[]{"debit", "credit"};
        String[] names = new String[ids.length]; int sel = 0;
        for (int i = 0; i < ids.length; i++) { names[i] = Kinds.name(ids[i]); if (ids[i].equals(kind)) sel = i; }
        kindBox.addView(Sheet.chips(a, names, sel, i -> { kind = ids[i]; drawKinds(); drawProviders(); updateCredit(); updatePreview(); }));
    }

    private void drawProviders() {
        provBox.removeAllViews();
        String[] L = !acct ? BANKS : "wallet".equals(kind) ? WALLETS : "invest".equals(kind) ? INVESTS : CRYPTOS;
        LinearLayout r = Ui.row(a);
        for (int i = 0; i < L.length; i++) {
            final int k = i;
            TextView c = Ui.text(a, 13, Ui.ink, false); c.setText(L[i]); c.setPadding(Ui.dp(12), Ui.dp(7), Ui.dp(12), Ui.dp(7));
            c.setBackground(Ui.panel(Ui.well, 14, true));
            c.setOnClickListener(v -> { fBank.setText(L[k]); fBank.setSelection(L[k].length()); if (!acct && edit == null) { skin = BANK_SKIN[k]; drawSkins(); } updatePreview(); v.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); });
            r.addView(c, Ui.lpm(-2, -2, 0, 0, 6, 0));
        }
        provBox.addView(sh.scrollRow(r));
    }

    private void drawNets() {
        netBox.removeAllViews();
        String[] lab = {"UnionPay", "VISA", "Mastercard", "AMEX", "JCB", "不顯示"};
        int sel = Math.max(0, Arrays.asList(NETS).indexOf(net == null ? "" : net));
        netBox.addView(sh.scrollRow(Sheet.chips(a, lab, sel, i -> { net = NETS[i]; drawNets(); updatePreview(); })));
    }

    private void drawSkins() {
        skinBox.removeAllViews();
        LinearLayout r = Ui.row(a);
        for (String s : SKINS) {
            View v = new View(a);
            android.graphics.drawable.GradientDrawable g = new android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                new int[]{Ui.lighten(Kinds.skinColor(s), .15f), Kinds.skinColor(s)});
            g.setShape(android.graphics.drawable.GradientDrawable.OVAL);
            if (s.equals(skin)) g.setStroke(Ui.dp(3), Ui.accent); else g.setStroke(Ui.dp(1), Ui.line);
            v.setBackground(g);
            v.setOnClickListener(x -> { skin = s; drawSkins(); updatePreview(); x.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK); });
            r.addView(v, Ui.lpm(Ui.dp(34), Ui.dp(34), 0, 0, 10, 0));
        }
        skinBox.addView(sh.scrollRow(r));
    }

    private void drawPhotoRow() {
        if (photoBtn == null) return;
        boolean has = photoBmp != null;
        photoBtn.setText(has ? "換一張照片" : "選擇照片");
        photoDel.setVisibility(has ? View.VISIBLE : View.GONE);
    }

    /** shrink the picture and keep it as JPEG; it is only stored (encrypted) when the card is saved */
    private void pickPhoto(android.net.Uri u) {
        try {
            android.graphics.BitmapFactory.Options o = new android.graphics.BitmapFactory.Options(); o.inJustDecodeBounds = true;
            try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) { android.graphics.BitmapFactory.decodeStream(in, null, o); }
            int ss = 1; while (o.outWidth / (ss * 2) >= 1200) ss *= 2;
            android.graphics.BitmapFactory.Options o2 = new android.graphics.BitmapFactory.Options(); o2.inSampleSize = ss;
            Bitmap bm; try (java.io.InputStream in = a.getContentResolver().openInputStream(u)) { bm = android.graphics.BitmapFactory.decodeStream(in, null, o2); }
            if (bm == null) { a.toast("圖片讀不出來"); return; }
            if (bm.getWidth() > 1200) bm = Bitmap.createScaledBitmap(bm, 1200, Math.round(bm.getHeight() * 1200f / bm.getWidth()), true);
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream(); bm.compress(Bitmap.CompressFormat.JPEG, 85, bo);
            photoUrl = "data:image/jpeg;base64," + android.util.Base64.encodeToString(bo.toByteArray(), android.util.Base64.NO_WRAP);
            photoBmp = bm; drawPhotoRow(); updatePreview();
        } catch (Exception e) { a.toast("圖片讀不出來"); }
    }

    private void updateCredit() { if (creditBox != null) creditBox.setVisibility("credit".equals(kind) ? View.VISIBLE : View.GONE); }

    private Card draft() {
        Card c = Card.make("draft", fBank.getText().toString().trim(), fProd.getText().toString().trim(),
            fLast4 != null ? fLast4.getText().toString().trim() : "", kind, skin, 0, net == null ? "" : net);
        if (c.bank.isEmpty()) c.bank = acct ? "名稱" : "銀行名稱";
        return c;
    }

    private void updatePreview() {
        if (preview == null) return;
        int w = a.getResources().getDisplayMetrics().widthPixels - Ui.dp(36);
        Bitmap b = CardFace.render(draft(), Math.round(w * 0.82f), false, photoBmp);
        preview.setImageBitmap(b); preview.setAdjustViewBounds(true);
    }

    static boolean looksLikeFullNumber(String s) { return s.matches(".*\\d[\\d \\-]{10,}\\d.*") && s.replaceAll("\\D", "").length() >= 12; }
    static boolean looksLikeSecret(String s) {
        String[] w = s.toLowerCase(Locale.ROOT).split("\\s+"); int words = 0;
        for (String x : w) if (x.matches("[a-z]{3,8}")) words++;
        return (words >= 12 && words / (float) Math.max(1, w.length) > .8f) || s.matches(".*[A-Za-z0-9+/_\\-]{32,}.*");
    }
    static boolean luhn(String d) { int s = 0; boolean alt = false; for (int i = d.length() - 1; i >= 0; i--) { int n = d.charAt(i) - '0'; if (alt) { n *= 2; if (n > 9) n -= 9; } s += n; alt = !alt; } return s % 10 == 0; }

    private boolean luhnOk;
    private void save() {
        String bank = fBank.getText().toString().trim(), prod = fProd.getText().toString().trim(), note = fNote.getText().toString().trim();
        String last4 = fLast4 != null ? fLast4.getText().toString().trim() : "";
        if (bank.isEmpty()) { a.toast(acct ? "請填寫賬戶名稱" : "請填寫銀行名稱"); return; }
        if (!last4.isEmpty() && !last4.matches("\\d{4}")) { a.toast("卡號後四位要剛好 4 個數字"); return; }
        if (looksLikeFullNumber(note) || looksLikeFullNumber(prod) || looksLikeFullNumber(bank)) { a.alert("備註裡好像有完整卡號", "請把完整卡號填到「完整卡號」那一欄，它會加密保存；備註是一般文字，沒有加密。"); return; }
        if (looksLikeSecret(note) || looksLikeSecret(prod)) { a.alert("好像填了金鑰或助記詞", "為了安全，請不要把 API 金鑰、密碼或錢包助記詞寫在這裡。這個 App 記賬不需要它們。"); return; }
        String num = fNum != null ? fNum.getText().toString().replaceAll("\\D", "") : "";
        if (!num.isEmpty() && (num.length() < 12 || num.length() > 19)) { a.toast("完整卡號要 12 到 19 位數字"); return; }
        if (!num.isEmpty()) last4 = num.substring(num.length() - 4);
        if (!num.isEmpty() && !luhn(num) && !luhnOk) { a.confirm("卡號好像打錯了", "這個號碼沒有通過銀行卡的校驗，要再檢查一下嗎？", "沒錯，儲存", () -> { luhnOk = true; save(); }); return; }
        double bal = parse(fBal), limit = fLimit != null ? parse(fLimit) : 0;
        int bill = fBill != null ? day(fBill) : 0, due = fDue != null ? day(fDue) : 0;
        Card c = edit;
        if (c == null) { c = Card.make(Store.uid(), bank, prod, last4, kind, skin, bal, net == null ? "" : net); Store.cards.add(c); }
        c.bank = bank; c.prod = prod; c.last4 = last4; c.kind = kind; c.skin = skin; c.net = acct ? c.net : (net == null ? "" : net); c.note = note; c.bal = bal;
        boolean cr = "credit".equals(kind);
        c.limit = cr ? limit : 0; c.bill = cr ? bill : 0; c.due = cr ? due : 0;
        if (numDel) vault.remove(c.id);
        if (photoUrl != null) {
            if (photoUrl.isEmpty()) { vault.remove("photo:" + c.id); c.hasPhoto = false; }
            else { c.hasPhoto = vault.put("photo:" + c.id, photoUrl); if (!c.hasPhoto) a.toast("照片沒有存成功"); }
        }
        boolean numOk = num.isEmpty() || vault.put(c.id, num);
        Store.save(); Faces.clear();
        sh.close(); a.refreshPages();
        a.toast(num.isEmpty() ? "已儲存" : numOk ? "已儲存，完整卡號已加密" : "卡片已儲存，完整卡號沒有存成功");
    }

    private static double parse(EditText e) { try { return Math.round(Double.parseDouble(e.getText().toString().trim()) * 100) / 100.0; } catch (Exception x) { return 0; } }
    private static int day(EditText e) { try { int d = Integer.parseInt(e.getText().toString().trim()); return d >= 1 && d <= 31 ? d : 0; } catch (Exception x) { return 0; } }
}
