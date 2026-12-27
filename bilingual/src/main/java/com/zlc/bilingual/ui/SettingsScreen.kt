package com.zlc.bilingual.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.zlc.bilingual.AppSettings
import com.zlc.bilingual.Engine
import com.zlc.bilingual.LANGS
import com.zlc.bilingual.langOf

private val MODES = listOf("dual" to "双语对照（原文 + 译文）", "only" to "仅显示译文")
private val STYLES = listOf("none" to "普通", "underline" to "虚线下划线", "bg" to "淡橙背景", "soft" to "淡化显示")

@Composable
fun SettingsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = TabBarSpace),
    ) {
        Text(
            text = "设置",
            style = MaterialTheme.typography.headlineLarge,
            color = LocalPalette.current.ink,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Section("翻译") {
            ChoiceRow(
                title = "翻译成",
                current = AppSettings.target,
                options = LANGS.map { it.code to it.name },
                onSelect = { AppSettings.updateTarget(it) },
            )
            Line()
            ChoiceRow(
                title = "翻译服务",
                current = AppSettings.engine.name,
                options = Engine.entries.map { it.name to "${it.label}（${it.desc}）" },
                onSelect = { AppSettings.updateEngine(Engine.valueOf(it)) },
            )
            Line()
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { AppSettings.updateAutoTranslate(!AppSettings.autoTranslate) }
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("打开网页自动翻译", style = MaterialTheme.typography.bodyLarge, color = LocalPalette.current.ink)
                    Text(
                        "关掉后，需要时点右下角「翻译网页」",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = AppSettings.autoTranslate,
                    onCheckedChange = { AppSettings.updateAutoTranslate(it) },
                    colors = SwitchDefaults.colors(
                        uncheckedThumbColor = LocalPalette.current.card,
                        uncheckedTrackColor = LocalPalette.current.border,
                        uncheckedBorderColor = LocalPalette.current.border,
                    ),
                )
            }
        }

        Section("网页显示") {
            ChoiceRow(
                title = "显示方式",
                current = AppSettings.mode,
                options = MODES,
                onSelect = { AppSettings.updateMode(it) },
            )
            Line()
            ChoiceRow(
                title = "译文样式",
                current = AppSettings.style,
                options = STYLES,
                onSelect = { AppSettings.updateStyle(it) },
            )
            StylePreview()
        }

        Section("划词翻译") {
            Text(
                text = "在任何 App 里长按选中文字 → 在弹出的菜单里点「双语翻译」（有的手机要先点「⋮」更多）→ 底部弹出译文，可以复制，输入框里的文字还能一键替换成译文。\n\n在别的 App 里把链接或文字「分享」给双语翻译，也能直接翻译。",
                style = MaterialTheme.typography.bodyMedium,
                color = LocalPalette.current.text,
                modifier = Modifier.padding(16.dp),
            )
        }

        Section("关于") {
            Text(
                "双语翻译 1.1.0",
                style = MaterialTheme.typography.titleMedium,
                color = LocalPalette.current.ink,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp),
            )
            Text(
                text = "思路参考了沉浸式翻译，以及 GitHub 开源项目 Read Frog（陪读蛙）、OpenImmersive Translator、KISS Translator：识别网页段落，只翻译看得到的部分，把译文放在原文下面。代码为本 App 独立编写。翻译服务来自谷歌翻译和必应翻译的免费接口。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
            )
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(
        text = title,
        style = MaterialTheme.typography.titleLarge,
        color = LocalPalette.current.ink,
        modifier = Modifier.padding(start = 4.dp, top = 28.dp, bottom = 14.dp),
    )
    Column(Modifier.softCard().fillMaxWidth(), content = content)
}

@Composable
private fun Line() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = LocalPalette.current.hairline)

@Composable
private fun ChoiceRow(
    title: String,
    current: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    val p = LocalPalette.current
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .heightIn(min = 58.dp)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, color = p.ink, modifier = Modifier.weight(1f))
        Text(
            text = options.find { it.first == current }?.second?.substringBefore('（') ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = p.secondary,
        )
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = p.tertiary, modifier = Modifier.size(22.dp))
    }
    if (open) ChoiceSheet(title, current, options, onSelect, onDismiss = { open = false })
}

/** 预览当前的显示效果 */
@Composable
private fun StylePreview() {
    val only = AppSettings.mode == "only"
    val style = AppSettings.style
    val sample = "这是一段示例译文，显示在原文的下面。"
    val transStyle: TextStyle = MaterialTheme.typography.bodyMedium.copy(color = LocalPalette.current.ink).let {
        when (style) {
            "underline" -> it.copy(textDecoration = TextDecoration.Underline)
            "soft" -> it.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            else -> it
        }
    }
    val p = LocalPalette.current
    Column(
        Modifier
            .padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
            .fillMaxWidth()
            .background(p.warm, RoundedCornerShape(14.dp))
            .padding(14.dp),
    ) {
        Text("效果预览", style = MaterialTheme.typography.labelMedium, color = p.secondary)
        Spacer(Modifier.height(6.dp))
        if (!only) Text("This is a sample paragraph from a foreign website.", style = MaterialTheme.typography.bodyMedium, color = p.text)
        Text(
            sample,
            style = transStyle,
            modifier = Modifier
                .padding(top = 4.dp)
                .background(if (style == "bg") p.primary.copy(alpha = 0.14f) else Color.Transparent, RoundedCornerShape(4.dp))
                .padding(horizontal = if (style == "bg") 4.dp else 0.dp),
        )
    }
}

@Suppress("unused")
private fun targetName() = langOf(AppSettings.target).name
