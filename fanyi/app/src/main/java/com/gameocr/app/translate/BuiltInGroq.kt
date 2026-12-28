package com.gameocr.app.translate

import com.gameocr.app.BuildConfig
import com.gameocr.app.data.OpenAiProvider
import com.gameocr.app.data.Settings
import com.gameocr.app.data.TranslatorEngine
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.HttpUrl.Companion.toHttpUrl
import timber.log.Timber

/**
 * zlc fork: the owner's Groq key is built into the APK (taken from the repository's GROQ_KEY
 * Actions secret at build time, never stored in the code), so the "大模型" choice works without
 * typing a key. It is only used while the custom OpenAI-compatible account points at Groq and the
 * user has not entered a key of their own; a typed key always wins.
 */
internal object BuiltInGroqPolicy {
    const val BASE_URL = "https://api.groq.com/openai/v1/"

    /** Best translation models first. Groq retires models over time; the first one still listed is used. */
    val PREFERRED_MODELS = listOf(
        "llama-3.3-70b-versatile",
        "openai/gpt-oss-120b",
        "meta-llama/llama-4-maverick-17b-128e-instruct",
        "openai/gpt-oss-20b",
        "llama-3.1-8b-instant",
    )

    val key: String get() = BuildConfig.GROQ_KEY

    fun available(): Boolean = key.isNotBlank()

    fun applies(settings: Settings): Boolean =
        available() &&
            settings.translatorEngine == TranslatorEngine.OPENAI &&
            settings.openAiProvider == OpenAiProvider.CUSTOM &&
            settings.apiKey.isBlank() &&
            settings.baseUrl.contains("api.groq.com", ignoreCase = true)

    /** True for a request snapshot that already carries the built-in key (after [BuiltInGroqResolver.resolve]). */
    fun isBuiltIn(settings: Settings): Boolean =
        available() &&
            settings.translatorEngine == TranslatorEngine.OPENAI &&
            settings.apiKey == key &&
            settings.baseUrl.contains("api.groq.com", ignoreCase = true)

    /** Keeps a still-listed model the user chose; otherwise the best preferred one that is listed. */
    fun pick(current: String, listed: List<String>): String? = when {
        current.isNotBlank() && current in listed -> current
        else -> PREFERRED_MODELS.firstOrNull { it in listed } ?: listed.firstOrNull()
    }
}

/** Fills the built-in key into one request snapshot and picks a model Groq still serves. */
@Singleton
class BuiltInGroqResolver @Inject constructor(
    private val modelList: OpenAiModelListClient,
) {
    private val mutex = Mutex()
    private val chosenByConfigured = HashMap<String, String>()

    internal suspend fun resolve(settings: Settings): Settings {
        if (!BuiltInGroqPolicy.applies(settings)) return settings
        val configured = settings.model.trim()
        val model = mutex.withLock {
            chosenByConfigured[configured] ?: fetchModel(settings, configured)?.also {
                chosenByConfigured[configured] = it
            }
        } ?: configured.ifBlank { BuiltInGroqPolicy.PREFERRED_MODELS.first() }
        return settings.copy(apiKey = BuiltInGroqPolicy.key, model = model)
    }

    /** Null when the list could not be read, so the next request tries again. */
    private suspend fun fetchModel(settings: Settings, configured: String): String? = runCatching {
        val listed = modelList.fetch(
            url = "${BuiltInGroqPolicy.BASE_URL}models".toHttpUrl(),
            apiKey = BuiltInGroqPolicy.key,
            timeoutSeconds = settings.apiTimeoutSeconds,
        )
        BuiltInGroqPolicy.pick(configured, listed)
    }.onFailure { Timber.tag("BuiltInGroq").w(it, "model list failed") }.getOrNull()
}
