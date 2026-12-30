package com.zlc.shenxing

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Quick-settings switch: on = resume at the last simulated place, off = back to the real location. */
class QuickTile : TileService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null

    override fun onStartListening() {
        job?.cancel()
        job = scope.launch { Engine.live.map { it.running to (it.yielded?.let { "暂停中" } ?: it.name) }.distinctUntilChanged().collect { draw(it.first, it.second) } }
    }

    override fun onStopListening() { job?.cancel() }

    override fun onClick() {
        if (Engine.live.value.running) { Engine.stop(this); return }
        val ok = Engine.isMockApp(this) && Store.lastPoint != null && runCatching { Engine.resumeLast(this) }.getOrDefault(false)
        if (!ok) open()
    }

    private fun draw(on: Boolean, name: String) {
        val t = qsTile ?: return
        t.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        t.label = "虚拟定位"
        if (Build.VERSION.SDK_INT >= 29) t.subtitle = if (on) name.ifBlank { "模拟中" } else Store.lastName.ifBlank { "已关闭" }
        t.updateTile()
    }

    private fun open() {
        val i = Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (Build.VERSION.SDK_INT >= 34) startActivityAndCollapse(PendingIntent.getActivity(this, 0, i, PendingIntent.FLAG_IMMUTABLE))
        else @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated") startActivityAndCollapse(i)
    }
}
