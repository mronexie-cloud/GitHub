package com.zlc.bilingual

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zlc.bilingual.ui.BilingualTheme
import com.zlc.bilingual.ui.DotName
import com.zlc.bilingual.ui.LangPicker
import com.zlc.bilingual.ui.LocalPalette
import com.zlc.bilingual.ui.Orb
import com.zlc.bilingual.ui.Pill
import com.zlc.bilingual.ui.PrimaryPill
import com.zlc.bilingual.ui.SoftPill
import kotlinx.coroutines.CancellationException

/** 划词翻译 / 分享翻译：从屏幕底部弹出的小窗口 */
class QuickTranslateActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        AppSettings.init(this)
        // 半透明的遮罩一直铺到状态栏后面
        enableEdgeToEdge(statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))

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

    val p = LocalPalette.current
    val rise = remember { Animatable(0f) }
    LaunchedEffect(Unit) { rise.animateTo(1f, tween(320, easing = CubicBezierEasing(.2f, .9f, .25f, 1f))) }

    fun copy() {
        result?.let {
            clipboard.setText(AnnotatedString(it))
            Toast.makeText(context, "已复制译文", Toast.LENGTH_SHORT).show()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .drawBehind { drawRect(Color(0xFF2F1E12), alpha = .42f * rise.value) }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onClose() },
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer { translationY = (1 - rise.value) * size.height }
                .fillMaxWidth()
                .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                .background(p.bg)
                .background(Brush.verticalGradient(.62f to p.peach.copy(alpha = 0f), 1f to p.floor))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 20.dp, bottom = 20.dp),
        ) {
            Box(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .padding(top = 10.dp, bottom = 12.dp)
                    .size(width = 40.dp, height = 5.dp)
                    .background(p.border, Pill)
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Orb(30.dp, breathing = result == null && error == null)
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "双语翻译",
                    style = MaterialTheme.typography.titleLarge,
                    color = p.ink,
                    maxLines = 1,
                    modifier = Modifier.weight(1f),
                )
                LangPicker(
                    code = target,
                    includeAuto = false,
                    onPick = { AppSettings.updateTarget(it) },
                    modifier = Modifier.widthIn(max = 170.dp),
                )
            }

            Spacer(Modifier.height(18.dp))
            DotName(detected?.let { "原文：$it" } ?: "原文", original = true)
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = p.secondary,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp, top = 6.dp),
            )

            Spacer(Modifier.height(18.dp))
            DotName(langOf(target).name, original = false)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 72.dp, max = 320.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(start = 16.dp, top = 6.dp),
            ) {
                when {
                    error != null -> Text(error!!, style = MaterialTheme.typography.bodyLarge, color = p.error)
                    result == null -> Unit // 上面的小球在呼吸，表示正在翻译
                    else -> SelectionContainer {
                        Text(
                            text = result!!,
                            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 19.sp, lineHeight = 28.sp),
                            fontWeight = FontWeight.Medium,
                            color = p.ink,
                        )
                    }
                }
            }

            if (detected != null) {
                Text(
                    text = AppSettings.engine.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = p.secondary,
                    modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                SoftPill("关闭", onClose, height = 54.dp)
                if (canReplace) {
                    SoftPill("复制", { copy() }, enabled = result != null, height = 54.dp)
                    PrimaryPill("替换原文", { result?.let(onReplace) }, Modifier.weight(1f), enabled = result != null)
                } else {
                    PrimaryPill("复制", { copy() }, Modifier.weight(1f), enabled = result != null)
                }
            }
        }
    }
}
