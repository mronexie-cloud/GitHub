package com.zlc.shenxing

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.Slider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.roundToInt

@Composable
private fun Line(title: String, value: String? = null, sub: String? = null, onClick: (() -> Unit)? = null, trailing: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(onClick = onClick) else Modifier).padding(horizontal = 16.dp).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(vertical = 9.dp)) { Txt(title); if (sub != null) Txt(sub, T.small, pal.ink3) }
        if (value != null) Txt(value, T.num.copy(fontSize = T.body.fontSize), pal.ink2, Modifier.padding(start = 10.dp))
        if (trailing != null) { Spacer(Modifier.width(10.dp)); trailing() }
        else if (onClick != null) { Spacer(Modifier.width(4.dp)); Ico(Icons.Rounded.ChevronRight, null, pal.ink3, 20.dp) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Slide(title: String, value: Float, range: ClosedFloatingPointRange<Float>, show: (Float) -> String, steps: Int = 0, onDone: (Float) -> Unit) {
    var v by remember(value) { mutableFloatStateOf(value) }
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp)) {
        Row { Txt(title, modifier = Modifier.weight(1f)); Txt(show(v), T.num.copy(fontSize = T.body.fontSize), pal.ink2) }
        Slider(v, { v = it }, onValueChangeFinished = { onDone(v) }, valueRange = range, steps = steps, modifier = Modifier.height(42.dp),
            thumb = { Box(Modifier.size(26.dp).shadow(3.dp, CircleShape).background(Color.White, CircleShape)) },
            track = { s ->
                val f = ((s.value - s.valueRange.start) / (s.valueRange.endInclusive - s.valueRange.start)).coerceIn(0f, 1f)
                Box(Modifier.fillMaxWidth().height(5.dp).background(if (pal.dark) Color(0xFF3A3F45) else Color(0xFFE4E1DA), CircleShape)) { Box(Modifier.fillMaxHeight().fillMaxWidth(f).background(pal.seal, CircleShape)) }
            })
    }
}

@Composable
fun SettingsScreen(a: AppState) {
    val p by Store.prefs.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val res = a.context.contentResolver
    var key by remember { mutableStateOf(false) }
    val backup = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { u: Uri? ->
        if (u != null) scope.launch {
            // the search key is the user's own secret, it stays out of a file that may get shared
            val t = Store.export().apply { getJSONObject("prefs").run { remove("key"); remove("real") } }.toString(1)
            val ok = withContext(Dispatchers.IO) { runCatching { res.openOutputStream(u, "wt")!!.use { it.write(t.toByteArray()) } }.isSuccess }
            a.say(if (ok) "备份已保存" else "保存失败，换个文件夹再试")
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u: Uri? ->
        if (u != null) scope.launch {
            val t = withContext(Dispatchers.IO) { runCatching { res.openInputStream(u)!!.bufferedReader().use { it.readText() } }.getOrNull() }
            val n = t?.let(Store::import)
            a.say(if (n == null) "这不是虚拟定位的备份文件" else "已恢复 ${n.first} 个地点、${n.second} 条路线")
        }
    }
    Column(Modifier.fillMaxSize()) {
        TopBar("设置", { a.screen = Screen.HOME })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(bottom = 30.dp)) {
            Group {
                Line("开启向导", sub = "模拟位置、悬浮窗、后台运行", onClick = { a.screen = Screen.SETUP })
                Hair()
                val n = p.realApps.size
                Line("用真实位置的应用", if (n == 0) "未设置" else "$n 个", if (n > 0 && !FrontApps.allowed(a.context)) "还没开权限，点进去打开" else "打开它们时自动暂停模拟", { a.screen = Screen.REAL })
            }
            Group("移动速度（公里/小时）") {
                // log scale: fine steps when walking, room for a car
                val lo = ln(1f); val hi = ln(150f)
                p.speeds.forEachIndexed { i, s ->
                    if (i > 0) Hair()
                    Slide(Prefs.GAITS[i], ln((s * 3.6).toFloat()).coerceIn(lo, hi), lo..hi, { "%.1f".format(exp(it)) }) { v -> Store.set { it.copy(speeds = it.speeds.toMutableList().also { l -> l[i] = (exp(v) * 10).roundToInt() / 36.0 }) } }
                }
                Hair()
                Line("速度自然起伏", sub = "在设定速度上下约一成浮动") { Tick(p.wave, "速度自然起伏") { v -> Store.set { it.copy(wave = v) } } }
            }
            Group("定位数据") {
                Slide("海拔", p.altitude.toFloat(), 0f..500f, { "${it.roundToInt()} 米" }) { v -> Store.set { it.copy(altitude = v.roundToInt().toDouble()) } }
                Hair()
                Slide("精度", p.accuracy.toFloat(), 1f..50f, { "${it.roundToInt()} 米" }) { v -> Store.set { it.copy(accuracy = v.roundToInt().toDouble()) } }
                Hair()
                Slide("随机偏移", p.drift.toFloat(), 0f..30f, { if (it < .5f) "关" else "最多 ${it.roundToInt()} 米" }) { v -> Store.set { it.copy(drift = v.roundToInt().toDouble()) } }
            }
            Group("悬浮摇杆") {
                Line("开始模拟时自动显示") { Tick(p.autoJoy, "自动显示摇杆") { v -> Store.set { it.copy(autoJoy = v) } } }
                Hair()
                Column(Modifier.padding(16.dp)) { Txt("大小", modifier = Modifier.padding(bottom = 9.dp)); Segments(listOf("小", "中", "大"), p.joySize, Modifier.fillMaxWidth()) { v -> Store.set { it.copy(joySize = v) } } }
                Hair()
                Slide("不透明度", p.joyAlpha.toFloat(), .3f..1f, { "${(it * 100).roundToInt()}%" }) { v -> Store.set { it.copy(joyAlpha = v.toDouble()) } }
                Hair()
                Line("震动反馈") { Tick(p.haptic, "震动反馈") { v -> Store.set { it.copy(haptic = v) } } }
            }
            Group("最近记录") {
                val opts = listOf(7, 30, 90, 0)
                Column(Modifier.padding(16.dp)) { Txt("保留多久", modifier = Modifier.padding(bottom = 9.dp)); Segments(listOf("7 天", "30 天", "90 天", "一直"), opts.indexOf(p.keepDays).coerceAtLeast(0), Modifier.fillMaxWidth()) { v -> Store.set { it.copy(keepDays = opts[v]) } } }
            }
            Group("搜索", "不填也能搜索。填了自己在高德开放平台申请的免费 Key，国内店铺和小区会更全。") {
                Line("高德搜索 Key", if (p.amapKey.isBlank()) "未填" else "已填", onClick = { key = true })
            }
            Group("备份", "收藏、路线和设置都只存在这台手机里。") {
                Line("导出备份", onClick = { backup.launch("虚拟定位备份.json") })
                Hair()
                Line("从备份恢复", onClick = { restore.launch(arrayOf("*/*")) })
            }
            Txt("虚拟定位 ${BuildConfig.VERSION_NAME}\n请用于开发测试和保护隐私，不要用来打卡作弊或骗取利益。", T.small, pal.ink3, Modifier.padding(horizontal = 30.dp, vertical = 24.dp))
        }
    }
    if (key) NameDialog("高德搜索 Key", p.amapKey, null, { key = false }, "Web 服务类型的 Key，留空就是不用", true) { n, _ -> Store.set { it.copy(amapKey = n) }; key = false }
}

@Composable
private fun Step(n: Int, title: String, text: String, done: Boolean, must: Boolean, button: String, onClick: () -> Unit) {
    Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp).fillMaxWidth().background(pal.card, RoundedCornerShape(22.dp)).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(30.dp).background(if (done) pal.liveSoft else pal.sunk, CircleShape), Alignment.Center) {
                if (done) Ico(Icons.Rounded.Check, "已完成", pal.live, 19.dp) else Txt("$n", T.bold, pal.ink2)
            }
            Txt(title, T.head, modifier = Modifier.weight(1f).padding(start = 12.dp))
            Txt(if (done) "已完成" else if (must) "必需" else "可选", T.small, if (done) pal.live else if (must) pal.seal else pal.ink3)
        }
        if (!done) {
            Txt(text, T.small, pal.ink2, Modifier.padding(start = 42.dp, top = 6.dp, bottom = 12.dp))
            Big(button, Modifier.padding(start = 42.dp).fillMaxWidth(), bg = if (must) pal.main else pal.sunk, fg = if (must) pal.onMain else pal.ink, onClick = onClick)
        }
    }
}

@Composable
fun SetupScreen(a: AppState) {
    val c = a.context
    var tick by remember { mutableIntStateOf(0) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { tick++ }
    val dev = remember(tick) { Engine.devOn(c) }
    val mock = remember(tick) { Engine.isMockApp(c) }
    val over = remember(tick) { Engine.canOverlay(c) }
    val power = remember(tick) { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    val note = remember(tick) { Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(c, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val askNote = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        tick++
        if (!ok) a.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
    }
    fun leave() { if (!Store.prefs.value.agreed) Store.set { it.copy(agreed = true) }; a.screen = Screen.HOME }
    // Settings scrolls to and highlights the row named in this argument
    fun dev(key: String) = Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS).putExtra(":settings:fragment_args_key", key)
        .putExtra(":settings:show_fragment_args", Bundle().apply { putString(":settings:fragment_args_key", key) })
    Column(Modifier.fillMaxSize()) {
        TopBar("开启向导", ::leave)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Txt(if (mock) "可以开始模拟了" else "先做完前两步", T.title.copy(fontSize = T.title.fontSize * 1.35f, lineHeight = T.title.lineHeight * 1.3f), modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp))
            Txt(if (mock) "下面没勾上的几项是可选的。" else "用的是安卓自带的模拟位置功能，不需要 Root。回到这里会自动打勾。", T.body, pal.ink2, Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 12.dp))
            Step(1, "打开开发者模式", "在「版本信息」里连点「版本号」7 次。一加、OPPO 的路径是：设置 > 关于本机 > 版本信息。", dev || mock, true, "打开关于本机") { a.open(Intent(Settings.ACTION_DEVICE_INFO_SETTINGS), Intent(Settings.ACTION_SETTINGS)) }
            Step(2, "设为模拟位置应用", "在开发者选项里找到「选择模拟位置信息应用」，选「虚拟定位」。", mock, true, "打开开发者选项") {
                if (!dev) a.say("请先完成第 1 步") else a.open(dev("mock_location_app"), Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
            }
            Step(3, "允许悬浮窗", "摇杆要浮在其他应用上面，才能边用边走。", over, false, "去打开") { a.open(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${c.packageName}"))) }
            Step(4, "允许后台运行", "避免锁屏后系统把模拟停掉。", power, false, "去允许") { a.open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${c.packageName}")), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) }
            Step(5, "允许通知", "在通知栏里随时停止、暂停或叫出摇杆。", note, false, "去允许") { if (Build.VERSION.SDK_INT >= 33) askNote.launch(Manifest.permission.POST_NOTIFICATIONS) }
            Column(Modifier.padding(horizontal = 30.dp, vertical = 14.dp)) {
                Txt("请用于开发测试和保护隐私，不要用来打卡作弊或骗取利益。部分应用能识别出模拟位置，它们可能会拒绝使用。", T.small, pal.ink3)
            }
        }
        Big(if (mock) "开始使用" else "先看看地图", Modifier.padding(horizontal = 16.dp, vertical = 10.dp).navigationBarsPadding().fillMaxWidth(), bg = if (mock) pal.main else pal.card, fg = if (mock) pal.onMain else pal.ink, onClick = ::leave)
    }
}
