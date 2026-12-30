package com.gameocr.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gameocr.app.R
import com.gameocr.app.data.FloatingSkill
import com.gameocr.app.data.Languages
import com.gameocr.app.data.MergeStrength
import com.gameocr.app.data.LoopTriggerMode
import com.gameocr.app.data.OcrEngineKind
import com.gameocr.app.data.OpenAiProvider
import com.gameocr.app.data.TranslatorEngine
import com.gameocr.app.onboarding.OnboardingPolicy
import com.gameocr.app.translate.BuiltInGroqPolicy
import com.gameocr.app.data.Settings as AppSettings
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.BorderStroke
import com.gameocr.app.ui.theme.apricotPillShadow
import com.gameocr.app.ui.theme.apricotShadow

/**
 * zlc fork: a simplified "pick a mode, pick languages, press Start" entry at the top of the home
 * screen. It only writes existing settings (floating-ball skill, loop trigger, language pair and
 * translator engine), so everything it sets can still be fine-tuned in the full settings screen.
 */
internal enum class QuickMode(val labelRes: Int, val descRes: Int, val badge: String, val color: Color) {
    FULL(R.string.quick_mode_full, R.string.quick_mode_full_desc, "A", Color(0xFFF26B1D)),
    REGION(R.string.quick_mode_region, R.string.quick_mode_region_desc, "⛶", Color(0xFFB5561C)),
    AUTO(R.string.quick_mode_auto, R.string.quick_mode_auto_desc, "∞", Color(0xFFE08A1E)),
    INSTANT(R.string.quick_mode_instant, R.string.quick_mode_instant_desc, "⚡", Color(0xFFD9483B)),
}

internal fun quickModeOf(skill: FloatingSkill, loopTrigger: LoopTriggerMode): QuickMode = when (skill) {
    FloatingSkill.WORD_SELECT -> QuickMode.REGION
    FloatingSkill.LOOP ->
        if (loopTrigger == LoopTriggerMode.FIXED_INTERVAL) QuickMode.INSTANT else QuickMode.AUTO
    else -> QuickMode.FULL
}

internal fun applyQuickMode(settings: AppSettings, mode: QuickMode): AppSettings = when (mode) {
    QuickMode.FULL -> settings.copy(floatingButtonSkill = FloatingSkill.FULL_SCREEN)
    QuickMode.REGION -> settings.copy(floatingButtonSkill = FloatingSkill.WORD_SELECT)
    QuickMode.AUTO -> settings.copy(
        floatingButtonSkill = FloatingSkill.LOOP,
        loopTriggerMode = LoopTriggerMode.SETTLED_PAGE,
    )
    QuickMode.INSTANT -> settings.copy(
        floatingButtonSkill = FloatingSkill.LOOP,
        loopTriggerMode = LoopTriggerMode.FIXED_INTERVAL,
    )
}

internal enum class QuickEngine(val labelRes: Int, val hintRes: Int) {
    OFFLINE(R.string.quick_engine_offline, R.string.quick_engine_offline_hint),
    ONLINE(R.string.quick_engine_online, R.string.quick_engine_online_hint),
    LLM(R.string.quick_engine_llm, R.string.quick_engine_llm_hint),
}

internal fun quickEngineOf(engine: TranslatorEngine): QuickEngine? = when (engine) {
    TranslatorEngine.GOOGLE_ML_KIT -> QuickEngine.OFFLINE
    TranslatorEngine.GOOGLE -> QuickEngine.ONLINE
    TranslatorEngine.OPENAI, TranslatorEngine.ANTHROPIC -> QuickEngine.LLM
    else -> null
}

/** The on-device engine needs a concrete source language, so "auto" falls back to English. */
internal fun applyQuickEngine(settings: AppSettings, engine: QuickEngine): AppSettings = when (engine) {
    QuickEngine.OFFLINE -> applyQuickReading(
        settings.copy(
            translatorEngine = TranslatorEngine.GOOGLE_ML_KIT,
            sourceLang = quickOfflineSource(settings.sourceLang, settings.targetLang),
        )
    )
    QuickEngine.ONLINE -> applyQuickReading(settings.copy(translatorEngine = TranslatorEngine.GOOGLE))
    QuickEngine.LLM ->
        if (settings.translatorEngine == TranslatorEngine.ANTHROPIC) {
            settings
        } else if (settings.apiKey.isBlank() && BuiltInGroqPolicy.available()) {
            // zlc fork: no key of the user's own, so use the built-in Groq key.
            settings.copy(
                translatorEngine = TranslatorEngine.OPENAI,
                openAiProvider = OpenAiProvider.CUSTOM,
                baseUrl = BuiltInGroqPolicy.BASE_URL,
                model = if (settings.baseUrl.contains("api.groq.com", ignoreCase = true) &&
                    settings.model.isNotBlank()
                ) settings.model else BuiltInGroqPolicy.PREFERRED_MODELS.first(),
            )
        } else {
            settings.copy(translatorEngine = TranslatorEngine.OPENAI)
        }
}

/**
 * zlc fork: automatic OCR guesses the script per region and, on mixed Chinese/Japanese screens,
 * sometimes hands CJK lines to the Latin recognizer (output like "70IVFTh-FEy-y"). When the user
 * has named the source language, read the screen with that language's recognizer instead.
 * Languages ML Kit has no recognizer for (Thai, Russian, ...) keep automatic OCR.
 */
internal fun quickOcrEngineFor(sourceLang: String): OcrEngineKind {
    val code = sourceLang.trim().lowercase()
    return when {
        code.startsWith("ja") -> OcrEngineKind.ML_KIT_JAPANESE
        code.startsWith("zh") -> OcrEngineKind.ML_KIT_CHINESE
        code.startsWith("ko") -> OcrEngineKind.ML_KIT_KOREAN
        code == "my" || code.startsWith("my-") -> OcrEngineKind.MYANMAR
        code in QUICK_LATIN_CODES -> OcrEngineKind.ML_KIT_LATIN
        else -> OcrEngineKind.ML_KIT_AUTO
    }
}

/** Only touches the ML Kit choices, so a user-picked Paddle/cloud OCR engine is left alone. */
internal fun applyQuickOcr(settings: AppSettings): AppSettings {
    if (settings.ocrEngine !in QUICK_MLKIT_ENGINES) return settings
    val wanted = quickOcrEngineFor(settings.sourceLang)
    return if (wanted == settings.ocrEngine) settings else settings.copy(ocrEngine = wanted)
}

/**
 * zlc fork: ML Kit returns one box per printed line, and with "merge adjacent text" off every line
 * was translated on its own, so a sentence wrapped over two lines came back as two broken halves.
 * Turn merging on (standard strength) so a paragraph is translated as one piece. A user who already
 * enabled merging keeps their own strength; other OCR engines are left alone.
 */
internal fun applyQuickReading(settings: AppSettings): AppSettings {
    val withOcr = applyQuickOcr(settings)
    if (withOcr.ocrEngine !in QUICK_MLKIT_ENGINES || withOcr.mergeAdjacentBlocks) return withOcr
    return withOcr.copy(mergeAdjacentBlocks = true, mergeStrength = MergeStrength.STANDARD)
}

private val QUICK_MLKIT_ENGINES = setOf(
    OcrEngineKind.ML_KIT_AUTO,
    OcrEngineKind.ML_KIT_LATIN,
    OcrEngineKind.ML_KIT_JAPANESE,
    OcrEngineKind.ML_KIT_CHINESE,
    OcrEngineKind.ML_KIT_KOREAN,
    OcrEngineKind.MYANMAR,
)

private val QUICK_LATIN_CODES = setOf("en", "ms", "id", "vi", "fr", "de", "es", "it", "pt", "nl", "tl")

internal fun quickLlmKeyMissing(settings: AppSettings): Boolean =
    if (settings.translatorEngine == TranslatorEngine.ANTHROPIC) {
        settings.anthropicApiKey.isBlank()
    } else {
        settings.apiKey.isBlank() && !BuiltInGroqPolicy.applies(settings)
    }

/** The offline translator has no Burmese, so a pair it cannot translate moves on to online translation. */
internal fun applyQuickPair(settings: AppSettings): AppSettings {
    if (settings.translatorEngine != TranslatorEngine.GOOGLE_ML_KIT) return settings
    val supported = OnboardingPolicy.isMlKitPairSupported(settings.sourceLang, settings.targetLang)
    return if (supported) settings else settings.copy(translatorEngine = TranslatorEngine.GOOGLE)
}

/** Whether "offline" can be offered for the chosen pair ("auto" is replaced by a language first). */
internal fun quickOfflineAvailable(settings: AppSettings): Boolean = OnboardingPolicy.isMlKitPairSupported(
    quickOfflineSource(settings.sourceLang, settings.targetLang), settings.targetLang,
)

internal fun quickOfflineSource(sourceLang: String, targetLang: String): String {
    if (!sourceLang.equals(Languages.AUTO.code, ignoreCase = true) && sourceLang.isNotBlank()) {
        return sourceLang
    }
    return if (targetLang.startsWith("en", ignoreCase = true)) "zh-CN" else "en"
}

private val QUICK_LANGUAGE_CODES = listOf(
    // zlc 全能翻譯: Southeast Asian languages first (Malaysia, Singapore, Myanmar)
    "auto", "zh-CN", "zh-TW", "en", "ms", "id", "my", "ta", "th", "vi", "ja", "ko", "fr", "de", "es", "ru",
)

@Composable
internal fun QuickStartCard(
    settings: AppSettings?,
    serviceRunning: Boolean,
    onUpdate: ((AppSettings) -> AppSettings) -> Unit,
    onStart: () -> Unit,
    onStop: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val s = settings ?: return
    val context = LocalContext.current
    val mode = quickModeOf(s.floatingButtonSkill, s.loopTriggerMode)
    val engine = quickEngineOf(s.translatorEngine)
    val offline = engine == QuickEngine.OFFLINE
    var modeMenuOpen by remember { mutableStateOf(false) }
    var engineMenuOpen by remember { mutableStateOf(false) }

    Card(
        modifier = modifier
            .padding(horizontal = 16.dp)
            .apricotShadow(MaterialTheme.shapes.large)
            .fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Language pair: source -> target
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                QuickLanguageBubble(
                    modifier = Modifier.weight(1f),
                    name = Languages.nameOf(context, s.sourceLang),
                    codes = QUICK_LANGUAGE_CODES.filter { code ->
                        !code.equals(s.targetLang, ignoreCase = true) && !(offline && code == "auto")
                    },
                    onPick = { picked ->
                        onUpdate { applyQuickReading(applyQuickPair(it.copy(sourceLang = picked))) }
                    },
                )
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    modifier = Modifier.size(22.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
                QuickLanguageBubble(
                    modifier = Modifier.weight(1f),
                    name = Languages.nameOf(context, s.targetLang),
                    codes = QUICK_LANGUAGE_CODES.filter { code ->
                        code != "auto" && !code.equals(s.sourceLang, ignoreCase = true)
                    },
                    onPick = { picked -> onUpdate { applyQuickPair(it.copy(targetLang = picked)) } },
                )
            }

            // Mode dropdown + Start
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Box(modifier = Modifier.fillMaxWidth()) {
                    Surface(
                        onClick = { modeMenuOpen = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            QuickModeBadge(mode)
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = stringResource(mode.labelRes),
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.titleMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                        }
                    }
                    DropdownMenu(expanded = modeMenuOpen, onDismissRequest = { modeMenuOpen = false }) {
                        QuickMode.entries.forEach { option ->
                            DropdownMenuItem(
                                leadingIcon = { QuickModeBadge(option) },
                                text = {
                                    Text(
                                        stringResource(option.labelRes),
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                },
                                onClick = {
                                    modeMenuOpen = false
                                    onUpdate { applyQuickMode(it, option) }
                                },
                            )
                        }
                    }
                }
                Button(
                    onClick = if (serviceRunning) {
                        onStop
                    } else {
                        {
                            onUpdate(::applyQuickReading)
                            onStart()
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp).apricotPillShadow(enabled = !serviceRunning),
                    shape = CircleShape,
                    colors = if (serviceRunning) {
                        ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.inverseSurface,
                            contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                        )
                    } else {
                        ButtonDefaults.buttonColors()
                    },
                ) {
                    Text(
                        text = stringResource(
                            if (serviceRunning) R.string.quick_stop else R.string.quick_start
                        ),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            // Translator engine: one small line instead of three buttons (zlc fork, simpler home).
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box {
                    TextButton(onClick = { engineMenuOpen = true }) {
                        Text(
                            text = stringResource(
                                R.string.quick_engine_line,
                                engine?.let { stringResource(it.labelRes) }
                                    ?: stringResource(R.string.quick_engine_custom),
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Icon(
                            Icons.Filled.ArrowDropDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    DropdownMenu(expanded = engineMenuOpen, onDismissRequest = { engineMenuOpen = false }) {
                        QuickEngine.entries.forEach { option ->
                            val available = option != QuickEngine.OFFLINE || quickOfflineAvailable(s)
                            DropdownMenuItem(
                                enabled = available,
                                text = {
                                    Column {
                                        Text(
                                            stringResource(option.labelRes),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = if (option == engine) FontWeight.Bold else FontWeight.Normal,
                                        )
                                        Text(
                                            stringResource(
                                                if (available) option.hintRes else R.string.quick_engine_offline_unsupported
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                },
                                onClick = {
                                    engineMenuOpen = false
                                    onUpdate { applyQuickEngine(it, option) }
                                },
                            )
                        }
                    }
                }
                if (engine == QuickEngine.OFFLINE) {
                    Text(
                        text = stringResource(R.string.quick_engine_offline_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
                if (engine == QuickEngine.LLM && quickLlmKeyMissing(s)) {
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.quick_open_settings))
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickModeBadge(mode: QuickMode) {
    Box(
        modifier = Modifier.size(30.dp).clip(CircleShape).background(mode.color),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = mode.badge, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
    }
}

@Composable
private fun QuickLanguageBubble(
    name: String,
    codes: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var open by remember { mutableStateOf(false) }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) {
            Surface(
                onClick = { open = true },
                modifier = Modifier.fillMaxWidth().height(76.dp),
                shape = MaterialTheme.shapes.medium,
                color = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Row(
                    modifier = Modifier.fillMaxSize().padding(start = 14.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
                }
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                codes.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(Languages.nameOf(context, option)) },
                        onClick = {
                            open = false
                            onPick(option)
                        },
                    )
                }
            }
        }
    }
}
