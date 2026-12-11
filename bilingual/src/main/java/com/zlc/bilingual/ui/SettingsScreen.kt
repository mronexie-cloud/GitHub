package com.zlc.bilingual.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.zlc.bilingual.AppSettings
import com.zlc.bilingual.Engine
import com.zlc.bilingual.LANGS
import com.zlc.bilingual.langOf

private val MODES = listOf("dual" to "双语对照（原文 + 译文）", "only" to "仅显示译文")
private val STYLES = listOf("none" to "普通", "underline" to "虚线下划线", "bg" to "淡紫背景", "soft" to "淡化显示")

@Composable
fun SettingsScreen() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "设置", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Section("翻译") {
            ChoiceRow(
                title = "翻译成",
                current = AppSettings.target,
                options = LANGS.map { it.code to it.name },
                onSelect = { AppSettings.updateTarget(it) },
            )
            ChoiceRow(
                title = "翻译服务",
                current = AppSettings.engine.name,
                options = Engine.entries.map { it.name to "${it.label}（${it.desc}）" },
                onSelect = { AppSettings.updateEngine(Engine.valueOf(it)) },
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { AppSettings.updateAutoTranslate(!AppSettings.autoTranslate) }
                    .padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text("打开网页自动翻译", style = MaterialTheme.typography.bodyLarge)
                    Text(
                        "关掉后，需要时点右下角「翻译网页」",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = AppSettings.autoTranslate, onCheckedChange = { AppSettings.updateAutoTranslate(it) })
            }
        }

        Section("网页显示") {
            ChoiceRow(
                title = "显示方式",
                current = AppSettings.mode,
                options = MODES,
                onSelect = { AppSettings.updateMode(it) },
            )
            ChoiceRow(
                title = "译文样式",
                current = AppSettings.style,
                options = STYLES,
                onSelect = { AppSettings.updateStyle(it) },
            )
            Spacer(Modifier.width(4.dp))
            StylePreview()
        }

        Section("划词翻译") {
            Text(
                text = "在任何 App 里长按选中文字 → 在弹出的菜单里点「双语翻译」（有的手机要先点「⋮」更多）→ 底部弹出译文，可以复制，输入框里的文字还能一键替换成译文。\n\n在别的 App 里把链接或文字「分享」给双语翻译，也能直接翻译。",
                style = MaterialTheme.typography.bodyMedium,
            )
        }

        Section("关于") {
            Text("双语翻译 1.0.0", style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.width(4.dp))
            Text(
                text = "思路参考了沉浸式翻译，以及 GitHub 开源项目 Read Frog（陪读蛙）、OpenImmersive Translator、KISS Translator：识别网页段落，只翻译看得到的部分，把译文放在原文下面。代码为本 App 独立编写。翻译服务来自微软翻译和谷歌翻译的免费接口。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
            )
            content()
        }
    }
}

@Composable
private fun ChoiceRow(
    title: String,
    current: String,
    options: List<Pair<String, String>>,
    onSelect: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { open = true }
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            text = options.find { it.first == current }?.second?.substringBefore('（') ?: "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(title) },
            text = {
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    items(options) { (value, label) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSelect(value)
                                    open = false
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = value == current, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(text = label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { open = false }) { Text("关闭") } },
        )
    }
}

/** 预览当前的显示效果 */
@Composable
private fun StylePreview() {
    val only = AppSettings.mode == "only"
    val style = AppSettings.style
    val sample = "这是一段示例译文，显示在原文的下面。"
    val transStyle: TextStyle = MaterialTheme.typography.bodyMedium.let {
        when (style) {
            "underline" -> it.copy(textDecoration = TextDecoration.Underline)
            "soft" -> it.copy(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
            else -> it
        }
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 6.dp),
    ) {
        Column(Modifier.padding(12.dp)) {
            Text("效果预览", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(4.dp))
            if (!only) Text("This is a sample paragraph from a foreign website.", style = MaterialTheme.typography.bodyMedium)
            Surface(
                color = if (style == "bg") MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent,
                shape = RoundedCornerShape(4.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(sample, style = transStyle, modifier = Modifier.padding(horizontal = if (style == "bg") 4.dp else 0.dp))
            }
        }
    }
}

@Suppress("unused")
private fun targetName() = langOf(AppSettings.target).name
