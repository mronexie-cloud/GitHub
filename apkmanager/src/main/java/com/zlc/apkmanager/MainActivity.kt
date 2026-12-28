package com.zlc.apkmanager

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.zlc.apkmanager.data.AppInfo
import com.zlc.apkmanager.ui.AdBlockScreen
import com.zlc.apkmanager.ui.ApkTheme
import com.zlc.apkmanager.ui.AppDetailScreen
import com.zlc.apkmanager.ui.AppListScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 顶部的仪表台永远是深色，所以状态栏图标固定用浅色；底部跟随面板的浅色 / 深色
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        setContent {
            ApkTheme {
                AppRoot()
            }
        }
    }
}

@Composable
private fun AppRoot(vm: MainViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var selectedPkg by rememberSaveable { mutableStateOf<String?>(null) }

    // 提示消息（导出成功、失败等）
    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.showSnackbar(it) }
    }

    // 有应用安装、卸载、更新时自动刷新列表
    DisposableEffect(Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                vm.refresh(silent = true)
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        onDispose { context.unregisterReceiver(receiver) }
    }

    var showAdBlock by rememberSaveable { mutableStateOf(false) }
    val selectedApp = selectedPkg?.let { pkg -> state.apps.find { it.packageName == pkg } }

    // 正在看的应用被卸载了，就回到列表
    LaunchedEffect(selectedPkg, selectedApp, state.loading) {
        if (selectedPkg != null && selectedApp == null && !state.loading) selectedPkg = null
    }

    BackHandler(enabled = showAdBlock || selectedPkg != null) {
        if (showAdBlock) showAdBlock = false else selectedPkg = null
    }

    val screen: Screen = when {
        showAdBlock -> Screen.AdBlock
        selectedApp != null -> Screen.Detail(selectedApp)
        else -> Screen.Home
    }

    AnimatedContent(
        targetState = screen,
        contentKey = { it.key },
        transitionSpec = {
            if (targetState != Screen.Home) {
                (slideInHorizontally { it } + fadeIn()) togetherWith
                    (slideOutHorizontally { -it / 4 } + fadeOut())
            } else {
                (slideInHorizontally { -it / 4 } + fadeIn()) togetherWith
                    (slideOutHorizontally { it } + fadeOut())
            }
        },
        label = "nav",
    ) { target ->
        when (target) {
            Screen.Home -> AppListScreen(
                state = state,
                vm = vm,
                snackbar = snackbar,
                listState = listState,
                onOpen = { selectedPkg = it.packageName },
                onOpenAdBlock = { showAdBlock = true },
            )
            is Screen.Detail -> AppDetailScreen(
                app = target.app,
                state = state,
                vm = vm,
                snackbar = snackbar,
                onBack = { selectedPkg = null },
            )
            Screen.AdBlock -> AdBlockScreen(onBack = { showAdBlock = false })
        }
    }
}

private sealed interface Screen {
    val key: String

    data object Home : Screen {
        override val key = "home"
    }

    data class Detail(val app: AppInfo) : Screen {
        override val key: String get() = "detail:" + app.packageName
    }

    data object AdBlock : Screen {
        override val key = "adblock"
    }
}
