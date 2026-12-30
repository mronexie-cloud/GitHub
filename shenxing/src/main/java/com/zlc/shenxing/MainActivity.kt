package com.zlc.shenxing

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope

class MainActivity : ComponentActivity() {
    private lateinit var app: AppState

    override fun onCreate(b: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(b)
        Engine.recover(this)
        app = AppState(this, lifecycleScope)
        setContent { ShenxingTheme { Root(app) } }
        if (b == null) take(intent)
    }

    override fun onNewIntent(i: Intent) { super.onNewIntent(i); take(i) }

    private fun take(i: Intent?) {
        when (i?.action) {
            Intent.ACTION_SEND -> i.getStringExtra(Intent.EXTRA_TEXT)?.let(app::incoming)
            Intent.ACTION_VIEW -> i.dataString?.let(app::incoming)
        }
    }
}
