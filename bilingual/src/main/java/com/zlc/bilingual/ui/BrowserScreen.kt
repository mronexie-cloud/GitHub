package com.zlc.bilingual.ui

import android.content.Intent
import android.view.ViewGroup
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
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
                .padding(start = 4.dp, end = 12.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { b.showHome = true; focus.clearFocus() }) {
                Icon(Icons.Outlined.Home, contentDescription = "首页")
            }
            TextField(
                value = addr,
                onValueChange = { addr = it },
                modifier = Modifier
                    .weight(1f)
                    .onFocusChanged { editing = it.isFocused },
                singleLine = true,
                placeholder = { Text("输入网址或搜索") },
                leadingIcon = {
                    Icon(
                        if (b.url.startsWith("https://") && !b.showHome) Icons.Outlined.Lock else Icons.Outlined.Language,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                },
                trailingIcon = {
                    if (editing && addr.isNotEmpty()) {
                        IconButton(onClick = { addr = "" }) { Icon(Icons.Filled.Close, contentDescription = "清除") }
                    }
                },
                textStyle = MaterialTheme.typography.bodyMedium,
                shape = RoundedCornerShape(24.dp),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = {
                    b.load(addr)
                    focus.clearFocus()
                }),
            )
        }

        if (!b.showHome && b.progress < 100) {
            LinearProgressIndicator(
                progress = { b.progress / 100f },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp),
            )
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
                ExtendedFloatingActionButton(
                    onClick = { b.setTranslate(!b.translateOn) },
                    icon = { Icon(Icons.Outlined.Translate, contentDescription = null) },
                    text = { Text(if (b.translateOn) "显示原文" else "翻译网页") },
                    containerColor = if (b.translateOn) MaterialTheme.colorScheme.surfaceContainerHigh else MaterialTheme.colorScheme.primary,
                    contentColor = if (b.translateOn) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(16.dp),
                )
            }
        }

        if (!b.showHome) BrowserToolbar(b)
    }
}

@Composable
private fun StatusChip(text: String, loading: Boolean, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(50),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shadowElevation = 2.dp,
        modifier = modifier.padding(top = 10.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (loading) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
            }
            Text(text = text, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun BrowserToolbar(b: BrowserState) {
    val context = LocalContext.current
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp),
            horizontalArrangement = Arrangement.SpaceAround,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = { b.webView.goBack() }, enabled = b.canBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "后退")
            }
            IconButton(onClick = { b.webView.goForward() }, enabled = b.canForward) {
                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "前进")
            }
            TextButton(
                onClick = { AppSettings.updateMode(if (AppSettings.mode == "only") "dual" else "only") },
                enabled = b.translateOn,
            ) {
                Text(if (AppSettings.mode == "only") "仅译文" else "双语对照")
            }
            IconButton(onClick = { b.webView.reload() }) {
                Icon(Icons.Filled.Refresh, contentDescription = "刷新")
            }
            IconButton(onClick = {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, b.url)
                }
                context.startActivity(Intent.createChooser(send, "分享网页"))
            }) {
                Icon(Icons.Outlined.Share, contentDescription = "分享")
            }
        }
    }
}

@Composable
private fun HomePage(onOpen: (String) -> Unit) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(top = 8.dp, bottom = 8.dp)) {
                    Text(
                        text = "双语翻译",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "打开任何外文网站，每一段下面都会显示${langOf(AppSettings.target).name}翻译，原文和译文对照着看。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            items(SITES) { site ->
                Surface(
                    onClick = { onOpen(site.url) },
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = site.name.take(1),
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text(
                                text = site.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = site.desc,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    Text(
                        text = "小技巧：在任何 App 里长按选中文字，点菜单里的「双语翻译」，就能直接翻译，还能把译文替换回去。在别的 App 里分享链接给「双语翻译」，会直接打开并翻译网页。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
}
