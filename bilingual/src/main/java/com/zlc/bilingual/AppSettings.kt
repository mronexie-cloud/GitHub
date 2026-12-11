package com.zlc.bilingual

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** 设置（保存在手机里，改了界面会立刻跟着变） */
object AppSettings {
    private lateinit var sp: SharedPreferences

    var target by mutableStateOf("zh-CN"); private set
    var engine by mutableStateOf(Engine.MICROSOFT); private set
    /** dual = 双语对照，only = 仅显示译文 */
    var mode by mutableStateOf("dual"); private set
    /** none / underline / bg / soft */
    var style by mutableStateOf("none"); private set
    var autoTranslate by mutableStateOf(true); private set

    fun init(context: Context) {
        if (::sp.isInitialized) return
        sp = context.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)
        target = sp.getString("target", "zh-CN") ?: "zh-CN"
        engine = runCatching { Engine.valueOf(sp.getString("engine", null) ?: "MICROSOFT") }
            .getOrDefault(Engine.MICROSOFT)
        mode = sp.getString("mode", "dual") ?: "dual"
        style = sp.getString("style", "none") ?: "none"
        autoTranslate = sp.getBoolean("auto", true)
    }

    fun updateTarget(v: String) { target = v; sp.edit().putString("target", v).apply() }
    fun updateEngine(v: Engine) { engine = v; sp.edit().putString("engine", v.name).apply() }
    fun updateMode(v: String) { mode = v; sp.edit().putString("mode", v).apply() }
    fun updateStyle(v: String) { style = v; sp.edit().putString("style", v).apply() }
    fun updateAutoTranslate(v: Boolean) { autoTranslate = v; sp.edit().putBoolean("auto", v).apply() }
}
