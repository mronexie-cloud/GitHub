package com.zlc.wallet;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Intent;
import android.net.Uri;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.util.Base64;
import android.os.Bundle;
import android.provider.Settings;
import android.view.autofill.AutofillManager;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 账号卡包: the whole app is assets/index.html (cards, all apps, relationship graph).
 * Data lives in the WebView's localStorage; this activity adds the system share sheet
 * for backups, the file picker for restoring them, launching other apps, and the back button.
 */
public class MainActivity extends Activity {
    private static final int PICK_FILE = 7;
    private WebView web;
    private ValueCallback<Uri[]> pending;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        boolean night = (getResources().getConfiguration().uiMode & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        applyBars(getSharedPreferences("app", MODE_PRIVATE).getString("bars", night ? "dark" : "light"));
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        s.setTextZoom(100);
        web.setOverScrollMode(WebView.OVER_SCROLL_NEVER);
        web.setWebViewClient(new WebViewClient());
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (pending != null) pending.onReceiveValue(null);
                pending = cb;
                Intent i = new Intent(Intent.ACTION_GET_CONTENT);
                i.addCategory(Intent.CATEGORY_OPENABLE);
                i.setType("*/*");
                try {
                    startActivityForResult(Intent.createChooser(i, "选择备份文件"), PICK_FILE);
                } catch (Exception e) {
                    pending = null;
                    return false;
                }
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(), "Android");
        setContentView(web);
        if (savedInstanceState != null) web.restoreState(savedInstanceState);
        else web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (web != null) web.evaluateJavascript("window.onAndroidResume&&onAndroidResume()", null);
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        web.saveState(out);
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        if (req == PICK_FILE && pending != null) {
            Uri u = (res == RESULT_OK && data != null) ? data.getData() : null;
            pending.onReceiveValue(u == null ? null : new Uri[]{u});
            pending = null;
            return;
        }
        super.onActivityResult(req, res, data);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.onAndroidBack ? window.onAndroidBack() : false", v -> {
            if (!"true".equals(v)) MainActivity.super.onBackPressed();
        });
    }

    /** Status bar, navigation bar and window in the page's own colour ("light" or "dark"). */
    private void applyBars(String theme) {
        boolean light = !"dark".equals(theme);
        int c = light ? 0xFFFBF4EC : 0xFF1A1815;
        android.view.Window w = getWindow();
        w.setBackgroundDrawable(new android.graphics.drawable.ColorDrawable(c));
        w.setStatusBarColor(c);
        web.setBackgroundColor(c);
        int f = w.getDecorView().getSystemUiVisibility();
        f = light ? (f | android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR) : (f & ~android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        if (Build.VERSION.SDK_INT >= 26) {
            w.setNavigationBarColor(c);
            f = light ? (f | android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR) : (f & ~android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        } else {
            w.setNavigationBarColor(0xFF1A1815);
        }
        w.getDecorView().setSystemUiVisibility(f);
    }

    class Bridge {
        /** "light" or "dark": matches the system bars to the page. */
        @JavascriptInterface
        public void setBars(String theme) {
            runOnUiThread(() -> {
                getSharedPreferences("app", MODE_PRIVATE).edit().putString("bars", theme).apply();
                applyBars(theme);
            });
        }

        @JavascriptInterface
        public void share(String text) {
            runOnUiThread(() -> {
                Intent i = new Intent(Intent.ACTION_SEND);
                i.setType("text/plain");
                i.putExtra(Intent.EXTRA_SUBJECT, "账号卡包备份");
                i.putExtra(Intent.EXTRA_TEXT, text);
                startActivity(Intent.createChooser(i, "保存或发送备份"));
            });
        }

        /** Opens the installed app by package; otherwise its app link, otherwise its website. */
        @JavascriptInterface
        public String openApp(String pkg, String scheme, String web) {
            try {
                if (pkg != null && !pkg.isEmpty()) {
                    Intent i = getPackageManager().getLaunchIntentForPackage(pkg);
                    if (i != null) {
                        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                        startActivity(i);
                        return "app";
                    }
                }
            } catch (Exception ignored) {
            }
            for (String u : new String[]{scheme, web}) {
                if (u == null || u.isEmpty()) continue;
                try {
                    Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(u));
                    i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    startActivity(i);
                    return "link";
                } catch (Exception ignored) {
                }
            }
            return "none";
        }

        /** Latest accounts + passwords for the autofill service (encrypted with the Keystore). */
        @JavascriptInterface
        public void syncVault(String json) {
            try {
                Vault.save(MainActivity.this, json);
            } catch (Exception ignored) {
            }
        }

        /** "on", "off" or "unsupported" (Android 7 and older have no autofill). */
        @JavascriptInterface
        public String autofillStatus() {
            if (Build.VERSION.SDK_INT < 26) return "unsupported";
            AutofillManager am = getSystemService(AutofillManager.class);
            if (am == null || !am.isAutofillSupported()) return "unsupported";
            return am.hasEnabledAutofillServices() ? "on" : "off";
        }

        @JavascriptInterface
        public void openAutofillSettings() {
            if (Build.VERSION.SDK_INT < 26) return;
            runOnUiThread(() -> {
                try {
                    Intent i = new Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE);
                    i.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(i);
                } catch (Exception e) {
                    try {
                        startActivity(new Intent(Settings.ACTION_SETTINGS));
                    } catch (Exception ignored) {
                    }
                }
            });
        }

        /** Apps on this phone that have a launcher icon: [{"pkg","label"}]. */
        @JavascriptInterface
        public String listApps() {
            JSONArray out = new JSONArray();
            try {
                PackageManager pm = getPackageManager();
                Intent i = new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);
                List<ResolveInfo> list = pm.queryIntentActivities(i, 0);
                Set<String> seen = new HashSet<>();
                for (ResolveInfo r : list) {
                    String p = r.activityInfo.packageName;
                    if (p.equals(getPackageName()) || !seen.add(p)) continue;
                    JSONObject o = new JSONObject();
                    o.put("pkg", p);
                    o.put("label", String.valueOf(r.loadLabel(pm)));
                    out.put(o);
                }
            } catch (Exception ignored) {
            }
            return out.toString();
        }

        private final Map<String, String> iconCache = new HashMap<>();

        /** The app's real icon as a 96px PNG data URL ("" if not installed). */
        @JavascriptInterface
        public String appIcon(String pkg) {
            synchronized (iconCache) {
                String c = iconCache.get(pkg);
                if (c != null) return c;
            }
            String res = "";
            try {
                Drawable d = getPackageManager().getApplicationIcon(pkg);
                Bitmap b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888);
                Canvas cv = new Canvas(b);
                d.setBounds(0, 0, 96, 96);
                d.draw(cv);
                ByteArrayOutputStream bo = new ByteArrayOutputStream();
                b.compress(Bitmap.CompressFormat.PNG, 100, bo);
                res = "data:image/png;base64," + Base64.encodeToString(bo.toByteArray(), Base64.NO_WRAP);
            } catch (Exception ignored) {
            }
            synchronized (iconCache) {
                iconCache.put(pkg, res);
            }
            return res;
        }

        @JavascriptInterface
        public void copy(String text) {
            ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
            if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("账号卡包备份", text));
        }
    }
}
