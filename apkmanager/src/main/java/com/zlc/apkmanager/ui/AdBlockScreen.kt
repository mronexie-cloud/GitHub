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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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

/** 列表页顶部的入口条 */
@Composable
fun AdBlockEntry(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val (on, _) = rememberAdBlockOn()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer,
        contentColor = if (on) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onTertiaryContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(if (on) Icons.Filled.CheckCircle else Icons.Outlined.Shield, contentDescription = null)
            Spacer(Modifier.width(12.dp))
            Text(
                text = if (on) "去广告已开启" else "一键去广告（未开启）",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            Text(text = if (on) "管理" else "去开启", style = MaterialTheme.typography.labelLarge)
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("一键去广告") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 状态
            item {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = if (on) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            if (on) Icons.Filled.CheckCircle else Icons.Outlined.Shield,
                            contentDescription = null,
                            modifier = Modifier.size(56.dp),
                            tint = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = if (on) "去广告已开启" else "去广告未开启",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = when {
                                host?.contains("adguard", true) == true -> "私人 DNS：$host"
                                vpnOn -> "本地模式运行中（AdGuard DNS）"
                                else -> "开启后，网页和很多 App 里的广告会明显减少"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Spacer(Modifier.height(20.dp))
                        if (on) {
                            OutlinedButton(onClick = { turnOff() }, modifier = Modifier.fillMaxWidth()) {
                                Text("关闭去广告")
                            }
                        } else {
                            Button(onClick = { turnOn() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                                Text("一键开启", style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }

            // 说明当前用的是哪种方式
            item {
                Section("工作方式") {
                    Text(
                        text = if (canWrite) {
                            "已获得授权：点“一键开启”会直接把系统私人 DNS 设置为 $ADGUARD_HOST，不需要任何确认。"
                        } else {
                            "点“一键开启”后，系统会弹出一次“连接请求”，点“确定”即可。它只接管域名查询，交给 AdGuard DNS（和私人 DNS 填 $ADGUARD_HOST 是同一套去广告服务器），不影响网速。状态栏会出现一个小钥匙图标，这是正常的。"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // 手动方式
            item {
                Section("也可以手动设置私人 DNS（不占用 VPN）") {
                    Step("1", "点下面的按钮，地址会自动复制，并打开系统设置")
                    Step("2", "找到“私人 DNS”（找不到就在设置顶部搜索“DNS”）")
                    Step("3", "选“私人 DNS 提供商主机名”，长按粘贴，点保存")
                    Step("4", "回到这里，状态会变成“已开启”")
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(ADGUARD_HOST))
                            toast("已复制 $ADGUARD_HOST")
                            openPrivateDnsSettings(context)
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("复制地址并打开设置") }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "小米：设置 → 连接与共享 → 私人 DNS\n三星：设置 → 连接 → 更多连接设置 → 私人 DNS\nOPPO / vivo / 荣耀：在设置里搜索“DNS”",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            // 能拦什么
            item {
                Section("能拦截什么") {
                    Text(
                        text = "✓ 网页广告、大部分 App 的弹窗和横幅广告、广告跟踪\n✗ YouTube、Facebook 等视频里的广告（它们和视频来自同一个服务器，无法区分）",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }

            // 高级：电脑授权一次，之后真正写入私人 DNS
            item {
                Section("高级：直接写入系统私人 DNS") {
                    if (canWrite) {
                        Text("✓ 已授权", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
                    } else {
                        Text(
                            text = "安卓不允许普通 App 直接改私人 DNS。如果你有电脑，可以授权一次（以后都不用再弄）：",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        TextButton(onClick = { showAdvanced = !showAdvanced }) {
                            Text(if (showAdvanced) "收起" else "查看方法")
                        }
                        if (showAdvanced) {
                            Step("1", "手机打开“开发者选项”里的 USB 调试，用数据线连电脑")
                            Step("2", "电脑安装 ADB 工具（搜索 platform-tools 下载）")
                            Step("3", "在电脑上运行下面这条命令（点击可复制）：")
                            Text(
                                text = ADB_COMMAND,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        clipboard.setText(AnnotatedString(ADB_COMMAND))
                                        toast("命令已复制")
                                    }
                                    .padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun Step(number: String, text: String) {
    Row(Modifier.padding(vertical = 4.dp)) {
        Text(
            text = number,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.width(20.dp),
        )
        Text(text = text, style = MaterialTheme.typography.bodyMedium)
    }
}
