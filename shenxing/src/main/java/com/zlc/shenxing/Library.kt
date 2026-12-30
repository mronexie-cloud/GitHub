package com.zlc.shenxing

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun NameDialog(title: String, name: String, group: String?, onClose: () -> Unit, hint: String = "名称", empty: Boolean = false, onDone: (String, String) -> Unit) {
    var n by remember { mutableStateOf(name) }
    var g by remember { mutableStateOf(group ?: "") }
    Dialog(onClose) {
        Column(Modifier.background(pal.card, RoundedCornerShape(26.dp)).padding(20.dp)) {
            Txt(title, T.title, modifier = Modifier.padding(bottom = 14.dp))
            Field(n, { n = it }, hint, Modifier.fillMaxWidth())
            if (group != null) { Spacer(Modifier.height(10.dp)); Field(g, { g = it }, "分组（可不填），如 公司、旅行", Modifier.fillMaxWidth()) }
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Big("取消", Modifier.weight(1f), bg = pal.sunk, fg = pal.ink, onClick = onClose)
                Big("保存", Modifier.weight(1f), enabled = empty || n.isNotBlank()) { onDone(n.trim(), g.trim()) }
            }
        }
    }
}

@Composable
private fun Empty(icon: ImageVector, title: String, text: String) = Column(Modifier.fillMaxWidth().padding(top = 90.dp, start = 40.dp, end = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
    Ico(icon, null, pal.ink3, 40.dp)
    Txt(title, T.head, modifier = Modifier.padding(top = 14.dp, bottom = 4.dp))
    Txt(text, T.small.copy(textAlign = TextAlign.Center), pal.ink2)
}

@Composable
private fun ActionRow(icon: ImageVector, text: String, danger: Boolean = false, onClick: () -> Unit) = Row(Modifier.fillMaxWidth().press(onClick = onClick).heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
    val c = if (danger) pal.seal else pal.ink
    Ico(icon, null, c, 21.dp); Spacer(Modifier.width(14.dp)); Txt(text, T.body, c)
}

@Composable
fun LibraryScreen(a: AppState) {
    val favs by Store.favs.collectAsStateWithLifecycle()
    val recent by Store.recent.collectAsStateWithLifecycle()
    val routes by Store.routes.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    var group by remember { mutableStateOf<String?>(null) }
    var place by remember { mutableStateOf<Place?>(null) }
    var route by remember { mutableStateOf<Route?>(null) }
    var edit by remember { mutableStateOf<Place?>(null) }
    var editRoute by remember { mutableStateOf<Route?>(null) }
    var out by remember { mutableStateOf<Route?>(null) }
    val scope = rememberCoroutineScope()
    val res = a.context.contentResolver
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) scope.launch {
            val t = withContext(Dispatchers.IO) { runCatching { res.openInputStream(u)!!.bufferedReader().use { it.readText() } }.getOrNull() }
            val pts = withContext(Dispatchers.Default) { t?.let(Parse::trackFile) }.orEmpty()
            if (pts.size < 2) a.say("这个文件里没有轨迹，请选 GPX 或 KML 文件")
            else {
                val n = Regex("<name>(?:<!\\[CDATA\\[)?([^<\\]]{1,40})").find(t!!)?.groupValues?.get(1)?.trim()?.ifBlank { null } ?: "导入的轨迹"
                Store.addRoute(n, pts, Loop.ONCE); tab = 1; a.say("已导入，共 ${pts.size} 个点")
            }
        }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/gpx+xml")) { u: Uri? ->
        val r = out; out = null
        if (u != null && r != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { res.openOutputStream(u, "wt")!!.use { it.write(Parse.gpx(r.name, r.pts).toByteArray()) } }.isSuccess }
            a.say(if (ok) "已导出" else "导出失败，换个文件夹再试")
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopBar("收藏与记录", { a.screen = Screen.HOME }) {
            if (tab == 1) Box(Modifier.size(48.dp).press(label = "导入轨迹文件") { pick.launch(arrayOf("*/*")) }, Alignment.Center) { Ico(Icons.Rounded.FileOpen, "导入轨迹文件") }
            if (tab == 2 && recent.isNotEmpty()) Box(Modifier.height(48.dp).press { Store.clearRecent(); a.say("最近记录已清空") }.padding(horizontal = 12.dp), Alignment.Center) { Txt("清空", T.bold, pal.seal) }
        }
        Segments(listOf("地点", "路线", "最近"), tab, Modifier.padding(horizontal = 16.dp).fillMaxWidth()) { tab = it }
        val groups = favs.map { it.group }.filter { it.isNotBlank() }.distinct()
        if (tab == 0 && groups.isNotEmpty()) Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chip("全部", group == null) { group = null }
            groups.forEach { g -> Chip(g, group == g) { group = if (group == g) null else g } }
        }
        LazyColumn(Modifier.weight(1f).padding(top = 8.dp), contentPadding = PaddingValues(bottom = 40.dp)) {
            when (tab) {
                0 -> {
                    val l = favs.filter { group == null || group !in groups || it.group == group }
                    if (l.isEmpty()) item { Empty(Icons.Rounded.StarOutline, "还没有收藏", "在地图上选好位置，点卡片右边的星星") }
                    items(l, { it.id }) { p ->
                        PlaceRow(Icons.Rounded.Star, p.name, p.group.ifBlank { Fmt.ll(p.p, 5) }, { a.show(p.p, p.name) }) {
                            Box(Modifier.size(46.dp).press(label = "更多") { place = p }, Alignment.Center) { Ico(Icons.Rounded.MoreHoriz, "更多", pal.ink3) }
                        }
                    }
                }
                1 -> {
                    if (routes.isEmpty()) item { Empty(Icons.Rounded.Route, "还没有路线", "在首页切到「路线」画一条保存，或点右上角导入 GPX、KML 文件") }
                    items(routes, { it.id }) { r ->
                        PlaceRow(Icons.Rounded.Route, r.name, "${Fmt.dist(remember(r.id) { Track(r.pts, r.loop).length })}  ${r.loop.label}", { a.loadRoute(r.name, r.pts, r.loop) }) {
                            Box(Modifier.size(46.dp).press(label = "更多") { route = r }, Alignment.Center) { Ico(Icons.Rounded.MoreHoriz, "更多", pal.ink3) }
                        }
                    }
                }
                else -> {
                    if (recent.isEmpty()) item { Empty(Icons.Rounded.History, "没有最近记录", "每次开始模拟或传送的位置会记在这里") }
                    items(recent, { it.id }) { p ->
                        PlaceRow(Icons.Rounded.History, p.name, SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(p.at)), { a.show(p.p, p.name) }) {
                            Box(Modifier.size(46.dp).press(label = "删除") { Store.delRecent(p.id) }, Alignment.Center) { Ico(Icons.Rounded.Close, "删除", pal.ink3, 19.dp) }
                        }
                    }
                }
            }
        }
    }
    place?.let { p ->
        Sheet({ place = null }) {
            Txt(p.name, T.title, modifier = Modifier.padding(vertical = 8.dp), lines = 1)
            ActionRow(Icons.Rounded.PlayArrow, if (Engine.live.value.running) "直接传送过去" else "从这里开始模拟") { place = null; a.screen = Screen.HOME; a.startHere(p.p, p.name) }
            ActionRow(Icons.Rounded.Edit, "改名或分组") { edit = p; place = null }
            ActionRow(Icons.Rounded.ContentCopy, "复制坐标") { place = null; a.copyFor = p.p }
            ActionRow(Icons.Rounded.DeleteOutline, "删除", true) { Store.delFav(p.id); place = null }
        }
    }
    route?.let { r ->
        Sheet({ route = null }) {
            Txt(r.name, T.title, modifier = Modifier.padding(vertical = 8.dp), lines = 1)
            ActionRow(Icons.Rounded.Edit, "改名") { editRoute = r; route = null }
            ActionRow(Icons.Rounded.SwapHoriz, "反向走") { a.loadRoute(r.name + "（反向）", r.pts.reversed(), r.loop); route = null }
            ActionRow(Icons.Rounded.IosShare, "导出 GPX 文件") { out = r; route = null; save.launch(r.name.replace(Regex("[\\\\/:*?\"<>|]"), "_") + ".gpx") }
            ActionRow(Icons.Rounded.DeleteOutline, "删除", true) { Store.delRoute(r.id); route = null }
        }
    }
    edit?.let { p -> NameDialog("编辑收藏", p.name, p.group, { edit = null }) { n, g -> Store.editFav(p.id, n, g); edit = null } }
    editRoute?.let { r -> NameDialog("路线改名", r.name, null, { editRoute = null }) { n, _ -> Store.renameRoute(r.id, n); editRoute = null } }
}
