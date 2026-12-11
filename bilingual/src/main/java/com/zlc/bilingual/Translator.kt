package com.zlc.bilingual

import android.util.Log
import android.util.LruCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

enum class Engine(val label: String, val desc: String) {
    MICROSOFT("微软翻译", "速度快，整页翻译推荐"),
    GOOGLE("谷歌翻译", "译文自然，长文更通顺"),
}

data class Lang(val code: String, val name: String, val ms: String)

val LANGS = listOf(
    Lang("zh-CN", "简体中文", "zh-Hans"),
    Lang("zh-TW", "繁體中文", "zh-Hant"),
    Lang("en", "English 英语", "en"),
    Lang("ja", "日本語 日语", "ja"),
    Lang("ko", "한국어 韩语", "ko"),
    Lang("ms", "Bahasa Melayu 马来语", "ms"),
    Lang("id", "Bahasa Indonesia 印尼语", "id"),
    Lang("th", "ไทย 泰语", "th"),
    Lang("vi", "Tiếng Việt 越南语", "vi"),
    Lang("my", "မြန်မာ 缅甸语", "my"),
    Lang("ne", "नेपाली 尼泊尔语", "ne"),
    Lang("ta", "தமிழ் 泰米尔语", "ta"),
    Lang("hi", "हिन्दी 印地语", "hi"),
    Lang("fr", "Français 法语", "fr"),
    Lang("de", "Deutsch 德语", "de"),
    Lang("es", "Español 西班牙语", "es"),
    Lang("pt", "Português 葡萄牙语", "pt"),
    Lang("it", "Italiano 意大利语", "it"),
    Lang("ru", "Русский 俄语", "ru"),
    Lang("ar", "العربية 阿拉伯语", "ar"),
)

fun langOf(code: String): Lang = LANGS.find { it.code == code } ?: LANGS[0]

/** 把翻译服务返回的语言代码（en / zh-Hans / zh-TW…）统一成本 App 的代码 */
fun canonical(code: String?): String? {
    if (code.isNullOrBlank()) return null
    val c = code.lowercase()
    return when {
        c == "zh" || c == "zh-cn" || c == "zh-hans" || c == "zh-sg" -> "zh-CN"
        c == "zh-tw" || c == "zh-hant" || c == "zh-hk" -> "zh-TW"
        else -> c.substringBefore('-')
    }
}

fun langNameOf(code: String?): String? {
    val c = canonical(code) ?: return null
    return LANGS.find { it.code == c }?.name ?: code
}

object Translator {

    data class TextResult(val text: String, val detected: String?, val engine: Engine)

    private const val UA =
        "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Mobile Safari/537.36"

    /** 翻译结果缓存；空字符串表示“和目标语言相同，不用翻译” */
    private val cache = LruCache<String, String>(5000)
    private val googleLimit = Semaphore(6)

    @Volatile private var msToken: String? = null
    @Volatile private var msTokenAt = 0L

    private fun key(text: String, target: Lang) = target.code + "\u0001" + text

    private fun other(e: Engine) = if (e == Engine.MICROSOFT) Engine.GOOGLE else Engine.MICROSOFT

    /** 网页段落批量翻译；已经是目标语言的段落返回 null */
    suspend fun translateBatch(texts: List<String>, target: Lang, engine: Engine): List<String?> =
        withContext(Dispatchers.IO) {
            val out = arrayOfNulls<String>(texts.size)
            val todo = ArrayList<Int>()
            texts.forEachIndexed { i, t ->
                val c = cache.get(key(t, target))
                if (c != null) out[i] = c.ifEmpty { null } else todo += i
            }
            if (todo.isNotEmpty()) {
                val src = todo.map { texts[it] }
                val res = runWithFallback(engine, src, target, null)
                todo.forEachIndexed { j, i ->
                    val (text, detected) = res[j]
                    val same = canonical(detected) == canonical(target.code)
                    val value = if (same) "" else text
                    cache.put(key(texts[i], target), value)
                    out[i] = value.ifEmpty { null }
                }
            }
            out.toList()
        }

    /** 文本翻译（一段文字）；from = null 表示自动检测 */
    suspend fun translateText(text: String, from: String?, target: Lang, engine: Engine): TextResult =
        withContext(Dispatchers.IO) {
            var used = engine
            val (t, d) = runWithFallback(engine, listOf(text), target, from) { used = it }.first()
            TextResult(t, d, used)
        }

    /** 先用选中的服务，失败换另一个，再失败用谷歌备用通道 */
    private suspend fun runWithFallback(
        engine: Engine,
        texts: List<String>,
        target: Lang,
        from: String?,
        onEngine: (Engine) -> Unit = {},
    ): List<Pair<String, String?>> {
        try {
            return run(engine, texts, target, from).also { onEngine(engine) }
        } catch (e: Exception) {
            Log.w("BT", "${engine.label} failed: $e")
        }
        val second = other(engine)
        try {
            return run(second, texts, target, from).also { onEngine(second) }
        } catch (e: Exception) {
            Log.w("BT", "${second.label} failed: $e")
        }
        return coroutineScope {
            texts.map { t -> async { googleLimit.withPermit { googleAlt(t, target.code, from ?: "auto") } } }.awaitAll()
        }.also { onEngine(Engine.GOOGLE) }
    }

    private suspend fun run(engine: Engine, texts: List<String>, target: Lang, from: String?): List<Pair<String, String?>> =
        when (engine) {
            Engine.MICROSOFT -> microsoft(texts, target.ms, from?.let { langOf(it).ms })
            Engine.GOOGLE -> coroutineScope {
                texts.map { t -> async { googleLimit.withPermit { google(t, target.code, from ?: "auto") } } }.awaitAll()
            }
        }

    // ---------------- 微软翻译（Edge 浏览器内置翻译使用的接口，支持批量） ----------------

    private fun microsoft(texts: List<String>, to: String, from: String?): List<Pair<String, String?>> {
        val result = ArrayList<Pair<String, String?>>(texts.size)
        var i = 0
        while (i < texts.size) {
            var j = i
            var chars = 0
            while (j < texts.size && j - i < 50 && (j == i || chars + texts[j].length < 9000)) {
                chars += texts[j].length
                j++
            }
            result += msCall(texts.subList(i, j), to, from, retry = true)
            i = j
        }
        return result
    }

    private fun msAuth(): String {
        val now = System.currentTimeMillis()
        val cached = msToken
        if (cached != null && now - msTokenAt < 8 * 60 * 1000) return cached
        val (code, body) = http("GET", "https://edge.microsoft.com/translate/auth", null, emptyMap())
        if (code != 200 || body.isBlank()) throw IOException("微软翻译授权失败（$code）")
        msToken = body.trim()
        msTokenAt = now
        return body.trim()
    }

    private fun msCall(texts: List<String>, to: String, from: String?, retry: Boolean): List<Pair<String, String?>> {
        val token = msAuth()
        val url = "https://api-edge.cognitive.microsofttranslator.com/translate?api-version=3.0&to=$to" +
            (if (from != null) "&from=$from" else "")
        val body = JSONArray().apply { texts.forEach { put(JSONObject().put("Text", it)) } }.toString()
        val (code, resp) = http(
            "POST", url, body,
            mapOf("Authorization" to "Bearer $token", "Content-Type" to "application/json")
        )
        if (code == 401 && retry) {
            msToken = null
            return msCall(texts, to, from, retry = false)
        }
        if (code != 200) throw IOException("微软翻译出错（$code）")
        val arr = JSONArray(resp)
        return List(arr.length()) { k ->
            val o = arr.getJSONObject(k)
            val t = o.getJSONArray("translations").getJSONObject(0).getString("text")
            val d = o.optJSONObject("detectedLanguage")?.optString("language")
            t to d
        }
    }

    // ---------------- 谷歌翻译（免费网页接口，一次一段） ----------------

    private fun google(text: String, to: String, from: String): Pair<String, String?> {
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&dt=t&sl=$from&tl=$to"
        val (code, resp) = http(
            "POST", url, "q=" + URLEncoder.encode(text, "UTF-8"),
            mapOf("Content-Type" to "application/x-www-form-urlencoded;charset=UTF-8")
        )
        if (code != 200) throw IOException("谷歌翻译出错（$code）")
        val d = JSONArray(resp)
        val parts = d.optJSONArray(0) ?: return "" to null
        val sb = StringBuilder()
        for (i in 0 until parts.length()) {
            val p = parts.optJSONArray(i) ?: continue
            if (!p.isNull(0)) sb.append(p.optString(0))
        }
        return sb.toString() to (d.opt(2) as? String)
    }

    /** 谷歌备用通道（Chrome 划词翻译插件用的接口） */
    private fun googleAlt(text: String, to: String, from: String): Pair<String, String?> {
        val url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=$from&tl=$to&q=" +
            URLEncoder.encode(text, "UTF-8")
        val (code, resp) = http("GET", url, null, emptyMap())
        if (code != 200) throw IOException("谷歌备用通道出错（$code）")
        val body = resp.trim()
        if (body.startsWith("[")) {
            val d = JSONArray(body)
            return when (val f = d.opt(0)) {
                is JSONArray -> f.optString(0) to f.optString(1, null)
                is String -> f to null
                else -> throw IOException("谷歌备用通道返回异常")
            }
        }
        val sentences = JSONObject(body).optJSONArray("sentences") ?: throw IOException("谷歌备用通道返回异常")
        val sb = StringBuilder()
        for (i in 0 until sentences.length()) sb.append(sentences.getJSONObject(i).optString("trans"))
        return sb.toString() to JSONObject(body).optString("src", null)
    }

    // ---------------- 网络 ----------------

    private fun http(method: String, url: String, body: String?, headers: Map<String, String>): Pair<Int, String> {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            c.setRequestProperty("User-Agent", UA)
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            }
            val code = c.responseCode
            val stream = if (code in 200..299) c.inputStream else c.errorStream
            val text = stream?.use { it.readBytes().toString(Charsets.UTF_8) } ?: ""
            return code to text
        } finally {
            c.disconnect()
        }
    }
}
