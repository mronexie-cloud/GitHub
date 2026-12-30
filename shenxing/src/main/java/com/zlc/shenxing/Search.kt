package com.zlc.shenxing

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.launch

@Composable
fun PlaceRow(icon: ImageVector, name: String, detail: String, onClick: () -> Unit, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().press(onClick = onClick).padding(start = 18.dp, end = 10.dp).heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(pal.sunk, RoundedCornerShape(12.dp)), Alignment.Center) { Ico(icon, null, pal.ink2, 19.dp) }
        Column(Modifier.weight(1f).padding(horizontal = 13.dp, vertical = 9.dp)) {
            Txt(name, T.bold, lines = 1)
            if (detail.isNotBlank()) Txt(detail, T.small, pal.ink2, lines = 1)
        }
        trailing()
    }
}

/** Shared by the full-screen search and the floating window. */
class SearchState {
    var q by mutableStateOf("")
    var found by mutableStateOf<List<Found>?>(null)
    var asked by mutableStateOf("")
    var loading by mutableStateOf(false)
    var failed by mutableStateOf(false)
    suspend fun run(a: android.content.Context, near: LL?) {
        val s = q.trim()
        if (s.isEmpty() || loading) return
        loading = true; failed = false; asked = s
        found = try { Net.search(a, s, near) } catch (e: java.io.IOException) { failed = true; null }
        loading = false
    }
}

@Composable
fun SearchScreen(a: AppState) {
    val s = remember { SearchState() }
    val focus = remember { FocusRequester() }
    val kb = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    val favs by Store.favs.collectAsStateWithLifecycle()
    val recent by Store.recent.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { focus.requestFocus() }
    fun go() {
        val plain = Parse.plain(s.q)
        when {
            plain != null -> { a.coordText = s.q.trim() }
            Parse.url(s.q) != null || s.q.startsWith("geo:") -> a.incoming(s.q)
            else -> { kb?.hide(); scope.launch { s.run(a.context, a.ctl.center) } }
        }
    }
    Column(Modifier.fillMaxSize().background(pal.page).statusBarsPadding().imePadding()) {
        Row(Modifier.padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(48.dp).press(label = "返回") { a.screen = Screen.HOME }, Alignment.Center) { Ico(Icons.AutoMirrored.Rounded.ArrowBack, "返回", size = 24.dp) }
            Field(s.q, { s.q = it; if (it.isBlank()) { s.found = null; s.failed = false } }, "地点、坐标或地图链接", Modifier.weight(1f).focusRequester(focus),
                KeyboardOptions(imeAction = ImeAction.Search), KeyboardActions(onSearch = { go() }), bg = pal.card)
        }
        val q = s.q.trim()
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (q.isEmpty()) {
                item { PlaceRow(Icons.Rounded.ContentPaste, "粘贴", "识别剪贴板里的坐标，或高德、百度、谷歌地图链接", { a.clip()?.let(a::incoming) ?: a.say("剪贴板是空的") }) }
                item { PlaceRow(Icons.Rounded.Pin, "输入坐标", "支持高德、GPS、百度三种坐标", { a.coordText = "" }) }
            } else when {
                Parse.plain(q) != null -> item { PlaceRow(Icons.Rounded.Pin, "前往坐标 $q", "点按选择坐标类型", ::go) }
                Parse.url(q) != null -> item { PlaceRow(Icons.Rounded.Link, "打开这个地图链接", q, ::go) }
                s.loading -> item { Row(Modifier.fillMaxWidth().padding(28.dp), Arrangement.Center) { CircularProgressIndicator(Modifier.size(26.dp), pal.seal, 3.dp) } }
                s.failed -> item { PlaceRow(Icons.Rounded.WifiOff, "没连上搜索服务", "检查网络后点按重试，或直接在地图上选点", ::go) }
                s.found == null || s.asked != q -> item { PlaceRow(Icons.Rounded.Search, "搜索「$q」", "", ::go) }
                s.found!!.isEmpty() -> item { PlaceRow(Icons.Rounded.SearchOff, "没有找到「$q」", "换成更完整的名字，比如加上城市名", ::go) }
                else -> items(s.found!!) { f -> PlaceRow(Icons.Rounded.Place, f.name, (if (f.rough) "位置可能略有偏差  " else "") + f.detail, { a.show(f.p, f.name) }) }
            }
            val fs = favs.filter { q.isEmpty() || it.name.contains(q, true) || it.group.contains(q, true) }.take(if (q.isEmpty()) 30 else 5)
            val rs = recent.filter { q.isEmpty() || it.name.contains(q, true) }.take(if (q.isEmpty()) 30 else 5)
            if (fs.isNotEmpty()) item { Txt("收藏", T.small, pal.ink2, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp)) }
            items(fs, { "f${it.id}" }) { p -> PlaceRow(Icons.Rounded.Star, p.name, p.group.ifBlank { Fmt.ll(p.p, 5) }, { a.show(p.p, p.name) }) }
            if (rs.isNotEmpty()) item { Txt("最近", T.small, pal.ink2, Modifier.padding(start = 20.dp, top = 16.dp, bottom = 4.dp)) }
            items(rs, { "r${it.id}" }) { p -> PlaceRow(Icons.Rounded.History, p.name, Fmt.ll(p.p, 5), { a.show(p.p, p.name) }) }
        }
    }
}

@Composable
fun CoordSheet(a: AppState) {
    val start = a.coordText ?: return
    var t by remember(start) { mutableStateOf(start) }
    var d by remember { mutableStateOf(Datum.GCJ) }
    val p = Parse.plain(t)
    val inChina = p == null || Coord.shifted(Coord.toWgs(p, Datum.WGS))
    fun go() { val x = p ?: return; a.coordText = null; a.show(Coord.toWgs(x, d), null) }
    Sheet({ a.coordText = null }) {
        Txt("前往坐标", T.title, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp))
        Field(t, { t = it }, "纬度, 经度（先后都能识别）", Modifier.fillMaxWidth(), KeyboardOptions(imeAction = ImeAction.Go), KeyboardActions(onGo = { go() }))
        Txt(when { t.isBlank() -> "例如 39.90872, 116.39748"; p == null -> "还不是完整的坐标"; else -> "纬度 ${p.lat}，经度 ${p.lng}" }, T.num, if (t.isNotBlank() && p == null) pal.seal else pal.ink2, Modifier.padding(start = 4.dp, top = 8.dp))
        Spacer(Modifier.height(16.dp))
        Txt("这个坐标从哪里来的", T.small, pal.ink2, Modifier.padding(start = 4.dp, bottom = 8.dp))
        Segments(Datum.entries.map { it.label }, d.ordinal, Modifier.fillMaxWidth(), 44.dp) { d = Datum.entries[it] }
        Txt(if (inChina || d == Datum.BD) d.hint + "。选错会偏几百米。" else "海外坐标不受影响，选哪个都一样。", T.small, pal.ink3, Modifier.padding(start = 4.dp, top = 8.dp))
        Spacer(Modifier.height(18.dp))
        Big("在地图上查看", Modifier.fillMaxWidth(), enabled = p != null) { go() }
    }
}

@Composable
fun CopySheet(a: AppState) {
    val p = a.copyFor ?: return
    Sheet({ a.copyFor = null }) {
        Txt("复制坐标", T.title, modifier = Modifier.padding(top = 6.dp, bottom = 8.dp))
        Datum.entries.forEach { d ->
            val s = Fmt.ll(Coord.fromWgs(p, d))
            Row(Modifier.fillMaxWidth().press { a.copy(s); Store.set { it.copy(copyDatum = d) }; a.copyFor = null }.heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Txt(d.label, T.bold); Txt(s, T.num, pal.ink2) }
                Ico(Icons.Rounded.ContentCopy, "复制", pal.ink3, 18.dp)
            }
        }
    }
}
