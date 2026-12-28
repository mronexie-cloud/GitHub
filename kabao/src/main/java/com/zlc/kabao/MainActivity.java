package com.zlc.kabao;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.KeyguardManager;
import android.content.ClipData;
import android.content.ClipDescription;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.hardware.biometrics.BiometricManager;
import android.hardware.biometrics.BiometricPrompt;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.PersistableBundle;
import android.provider.OpenableColumns;
import android.util.Base64;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.view.Display;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * 卡包記賬: a full-screen WebView running assets/index.html.
 * Everything is kept in the WebView's localStorage on this phone; the app has no INTERNET permission.
 * Full card numbers go to {@link CardVault} (Android Keystore encryption), never to localStorage,
 * and are shown only after the phone's fingerprint / face / screen-lock check. No CVV is ever stored.
 */
public class MainActivity extends Activity {
    private static final int REQ_PICK = 41, REQ_AUTH = 42;
    private static final int MAX_FILE = 10 * 1024 * 1024;
    private WebView web;
    private CardVault vault;
    private String pendingRevealId;
    private final Handler main = new Handler(Looper.getMainLooper());
    private TextRecognizer recognizer;

    /**
     * Ask for the screen's fastest refresh rate (90 / 120 Hz where the phone has it). Without this many
     * phones run an app at 60 Hz even on a faster screen, which makes scrolling look less smooth.
     */
    private void useHighestRefreshRate() {
        try {
            if (Build.VERSION.SDK_INT < 23) return;
            Display d = getWindowManager().getDefaultDisplay();
            Display.Mode cur = d.getMode(), best = cur;
            for (Display.Mode m : d.getSupportedModes()) {
                if (m.getPhysicalWidth() == cur.getPhysicalWidth() && m.getPhysicalHeight() == cur.getPhysicalHeight()
                        && m.getRefreshRate() > best.getRefreshRate()) best = m;
            }
            WindowManager.LayoutParams lp = getWindow().getAttributes();
            lp.preferredDisplayModeId = best.getModeId();
            lp.preferredRefreshRate = best.getRefreshRate();
            getWindow().setAttributes(lp);
        } catch (Throwable ignored) { }
    }

    private void applyBars(boolean dark) {
        Window w = getWindow();
        int top = dark ? 0xFF161E26 : 0xFFDCE5EB, bottom = dark ? 0xFF0B0B0D : 0xFFF6F6F4;
        w.setStatusBarColor(top);
        w.setNavigationBarColor(bottom);
        w.getDecorView().setBackgroundColor(bottom);
        if (web != null) web.setBackgroundColor(bottom);
        View d = w.getDecorView();
        int f = d.getSystemUiVisibility();
        int light = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
        if (Build.VERSION.SDK_INT >= 26) light |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        d.setSystemUiVisibility(dark ? (f & ~light) : (f | light));
    }

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        vault = new CardVault(this);
        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setTextZoom(100);
        s.setAllowFileAccess(true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) {
                return true; // the page never navigates away
            }
        });
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        if (Build.VERSION.SDK_INT >= 23) s.setOffscreenPreRaster(true);
        useHighestRefreshRate();
        web.addJavascriptInterface(new Bridge(this), "Android");
        setContentView(web);
        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl("file:///android_asset/index.html");
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    public void onBackPressed() {
        // Let the page close its own sheets and screens first; otherwise leave the app.
        web.evaluateJavascript("window.onAndroidBack ? window.onAndroidBack() : false", v -> {
            if (!"true".equals(v)) MainActivity.super.onBackPressed();
        });
    }

    private void js(String fn, String... args) {
        StringBuilder b = new StringBuilder("window.").append(fn).append("&&window.").append(fn).append("(");
        for (int i = 0; i < args.length; i++) { if (i > 0) b.append(','); b.append(JSONObject.quote(args[i] == null ? "" : args[i])); }
        b.append(')');
        main.post(() -> web.evaluateJavascript(b.toString(), null));
    }

    /** Fingerprint / face / PIN check, then hands the decrypted number to the page. */
    private void startReveal(String id) {
        KeyguardManager km = (KeyguardManager) getSystemService(Context.KEYGUARD_SERVICE);
        if (km == null || !km.isDeviceSecure()) { js("onReveal", id, "", "nolock"); return; }
        pendingRevealId = id;
        String title = "查看完整卡號", sub = "請驗證指紋或螢幕鎖";
        if (Build.VERSION.SDK_INT >= 29) {
            BiometricPrompt.Builder pb = new BiometricPrompt.Builder(this).setTitle(title).setSubtitle(sub);
            if (Build.VERSION.SDK_INT >= 30) {
                pb.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK | BiometricManager.Authenticators.DEVICE_CREDENTIAL);
            } else {
                pb.setDeviceCredentialAllowed(true);
            }
            pb.build().authenticate(new CancellationSignal(), getMainExecutor(), new BiometricPrompt.AuthenticationCallback() {
                @Override public void onAuthenticationSucceeded(BiometricPrompt.AuthenticationResult r) { finishReveal(true); }
                @Override public void onAuthenticationError(int code, CharSequence msg) { finishReveal(false); }
            });
        } else {
            Intent i = km.createConfirmDeviceCredentialIntent(title, sub);
            if (i == null) { js("onReveal", id, "", "nolock"); return; }
            startActivityForResult(i, REQ_AUTH);
        }
    }

    private void finishReveal(boolean ok) {
        String id = pendingRevealId; pendingRevealId = null;
        if (id == null) return;
        if (!ok) { js("onReveal", id, "", "cancel"); return; }
        String n = vault.get(id);
        js("onReveal", id, n == null ? "" : n, n == null ? "missing" : "ok");
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (req == REQ_AUTH) { finishReveal(res == RESULT_OK); return; }
        if (req != REQ_PICK) return;
        List<Uri> uris = new ArrayList<>();
        if (res == RESULT_OK && data != null) {
            if (data.getClipData() != null) for (int k = 0; k < data.getClipData().getItemCount(); k++) uris.add(data.getClipData().getItemAt(k).getUri());
            else if (data.getData() != null) uris.add(data.getData());
        }
        if (uris.isEmpty()) { js("onFilePicked", "", "", "cancel", "0", "0"); return; }
        final String total = String.valueOf(uris.size());
        new Thread(() -> {
            for (int k = 0; k < uris.size(); k++) {
                Uri uri = uris.get(k);
                String idx = String.valueOf(k), name = "file";
                try (Cursor c = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst()) name = c.getString(0);
                } catch (Exception ignored) { }
                try (InputStream in = getContentResolver().openInputStream(uri)) {
                    ByteArrayOutputStream out = new ByteArrayOutputStream();
                    byte[] buf = new byte[65536]; int n, size = 0; boolean big = false;
                    while ((n = in.read(buf)) > 0) { size += n; if (size > MAX_FILE) { big = true; break; } out.write(buf, 0, n); }
                    if (big) js("onFilePicked", name, "", "toobig", idx, total);
                    else js("onFilePicked", name, Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP), "ok", idx, total);
                } catch (Exception e) {
                    js("onFilePicked", name, "", "error", idx, total);
                }
            }
        }).start();
    }

    @Override
    protected void onDestroy() {
        if (recognizer != null) recognizer.close();
        super.onDestroy();
    }

    private void ocrDone(String id, String json, String err) {
        String code = "window.__ocrDone&&__ocrDone(" + JSONObject.quote(id) + "," + (json == null ? "null" : JSONObject.quote(json))
                + "," + (err == null ? "null" : JSONObject.quote(err)) + ")";
        main.post(() -> web.evaluateJavascript(code, null));
    }

    class Bridge {
        private final Context ctx;
        Bridge(Context c) { ctx = c; }

        @JavascriptInterface
        public void vibrate(int ms) {
            Vibrator v = (Vibrator) ctx.getSystemService(Context.VIBRATOR_SERVICE);
            if (v == null) return;
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(Math.max(1, ms), VibrationEffect.DEFAULT_AMPLITUDE));
            else v.vibrate(ms);
        }

        /** Blocks screenshots and the recent-apps preview while on. */
        @JavascriptInterface
        public void setSecure(boolean on) {
            runOnUiThread(() -> {
                if (on) getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
                else getWindow().clearFlags(WindowManager.LayoutParams.FLAG_SECURE);
            });
        }

        /** Light or dark: match the status bar, navigation bar and window colour to the page. */
        @JavascriptInterface
        public void setTheme(boolean dark) {
            runOnUiThread(() -> applyBars(dark));
        }

        @JavascriptInterface public boolean vaultAvailable() { return true; }
        @JavascriptInterface public boolean vaultPut(String id, String digits) {
            if (id == null || digits == null || !digits.matches("\\d{12,19}")) return false;
            return vault.put(id, digits);
        }
        /** Photo of the user's own card, used as its card face: encrypted like the numbers, never in the backup. */
        @JavascriptInterface public boolean photoPut(String id, String dataUrl) {
            if (id == null || dataUrl == null || !dataUrl.startsWith("data:image/jpeg;base64,") || dataUrl.length() > 3_000_000) return false;
            return vault.put("photo:" + id, dataUrl);
        }
        @JavascriptInterface public String photoGet(String id) { String v = id == null ? null : vault.get("photo:" + id); return v == null ? "" : v; }
        @JavascriptInterface public void photoDel(String id) { if (id != null) vault.remove("photo:" + id); }
        @JavascriptInterface public boolean vaultHas(String id) { return id != null && vault.has(id); }
        @JavascriptInterface public void vaultRemove(String id) { if (id != null) vault.remove(id); }
        @JavascriptInterface public void vaultClear() { vault.clear(); }
        /** Asks for fingerprint / screen lock, then calls window.onReveal(id, number, status). */
        @JavascriptInterface public void reveal(String id) { runOnUiThread(() -> startReveal(id)); }

        /** Copies a revealed number, marked sensitive so the keyboard won't preview it, and clears it after 60 s. */
        @JavascriptInterface public void copySecret(String text) {
            runOnUiThread(() -> {
                ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm == null) return;
                ClipData clip = ClipData.newPlainText("card", text);
                PersistableBundle ex = new PersistableBundle();
                ex.putBoolean(Build.VERSION.SDK_INT >= 33 ? ClipDescription.EXTRA_IS_SENSITIVE : "android.content.extra.IS_SENSITIVE", true);
                clip.getDescription().setExtras(ex);
                cm.setPrimaryClip(clip);
                main.postDelayed(() -> {
                    try {
                        ClipData now = cm.getPrimaryClip();
                        if (now != null && now.getItemCount() > 0 && text.contentEquals(String.valueOf(now.getItemAt(0).getText()))) {
                            if (Build.VERSION.SDK_INT >= 28) cm.clearPrimaryClip(); else cm.setPrimaryClip(ClipData.newPlainText("", ""));
                        }
                    } catch (Exception ignored) { }
                }, 60000);
            });
        }

        /** Opens the file picker for a bank statement; calls window.onFilePicked(name, base64, status). */
        @JavascriptInterface public void pickFile() {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true);
                i.putExtra(Intent.EXTRA_MIME_TYPES, new String[]{"text/csv", "text/comma-separated-values", "text/plain",
                        "application/vnd.ms-excel", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                        "application/octet-stream", "application/csv", "application/pdf", "image/*"});
                try { startActivityForResult(i, REQ_PICK); } catch (Exception e) { js("onFilePicked", "", "", "error"); }
            });
        }

        /** Reads the text of a picture on the phone (ML Kit, model inside the APK); answers __ocrDone(id, "[{t,x,y,w,h}]"). */
        @JavascriptInterface public void ocr(String id, String base64) {
            new Thread(() -> {
                try {
                    byte[] b = Base64.decode(base64, Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(b, 0, b.length);
                    if (bmp == null) { ocrDone(id, null, "圖片讀不出來"); return; }
                    synchronized (MainActivity.this) {
                        if (recognizer == null) recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build());
                    }
                    recognizer.process(InputImage.fromBitmap(bmp, 0))
                            .addOnSuccessListener(text -> {
                                JSONArray a = new JSONArray();
                                try {
                                    for (Text.TextBlock blk : text.getTextBlocks()) for (Text.Line ln : blk.getLines()) {
                                        Rect r = ln.getBoundingBox(); if (r == null) continue;
                                        JSONObject o = new JSONObject();
                                        o.put("t", ln.getText()); o.put("x", r.left); o.put("y", r.top); o.put("w", r.width()); o.put("h", r.height());
                                        a.put(o);
                                    }
                                } catch (Exception ignored) { }
                                ocrDone(id, a.toString(), null);
                            })
                            .addOnFailureListener(e -> ocrDone(id, null, "辨識失敗：" + e.getMessage()));
                } catch (Throwable e) {
                    ocrDone(id, null, "辨識失敗：" + e.getMessage());
                }
            }).start();
        }

        /** PDF reader font maps shipped in assets/pdf/cmaps (the page can't fetch file:// itself). */
        @JavascriptInterface public String readAsset(String path) {
            if (path == null || !path.matches("pdf/cmaps/[A-Za-z0-9._\\-]+\\.bcmap")) return "";
            try (InputStream in = getAssets().open(path)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }

        /** Opens the system share sheet with the backup text (save to notes, send to self, etc.). */
        @JavascriptInterface
        public void share(String text, String subject) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, subject);
                i.putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(i, "匯出備份"));
            });
        }
    }
}
