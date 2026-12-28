package com.zlc.bilingual.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zlc.bilingual.AppSettings
import com.zlc.bilingual.LANGS
import com.zlc.bilingual.Translator
import com.zlc.bilingual.langNameOf
import com.zlc.bilingual.langOf
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

@Composable
fun TextTranslateScreen() {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current
    var input by rememberSaveable { mutableStateOf("") }
    var source by rememberSaveable { mutableStateOf("auto") }
    var result by remember { mutableStateOf<Translator.TextResult?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val target = AppSettings.target
    val engine = AppSettings.engine

    // 打字停下 0.6 秒后自动翻译
    LaunchedEffect(input, source, target, engine) {
        if (input.isBlank()) {
            result = null
            error = null
            return@LaunchedEffect
        }
        delay(600)
        loading = true
        error = null
        try {
            result = Translator.translateText(input.trim(), source.takeIf { it != "auto" }, langOf(target), engine)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "翻译失败：" + (e.message ?: "请检查网络")
        } finally {
            loading = false
        }
    }

    val p = LocalPalette.current
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = TabBarSpace),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text(
            text = "文本翻译",
            style = MaterialTheme.typography.headlineLarge,
            color = p.ink,
            modifier = Modifier.padding(horizontal = 4.dp),
        )

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LangPicker(
                code = source,
                includeAuto = true,
                onPick = { source = it },
                modifier = Modifier.weight(1f),
            )
            GlassButton(
                Icons.Outlined.SwapHoriz, "交换语言",
                onClick = {
                    val old = target
                    AppSettings.updateTarget(source)
                    source = old
                },
                enabled = source != "auto",
                tint = p.primary,
            )
            LangPicker(
                code = target,
                includeAuto = false,
                onPick = { AppSettings.updateTarget(it) },
                modifier = Modifier.weight(1f),
            )
        }

        Column(Modifier.softCard(RoundedCornerShape(24.dp)).fillMaxWidth()) {
            BasicTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 150.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp, color = p.ink),
                cursorBrush = SolidColor(p.primary),
                decorationBox = { field ->
                    Box(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 10.dp)) {
                        if (input.isEmpty()) {
                            Text("输入或粘贴要翻译的文字", style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp), color = p.tertiary)
                        }
                        field()
                    }
                },
            )
            Row(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SoftPill("粘贴", { clipboard.getText()?.text?.let { input = it } }, icon = Icons.Outlined.ContentPaste)
                if (input.isNotEmpty()) SoftPill("清空", { input = "" })
            }
        }

        error?.let {
            Text(text = it, color = p.error, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp))
        }

        val r = result
        if (r == null) {
            // 还没有译文：小球在等；正在翻译时会呼吸
            if (error == null) {
                Box(Modifier.fillMaxWidth().padding(top = 26.dp), contentAlignment = Alignment.Center) {
                    Orb(72.dp, breathing = loading, dim = !loading)
                }
            }
        } else {
            FadeUp(r) {
                Column(
                    Modifier
                        .softCard(RoundedCornerShape(24.dp))
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 14.dp, top = 12.dp, bottom = 18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        DotName(langOf(target).name, original = false, modifier = Modifier.weight(1f))
                        if (loading) {
                            Orb(22.dp, breathing = true)
                            Spacer(Modifier.width(10.dp))
                        }
                        GlassButton(Icons.Outlined.ContentCopy, "复制", {
                            clipboard.setText(AnnotatedString(r.text))
                            Toast.makeText(context, "已复制译文", Toast.LENGTH_SHORT).show()
                        })
                    }
                    Spacer(Modifier.height(8.dp))
                    SelectionContainer {
                        Text(
                            text = r.text,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 28.sp),
                            fontWeight = FontWeight.Medium,
                            color = p.ink,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = listOfNotNull(
                            langNameOf(r.detected)?.let { "原文：$it" },
                            r.engine.label,
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.labelMedium,
                        color = p.secondary,
                    )
                }
            }
        }
    }
}

/** 语言选择按钮（点开是语言列表） */
@Composable
fun LangPicker(
    code: String,
    includeAuto: Boolean,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    SoftPill(
        text = if (code == "auto") "自动检测" else langOf(code).name,
        onClick = { open = true },
        modifier = modifier,
        trailing = Icons.Filled.KeyboardArrowDown,
        height = 46.dp,
    )
    if (open) {
        ChoiceSheet(
            title = "语言",
            current = code,
            options = (if (includeAuto) listOf("auto" to "自动检测") else emptyList()) + LANGS.map { it.code to it.name },
            onSelect = onPick,
            onDismiss = { open = false },
        )
    }
}
