package com.zlc.vdl;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.os.Bundle;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.LinearLayout;
import android.widget.TextView;

/** In-app browser for a platform: visiting (or signing in) gives the cookies some platforms require. */
public class LoginActivity extends Activity {
    private WebView web;
    private boolean autoDone;

    @SuppressLint("SetJavaScriptEnabled")
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String platform = getIntent().getStringExtra("platform");
        boolean auto = getIntent().getBooleanExtra("auto", false);
        String home = Engine.platformHome(platform);
        if (home == null) { finish(); return; }

        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(getColor(R.color.bg));
        TextView title = Look.text(this, Engine.platformName(platform), R.color.accent, 19, true);
        TextView sub = Look.text(this, auto ? "正在获取 Cookie…" : "登录后点“完成”", R.color.ink2, 13, false);
        TextView done = Look.capsule(this, "完成", true);
        done.setOnClickListener(v -> close());
        LinearLayout bar = Look.bar(this, title, sub, done);
        root.addView(bar);

        web = new WebView(this);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        CookieManager.getInstance().setAcceptCookie(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web, true);
        web.setWebViewClient(new WebViewClient() {
            @Override
            public void onPageFinished(WebView view, String url) {
                if (auto && !autoDone) {
                    autoDone = true;
                    web.postDelayed(() -> close(), 6000);
                }
            }
        });
        root.addView(web, new LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1));
        setContentView(root);
        web.loadUrl(home);
        if (auto) web.postDelayed(this::close, 15000); // never get stuck if the page keeps loading
    }

    private void close() {
        if (isFinishing()) return;
        CookieManager.getInstance().flush();
        Engine.writeCookies();
        setResult(RESULT_OK);
        finish();
    }

    @Override
    public void onBackPressed() {
        if (web != null && web.canGoBack()) web.goBack();
        else close();
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
