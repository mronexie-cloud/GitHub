package com.zlc.apkmanager

import android.app.Application
import android.content.ClipData
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.zlc.apkmanager.data.ApkExporter
import com.zlc.apkmanager.data.AppDetails
import com.zlc.apkmanager.data.AppInfo
import com.zlc.apkmanager.data.AppRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

enum class SortMode(val label: String) {
    NAME("按名称"),
    SIZE("按大小"),
    INSTALLED("按安装时间"),
    UPDATED("按更新时间"),
}

data class UiState(
    val loading: Boolean = true,
    val refreshing: Boolean = false,
    val apps: List<AppInfo> = emptyList(),
    val query: String = "",
    val showSystem: Boolean = false,
    val sort: SortMode = SortMode.NAME,
    val progressTitle: String? = null,
    val progress: Float = 0f,
) {
    val userCount: Int get() = apps.count { !it.isSystem }
    val systemCount: Int get() = apps.size - userCount

    val visibleApps: List<AppInfo> by lazy {
        val q = query.trim()
        val filtered = apps.filter {
            it.isSystem == showSystem &&
                (q.isEmpty() || it.label.contains(q, ignoreCase = true) ||
                    it.packageName.contains(q, ignoreCase = true))
        }
        when (sort) {
            SortMode.NAME -> {
                val collator = Collator.getInstance(Locale.CHINA)
                filtered.sortedWith { a, b -> collator.compare(a.label, b.label) }
            }
            SortMode.SIZE -> filtered.sortedByDescending { it.sizeBytes }
            SortMode.INSTALLED -> filtered.sortedByDescending { it.firstInstall }
            SortMode.UPDATED -> filtered.sortedByDescending { it.lastUpdate }
        }
    }
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repo = AppRepository(application)

    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var loadJob: Job? = null
    private var busyJob: Job? = null

    init {
        refresh()
    }

    fun refresh(silent: Boolean = false) {
        loadJob?.cancel()
        if (!silent) _state.update { it.copy(refreshing = !it.loading) }
        loadJob = viewModelScope.launch {
            try {
                val apps = repo.loadApps()
                _state.update { it.copy(apps = apps, loading = false, refreshing = false) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _state.update { it.copy(loading = false, refreshing = false) }
                _messages.send("读取应用失败：${e.message}")
            }
        }
    }

    fun setQuery(q: String) = _state.update { it.copy(query = q) }
    fun setShowSystem(show: Boolean) = _state.update { it.copy(showSystem = show) }
    fun setSort(mode: SortMode) = _state.update { it.copy(sort = mode) }

    suspend fun loadDetails(pkg: String): AppDetails = repo.loadDetails(pkg)

    fun export(app: AppInfo) = runBusy("正在导出 ${app.label}") {
        val path = ApkExporter.exportToDownloads(getApplication<Application>(), app, ::onProgress)
        _messages.send("已保存到：$path")
    }

    fun share(app: AppInfo) = runBusy("正在准备分享") {
        val ctx = getApplication<Application>()
        val uri = ApkExporter.prepareShare(ctx, app, ::onProgress)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = if (app.isSplit) "application/octet-stream" else "application/vnd.android.package-archive"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(app.label, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(send, "分享 ${app.label}")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(chooser)
    }

    private fun onProgress(p: Float) = _state.update { it.copy(progress = p) }

    private fun runBusy(title: String, block: suspend () -> Unit) {
        if (busyJob?.isActive == true) return
        busyJob = viewModelScope.launch {
            _state.update { it.copy(progressTitle = title, progress = 0f) }
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _messages.send("操作失败：${e.message ?: e.javaClass.simpleName}")
            } finally {
                _state.update { it.copy(progressTitle = null) }
            }
        }
    }
}
