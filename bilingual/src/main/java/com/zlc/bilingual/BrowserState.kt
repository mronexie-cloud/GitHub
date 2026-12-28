package com.zlc.bilingual

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import android.webkit.ConsoleMessage
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder

/** 浏览器：一个常驻的 WebView + 网页翻译开关 */
@SuppressLint("SetJavaScriptEnabled")
class BrowserState(private val context: Context) {

    var url by mutableStateOf("")
    var title by mutableStateOf("")
    var progress by mutableIntStateOf(100)
    var canBack by mutableStateOf(false)
    var canForward by mutableStateOf(false)
    var showHome by mutableStateOf(true)
    var translateOn by mutableStateOf(AppSettings.autoTranslate)
    var pending by mutableIntStateOf(0)
    var error by mutableStateOf<String?>(null)

    private val scope = MainScope()
    private val script: String by lazy {
        context.assets.open("bilingual.js").bufferedReader().use { it.readText() }
    }

    val webView: WebView = WebView(context).apply {
        settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            useWideViewPort = true
            loadWithOverviewMode = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            mediaPlaybackRequiresUserGesture = true
        }
        addJavascriptInterface(Bridge(), "BT")
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val u = request.url
                val scheme = u.scheme ?: return false
                if (scheme == "http" || scheme == "https") return false
                openExternal(u)
                return true
            }

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                this@BrowserState.url = url
                this@BrowserState.pending = 0
                updateNav()
            }

            override fun onPageFinished(view: WebView, url: String) {
                this@BrowserState.url = url
                this@BrowserState.title = view.title ?: ""
                updateNav()
                if (translateOn) inject()
            }

            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                this@BrowserState.url = url
                updateNav()
            }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) {
                this@BrowserState.progress = newProgress
            }

            override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                if (m.message().startsWith("[BT]") || m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                    Log.i("BTJS", m.message() + " @" + m.lineNumber())
                }
                return true
            }

            override fun onReceivedTitle(view: WebView, t: String?) {
                this@BrowserState.title = t ?: ""
            }
        }
    }

    private fun updateNav() {
        canBack = webView.canGoBack()
        canForward = webView.canGoForward()
    }

    private fun openExternal(u: Uri) {
        try {
            val intent = if (u.scheme == "intent") {
                Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME).apply {
                    addCategory(Intent.CATEGORY_BROWSABLE)
                    component = null
                    selector = null
                }
            } else {
                Intent(Intent.ACTION_VIEW, u)
            }
            context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: Exception) {
            // intent:// 链接打不开时，跳到网页提供的备用地址
            if (u.scheme == "intent") {
                runCatching {
                    Intent.parseUri(u.toString(), Intent.URI_INTENT_SCHEME)
                        .getStringExtra("browser_fallback_url")
                }.getOrNull()?.let { webView.loadUrl(it) }
            }
        }
    }

    /** 输入网址或关键词 */
    fun load(input: String) {
        val t = input.trim()
        if (t.isEmpty()) return
        val target = when {
            t.startsWith("http://") || t.startsWith("https://") -> t
            Regex("""^[\w-]+(\.[\w-]+)+(:\d+)?(/\S*)?$""").matches(t) -> "https://$t"
            else -> "https://www.google.com/search?q=" + URLEncoder.encode(t, "UTF-8")
        }
        showHome = false
        webView.loadUrl(target)
    }

    private fun configJson(): String = JSONObject()
        .put("target", AppSettings.target)
        .put("mode", AppSettings.mode)
        .put("style", AppSettings.style)
        .toString()

    private fun inject() {
        Log.i("BT", "inject on $url")
        webView.evaluateJavascript("window.__btConfig=${configJson()};\n$script", null)
    }

    fun setTranslate(on: Boolean) {
        translateOn = on
        if (on) inject() else webView.evaluateJavascript("window.__bt&&window.__bt.stop()", null)
    }

    /** 显示方式 / 样式变了：不用重新翻译 */
    fun applyConfig() {
        if (translateOn) webView.evaluateJavascript("window.__bt&&window.__bt.setConfig(${configJson()})", null)
    }

    /** 目标语言 / 翻译服务变了：重新翻译 */
    fun restartTranslation() {
        if (!translateOn) return
        webView.evaluateJavascript(
            "if(window.__bt){window.__bt.stop();window.__bt.start(${configJson()});}", null
        )
    }

    fun destroy() {
        scope.cancel()
        webView.destroy()
    }

    /** 网页脚本调用的接口 */
    inner class Bridge {
        @JavascriptInterface
        fun translate(batchId: String, json: String) {
            scope.launch {
                val texts = runCatching {
                    val a = JSONArray(json)
                    List(a.length()) { a.optString(it) }
                }.getOrDefault(emptyList())
                Log.i("BT", "translate batch $batchId: ${texts.size} texts")
                val results: List<String?>? = try {
                    Translator.translateBatch(texts, langOf(AppSettings.target), AppSettings.engine).also { r ->
                        Log.i("BT", "batch $batchId done: ${r.count { it != null }} translated")
                    }
                } catch (e: Exception) {
                    Log.w("BT", "batch $batchId failed", e)
                    error = "翻译失败，请检查网络，稍后自动重试"
                    null
                }
                val payload = if (results == null) "null" else JSONArray().also { arr ->
                    results.forEach { arr.put(it ?: JSONObject.NULL) }
                }.toString()
                webView.evaluateJavascript(
                    "window.__bt&&window.__bt.done(${JSONObject.quote(batchId)},$payload)", null
                )
            }
        }

        @JavascriptInterface
        fun status(count: Int) {
            scope.launch { pending = count }
        }
    }
}
