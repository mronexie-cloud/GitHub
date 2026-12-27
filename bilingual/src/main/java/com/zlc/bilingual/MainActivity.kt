package com.zlc.bilingual

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.zlc.bilingual.ui.BilingualTheme
import com.zlc.bilingual.ui.BrowserScreen
import com.zlc.bilingual.ui.FadeUp
import com.zlc.bilingual.ui.Horizon
import com.zlc.bilingual.ui.LocalPalette
import com.zlc.bilingual.ui.Pill
import com.zlc.bilingual.ui.SettingsScreen
import com.zlc.bilingual.ui.TextTranslateScreen
import com.zlc.bilingual.ui.softCard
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
            // 手机切换深色 / 浅色时，状态栏图标跟着变
            val dark = isSystemInDarkTheme()
            LaunchedEffect(dark) { enableEdgeToEdge() }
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

    // 打开网页时，底部栏排在网页下面（不挡内容）；其他页面上，它浮在暖色的底部上
    val reading = tab == 0 && !browser.showHome
    Box(
        Modifier
            .fillMaxSize()
            .background(LocalPalette.current.bg)
    ) {
        Horizon(tall = tab == 0 && browser.showHome)
        Column(Modifier.windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    0 -> BrowserScreen(browser)
                    1 -> FadeUp(1) { TextTranslateScreen() }
                    else -> FadeUp(2) { SettingsScreen() }
                }
            }
            if (reading) TabBar(tab, { tab = it }, Modifier.navigationBarsPadding().padding(bottom = 8.dp))
        }
        if (!reading) {
            TabBar(
                tab, { tab = it },
                Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.systemBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(bottom = 12.dp),
            )
        }
    }
}

/** 悬浮的胶囊形底部栏 */
@Composable
private fun TabBar(tab: Int, onTab: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .padding(horizontal = 20.dp)
            .widthIn(max = 480.dp)
            .softCard(Pill, elevation = 10.dp)
            .fillMaxWidth()
            .height(64.dp)
            .selectableGroup(),
    ) {
        TabItem(Icons.Outlined.Language, "网页翻译", tab == 0) { onTab(0) }
        TabItem(Icons.Outlined.Translate, "文本翻译", tab == 1) { onTab(1) }
        TabItem(Icons.Outlined.Settings, "设置", tab == 2) { onTab(2) }
    }
}

@Composable
private fun RowScope.TabItem(icon: ImageVector, label: String, on: Boolean, onClick: () -> Unit) {
    val p = LocalPalette.current
    val dot by animateFloatAsState(if (on) 1f else 0f, tween(250), label = "dot")
    Box(
        Modifier
            .weight(1f)
            .fillMaxHeight()
            .selectable(on, remember { MutableInteractionSource() }, indication = null, role = Role.Tab, onClick = onClick),
    ) {
        Column(Modifier.align(Alignment.Center).padding(bottom = 7.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null, tint = if (on) p.primary else p.secondary, modifier = Modifier.size(23.dp))
            Spacer(Modifier.height(2.dp))
            Text(label, style = MaterialTheme.typography.labelSmall, color = if (on) p.tintInk else p.secondary, maxLines = 1)
        }
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 6.dp)
                .size(4.dp)
                .graphicsLayer { scaleX = dot; scaleY = dot }
                .background(p.primary, CircleShape),
        )
    }
}
