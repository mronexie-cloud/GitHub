package com.zlc.bilingual

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.zlc.bilingual.ui.BilingualTheme
import com.zlc.bilingual.ui.LangPicker
import kotlinx.coroutines.CancellationException

/** 划词翻译 / 分享翻译：从屏幕底部弹出的小窗口 */
class QuickTranslateActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)

        val isProcessText = intent?.action == Intent.ACTION_PROCESS_TEXT
        val text = (
            if (isProcessText) intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()
            else intent?.getStringExtra(Intent.EXTRA_TEXT)
            )?.trim().orEmpty()
        val readOnly = !isProcessText || intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true)

        if (text.isEmpty()) {
            finish()
            return
        }

        // 分享过来的是网页链接：直接用浏览器打开并翻译
        if (!isProcessText) {
            val link = Regex("""https?://\S+""").find(text)?.value
            if (link != null && text.length - link.length < 80) {
                startActivity(
                    Intent(Intent.ACTION_VIEW, Uri.parse(link), this, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
                finish()
                return
            }
        }

        setContent {
            BilingualTheme {
                QuickSheet(
                    text = text,
                    canReplace = !readOnly,
                    onReplace = { result ->
                        setResult(RESULT_OK, Intent().putExtra(Intent.EXTRA_PROCESS_TEXT, result))
                        finish()
                    },
                    onClose = { finish() },
                )
            }
        }
    }
}

@Composable
private fun QuickSheet(
    text: String,
    canReplace: Boolean,
    onReplace: (String) -> Unit,
    onClose: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var result by remember { mutableStateOf<String?>(null) }
    var detected by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val target = AppSettings.target

    LaunchedEffect(target) {
        result = null
        error = null
        try {
            val r = Translator.translateText(text, null, langOf(target), AppSettings.engine)
            result = r.text
            detected = langNameOf(r.detected)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = "翻译失败，请检查网络"
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.35f))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { },
        ) {
            Column(
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "双语翻译",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    LangPicker(
                        code = target,
                        includeAuto = false,
                        onPick = { AppSettings.updateTarget(it) },
                    )
                }

                Text(
                    text = text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                )

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Box(
                        modifier = Modifier
                            .heightIn(min = 72.dp, max = 320.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                    ) {
                        when {
                            error != null -> Text(error!!, color = MaterialTheme.colorScheme.error)
                            result == null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                            else -> SelectionContainer {
                                Text(text = result!!, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }

                detected?.let {
                    Text(
                        text = "原文：$it · ${AppSettings.engine.label}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = onClose) { Text("关闭") }
                    Spacer(Modifier.weight(1f))
                    OutlinedButton(
                        onClick = {
                            result?.let {
                                clipboard.setText(AnnotatedString(it))
                                Toast.makeText(context, "已复制译文", Toast.LENGTH_SHORT).show()
                            }
                        },
                        enabled = result != null,
                    ) { Text("复制") }
                    if (canReplace) {
                        Button(onClick = { result?.let(onReplace) }, enabled = result != null) { Text("替换原文") }
                    }
                }
                Spacer(Modifier.height(4.dp))
            }
        }
    }
}
