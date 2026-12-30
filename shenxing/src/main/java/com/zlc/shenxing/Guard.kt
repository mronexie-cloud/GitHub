package com.zlc.shenxing

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Process
import android.provider.MediaStore

/**
 * Decides when the simulation has to step aside for an app the user wants to have the real position.
 * Pure logic: feed it the apps that came to the front, in order, and the time.
 */
class Guard(private val hold: Long = HOLD) {
    companion object { const val HOLD = 8000L }

    var front: String? = null; private set
    /** The app that has the real position now, or null while the simulation is allowed to run. */
    var holder: String? = null; private set
    private var leftAt = 0L

    fun step(opened: List<String>, now: Long, chosen: Set<String>): String? {
        for (p in opened) {
            front = p
            if (p in chosen) holder = p
        }
        val h = holder
        when {
            h == null -> {}
            h !in chosen -> clear()
            front in chosen -> { holder = front; leftAt = 0 }
            leftAt == 0L -> leftAt = now
            now - leftAt >= hold -> clear()
        }
        if (holder == null && front in chosen) holder = front
        return holder
    }

    /** "Carry on now". Ignored while a chosen app is still in front. */
    fun skip(chosen: Set<String>) { if (front !in chosen) clear() }

    fun clear() { holder = null; leftAt = 0 }
}

/** Reads which app came to the front, through Android's usage access permission. */
class FrontApps(private val c: Context) {
    companion object {
        fun allowed(c: Context): Boolean = runCatching {
            @Suppress("DEPRECATION")
            c.getSystemService(AppOpsManager::class.java).checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
        }.getOrDefault(false)

        fun label(c: Context, pkg: String): String = runCatching {
            c.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(pkg, 0)).toString() }
        }.getOrDefault("指定应用")
    }

    private val usage = c.getSystemService(UsageStatsManager::class.java)
    private var from = 0L

    /** Windows that open on top of an app on its behalf. The app underneath still counts as being in front. */
    private val helpers: Set<String> by lazy {
        setOf("android", "com.android.systemui", "com.android.permissioncontroller", "com.google.android.permissioncontroller",
            "com.android.documentsui", "com.google.android.documentsui", "com.android.providers.media.module", "com.google.android.providers.media.module",
            "com.android.packageinstaller", "com.google.android.packageinstaller", "com.android.intentresolver") +
            runCatching { c.packageManager.queryIntentActivities(Intent(MediaStore.ACTION_IMAGE_CAPTURE), 0).map { it.activityInfo.packageName } }.getOrDefault(emptyList())
    }

    /** Apps opened since the last call, oldest first. */
    fun poll(chosen: Set<String>): List<String> {
        val now = System.currentTimeMillis()
        if (from == 0L || from > now) from = now - 12 * 3_600_000L
        val out = ArrayList<String>()
        val ev = runCatching { usage.queryEvents(from, now) }.getOrNull() ?: return out
        val e = UsageEvents.Event()
        while (ev.getNextEvent(e)) {
            if (e.timeStamp >= from) from = e.timeStamp + 1
            @Suppress("DEPRECATION")
            if (e.eventType != UsageEvents.Event.MOVE_TO_FOREGROUND) continue // same value as ACTIVITY_RESUMED
            val p = e.packageName ?: continue
            if (p in chosen || p !in helpers) out += p
        }
        return out
    }
}
