package com.zlc.pages;

import android.app.Activity;
import android.content.Intent;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.view.View;
import android.webkit.WebView;
import android.widget.ImageView;

/** Emulator helper: shows one test page (a picture or a web page from assets) without system bars unless asked. */
public class PageActivity extends Activity {
    @Override protected void onCreate(Bundle state) { super.onCreate(state); show(getIntent()); }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); show(intent); }

    private void show(Intent intent) {
        String page = intent.getStringExtra("page");
        View view;
        if (page.endsWith(".png")) {
            ImageView image = new ImageView(this);
            image.setScaleType(ImageView.ScaleType.FIT_XY);
            try { image.setImageBitmap(BitmapFactory.decodeStream(getAssets().open(page))); }
            catch (java.io.IOException e) { throw new RuntimeException(e); }
            view = image;
        } else {
            WebView web = new WebView(this);
            web.loadUrl("file:///android_asset/" + page);
            view = web;
        }
        setContentView(view);
        // "bars": keep the clock and the buttons on screen, as an ordinary app does
        boolean bars = intent.hasExtra("bars");
        if (bars) getWindow().clearFlags(android.view.WindowManager.LayoutParams.FLAG_FULLSCREEN);
        getWindow().getDecorView().setSystemUiVisibility(bars ? View.SYSTEM_UI_FLAG_VISIBLE : View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
            | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_FULLSCREEN
            | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN);
    }
}
