package com.zlc.bilingual.ui

import android.content.Intent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.Translate
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.zlc.bilingual.AppSettings
import com.zlc.bilingual.BrowserState
import com.zlc.bilingual.langOf
import kotlinx.coroutines.delay

private data class Site(val name: String, val desc: String, val url: String)

private val SITES = listOf(
    Site("BBC News", "英国新闻", "https://www.bbc.com/news"),
    Site("Reddit", "国外论坛", "https://www.reddit.com"),
    Site("X", "推特", "https://x.com/explore"),
    Site("Wikipedia", "维基百科", "https://en.wikipedia.org"),
    Site("GitHub", "热门开源项目", "https://github.com/trending"),
    Site("Hacker News", "科技资讯", "https://news.ycombinator.com"),
    Site("The Verge", "数码科技", "https://www.theverge.com"),
    Site("Medium", "博客文章", "https://medium.com"),
    Site("NHK", "日本新闻", "https://www3.nhk.or.jp/news/"),
    Site("Product Hunt", "每日新产品", "https://www.producthunt.com"),
)

@Composable
fun BrowserScreen(b: BrowserState) {
    val p = LocalPalette.current
    val focus = LocalFocusManager.current
    var editing by remember { mutableStateOf(false) }
    var addr by remember { mutableStateOf("") }

    LaunchedEffect(b.url, editing) { if (!editing) addr = b.url }
    LaunchedEffect(b.error) {
        if (b.error != null) {
            delay(3000)
            b.error = null
        }
    }

    BackHandler(enabled = !b.showHome) {
        if (b.canBack) b.webView.goBack() else b.showHome = true
    }

    Column(Modifier.fillMaxSize()) {
        // 地址栏
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = if (b.showHome) 20.dp else 12.dp, end = if (b.showHome) 20.dp else 12.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (!b.showHome) {
                GlassButton(Icons.Outlined.Home, "首页", { b.showHome = true; focus.clearFocus() })
                Spacer(Modifier.width(10.dp))
            }
            AddressPill(
                value = addr,
                onChange = { addr = it },
                editing = editing,
                onEditing = { editing = it },
                secure = b.url.startsWith("https://") && !b.showHome,
                onGo = {
                    b.load(addr)
                    focus.clearFocus()
                },
                modifier = Modifier.weight(1f),
            )
        }

        if (!b.showHome) {
            Box(Modifier.fillMaxWidth().height(3.dp)) {
                if (b.progress < 100) {
                    LinearProgressIndicator(
                        progress = { b.progress / 100f },
                        modifier = Modifier.fillMaxSize(),
                        color = p.primary,
                        trackColor = p.hairline,
                        gapSize = 0.dp,
                        drawStopIndicator = {},
                    )
                }
            }
        }

        Box(
            Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (b.showHome) {
                HomePage(onOpen = { b.load(it); focus.clearFocus() })
            } else {
                AndroidView(
                    factory = { b.webView.also { (it.parent as? ViewGroup)?.removeView(it) } },
                    modifier = Modifier.fillMaxSize(),
                )
                if (b.translateOn && b.pending > 0) {
                    StatusChip(text = "正在翻译…", loading = true, modifier = Modifier.align(Alignment.TopCenter))
                }
                b.error?.let { StatusChip(text = it, loading = false, modifier = Modifier.align(Alignment.TopCenter)) }
                Box(
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp)
                ) {
                    if (b.translateOn) {
                        Row(
                            Modifier
                                .pressable { b.setTranslate(false) }
                                .softCard(Pill, elevation = 10.dp)
                                .height(50.dp)
                                .padding(horizontal = 20.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.Translate, contentDescription = null, tint = p.primary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("显示原文", style = MaterialTheme.typography.labelLarge, color = p.ink)
                        }
                    } else {
                        PrimaryPill("翻译网页", { b.setTranslate(true) }, icon = Icons.Outlined.Translate)
                    }
                }
            }
        }

        if (!b.showHome) BrowserToolbar(b)
    }
}

/** 地址 / 搜索框：药丸形，右边是橙色的“前往”圆按钮 */
@Composable
private fun AddressPill(
    value: String,
    onChange: (String) -> Unit,
    editing: Boolean,
    onEditing: (Boolean) -> Unit,
    secure: Boolean,
    onGo: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalPalette.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.onFocusChanged { onEditing(it.isFocused) },
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = p.ink),
        cursorBrush = SolidColor(p.primary),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
        decorationBox = { field ->
            Row(
                Modifier
                    .height(52.dp)
                    .background(p.card, Pill)
                    .border(1.5.dp, if (editing) p.primary else p.border, Pill)
                    .padding(start = 18.dp, end = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    if (secure) Icons.Outlined.Lock else Icons.Outlined.Language,
                    contentDescription = null,
                    tint = p.secondary,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) Text("输入网址或搜索", style = MaterialTheme.typography.bodyLarge, color = p.tertiary, maxLines = 1)
                    field()
                }
                if (editing && value.isNotEmpty()) {
                    GlassButton(Icons.Filled.Close, "清除", { onChange("") }, size = 36.dp, tint = p.secondary, container = Color.Transparent)
                    Spacer(Modifier.width(6.dp))
                }
                if (editing || value.isEmpty()) {
                    GlassButton(
                        Icons.AutoMirrored.Filled.ArrowForward, "前往", { if (value.isNotBlank()) onGo() },
                        size = 38.dp, tint = Color.White, container = p.primary,
                    )
                }
            }
        },
    )
}

@Composable
private fun StatusChip(text: String, loading: Boolean, modifier: Modifier = Modifier) {
    val p = LocalPalette.current
    Row(
        modifier
            .padding(top = 12.dp)
            .softCard(Pill)
            .height(40.dp)
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            Orb(18.dp, breathing = true)
            Spacer(Modifier.width(9.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = p.ink)
    }
}

@Composable
private fun BrowserToolbar(b: BrowserState) {
    val context = LocalContext.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassButton(Icons.AutoMirrored.Filled.ArrowBack, "后退", { b.webView.goBack() }, enabled = b.canBack)
        GlassButton(Icons.AutoMirrored.Filled.ArrowForward, "前进", { b.webView.goForward() }, enabled = b.canForward)
        SoftPill(
            if (AppSettings.mode == "only") "仅译文" else "双语对照",
            { AppSettings.updateMode(if (AppSettings.mode == "only") "dual" else "only") },
            enabled = b.translateOn,
            height = 42.dp,
        )
        GlassButton(Icons.Filled.Refresh, "刷新", { b.webView.reload() })
        GlassButton(Icons.Outlined.Share, "分享", {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, b.url)
            }
            context.startActivity(Intent.createChooser(send, "分享网页"))
        })
    }
}

@Composable
private fun HomePage(onOpen: (String) -> Unit) {
    val p = LocalPalette.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 12.dp, bottom = TabBarSpace),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = buildAnnotatedString {
                            append("双语")
                            withStyle(SpanStyle(color = p.primary)) { append("翻译") }
                        },
                        style = MaterialTheme.typography.headlineLarge,
                        color = p.ink,
                        modifier = Modifier.weight(1f),
                    )
                    Orb(72.dp)
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "打开任何外文网站，每一段下面都会显示${langOf(AppSettings.target).name}翻译，原文和译文对照着看。",
                    style = MaterialTheme.typography.bodyLarge,
                    color = p.text,
                )
            }
        }
        items(SITES) { site ->
            Row(
                modifier = Modifier
                    .pressable { onOpen(site.url) }
                    .softCard()
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(p.tint, RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = site.name.take(1), style = MaterialTheme.typography.titleLarge, color = p.tintInk)
                }
                Spacer(Modifier.width(11.dp))
                Column {
                    Text(
                        text = site.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = p.ink,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = site.desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = p.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.padding(top = 6.dp).softCard(RoundedCornerShape(24.dp), color = p.warm)) {
                Text(
                    text = "小技巧：在任何 App 里长按选中文字，点菜单里的「双语翻译」，就能直接翻译，还能把译文替换回去。在别的 App 里分享链接给「双语翻译」，会直接打开并翻译网页。",
                    style = MaterialTheme.typography.bodyMedium,
                    color = p.text,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }
}
