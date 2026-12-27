package com.zlc.apkmanager.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zlc.apkmanager.MainViewModel
import com.zlc.apkmanager.SortMode
import com.zlc.apkmanager.UiState
import com.zlc.apkmanager.data.AppInfo

@Composable
fun AppListScreen(
    state: UiState,
    vm: MainViewModel,
    snackbar: SnackbarHostState,
    listState: LazyListState,
    onOpen: (AppInfo) -> Unit,
    onOpenAdBlock: () -> Unit,
) {
    Box(Modifier.fillMaxSize().background(Deck.Canvas)) {
        Column(Modifier.fillMaxSize()) {
            StageHeader("去广告管家", eyebrow = if (state.loading) "正在扫描…" else "已安装 ${state.apps.size} 个应用") {
                SortButton(state.sort, vm::setSort)
            }
            // 搜索时收起仪表台，把地方让给结果
            AnimatedVisibility(visible = state.query.isBlank()) { Stage(state, onOpenAdBlock) }

            Sheet(Modifier.weight(1f)) {
                SearchField(query = state.query, onChange = vm::setQuery)
                if (state.loading) LoadingView() else AppList(state, vm, listState, onOpen)
            }
        }

        // 列表在底部标签后面淡出
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(120.dp)
                .background(Brush.verticalGradient(listOf(MaterialTheme.colorScheme.surface.copy(alpha = 0f), MaterialTheme.colorScheme.surface))),
        )
        Column(
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            SnackbarHost(snackbar)
            Tabs(state, vm::setShowSystem)
        }
    }
}

/** 仪表台：左边刻度盘（白弧 = 用户应用占比），右边是去广告的状态 */
@Composable
private fun Stage(state: UiState, onOpenAdBlock: () -> Unit) {
    val (on, _) = rememberAdBlockOn()
    val total = state.apps.size
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 20.dp, end = 20.dp, top = 6.dp, bottom = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dial(if (total == 0) 0f else state.userCount.toFloat() / total, live = false, modifier = Modifier.size(136.dp)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(if (state.loading) "—" else "${state.userCount}", style = Type.Figure, color = Deck.Ink)
                Text("用户应用", style = Type.Eyebrow, color = Deck.Sub)
            }
        }
        Spacer(Modifier.width(20.dp))
        Column(
            Modifier
                .weight(1f)
                .press(onClick = onOpenAdBlock)
                .clip(RoundedCornerShape(18.dp))
                .background(Deck.Panel)
                .padding(16.dp),
        ) {
            StatePill(if (on) "已开启" else "未开启", if (on) Deck.Ok else Deck.Caution, dark = true)
            Spacer(Modifier.height(12.dp))
            Text(if (on) "去广告" else "一键去广告", style = Type.SheetTitle, color = Deck.Ink)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (on) "管理" else "去开启", style = Type.Meta, color = Deck.Sub)
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = Deck.Sub, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun SortButton(sort: SortMode, onSort: (SortMode) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        RoundButton(Icons.AutoMirrored.Filled.Sort, "排序", onClick = { open = true })
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            shape = RoundedCornerShape(20.dp),
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
        ) {
            SortMode.entries.forEach { mode ->
                DropdownMenuItem(
                    text = {
                        Text(
                            mode.label,
                            style = Type.Value.copy(fontWeight = if (mode == sort) FontWeight.SemiBold else FontWeight.Normal),
                            modifier = Modifier.widthIn(min = 120.dp),
                        )
                    },
                    onClick = {
                        onSort(mode)
                        open = false
                    },
                    trailingIcon = { if (mode == sort) Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(20.dp)) },
                )
            }
        }
    }
}

@Composable
private fun SearchField(query: String, onChange: (String) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = query,
        onValueChange = onChange,
        singleLine = true,
        textStyle = Type.Value.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.onSurface),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(scheme.surfaceContainerHigh)
                    .padding(start = 16.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(10.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) Text("搜索应用名称或包名", style = Type.Body, color = scheme.onSurfaceVariant)
                    field()
                }
                if (query.isNotEmpty()) {
                    Box(Modifier.size(44.dp).clip(CircleShape).clickable { onChange("") }, contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Close, contentDescription = "清除", tint = scheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppList(state: UiState, vm: MainViewModel, listState: LazyListState, onOpen: (AppInfo) -> Unit) {
    val context = LocalContext.current
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = { vm.refresh() },
        modifier = Modifier.fillMaxSize(),
    ) {
        val apps = state.visibleApps
        if (apps.isEmpty()) {
            EmptyView(if (state.query.isBlank()) "这里还没有应用" else "没有找到“${state.query}”")
        } else {
            val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 2.dp, bottom = nav + 104.dp),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    AppRow(app = app, sizeText = formatSize(context, app.sizeBytes)) { onOpen(app) }
                }
            }
        }
    }
}

/** 两行密排：上行是包名和版本，下行是名称 ···· 大小 */
@Composable
private fun AppRow(app: AppInfo, sizeText: String, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(start = 16.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(packageName = app.packageName, size = 42.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Spacer(Modifier.height(12.dp))
            Row {
                Text(
                    app.packageName, style = Type.Eyebrow, color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    "v${app.versionName}" + if (app.isSplit) " · 分包" else "",
                    style = Type.Eyebrow, color = scheme.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 110.dp),
                )
            }
            Spacer(Modifier.height(1.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(app.label, style = Type.Value, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(8.dp))
                Leader(Modifier.weight(0.35f))
                Spacer(Modifier.width(8.dp))
                Text(sizeText, style = Type.Value, maxLines = 1)
            }
            Spacer(Modifier.height(12.dp))
            HorizontalDivider(thickness = 0.5.dp, color = scheme.outlineVariant)
        }
    }
}

/** 悬浮标签栏：选中的一项用紫色（唯一用紫色的地方） */
@Composable
private fun Tabs(state: UiState, onSelect: (Boolean) -> Unit) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = 10.dp,
        modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth().height(64.dp),
    ) {
        Row(Modifier.fillMaxSize().padding(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Tab(Icons.Outlined.Apps, "用户应用", state.userCount, !state.showSystem, Modifier.weight(1f)) { onSelect(false) }
            Tab(Icons.Outlined.Memory, "系统应用", state.systemCount, state.showSystem, Modifier.weight(1f)) { onSelect(true) }
        }
    }
}

@Composable
private fun Tab(icon: ImageVector, label: String, count: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val well by animateColorAsState(if (selected) scheme.surfaceContainerHigh else Color.Transparent, label = "well")
    // 浅色面板上用深一点的紫色，保证文字看得清
    val violet = if (scheme.surface == Color.White) Color(0xFF6350E0) else Color(0xFFAFA2FF)
    val ink by animateColorAsState(if (selected) violet else scheme.onSurfaceVariant, label = "ink")
    Row(
        modifier.fillMaxHeight().clip(CircleShape).background(well).clickable(onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(7.dp))
        Text("$label $count", style = Type.Value.copy(fontSize = Type.Body.fontSize), color = ink, maxLines = 1)
    }
}

@Composable
private fun LoadingView() {
    Column(Modifier.fillMaxSize().padding(bottom = 90.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        CircularProgressIndicator(color = MaterialTheme.colorScheme.onSurface, trackColor = MaterialTheme.colorScheme.outlineVariant, strokeWidth = 3.dp)
        Spacer(Modifier.height(18.dp))
        Text("正在读取已安装的应用…", style = Type.Body, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyView(message: String) {
    Column(Modifier.fillMaxSize().padding(bottom = 90.dp), Arrangement.Center, Alignment.CenterHorizontally) {
        Icon(Icons.Outlined.Apps, contentDescription = null, modifier = Modifier.size(48.dp), tint = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(14.dp))
        Text(message, style = Type.Value)
    }
}
