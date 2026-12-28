package com.zlc.kabao.nat;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.KeyguardManager;
import android.content.*;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.CancellationSignal;
import android.content.res.Configuration;
import android.graphics.*;
import android.os.Bundle;
import android.view.*;
import android.view.animation.PathInterpolator;
import android.widget.*;
import java.util.*;

/** Native 卡包記賬. Test build: sample data under its own app id. */
public class MainActivity extends Activity {
    private FrameLayout root, pages;
    private HomePage home;
    private CardsPage cardsPage;
    private LedgerPage ledger;
    private View[] pageViews;
    private int tab = 0;
    private FrameLayout tabBar;
    private final Deque<Object> overlays = new ArrayDeque<>();   // full-screen layers (View) and sheets (Sheet)
    CardVault vault;
    private Meter meter;
    private TextView meterText;
    static final PathInterpolator EASE = new PathInterpolator(.2f, .8f, .2f, 1f);

    @Override protected void onCreate(Bundle b) {
        super.onCreate(b);
        useHighestRefreshRate();
        boolean preview = getPackageName().endsWith(".preview");
        Store.init(this, preview);                 // sample data only in the test build
        vault = new CardVault(this); Faces.vault = vault;
        String th = Store.set.optString("theme", "auto");
        // test builds only: the emulator check opens one screen in a given theme (adb: --es shot cards --es theme light)
        String shot = preview ? getIntent().getStringExtra("shot") : null;
        if (shot != null && getIntent().getStringExtra("theme") != null) th = getIntent().getStringExtra("theme");
        boolean sysDark = (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        boolean dark = "dark".equals(th) || ("auto".equals(th) && sysDark);
        Ui.init(this, dark); Kinds.init(dark);
        applyBars();
        if (Store.set.optBoolean("secure", false)) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        // draw the card pictures for the pile and the wall now, off the main thread, so opening them never waits
        int sw = getResources().getDisplayMetrics().widthPixels; float dp = Ui.density;
        List<Card> bank = Store.bankCards();
        Faces.get(bank, CardPileView.faceWidth(sw, dp), true, x -> { });
        Faces.get(bank, CardWallView.faceWidth(sw, dp), true, x -> { });

        root = new FrameLayout(this); root.setBackground(Ui.pageBg());
        root.setOnApplyWindowInsetsListener((v, in) -> {
            int top = in.getSystemWindowInsetTop(), sysB = in.getSystemWindowInsetBottom(), navB = in.getStableInsetBottom();
            boolean ime = sysB > navB + Ui.dp(80);          // keyboard up: keep content above it
            Ui.navInset = navB;
            root.setPadding(in.getSystemWindowInsetLeft(), top, in.getSystemWindowInsetRight(), ime ? sysB : 0);
            if (tabBar != null) { FrameLayout.LayoutParams tp = (FrameLayout.LayoutParams) tabBar.getLayoutParams(); tp.height = Ui.dp(TAB_H) + (ime ? 0 : navB); tabBar.setLayoutParams(tp); }
            return in.consumeSystemWindowInsets();
        });
        pages = new FrameLayout(this);
        root.addView(pages, new FrameLayout.LayoutParams(-1, -1));
        home = new HomePage(this); cardsPage = new CardsPage(this); ledger = new LedgerPage(this);
        pageViews = new View[]{home.view, cardsPage.view, ledger.view};
        for (View v : pageViews) { pages.addView(v, new FrameLayout.LayoutParams(-1, -1)); v.setVisibility(View.GONE); }
        buildTabBar();
        meterText = Ui.text(this, 9, Ui.sub, false); meterText.setGravity(Gravity.CENTER);
        meterText.setBackground(Ui.round(Ui.dark ? 0xCC12305F : 0xCCFFFFFF, 8)); meterText.setPadding(Ui.dp(8), Ui.dp(2), Ui.dp(8), Ui.dp(2));
        FrameLayout.LayoutParams mp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL); mp.topMargin = Ui.dp(2);
        root.addView(meterText, mp);
        meter = new Meter(meterText, getWindowManager().getDefaultDisplay()); meter.show();
        meterText.setOnClickListener(v -> meter.reset());
        if (!preview || shot != null) meterText.setVisibility(View.GONE);   // the frame readout is for test builds only
        setContentView(root);
        showTab(0, false);
        home.refresh(true);
        if (shot != null) root.postDelayed(() -> openShot(shot), 600);
        // first start of the version that replaces the old app: bring its data over
        android.content.SharedPreferences mp2 = getSharedPreferences("kabao_native", MODE_PRIVATE);
        if (!preview && !mp2.getBoolean("migrated", false) && Store.cards.isEmpty() && Store.recs.isEmpty()) moveOldData(false);
    }

    @Override protected void onResume() { super.onResume(); if (meterText.getVisibility() == View.VISIBLE) meter.start(); }
    @Override protected void onPause() { meter.stop(); super.onPause(); }

    // ---------- header used by every page ----------
    View header(String title, String[] icons, Runnable[] acts) { return header(title, null, icons, acts); }

    /** a 32 sp title with a 15 sp line under it, and 42 dp glass buttons with 16 dp icons on the right */
    View header(String title, String sub, String[] icons, Runnable[] acts) {
        LinearLayout h = Ui.row(this); h.setPadding(Ui.dp(8), Ui.dp(14), Ui.dp(4), Ui.dp(14));
        LinearLayout tl = Ui.col(this);
        TextView t = Ui.text(this, 32, Ui.ink, true); t.setText(title); tl.addView(t);
        if (sub != null) { TextView st = Ui.line1(this, 15, Ui.sub, false); st.setText(sub); tl.addView(st, Ui.lpm(-2, -2, 0, 4, 0, 0)); }
        h.addView(tl, Ui.lpw(1));
        for (int i = 0; i < icons.length; i++) {
            Icon ic = glassBtn(icons[i]);
            final Runnable r = acts[i]; ic.setOnClickListener(v -> r.run());
            h.addView(ic, Ui.lpm(Ui.dp(42), Ui.dp(42), 8, 0, 0, 0));
        }
        return h;
    }

    /** the style's round button: 42 dp, white 12% with a 26% outline, 16 dp icon (13 dp padding all round) */
    Icon glassBtn(String icon) {
        Icon ic = new Icon(this, icon, Ui.ink); ic.setBackground(Ui.glassCircle());
        ic.setPadding(Ui.dp(13), Ui.dp(13), Ui.dp(13), Ui.dp(13)); Ui.press(ic); return ic;
    }

    // ---------- bottom bar: flat, 20 dp icons with 11 sp labels ----------
    private final Icon[] tabIc = new Icon[5];
    private final TextView[] tabLb = new TextView[5];
    private static final int TAB_H = 56;
    private void buildTabBar() {
        tabBar = new FrameLayout(this);
        tabBar.setBackgroundColor(Ui.dark ? 0xFF1F3F7A : 0xFFFFFFFF);   // solid, so nothing reads through
        View hair = new View(this); hair.setBackgroundColor(Ui.dark ? 0x1FFFFFFF : 0x1F12305F);
        tabBar.addView(hair, new FrameLayout.LayoutParams(-1, Math.max(1, Ui.dp(1)), Gravity.TOP));
        LinearLayout row = Ui.row(this); row.setGravity(Gravity.TOP); row.setPadding(Ui.dp(6), Ui.dp(7), Ui.dp(6), 0);
        String[] ic = {"home", "cards", "plus", "ledger", "gear"}, lb = {"資產", "卡包", "新增", "記賬", "設定"};
        for (int i = 0; i < 5; i++) {
            LinearLayout cell = Ui.col(this); cell.setGravity(Gravity.CENTER_HORIZONTAL);
            Icon b = new Icon(this, ic[i], i == 2 ? Ui.onAccent : idleTab());
            if (i == 2) {
                FrameLayout cap = new FrameLayout(this); cap.setBackground(Ui.round(Ui.accent, 13));
                cap.addView(b, new FrameLayout.LayoutParams(Ui.dp(18), Ui.dp(18), Gravity.CENTER));
                cell.addView(cap, Ui.lpm(Ui.dp(38), Ui.dp(26), 0, 0, 0, 0));
            } else cell.addView(b, Ui.lpm(Ui.dp(20), Ui.dp(20), 0, 3, 0, 3));
            TextView t = Ui.text(this, 11, i == 2 ? Ui.sub : idleTab(), false); t.setText(lb[i]);
            cell.addView(t, Ui.lpm(-2, -2, 0, 3, 0, 0));
            tabIc[i] = b; tabLb[i] = t;
            final int k = i;
            cell.setOnClickListener(v -> { if (k == 0) go(0); else if (k == 1) go(1); else if (k == 2) addChooser(); else if (k == 3) go(2); else openSettings(); });
            Ui.press(cell); if (Build.VERSION.SDK_INT >= 26) cell.setDefaultFocusHighlightEnabled(false);
            row.addView(cell, new LinearLayout.LayoutParams(0, -1, 1));
        }
        tabBar.addView(row, new FrameLayout.LayoutParams(-1, Ui.dp(TAB_H), Gravity.TOP));
        FrameLayout.LayoutParams p = new FrameLayout.LayoutParams(-1, Ui.dp(TAB_H) + Ui.navInset, Gravity.BOTTOM);
        root.addView(tabBar, p);
        placeTabInd(false);
    }

    private int idleTab() { return Ui.dark ? 0xB8FFFFFF : 0xFF5F7395; }

    private void placeTabInd(boolean anim) {
        int[] btn = {0, 1, 3};
        for (int i = 0; i < 3; i++) {
            boolean on = i == tab; int c = on ? Ui.ink : idleTab();
            tabIc[btn[i]].setColor(c); tabLb[btn[i]].setTextColor(c);
            tabLb[btn[i]].setTypeface(on ? Ui.MEDIUM : android.graphics.Typeface.DEFAULT);
        }
    }

    void go(int i) {
        if (i == tab) { // tap again: back to the top
            View v = pageViews[i]; if (v instanceof ScrollView) ((ScrollView) v).smoothScrollTo(0, 0); return;
        }
        tabBar.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
        int from = tab; tab = i; placeTabInd(true);
        if (i == 0) home.refresh(true); else if (i == 1) cardsPage.refresh(); else ledger.refresh();
        View in = pageViews[i], out = pageViews[from];
        float dx = Ui.dp(28) * (i > from ? 1 : -1);
        in.setVisibility(View.VISIBLE); in.setAlpha(0); in.setTranslationX(dx);
        in.animate().alpha(1).translationX(0).setDuration(300).setInterpolator(EASE).withLayer().start();
        out.animate().alpha(0).translationX(-dx * 0.5f).setDuration(200).setInterpolator(EASE).withLayer().withEndAction(() -> { out.setVisibility(View.GONE); out.setAlpha(1); out.setTranslationX(0); }).start();
        meter.reset();
    }

    private void showTab(int i, boolean anim) {
        tab = i; for (int k = 0; k < pageViews.length; k++) pageViews[k].setVisibility(k == i ? View.VISIBLE : View.GONE);
        if (i == 1) cardsPage.refresh(); else if (i == 2) ledger.refresh();
    }

    void toggleHide() {
        try { Store.set.put("hide", !Store.hide()); } catch (Exception ignored) { }
        Store.save(); home.refresh(false);
        root.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
    }

    void openSettings() { new SettingsSheet(this).show(); }

    private void openShot(String s) {
        List<Card> bank = Store.bankCards();
        switch (s) {
            case "cards": go(1); break;
            case "ledger": go(2); break;
            case "wall": openWall(); break;
            case "pile": openPile(); break;
            case "detail": if (!bank.isEmpty()) openCard(bank.get(Math.min(3, bank.size() - 1))); break;
            case "record": openRecord(null, null); break;
            case "addcard": new CardForm(this, null, false).show(); break;
            case "settings": openSettings(); break;
            case "add": addChooser(); break;
            case "longhome": case "longcards": {   // test build only: a card with a long name and a big amount
                boolean has = false; for (Card x : Store.cards) if ("9999".equals(x.last4)) has = true;
                if (!has) { Card x = Card.make(Store.uid(), "中國工商銀行股份有限公司", "白金尊享無限信用卡", "9999", "credit", "navy", 12345678.90, "Mastercard");
                    x.due = 30; x.limit = 20000000; Store.cards.add(x); Store.save(); refreshPages(); }
                if ("longcards".equals(s)) go(1); else home.refresh(false);
                break; }
            default: break;
        }
    }

    /** reads the old version's data; when asked again from settings it replaces what is here now */
    void moveOldData(boolean again) {
        TextView wait = Ui.text(this, 15, Ui.ink, true); wait.setText("正在把舊版的資料搬過來…"); wait.setGravity(Gravity.CENTER);
        wait.setBackgroundColor(Ui.bg); wait.setClickable(true);
        root.addView(wait, new FrameLayout.LayoutParams(-1, -1));
        String before = again ? Store.toJson() : null;
        Migrate.run(this, root, (nc, nr) -> {
            root.removeView(wait);
            android.content.SharedPreferences sp = getSharedPreferences("kabao_native", MODE_PRIVATE);
            if (nc >= 0) {
                sp.edit().putBoolean("migrated", true).apply();
                Faces.clear(); refreshPages();
                alert("舊資料已搬過來", nc + " 張卡、" + nr + " 筆賬。完整卡號和卡面照片也還在。");
            } else if (nc == -1) {
                sp.edit().putBoolean("migrated", true).apply();
                if (again) { if (before != null) { Store.parse(before); Store.save(); } toast("沒有找到舊版的資料"); }
            } else {
                if (before != null) { Store.parse(before); Store.save(); }
                toast("舊資料這次沒讀到，下次打開會再試，也可以在設定裡再試");
            }
        });
    }

    private void applyBars() {
        Window w = getWindow();
        // the page background runs up behind the status bar and down behind the gesture bar
        w.setStatusBarColor(0); w.setNavigationBarColor(0);
        if (Build.VERSION.SDK_INT >= 29) { w.setNavigationBarContrastEnforced(false); w.setStatusBarContrastEnforced(false); }
        int f = w.getDecorView().getSystemUiVisibility()
            | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (!Ui.dark) f |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR; else f &= ~View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) { if (!Ui.dark) f |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; else f &= ~View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR; }
        w.getDecorView().setSystemUiVisibility(f);
        w.getDecorView().setBackgroundColor(Ui.bg);
    }

    void setSecure(boolean on) { if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE); else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE); }

    /** pages redraw only if the data changed since they were drawn */
    void refreshPages() {
        if (tab == 0) home.refresh(false); else if (tab == 1) cardsPage.refresh(); else ledger.refresh();
    }

    private void addChooser() {
        Sheet sh = new Sheet(this, "新增");
        String[][] items = {{"記一筆", "支出、收入、轉賬或還款"}, {"新增銀行卡", "儲蓄卡或信用卡"}, {"新增其他賬戶", "電子錢包、理財投資、加密貨幣"}, {"匯入銀行賬單", "CSV、Excel、PDF 或截圖"}};
        for (int i = 0; i < items.length; i++) {
            final int k = i;
            LinearLayout r = Ui.listRow(this, null, items[i][0], items[i][1], "›", Ui.sub, null, 0);
            r.setBackground(Ui.panel(Ui.glass, 16, true)); r.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
            r.setOnClickListener(v -> { sh.close();
                if (k == 0) { if (Store.cards.isEmpty()) { toast("先新增一張卡吧"); new CardForm(this, null, false).show(); } else new RecordSheet(this, null, null).show(); }
                else if (k == 3) importBill(null);
                else new CardForm(this, null, k == 2).show(); });
            sh.body.addView(r, Ui.lpm(-1, -2, 0, 0, 0, 10));
        }
        sh.show();
    }

    void openRecord(Rec r, String cardId) { new RecordSheet(this, r, cardId).show(); }

    void confirm(String title, String msg, String ok, Runnable yes) {
        new AlertDialog.Builder(this, Ui.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle(title).setMessage(msg).setNegativeButton("取消", null).setPositiveButton(ok, (d, w) -> yes.run()).show();
    }
    void alert(String title, String msg) {
        new AlertDialog.Builder(this, Ui.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
            .setTitle(title).setMessage(msg).setPositiveButton("知道了", null).show();
    }

    // ---------- full card number: fingerprint / screen lock first ----------
    private static final int REQ_AUTH = 41, REQ_OPEN = 42, REQ_SAVE = 43;
    private java.util.function.Consumer<Boolean> authDone;

    void auth(java.util.function.Consumer<Boolean> done) {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) { alert("手機沒有設定螢幕鎖", "要先在手機設定裡開啟指紋或螢幕鎖，才能查看完整卡號。"); return; }
        authDone = done;
        String title = "查看完整卡號", sub = "請驗證指紋或螢幕鎖";
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricPrompt.Builder pb = new BiometricPrompt.Builder(this).setTitle(title).setSubtitle(sub);
            if (Build.VERSION.SDK_INT >= 30) pb.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            else pb.setDeviceCredentialAllowed(true);
            pb.build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { authEnd(true); }
                @Override public void onAuthenticationError(int code, CharSequence msg) { authEnd(false); }
            });
        } else {
            Intent i = km.createConfirmDeviceCredentialIntent(title, sub);
            if (i == null) { authEnd(false); return; }
            startActivityForResult(i, REQ_AUTH);
        }
    }
    private void authEnd(boolean ok) { java.util.function.Consumer<Boolean> d = authDone; authDone = null; if (d != null) d.accept(ok); }

    private java.util.function.Consumer<Uri> fileDone;
    private java.util.function.Consumer<List<Uri>> filesDone;
    private static final int REQ_OPEN_MANY = 44;
    FrameLayout hostForEngine() { return root; }
    void openFiles(String[] mimes, java.util.function.Consumer<List<Uri>> done) {
        filesDone = done;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        if (mimes != null) i.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
        i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
        startActivityForResult(i, REQ_OPEN_MANY);
    }
    void importBill(String cardId) { new BillSheet(this, cardId).start(); }
    void openFile(String[] mimes, java.util.function.Consumer<Uri> done) {
        fileDone = done;
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("*/*");
        if (mimes != null) i.putExtra(Intent.EXTRA_MIME_TYPES, mimes);
        startActivityForResult(i, REQ_OPEN);
    }
    void saveFile(String name, java.util.function.Consumer<Uri> done) {
        fileDone = done;
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT); i.addCategory(Intent.CATEGORY_OPENABLE); i.setType("application/json"); i.putExtra(Intent.EXTRA_TITLE, name);
        startActivityForResult(i, REQ_SAVE);
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_AUTH) { authEnd(res == RESULT_OK); return; }
        if (req == REQ_OPEN_MANY) {
            java.util.function.Consumer<List<Uri>> d = filesDone; filesDone = null;
            List<Uri> L = new ArrayList<>();
            if (res == RESULT_OK && data != null) {
                if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) L.add(data.getClipData().getItemAt(k).getUri());
                else if (data.getData() != null) L.add(data.getData());
            }
            if (d != null && !L.isEmpty()) d.accept(L);
            return;
        }
        if (req == REQ_OPEN || req == REQ_SAVE) { java.util.function.Consumer<Uri> d = fileDone; fileDone = null; if (d != null && res == RESULT_OK && data != null && data.getData() != null) d.accept(data.getData()); }
    }

    void toast(String s) { Toast.makeText(this, s, Toast.LENGTH_SHORT).show(); }

    // ---------- full-screen layers: card pile, card wall, card details ----------
    private FrameLayout layer() {
        FrameLayout f = new FrameLayout(this); f.setBackground(Ui.pageBg()); f.setClickable(true);
        root.addView(f, root.indexOfChild(meterText), new FrameLayout.LayoutParams(-1, -1));
        overlays.push(f);
        return f;
    }

    void addLayer(View v, Sheet s) { root.addView(v, root.indexOfChild(meterText), new FrameLayout.LayoutParams(-1, -1)); overlays.push(s); }
    void removeLayer(View v) { root.removeView(v); overlays.removeIf(o -> o instanceof Sheet && ((Sheet) o).layer == v); }
    void closeAllLayers() { while (!overlays.isEmpty()) { Object o = overlays.poll(); if (o instanceof Sheet) root.removeView(((Sheet) o).layer); else root.removeView((View) o); } }

    private void showLayer(FrameLayout f) {
        f.setAlpha(0); f.setScaleX(0.97f); f.setScaleY(0.97f);
        f.animate().alpha(1).scaleX(1).scaleY(1).setDuration(260).setInterpolator(EASE).withLayer().start();
        meter.reset();
    }

    private void closeLayer() {
        Object o = overlays.peek(); if (o == null) return;
        if (o instanceof Sheet) { ((Sheet) o).close(); return; }
        overlays.poll(); View f = (View) o;
        f.animate().alpha(0).scaleX(0.97f).scaleY(0.97f).setDuration(200).setInterpolator(EASE).withLayer().withEndAction(() -> root.removeView(f)).start();
    }

    private Icon roundBtn(String icon) { return glassBtn(icon); }

    void openPile() { cardView(false); }
    void openWall() { cardView(true); }

    private void cardView(boolean wall) {
        List<Card> bank = Store.bankCards();
        if (bank.isEmpty()) { toast("還沒有銀行卡"); return; }
        FrameLayout f = layer();
        final FrameLayout stage = new FrameLayout(this); f.addView(stage, new FrameLayout.LayoutParams(-1, -1));
        LinearLayout head = Ui.col(this);
        TextView title = Ui.line1(this, 20, Ui.ink, true), sub = Ui.line1(this, 14, Ui.sub, false);
        head.addView(title); head.addView(sub, Ui.lpm(-1, -2, 0, 4, 0, 0));
        FrameLayout.LayoutParams hp = new FrameLayout.LayoutParams(-1, -2, Gravity.TOP); hp.setMargins(Ui.dp(20), Ui.dp(18), Ui.dp(120), 0);
        f.addView(head, hp);
        CardPileView pile = new CardPileView(this, bank); pile.setId(1);
        CardWallView wallV = new CardWallView(this, bank); wallV.setId(2);
        pile.listener = new CardPileView.Listener() {
            public void onCenter(int i) { Card c = bank.get(i); title.setText(c.title()); sub.setText(c.kindName() + (c.last4.isEmpty() ? "" : " · " + c.last4) + " · " + c.money()); }
            public void onOpen(int i) { openCard(bank.get(i)); }
        };
        wallV.listener = i -> openCard(bank.get(i));
        stage.addView(wall ? wallV : pile, new FrameLayout.LayoutParams(-1, -1));
        head.setAlpha(wall ? 0 : 1);
        Icon sw = roundBtn(wall ? "stack" : "grid"), close = roundBtn("close");
        sw.setOnClickListener(v -> {
            boolean toWall = pile.getParent() != null;
            View in = toWall ? wallV : pile, out = toWall ? pile : wallV;
            if (in.getParent() == null) stage.addView(in, new FrameLayout.LayoutParams(-1, -1));
            in.setAlpha(0); in.setScaleX(0.96f); in.setScaleY(0.96f);
            in.animate().alpha(1).scaleX(1).scaleY(1).setDuration(260).setInterpolator(EASE).withLayer().start();
            out.animate().alpha(0).setDuration(180).withLayer().withEndAction(() -> { stage.removeView(out); out.setAlpha(1); }).start();
            head.animate().alpha(toWall ? 0 : 1).setDuration(180).start();
            sw.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK);
            meter.reset();
        });
        close.setOnClickListener(v -> closeLayer());
        LinearLayout btns = Ui.row(this); btns.addView(sw, Ui.lp(Ui.dp(42), Ui.dp(42))); btns.addView(close, Ui.lpm(Ui.dp(42), Ui.dp(42), 8, 0, 0, 0));
        FrameLayout.LayoutParams bp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END); bp.setMargins(0, Ui.dp(16), Ui.dp(16), 0);
        f.addView(btns, bp);
        showLayer(f);
    }

    void openCard(Card c) {
        FrameLayout f = layer();
        ScrollView sv = new ScrollView(this); sv.setVerticalScrollBarEnabled(false);
        LinearLayout col = Ui.col(this); col.setPadding(Ui.dp(16), Ui.dp(16), Ui.dp(16), Ui.dp(40));
        sv.addView(col); f.addView(sv, new FrameLayout.LayoutParams(-1, -1));
        int w = getResources().getDisplayMetrics().widthPixels - Ui.dp(32);
        if (c.isCard()) {
            ImageView face = new ImageView(this);
            Bitmap bm = Faces.peek(c, w, false);
            face.setImageBitmap(bm != null ? bm : CardFace.render(c, w, false, Faces.photo(c)));
            col.addView(face, Ui.lp(-1, Math.round(w / 1.586f)));
        }
        TextView t = Ui.text(this, 23, Ui.ink, true); t.setText(c.title());
        TextView s = Ui.text(this, 14, Ui.sub, false); s.setText(c.kindName() + (c.last4.isEmpty() ? "" : " · 尾號 " + c.last4) + (c.note.isEmpty() ? "" : " · " + c.note));
        TextView m = Ui.text(this, 32, c.shown() < 0 ? Ui.red : Ui.ink, true); m.setText(c.money());
        col.addView(t, Ui.lpm(-1, -2, 4, 22, 0, 6)); col.addView(s, Ui.lpm(-1, -2, 4, 0, 0, 0)); col.addView(m, Ui.lpm(-1, -2, 4, 14, 0, 16));
        // actions
        LinearLayout acts = Ui.row(this);
        acts.addView(roundAct("plus", "記一筆", v -> openRecord(null, c.id)), Ui.lpw(1));
        acts.addView(roundAct("down", "匯入賬單", v -> importBill(c.id)), Ui.lpw(1));
        acts.addView(roundAct("pen", "編輯", v -> new CardForm(this, c, false).show()), Ui.lpw(1));
        col.addView(acts, Ui.lpm(-1, -2, 0, 0, 0, 14));
        if ("credit".equals(c.kind)) {
            LinearLayout info = Ui.section(this, "信用卡", null);
            if (c.limit > 0) info.addView(kv("額度", Store.money(c.limit)));
            if (c.limit > 0) info.addView(kv("可用", Store.money(Math.max(0, c.limit - c.bal))));
            if (c.bill > 0) info.addView(kv("出賬日", "每月 " + c.bill + " 號"));
            if (c.due > 0) info.addView(kv("還款日", "每月 " + c.due + " 號（還有 " + Store.daysUntil(c.due) + " 天）"));
            col.addView(info, Ui.lpm(-1, -2, 0, 0, 0, 12));
        }
        if (c.isCard() && vault.has(c.id)) {
            LinearLayout nb = Ui.row(this); nb.setBackground(Ui.panel(Ui.glass, 18, true)); nb.setPadding(Ui.dp(16), Ui.dp(14), Ui.dp(16), Ui.dp(14));
            TextView nt = Ui.text(this, 16, Ui.ink, true); nt.setText("•••• •••• •••• " + c.last4); nt.setLetterSpacing(0.08f); nb.addView(nt, Ui.lpw(1));
            TextView nr = Ui.text(this, 14, Ui.accentText, true); nr.setText("顯示完整卡號"); nb.addView(nr);
            nb.setOnClickListener(v -> auth(ok -> {
                if (!ok) return;
                String n = vault.get(c.id); if (n == null) { toast("讀不到完整卡號，可以重新填一次"); return; }
                StringBuilder g = new StringBuilder(); for (int i = 0; i < n.length(); i++) { if (i > 0 && i % 4 == 0) g.append(' '); g.append(n.charAt(i)); }
                nt.setText(g); nr.setText("複製");
                nb.setOnClickListener(x -> { ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    ClipData cd = ClipData.newPlainText("卡號", n);
                    if (Build.VERSION.SDK_INT >= 24) { android.os.PersistableBundle pb = new android.os.PersistableBundle(); pb.putBoolean("android.content.extra.IS_SENSITIVE", true); cd.getDescription().setExtras(pb); }
                    cm.setPrimaryClip(cd); toast("已複製，1 分鐘後清除");
                    nb.postDelayed(() -> { try { if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip(); else cm.setPrimaryClip(ClipData.newPlainText("", "")); } catch (Exception ignored) { } }, 60000); });
                nb.postDelayed(() -> { nt.setText("•••• •••• •••• " + c.last4); nr.setText("顯示完整卡號"); }, 30000);
            }));
            col.addView(nb, Ui.lpm(-1, -2, 0, 0, 0, 12));
        }
        // this card's records
        List<Rec> L = new ArrayList<>(); for (Rec r : Store.recs) if (c.id.equals(r.card) || c.id.equals(r.to)) L.add(r);
        L.sort((a1, a2) -> a2.date.compareTo(a1.date));
        LinearLayout rs = Ui.section(this, "最近記錄", L.size() + " 筆");
        if (L.isEmpty()) { TextView e = Ui.text(this, 13, Ui.sub, false); e.setText("還沒有記錄"); rs.addView(e); }
        for (int i = 0; i < Math.min(20, L.size()); i++) {
            Rec r = L.get(i);
            boolean in = "income".equals(r.kind) || ("transfer".equals(r.kind) && c.id.equals(r.to));
            String name = "transfer".equals(r.kind) ? ("credit".equals(c.kind) && c.id.equals(r.to) ? "還款" : "轉賬") : r.cat;
            LinearLayout row = Ui.listRow(this, Ui.catDot(this, name), name, r.date.substring(5).replace('-', '/') + (r.note.isEmpty() ? "" : " · " + r.note),
                Store.moneySigned(in ? r.amt : -r.amt), in ? Ui.green : Ui.ink, null, 0);
            row.setOnClickListener(v -> openRecord(r, null));
            Ui.addRow(rs, row);
        }
        col.addView(rs);
        // top row (back, bank name) scrolls with the page, so nothing floats over the card when scrolled
        Icon back = roundBtn("back"); back.setOnClickListener(v -> closeLayer());
        TextView top = Ui.line1(this, 17, Ui.ink, true); top.setText(c.bank); top.setGravity(Gravity.CENTER);
        LinearLayout bar = Ui.row(this);
        bar.addView(back, Ui.lp(Ui.dp(42), Ui.dp(42))); bar.addView(top, Ui.lpw(1)); bar.addView(new View(this), Ui.lp(Ui.dp(42), Ui.dp(42)));
        col.addView(bar, 0, Ui.lpm(-1, -2, 0, 0, 0, 16));
        f.setTranslationY(Ui.dp(40)); f.setAlpha(0);
        f.animate().translationY(0).alpha(1).setDuration(300).setInterpolator(EASE).withLayer().start();
        root.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
    }

    private View roundAct(String icon, String label, View.OnClickListener l) {
        LinearLayout b = Ui.col(this); b.setGravity(Gravity.CENTER_HORIZONTAL);
        Icon ic = new Icon(this, icon, Ui.ink); ic.setBackground(Ui.glassCircle()); ic.setPadding(Ui.dp(15), Ui.dp(15), Ui.dp(15), Ui.dp(15));
        ic.setOnClickListener(l); Ui.press(ic);
        TextView t = Ui.text(this, 12.5f, Ui.sub, false); t.setText(label);
        b.addView(ic, Ui.lp(Ui.dp(48), Ui.dp(48))); b.addView(t, Ui.lpm(-2, -2, 0, 6, 0, 0));
        return b;
    }

    private View actBtn(String s, View.OnClickListener l) {
        TextView b = Ui.text(this, 15, Ui.ink, true); b.setText(s); b.setGravity(Gravity.CENTER); b.setPadding(0, Ui.dp(14), 0, Ui.dp(14));
        b.setBackground(Ui.panel(Ui.glass, 16, true)); b.setOnClickListener(l); Ui.press(b); return b;
    }

    private View kv(String k, String v) {
        LinearLayout r = Ui.row(this); r.setPadding(0, Ui.dp(6), 0, Ui.dp(6));
        TextView kt = Ui.text(this, 14, Ui.sub, false); kt.setText(k); r.addView(kt, Ui.lpw(1));
        TextView vt = Ui.text(this, 14, Ui.ink, true); vt.setText(v); r.addView(vt);
        return r;
    }

    @Override public void onBackPressed() { if (!overlays.isEmpty()) closeLayer(); else if (tab != 0) go(0); else super.onBackPressed(); }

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
