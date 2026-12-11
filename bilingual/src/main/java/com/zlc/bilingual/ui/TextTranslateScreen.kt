package com.zlc.bilingual.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(text = "文本翻译", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Row(verticalAlignment = Alignment.CenterVertically) {
            LangPicker(
                code = source,
                includeAuto = true,
                onPick = { source = it },
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = {
                    val old = target
                    AppSettings.updateTarget(source)
                    source = old
                },
                enabled = source != "auto",
            ) {
                Icon(Icons.Outlined.SwapHoriz, contentDescription = "交换语言")
            }
            LangPicker(
                code = target,
                includeAuto = false,
                onPick = { AppSettings.updateTarget(it) },
                modifier = Modifier.weight(1f),
            )
        }

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column {
                TextField(
                    value = input,
                    onValueChange = { input = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 160.dp),
                    placeholder = { Text("输入或粘贴要翻译的文字") },
                    textStyle = MaterialTheme.typography.bodyLarge,
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                        focusedIndicatorColor = Color.Transparent,
                        unfocusedIndicatorColor = Color.Transparent,
                    ),
                )
                Row(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) {
                    TextButton(onClick = { clipboard.getText()?.text?.let { input = it } }) { Text("粘贴") }
                    TextButton(onClick = { input = "" }, enabled = input.isNotEmpty()) { Text("清空") }
                }
            }
        }

        if (loading) LinearProgressIndicator(modifier = Modifier.fillMaxWidth())

        error?.let {
            Text(text = it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        }

        result?.let { r ->
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(16.dp)) {
                    SelectionContainer {
                        Text(text = r.text, style = MaterialTheme.typography.bodyLarge)
                    }
                    Spacer(Modifier.width(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = listOfNotNull(
                                langNameOf(r.detected)?.let { "原文：$it" },
                                r.engine.label,
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = {
                            clipboard.setText(AnnotatedString(r.text))
                            Toast.makeText(context, "已复制译文", Toast.LENGTH_SHORT).show()
                        }) {
                            Icon(Icons.Outlined.ContentCopy, contentDescription = "复制")
                        }
                    }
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
    Box(modifier) {
        FilledTonalButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth()) {
            Text(
                text = if (code == "auto") "自动检测" else langOf(code).name,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(
            expanded = open,
            onDismissRequest = { open = false },
            modifier = Modifier.heightIn(max = 420.dp),
        ) {
            if (includeAuto) {
                DropdownMenuItem(
                    text = { Text("自动检测") },
                    onClick = { onPick("auto"); open = false },
                    trailingIcon = { if (code == "auto") Icon(Icons.Filled.Check, contentDescription = null) },
                )
            }
            LANGS.forEach { lang ->
                DropdownMenuItem(
                    text = { Text(lang.name) },
                    onClick = { onPick(lang.code); open = false },
                    trailingIcon = { if (code == lang.code) Icon(Icons.Filled.Check, contentDescription = null) },
                )
            }
        }
    }
}
