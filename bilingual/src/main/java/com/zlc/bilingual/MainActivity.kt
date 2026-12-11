package com.zlc.bilingual

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.zlc.bilingual.ui.BilingualTheme
import com.zlc.bilingual.ui.BrowserScreen
import com.zlc.bilingual.ui.SettingsScreen
import com.zlc.bilingual.ui.TextTranslateScreen
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {

    private val openUrl = MutableStateFlow<String?>(null)
    private var browser: BrowserState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        enableEdgeToEdge()
        openUrl.value = intent?.dataString
        val state = BrowserState(this).also { browser = it }
        setContent {
            BilingualTheme {
                MainScreen(state, openUrl)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.dataString?.let { openUrl.value = it }
    }

    override fun onResume() {
        super.onResume()
        browser?.webView?.onResume()
    }

    override fun onPause() {
        browser?.webView?.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        browser?.destroy()
        browser = null
        super.onDestroy()
    }
}

@Composable
private fun MainScreen(browser: BrowserState, openUrl: MutableStateFlow<String?>) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val pendingUrl by openUrl.collectAsState()

    // 从别的 App 打开链接 / 分享链接过来
    LaunchedEffect(pendingUrl) {
        val u = pendingUrl ?: return@LaunchedEffect
        browser.load(u)
        tab = 0
        openUrl.value = null
    }

    // 设置变了，网页上的翻译跟着变
    val target = AppSettings.target
    val engine = AppSettings.engine
    LaunchedEffect(target, engine) { browser.restartTranslation() }
    val mode = AppSettings.mode
    val style = AppSettings.style
    LaunchedEffect(mode, style) { browser.applyConfig() }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 },
                    icon = { Icon(Icons.Outlined.Language, contentDescription = null) },
                    label = { Text("网页翻译") },
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 },
                    icon = { Icon(Icons.Outlined.Translate, contentDescription = null) },
                    label = { Text("文本翻译") },
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 },
                    icon = { Icon(Icons.Outlined.Settings, contentDescription = null) },
                    label = { Text("设置") },
                )
            }
        },
    ) { padding ->
        Box(
            Modifier
                .padding(padding)
                .fillMaxSize()
        ) {
            when (tab) {
                0 -> BrowserScreen(browser)
                1 -> TextTranslateScreen()
                else -> SettingsScreen()
            }
        }
    }
}
