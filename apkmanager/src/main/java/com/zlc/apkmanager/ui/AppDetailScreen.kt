package com.zlc.apkmanager.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zlc.apkmanager.MainViewModel
import com.zlc.apkmanager.UiState
import com.zlc.apkmanager.data.AppDetails
import com.zlc.apkmanager.data.AppInfo
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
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

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("应用详情") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                actions = {
                    IconButton(onClick = {
                        context.safeStart(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", app.packageName, null)
                            )
                        )
                    }) {
                        Icon(Icons.Outlined.Settings, contentDescription = "系统应用信息")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item { Header(app, formatSize(context, app.sizeBytes)) }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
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

            item {
                InfoCard(title = "基本信息") {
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
                    InfoRow("安装位置", app.sourceDir, onClick = { copy("安装位置", app.sourceDir) })
                }
            }

            item { SignatureCard(details, onCopy = { copy("签名", it) }) }
            item { PermissionCard(details) }
        }
    }

    state.progressTitle?.let { title -> ProgressDialog(title, state.progress) }
}

@Composable
private fun Header(app: AppInfo, sizeText: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(packageName = app.packageName, size = 88.dp)
        Spacer(Modifier.height(12.dp))
        Text(
            text = app.label,
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
        )
        Text(
            text = app.packageName,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Tag(text = "v${app.versionName}")
            Tag(
                text = if (app.isSystem) "系统应用" else "用户应用",
                container = MaterialTheme.colorScheme.primaryContainer,
                content = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Tag(
                text = sizeText,
                container = MaterialTheme.colorScheme.tertiaryContainer,
                content = MaterialTheme.colorScheme.onTertiaryContainer,
            )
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
    val container = if (danger) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
    val content = if (danger) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer
    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.alpha(if (enabled) 1f else 0.38f),
        shape = RoundedCornerShape(18.dp),
        color = container,
        contentColor = content,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.height(6.dp))
            Text(text = label, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun InfoCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(8.dp))
            content()
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String, onClick: (() -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(96.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SignatureCard(details: AppDetails?, onCopy: (String) -> Unit) {
    val sha = details?.signatureSha256
    val signer = details?.signer
    InfoCard(title = "签名证书") {
        when {
            details == null -> Text("读取中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            sha == null -> Text("无法读取签名信息", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                Text(
                    text = "SHA-256（点击复制）",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = sha,
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onCopy(sha) }
                        .padding(vertical = 4.dp),
                )
                if (signer != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "签名者",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(text = signer, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun PermissionCard(details: AppDetails?) {
    var expanded by remember { mutableStateOf(false) }
    val perms = details?.permissions.orEmpty()
    InfoCard(title = if (details == null) "权限" else "权限（${perms.size}）") {
        when {
            details == null -> Text("读取中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            perms.isEmpty() -> Text("此应用没有申请任何权限", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else -> {
                val shown = if (expanded) perms else perms.take(6)
                shown.forEach { p ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Text(
                            text = p.substringAfterLast('.'),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = p,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                if (perms.size > 6) {
                    TextButton(onClick = { expanded = !expanded }) {
                        Text(if (expanded) "收起" else "展开全部 ${perms.size} 项")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProgressDialog(title: String, progress: Float) {
    AlertDialog(
        onDismissRequest = {},
        confirmButton = {},
        title = { Text(title) },
        text = {
            Column {
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "${(progress * 100).toInt()}%",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        },
    )
}
