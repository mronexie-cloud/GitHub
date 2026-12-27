package com.zlc.kabao.nat;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.webkit.*;
import android.widget.FrameLayout;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Brings the old version's cards, records and settings over on first start. The old version was a web
 * page in this same app, so its data sits in the app's web storage; a hidden page at the same address
 * reads it. Full card numbers and card photos were already in the phone's secure storage (same keys),
 * so they need no move. Nothing is deleted from the old storage.
 */
final class Migrate {
    interface Done { void done(int cards, int recs); }

    @SuppressLint({"SetJavaScriptEnabled", "AddJavascriptInterface"})
    static void run(MainActivity a, FrameLayout host, Done done) {
        WebView w = new WebView(a);
        WebSettings s = w.getSettings();
        s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setAllowFileAccess(true); s.setBlockNetworkLoads(true);
        Handler main = new Handler(Looper.getMainLooper());
        final boolean[] finished = {false};
        Runnable end = () -> { try { host.removeView(w); w.destroy(); } catch (Exception ignored) { } };
        w.addJavascriptInterface(new Object() {
            @JavascriptInterface public void got(String json) {
                main.post(() -> {
                    if (finished[0]) return; finished[0] = true;
                    int nc = -1, nr = 0;
                    try {
                        if (json != null && !json.isEmpty()) {
                            JSONObject o = new JSONObject(json);
                            JSONArray cs = o.optJSONArray("cards");
                            if (cs != null) {
                                Store.parse(json); Store.save();
                                nc = Store.cards.size(); nr = Store.recs.size();
                            }
                        }
                    } catch (Exception ignored) { }
                    end.run();
                    done.done(nc, nr);
                });
            }
        }, "N");
        w.setWebViewClient(new WebViewClient());
        w.setAlpha(0f);
        host.addView(w, 0, new FrameLayout.LayoutParams(2, 2));
        // same address family as the old page (file:///android_asset/index.html), so it sees the same storage
        w.loadUrl("file:///android_asset/migrate.html");
        main.postDelayed(() -> { if (!finished[0]) { finished[0] = true; end.run(); done.done(-2, 0); } }, 15000);
    }
}
