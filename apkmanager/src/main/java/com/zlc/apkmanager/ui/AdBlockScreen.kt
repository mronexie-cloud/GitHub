package com.zlc.apkmanager.ui

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.VpnService
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zlc.apkmanager.AdBlockVpnService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

const val ADGUARD_HOST = "dns.adguard-dns.com"
private const val ADB_COMMAND =
    "adb shell pm grant com.zlc.apkmanager android.permission.WRITE_SECURE_SETTINGS"

/** 读取系统当前的私人 DNS 地址（没开就是 null） */
@Suppress("DEPRECATION")
fun readPrivateDnsHost(context: Context): String? {
    val cm = context.getSystemService(ConnectivityManager::class.java) ?: return null
    return runCatching {
        cm.allNetworks.firstNotNullOfOrNull { cm.getLinkProperties(it)?.privateDnsServerName }
    }.getOrNull()
}

/** 用电脑授权过一次后，App 就能直接改系统的私人 DNS */
fun canWriteSecureSettings(context: Context): Boolean =
    context.checkSelfPermission(Manifest.permission.WRITE_SECURE_SETTINGS) ==
        PackageManager.PERMISSION_GRANTED

fun setPrivateDns(context: Context, host: String?): Boolean = try {
    val cr = context.contentResolver
    if (host == null) {
        Settings.Global.putString(cr, "private_dns_mode", "opportunistic")
    } else {
        Settings.Global.putString(cr, "private_dns_specifier", host)
        Settings.Global.putString(cr, "private_dns_mode", "hostname")
    }
    true
} catch (e: SecurityException) {
    false
}

/** 尽量直接打开"私人 DNS"设置，打不开就退到网络设置 / 设置首页 */
fun openPrivateDnsSettings(context: Context) {
    val candidates = listOf(
        Intent("android.settings.PRIVATE_DNS_SETTINGS"),
        Intent(Settings.ACTION_WIRELESS_SETTINGS),
        Intent(Settings.ACTION_SETTINGS),
    )
    for (intent in candidates) {
        try {
            context.startActivity(intent)
            return
        } catch (e: ActivityNotFoundException) {
            // 试下一个
        } catch (e: SecurityException) {
            // 试下一个
        }
    }
}

/** 去广告是否已开启（任一方式） */
@Composable
fun rememberAdBlockOn(refreshKey: Int = 0): Pair<Boolean, String?> {
    val context = LocalContext.current
    val vpnOn by AdBlockVpnService.running.collectAsState()
    var host by remember { mutableStateOf(readPrivateDnsHost(context)) }
    LifecycleResumeEffect(refreshKey) {
        host = readPrivateDnsHost(context)
        onPauseOrDispose { }
    }
    val privateOn = host?.contains("adguard", ignoreCase = true) == true
    return Pair(vpnOn || privateOn, host)
}

@Composable
fun AdBlockScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }
    val (on, host) = rememberAdBlockOn(refreshKey)
    val vpnOn by AdBlockVpnService.running.collectAsState()
    var canWrite by remember { mutableStateOf(canWriteSecureSettings(context)) }
    var showAdvanced by remember { mutableStateOf(false) }

    LifecycleResumeEffect(Unit) {
        canWrite = canWriteSecureSettings(context)
        onPauseOrDispose { }
    }

    fun refreshSoon() {
        scope.launch {
            delay(1500)
            refreshKey++
        }
    }

    fun toast(msg: String) = Toast.makeText(context, msg, Toast.LENGTH_LONG).show()

    fun startVpnService() {
        context.startService(Intent(context, AdBlockVpnService::class.java))
        toast("去广告已开启")
    }

    val vpnPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) startVpnService()
        else toast("需要点“确定”才能开启")
    }

    fun turnOn() {
        if (canWrite) {
            // 真正写入系统私人 DNS：dns.adguard-dns.com
            if (setPrivateDns(context, ADGUARD_HOST)) {
                toast("已设置私人 DNS：$ADGUARD_HOST")
                refreshSoon()
                return
            }
        }
        // 没有电脑授权：用本地 VPN 方式，效果相同
        val prepare = VpnService.prepare(context)
        if (prepare != null) vpnPermission.launch(prepare) else startVpnService()
    }

    fun turnOff() {
        if (vpnOn) {
            context.startService(
                Intent(context, AdBlockVpnService::class.java).setAction(AdBlockVpnService.ACTION_STOP)
            )
        }
        if (canWrite && host?.contains("adguard", ignoreCase = true) == true) {
            setPrivateDns(context, null)
        }
        toast("去广告已关闭")
        refreshSoon()
    }

    Box(Modifier.fillMaxSize().background(Deck.Canvas)) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
        ) {
            StageHeader("一键去广告", onBack = onBack)

            // 仪表台：开着是整圈白弧 + 绿点，关着只有刻度
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.height(12.dp))
                Dial(if (on) 1f else 0f, live = on, modifier = Modifier.size(272.dp)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            if (on) Icons.Outlined.VerifiedUser else Icons.Outlined.Shield,
                            contentDescription = null,
                            tint = if (on) Deck.Ink else Deck.Faint,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("去广告", style = Type.Eyebrow, color = Deck.Sub)
                        Text(if (on) "已开启" else "未开启", style = Type.Figure, color = Deck.Ink)
                    }
                }
                Spacer(Modifier.height(18.dp))
                StatePill(if (on) "运行中" else "未保护", if (on) Deck.Ok else Deck.Caution, dark = true)
                Spacer(Modifier.height(10.dp))
                Text(
                    text = when {
                        host?.contains("adguard", true) == true -> "私人 DNS：$host"
                        vpnOn -> "本地模式运行中（AdGuard DNS）"
                        else -> "开启后，网页和很多 App 里的广告会明显减少"
                    },
                    style = Type.Body,
                    color = Deck.Sub,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(20.dp))
                if (on) {
                    PillButton("关闭去广告", onClick = { turnOff() }, container = Deck.Panel, content = Deck.Ink)
                } else {
                    PillButton("一键开启", onClick = { turnOn() }, container = Color.White, content = Color(0xFF111114))
                }
                Spacer(Modifier.height(28.dp))
            }

            Sheet {
                // 说明当前用的是哪种方式
                Section("工作方式") {
                    Text(
                        text = if (canWrite) {
                            "已获得授权：点“一键开启”会直接把系统私人 DNS 设置为 $ADGUARD_HOST，不需要任何确认。"
                        } else {
                            "点“一键开启”后，系统会弹出一次“连接请求”，点“确定”即可。它只接管域名查询，交给 AdGuard DNS（和私人 DNS 填 $ADGUARD_HOST 是同一套去广告服务器），不影响网速。状态栏会出现一个小钥匙图标，这是正常的。"
                        },
                        style = Type.Body,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 能拦什么
                Section("能拦截什么") {
                    Block(Deck.Ok, "能拦", "网页广告、大部分 App 的弹窗和横幅广告、广告跟踪")
                    Block(Deck.Alert, "拦不了", "YouTube、Facebook 等视频里的广告（它们和视频来自同一个服务器，无法区分）")
                }

                // 手动方式
                Section("也可以手动设置私人 DNS（不占用 VPN）") {
                    Step("1", "点下面的按钮，地址会自动复制，并打开系统设置")
                    Step("2", "找到“私人 DNS”（找不到就在设置顶部搜索“DNS”）")
                    Step("3", "选“私人 DNS 提供商主机名”，长按粘贴，点保存")
                    Step("4", "回到这里，状态会变成“已开启”", last = true)
                    Spacer(Modifier.height(14.dp))
                    PillButton("复制地址并打开设置", onClick = {
                        clipboard.setText(AnnotatedString(ADGUARD_HOST))
                        toast("已复制 $ADGUARD_HOST")
                        openPrivateDnsSettings(context)
                    })
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "小米：设置 → 连接与共享 → 私人 DNS\n三星：设置 → 连接 → 更多连接设置 → 私人 DNS\nOPPO / vivo / 荣耀：在设置里搜索“DNS”",
                        style = Type.Meta.copy(lineHeight = 21.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // 高级：电脑授权一次，之后真正写入私人 DNS
                Section("高级：直接写入系统私人 DNS") {
                    if (canWrite) {
                        Spacer(Modifier.height(4.dp))
                        StatePill("已授权", Deck.Ok, dark = true)
                    } else {
                        Text(
                            text = "安卓不允许普通 App 直接改私人 DNS。如果你有电脑，可以授权一次（以后都不用再弄）：",
                            style = Type.Body,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        AnimatedVisibility(showAdvanced) {
                            Column {
                                Step("1", "手机打开“开发者选项”里的 USB 调试，用数据线连电脑")
                                Step("2", "电脑安装 ADB 工具（搜索 platform-tools 下载）")
                                Step("3", "在电脑上运行下面这条命令（点击可复制）：", last = true)
                                Text(
                                    text = ADB_COMMAND,
                                    style = Type.Meta.copy(fontFamily = FontFamily.Monospace, lineHeight = 20.sp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                        .clickable {
                                            clipboard.setText(AnnotatedString(ADB_COMMAND))
                                            toast("命令已复制")
                                        }
                                        .padding(16.dp),
                                )
                                Spacer(Modifier.height(12.dp))
                            }
                        }
                        PillButton(if (showAdvanced) "收起" else "查看方法", onClick = { showAdvanced = !showAdvanced })
                    }
                }
                Spacer(Modifier.height(28.dp))
                Spacer(Modifier.navigationBarsPadding())
            }
        }
        StatusBarScrim()
    }
}

@Composable
private fun Block(color: Color, label: String, text: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 9.dp)) {
        Box(Modifier.padding(top = 7.dp).size(8.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(12.dp))
        Column {
            Text(label, style = Type.Value)
            Text(text, style = Type.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 时间线上的一步 */
@Composable
private fun Step(number: String, text: String, last: Boolean = false) {
    val line = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                if (!last) {
                    val x = 12.dp.toPx()
                    drawLine(line, Offset(x, 30.dp.toPx()), Offset(x, size.height), 1.5.dp.toPx())
                }
            }
            .padding(bottom = 14.dp),
    ) {
        Box(
            Modifier.size(24.dp).border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Text(number, style = Type.Meta.copy(fontWeight = FontWeight.Bold, lineHeight = 14.sp)) }
        Spacer(Modifier.width(14.dp))
        Text(text, style = Type.Body, modifier = Modifier.weight(1f))
    }
}
