package com.zlc.apkmanager.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.zlc.apkmanager.MainViewModel
import com.zlc.apkmanager.UiState
import com.zlc.apkmanager.data.AppDetails
import com.zlc.apkmanager.data.AppInfo
import kotlinx.coroutines.launch

@Composable
fun AppDetailScreen(
    app: AppInfo,
    state: UiState,
    vm: MainViewModel,
    snackbar: SnackbarHostState,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val details by produceState<AppDetails?>(initialValue = null, app.packageName, app.lastUpdate) {
        value = vm.loadDetails(app.packageName)
    }
    val launchIntent = remember(app.packageName, app.lastUpdate) {
        context.packageManager.getLaunchIntentForPackage(app.packageName)
    }

    fun copy(what: String, text: String) {
        clipboard.setText(AnnotatedString(text))
        scope.launch { snackbar.showSnackbar("已复制$what") }
    }

    Box(Modifier.fillMaxSize().background(Deck.Canvas)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            StageHeader("应用详情", onBack = onBack) {
                RoundButton(Icons.Outlined.Settings, "系统应用信息", onClick = {
                    context.safeStart(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", app.packageName, null)
                        )
                    )
                })
            }
            Column(Modifier.padding(horizontal = 20.dp)) {
                Header(app)
                StatPanel(app, formatSize(context, app.sizeBytes))
                Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 26.dp)) {
                    ActionButton(
                        icon = Icons.Outlined.PlayArrow,
                        label = "打开",
                        enabled = launchIntent != null,
                        modifier = Modifier.weight(1f),
                    ) { launchIntent?.let { context.safeStart(it) } }
                    ActionButton(
                        icon = Icons.Outlined.FileDownload,
                        label = "导出",
                        modifier = Modifier.weight(1f),
                    ) { vm.export(app) }
                    ActionButton(
                        icon = Icons.Outlined.Share,
                        label = "分享",
                        modifier = Modifier.weight(1f),
                    ) { vm.share(app) }
                    ActionButton(
                        icon = Icons.Outlined.Delete,
                        label = "卸载",
                        enabled = !app.isSystem,
                        danger = true,
                        modifier = Modifier.weight(1f),
                    ) {
                        context.safeStart(
                            Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null))
                        )
                    }
                }
            }

            Sheet {
                Section("基本信息") {
                    InfoRow("版本名称", app.versionName)
                    InfoRow("版本号", app.versionCode.toString())
                    InfoRow("目标 SDK", sdkLabel(app.targetSdk))
                    InfoRow("最低 SDK", sdkLabel(app.minSdk))
                    InfoRow("安装包大小", formatSize(context, app.sizeBytes))
                    InfoRow(
                        "安装包类型",
                        if (app.isSplit) "分包 APK（${app.allApkPaths.size} 个文件）" else "单个 APK"
                    )
                    InfoRow("首次安装", formatDate(app.firstInstall))
                    InfoRow("最近更新", formatDate(app.lastUpdate))
                    LongRow("安装位置（点击复制）", app.sourceDir) { copy("安装位置", app.sourceDir) }
                }
                SignatureSection(details, onCopy = { copy("签名", it) })
                PermissionSection(details)
                Spacer(Modifier.height(32.dp))
                Spacer(Modifier.navigationBarsPadding())
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding())
    }

    state.progressTitle?.let { title -> ProgressDialog(title, state.progress) }
}

@Composable
private fun Header(app: AppInfo) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 20.dp), verticalAlignment = Alignment.CenterVertically) {
        AppIcon(packageName = app.packageName, size = 72.dp)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(app.label, style = Type.Title, color = Deck.Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(app.packageName, style = Type.Meta, color = Deck.Sub)
        }
    }
}

/** 四格仪表：类型、大小、目标系统、最低系统 */
@Composable
private fun StatPanel(app: AppInfo, sizeText: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(IntrinsicSize.Min)
            .clip(RoundedCornerShape(18.dp))
            .background(Deck.Panel)
            .padding(vertical = 15.dp),
    ) {
        val cells = listOf(
            "类型" to if (app.isSystem) "系统" else "用户",
            "大小" to sizeText,
            "目标" to "API ${app.targetSdk}",
            "最低" to "API ${app.minSdk}",
        )
        cells.forEachIndexed { i, (k, v) ->
            if (i > 0) Box(Modifier.width(1.dp).fillMaxHeight().background(Deck.Hairline))
            Column(Modifier.weight(1f).padding(horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(k, style = Type.Eyebrow, color = Deck.Sub)
                Spacer(Modifier.height(2.dp))
                Text(v, style = Type.Value, color = Deck.Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun ActionButton(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    danger: Boolean = false,
    onClick: () -> Unit,
) {
    val ink = if (danger) Deck.AlertOnDark else Deck.Ink
    Column(
        modifier.alpha(if (enabled) 1f else 0.36f).press(enabled = enabled, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp).clip(CircleShape).background(Deck.Panel), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.height(8.dp))
        Text(label, style = Type.Meta, color = ink)
    }
}

/** 标签 ···· 数值 */
@Composable
private fun InfoRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(10.dp))
        Leader(Modifier.weight(1f))
        Spacer(Modifier.width(10.dp))
        Text(value, style = Type.Value, textAlign = TextAlign.End, modifier = Modifier.weight(3f, fill = false))
    }
}

/** 放不进一行的长内容：小字在上，等宽内容在下 */
@Composable
private fun LongRow(label: String, value: String, mono: Boolean = true, onClick: (() -> Unit)? = null) {
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 10.dp),
    ) {
        Text(label, style = Type.Eyebrow, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(value, style = Type.Meta.copy(fontFamily = if (mono) FontFamily.Monospace else null, lineHeight = 20.sp))
    }
}

@Composable
private fun Hint(text: String) = Text(
    text, style = Type.Body, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 6.dp),
)

@Composable
private fun SignatureSection(details: AppDetails?, onCopy: (String) -> Unit) {
    val sha = details?.signatureSha256
    val signer = details?.signer
    Section("签名证书") {
        when {
            details == null -> Hint("读取中…")
            sha == null -> Hint("无法读取签名信息")
            else -> {
                LongRow("SHA-256（点击复制）", sha) { onCopy(sha) }
                if (signer != null) LongRow("签名者", signer, mono = false)
            }
        }
    }
}

@Composable
private fun PermissionSection(details: AppDetails?) {
    var expanded by remember { mutableStateOf(false) }
    val perms = details?.permissions.orEmpty()
    Section("权限", trailing = if (details == null) null else "${perms.size}") {
        when {
            details == null -> Hint("读取中…")
            perms.isEmpty() -> Hint("此应用没有申请任何权限")
            else -> {
                val shown = if (expanded) perms else perms.take(6)
                shown.forEach { p ->
                    Column(Modifier.padding(vertical = 10.dp)) {
                        Text(p, style = Type.Eyebrow, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(p.substringAfterLast('.'), style = Type.Value)
                    }
                    HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                }
                if (perms.size > 6) {
                    Spacer(Modifier.height(16.dp))
                    PillButton(if (expanded) "收起" else "展开全部 ${perms.size} 项", onClick = { expanded = !expanded })
                }
            }
        }
    }
}

@Composable
private fun ProgressDialog(title: String, progress: Float) {
    Dialog(onDismissRequest = {}) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(28.dp))
                .background(Deck.Canvas)
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Dial(progress, live = true, modifier = Modifier.size(168.dp)) {
                Text("${(progress * 100).toInt()}%", style = Type.Figure, color = Deck.Ink)
            }
            Spacer(Modifier.height(18.dp))
            Text(title, style = Type.SheetTitle, color = Deck.Ink, textAlign = TextAlign.Center)
        }
    }
}
