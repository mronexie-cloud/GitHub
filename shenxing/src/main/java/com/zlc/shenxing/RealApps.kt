package com.zlc.shenxing

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

private data class AppRow(val pkg: String, val label: String)

private fun installed(c: Context, first: Set<String>): List<AppRow> {
    val pm = c.packageManager
    val byName = Collator.getInstance(Locale.CHINA)
    return pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { AppRow(it.activityInfo.packageName, it.activityInfo.applicationInfo.loadLabel(pm).toString()) }
        .distinctBy { it.pkg }.filter { it.pkg != c.packageName }
        .sortedWith(compareByDescending<AppRow> { it.pkg in first }.then { a, b -> byName.compare(a.label, b.label) })
}

@Composable
private fun AppIcon(c: Context, pkg: String) {
    val img by produceState<ImageBitmap?>(null, pkg) {
        value = withContext(Dispatchers.IO) { runCatching { c.packageManager.getApplicationIcon(pkg).toBitmap(120, 120).asImageBitmap() }.getOrNull() }
    }
    val i = img
    if (i != null) Image(i, null, Modifier.size(40.dp)) else Box(Modifier.size(40.dp).background(pal.sunk, RoundedCornerShape(12.dp)))
}

/** Apps that always get the real position. */
@Composable
fun RealAppsScreen(a: AppState) {
    val c = a.context
    val prefs by Store.prefs.collectAsStateWithLifecycle()
    var ok by remember { mutableStateOf(FrontApps.allowed(c)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { ok = FrontApps.allowed(c) }
    var q by remember { mutableStateOf("") }
    // chosen ones go first, in the order they had when the page opened, so rows don't jump while tapping
    val all by produceState<List<AppRow>?>(null) { val first = Store.prefs.value.realApps; value = withContext(Dispatchers.IO) { runCatching { installed(c, first) }.getOrDefault(emptyList()) } }
    Column(Modifier.fillMaxSize()) {
        TopBar("用真实位置的应用", { a.screen = Screen.SETTINGS })
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 40.dp)) {
            item {
                Txt("打开勾选的应用时，模拟自动暂停，它拿到的是真实位置。离开约 ${Guard.HOLD / 1000} 秒后自动继续。", T.body, pal.ink2, Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 14.dp))
            }
            if (!ok) item {
                Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp).fillMaxWidth().background(pal.card, RoundedCornerShape(22.dp)).padding(16.dp)) {
                    Txt("还差一个权限", T.head)
                    Txt("在「使用情况访问权限」里打开神行定位，它才知道哪个应用正在使用。只在模拟时查看，不保存也不上传。", T.small, pal.ink2, Modifier.padding(top = 5.dp))
                    Txt("如果开关是灰的：长按神行定位图标进应用信息，点右上角菜单，选「允许受限制的设置」，再回来打开。", T.small, pal.ink3, Modifier.padding(top = 5.dp, bottom = 13.dp))
                    Big("去打开", Modifier.fillMaxWidth()) {
                        a.open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS, Uri.parse("package:${c.packageName}")), Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                    }
                }
            }
            item { Field(q, { q = it }, "找应用", Modifier.padding(horizontal = 16.dp).padding(bottom = 8.dp).fillMaxWidth(), bg = pal.card, lead = Icons.Rounded.Search) }
            val l = all
            if (l == null) item { Box(Modifier.fillMaxWidth().padding(30.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(26.dp), pal.seal, 3.dp) } }
            else {
                val s = q.trim()
                val shown = l.filter { s.isEmpty() || it.label.contains(s, true) }
                if (shown.isEmpty()) item { Txt("没有找到「$s」", T.body, pal.ink2, Modifier.padding(24.dp)) }
                items(shown, { it.pkg }) { r ->
                    val on = r.pkg in prefs.realApps
                    fun flip() = Store.set { it.copy(realApps = if (on) it.realApps - r.pkg else it.realApps + r.pkg) }
                    Row(Modifier.fillMaxWidth().press(label = r.label, onClick = ::flip).padding(start = 20.dp, end = 18.dp).heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(c, r.pkg)
                        Txt(r.label, T.body, modifier = Modifier.weight(1f).padding(horizontal = 14.dp), lines = 1)
                        Tick(on, r.label) { flip() }
                    }
                }
            }
        }
    }
}
