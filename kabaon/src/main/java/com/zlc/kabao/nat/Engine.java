package com.zlc.kabao.nat;

import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.graphics.*;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.text.InputType;
import android.util.Base64;
import android.webkit.*;
import android.widget.*;
import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.*;
import java.util.*;

/**
 * Reads bank statements with the same reader code as the web version, in a WebView that is never shown
 * and has no internet (the app has no internet permission). Screenshots are read by ML Kit on the phone.
 */
final class Engine {
    interface Listener { void progress(String m); void done(JSONObject result); }

    private final MainActivity a;
    private final WebView web;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> names = new ArrayList<>();
    private final List<byte[]> data = new ArrayList<>();
    private boolean ready;
    private Runnable pending;
    private Listener listener;
    private static TextRecognizer recognizer;

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    Engine(MainActivity a, FrameLayout host) {
        this.a = a;
        web = new WebView(a);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true); s.setAllowFileAccess(false); s.setAllowContentAccess(false);
        s.setBlockNetworkLoads(true); s.setDomStorageEnabled(false);
        web.addJavascriptInterface(new Bridge(), "N");
        web.setWebViewClient(new WebViewClient() {
            @Override public void onPageFinished(WebView v, String u) { ready = true; if (pending != null) { Runnable r = pending; pending = null; r.run(); } }
            @Override public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest r) { return true; }
        });
        web.setAlpha(0f);
        host.addView(web, 0, new FrameLayout.LayoutParams(2, 2));
        web.loadUrl("file:///android_asset/engine.html");
    }

    void destroy() { try { ((FrameLayout) web.getParent()).removeView(web); web.destroy(); } catch (Exception ignored) { } }

    /** reads the files off the main thread, then hands them to the reader */
    void read(List<Uri> uris, Listener l) {
        listener = l; names.clear(); data.clear();
        new Thread(() -> {
            List<String> tooBig = new ArrayList<>();
            for (Uri u : uris) {
                String name = "file";
                try (android.database.Cursor c = a.getContentResolver().query(u, new String[]{android.provider.OpenableColumns.DISPLAY_NAME}, null, null, null)) {
                    if (c != null && c.moveToFirst()) name = c.getString(0);
                } catch (Exception ignored) { }
                try (InputStream in = a.getContentResolver().openInputStream(u)) {
                    ByteArrayOutputStream bo = new ByteArrayOutputStream(); byte[] buf = new byte[65536]; int n; long t = 0;
                    while ((n = in.read(buf)) > 0) { bo.write(buf, 0, n); t += n; if (t > 10_000_000) throw new IOException("big"); }
                    names.add(name); data.add(bo.toByteArray());
                } catch (IOException e) { if ("big".equals(e.getMessage())) tooBig.add(name); else { names.add(name); data.add(null); } }
                catch (Exception e) { names.add(name); data.add(null); }
            }
            main.post(() -> {
                for (String n : tooBig) a.toast("「" + n + "」超過 10MB，請分開匯出");
                if (names.isEmpty()) { listener.done(null); return; }
                Runnable go = () -> web.evaluateJavascript("E.run(" + new JSONArray(names) + ")", null);
                if (ready) go.run(); else pending = go;
            });
        }).start();
    }

    void cat(String desc, String kind, ValueCallback<String> cb) {
        web.evaluateJavascript("E.cat(" + JSONObject.quote(desc) + "," + JSONObject.quote(kind) + ")", v -> cb.onReceiveValue(v == null ? "其他" : v.replace("\"", "")));
    }

    private void js(String code) { main.post(() -> web.evaluateJavascript(code, null)); }

    private final class Bridge {
        @JavascriptInterface public String file(int i) {
            if (i < 0 || i >= data.size() || data.get(i) == null) return "";
            return Base64.encodeToString(data.get(i), Base64.NO_WRAP);
        }
        @JavascriptInterface public void progress(String m) { main.post(() -> { if (listener != null) listener.progress(m); }); }
        @JavascriptInterface public void done(String json) {
            main.post(() -> { JSONObject o = null; try { o = new JSONObject(json); } catch (Exception ignored) { } data.clear(); if (listener != null) listener.done(o); });
        }
        @JavascriptInterface public String readAsset(String path) {
            if (path == null || !path.matches("pdf/cmaps/[A-Za-z0-9._\\-]+\\.bcmap")) return "";
            try (InputStream in = a.getAssets().open(path)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream(); byte[] buf = new byte[16384]; int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
            } catch (Exception e) { return ""; }
        }
        /** the PDF's password is typed here, used to open this file only, and never stored */
        @JavascriptInterface public void askPassword(String id, String name, boolean again) {
            main.post(() -> {
                EditText e = new EditText(a); e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD); e.setHint("輸入密碼");
                LinearLayout box = Ui.col(a); box.setPadding(Ui.dp(22), Ui.dp(4), Ui.dp(22), 0); box.addView(e);
                final boolean[] answered = {false};
                AlertDialog d = new AlertDialog.Builder(a, Ui.dark ? android.R.style.Theme_DeviceDefault_Dialog_Alert : android.R.style.Theme_DeviceDefault_Light_Dialog_Alert)
                    .setTitle(again ? "密碼不對，再試一次" : "這個 PDF 有密碼")
                    .setMessage("「" + name + "」\n銀行賬單的密碼通常是身分證後 6 位或生日。密碼只用來打開這份檔案，不會儲存。")
                    .setView(box)
                    .setNegativeButton("取消", (x, w) -> { answered[0] = true; js("__pw(" + JSONObject.quote(id) + ",null)"); })
                    .setPositiveButton("打開", (x, w) -> { answered[0] = true; js("__pw(" + JSONObject.quote(id) + "," + JSONObject.quote(e.getText().toString()) + ")"); })
                    .create();
                d.setOnDismissListener(x -> { if (!answered[0]) js("__pw(" + JSONObject.quote(id) + ",null)"); });
                d.show();
            });
        }
        @JavascriptInterface public void ocr(String id, String b64) {
            new Thread(() -> {
                try {
                    byte[] b = Base64.decode(b64, Base64.DEFAULT);
                    Bitmap bmp = BitmapFactory.decodeByteArray(b, 0, b.length);
                    if (bmp == null) { ocrDone(id, null, "圖片讀不出來"); return; }
                    synchronized (Engine.class) { if (recognizer == null) recognizer = TextRecognition.getClient(new ChineseTextRecognizerOptions.Builder().build()); }
                    recognizer.process(InputImage.fromBitmap(bmp, 0))
                        .addOnSuccessListener(text -> {
                            JSONArray arr = new JSONArray();
                            try {
                                for (Text.TextBlock blk : text.getTextBlocks()) for (Text.Line ln : blk.getLines()) {
                                    Rect r = ln.getBoundingBox(); if (r == null) continue;
                                    JSONObject o = new JSONObject();
                                    o.put("t", ln.getText()); o.put("x", r.left); o.put("y", r.top); o.put("w", r.width()); o.put("h", r.height());
                                    arr.put(o);
                                }
                            } catch (Exception ignored) { }
                            ocrDone(id, arr.toString(), null);
                        })
                        .addOnFailureListener(e -> ocrDone(id, null, "辨識失敗：" + e.getMessage()));
                } catch (Throwable e) { ocrDone(id, null, "辨識失敗：" + e.getMessage()); }
            }).start();
        }
    }

    private void ocrDone(String id, String json, String err) {
        js("__ocrDone(" + JSONObject.quote(id) + "," + (json == null ? "null" : JSONObject.quote(json)) + "," + (err == null ? "null" : JSONObject.quote(err)) + ")");
    }
}
