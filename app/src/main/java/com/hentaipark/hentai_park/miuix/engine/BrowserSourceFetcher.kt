package com.hentaipark.hentai_park.miuix.engine

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.*
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayInputStream

class TransportException(
    val code: String,
    override val message: String,
    val url: String?,
    val diagnostics: JsonObject = buildJsonObject {},
) : Exception(message)

/** Minimal same-origin fetch channel. Untrusted pages never receive a Java bridge. */
class BrowserSourceFetcher(private val context: Context, private val http: HttpService) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun request(key: String, payload: JsonObject, domains: List<String>): JsonObject = mutex.withLock {
        val target = payload["url"]?.jsonPrimitive?.content?.toHttpUrlOrNull()
            ?: throw TransportException("CONFIG", "Invalid browser URL", null)
        fun fail(message: String): Nothing = throw TransportException("UNSUPPORTED", message, target.toString())
        fun allowed(url: HttpUrl): Boolean = url.scheme == "https" && url.port == 443 &&
            url.username.isEmpty() && url.password.isEmpty() && domains.any {
                val host = it.lowercase().removePrefix("*.").removePrefix(".")
                host.isNotEmpty() && (url.host == host || url.host.endsWith(".$host"))
            }
        val origin = payload["origin"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?.toHttpUrlOrNull() ?: target.newBuilder().encodedPath("/").query(null).fragment(null).build()
        if (!allowed(target) || !allowed(origin) || origin.host != target.host || origin.port != target.port) fail("Browser request must use a declared HTTPS origin")
        if (payload["connectAddress"] != null || payload["bodyBase64"] != null ||
            payload["followRedirects"]?.jsonPrimitive?.booleanOrNull == false) fail("Browser request options are not supported")
        val method = (payload["method"]?.jsonPrimitive?.content ?: "GET").uppercase()
        if (method !in listOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")) fail("Unsupported browser method: $method")
        val body = payload["body"]
        if (body != null && (body !is JsonPrimitive || !body.isString || method in listOf("GET", "HEAD"))) fail("Unsupported browser body")
        val headers = payload["headers"] as? JsonObject ?: buildJsonObject {}
        // Fetch silently drops forbidden headers; rejecting is safer than changing request semantics.
        val forbidden = setOf("cookie", "host", "origin", "referer", "user-agent", "content-length", "connection", "accept-encoding")
        if (headers.keys.any { it.lowercase() in forbidden || it.startsWith("sec-", true) || it.startsWith("proxy-", true) }) fail("Browser fetch cannot preserve forbidden headers")
        val options = buildJsonObject {
            put("method", method); put("headers", headers); put("credentials", "include")
            // Fetch redirects cannot be vetted before WebView sends them; fail closed.
            put("redirect", "error")
            if (body != null) put("body", body)
        }
        withContext(Dispatchers.Main.immediate) {
            val view = WebView(context)
            val cookies = CookieManager.getInstance()
            val visited = linkedSetOf(target.toString(), origin.toString())
            var navigationStarted = false
            val ready = CompletableDeferred<Unit>()
            suspend fun evaluate(script: String): String {
                val result = CompletableDeferred<String>()
                view.evaluateJavascript(script) { result.complete(it ?: "null") }
                return result.await()
            }
            try {
                withTimeout(25_000) {
                    view.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = WebSettings.LOAD_NO_CACHE
                        userAgentString = http.userAgent
                    }
                    cookies.setAcceptThirdPartyCookies(view, false)
                    cookies.setAcceptCookie(true)
                    // Reuse the partition's scoped snapshot and await installation before navigation.
                    for (cookie in http.cookieJar.browserCookies(key)) {
                        val url = "https://${cookie.domain}${cookie.path}".toHttpUrlOrNull() ?: continue
                        if (!allowed(url)) continue
                        val installed = CompletableDeferred<Boolean>()
                        cookies.setCookie(url.toString(), cookie.toString()) { installed.complete(it) }
                        if (!installed.await()) fail("Unable to install browser cookies")
                    }
                    view.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val url = request?.url?.toString()?.toHttpUrlOrNull()
                            if (url == null || !allowed(url)) {
                                ready.completeExceptionally(TransportException("UNSUPPORTED", "Browser navigation blocked", request?.url?.toString()))
                                return true
                            }
                            return false
                        }
                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            val url = request?.url?.toString()?.toHttpUrlOrNull()
                            if (url != null && allowed(url)) return null
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            val parsed = url?.toHttpUrlOrNull()
                            if (parsed != null && allowed(parsed)) {
                                visited.add(parsed.toString())
                                ready.complete(Unit)
                            }
                        }
                    }
                    navigationStarted = true
                    view.loadUrl(origin.newBuilder().encodedPath("/").query(null).fragment(null).build().toString())
                    ready.await()
                    val page = evaluate("JSON.stringify({url:location.href,age:!!document.querySelector('input[type=date],input[name*=birth],form[action*=age]')})")
                    val state = json.parseToJsonElement(json.parseToJsonElement(page).jsonPrimitive.content).jsonObject
                    val realUrl = state["url"]?.jsonPrimitive?.content
                    if (state["age"]?.jsonPrimitive?.booleanOrNull == true) {
                        throw TransportException("CONFIRM_REQUIRED", "请在浏览器中手动确认年龄", realUrl)
                    }
                    if (realUrl?.toHttpUrlOrNull()?.host != target.host) fail("Browser origin changed; request not sent")
                    val marker = "__parkFetch" + java.util.UUID.randomUUID().toString().replace("-", "")
                    evaluate("""
                        (function(){var k=${JsonPrimitive(marker)}; window[k]=null;
                        fetch(${JsonPrimitive(target.toString())}, $options).then(async function(r){
                            if(r.type==='opaque'||r.type==='opaqueredirect') throw new Error('Opaque response is unsupported');
                            var h={};r.headers.forEach(function(v,k){h[k]=v});
                            var b;
                            if(${JsonPrimitive(payload["responseType"]?.jsonPrimitive?.content == "base64")}) {
                                var a=new Uint8Array(await r.arrayBuffer()),s='';for(var i=0;i<a.length;i++)s+=String.fromCharCode(a[i]);b=btoa(s);
                            } else b=await r.text();
                            window[k]={status:r.status,url:r.url,headers:h,body:b};
                        }).catch(function(e){window[k]={error:'Browser fetch failed (network, CORS or redirect); no response fabricated: '+String(e.message||e)}});})()
                    """.trimIndent())
                    while (true) {
                        val raw = evaluate("JSON.stringify(window[${JsonPrimitive(marker)}])")
                        val encoded = json.parseToJsonElement(raw) as? JsonPrimitive
                        val result = encoded?.contentOrNull?.let { json.parseToJsonElement(it) } as? JsonObject
                        if (result != null) {
                            result["error"]?.let { throw TransportException("NETWORK", it.jsonPrimitive.content, target.toString()) }
                            val resultUrl = result["url"]?.jsonPrimitive?.content?.toHttpUrlOrNull()
                            if (resultUrl == null || !allowed(resultUrl)) fail("Browser response URL blocked")
                            visited.add(resultUrl.toString())
                            if (payload["responseType"]?.jsonPrimitive?.content != "base64") {
                                val text = result["body"]?.jsonPrimitive?.content.orEmpty()
                                if (Regex("""(?is)<(?:input[^>]+(?:type\s*=\s*["']?date|name\s*=\s*["']?[^ >]*birth)|form[^>]+action\s*=\s*["'][^"']*(?:age[-_/]?verif|age[-_/]?confirm))""").containsMatchIn(text)) {
                                    throw TransportException("CONFIRM_REQUIRED", "请在浏览器中手动确认年龄", resultUrl.toString())
                                }
                            }
                            return@withTimeout result
                        }
                        delay(100)
                    }
                    @Suppress("UNREACHABLE_CODE")
                    error("Unreachable")
                }
            } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
                throw TransportException("NETWORK", "Browser request timed out", target.toString(), buildJsonObject {
                    put("transport", "browser"); put("host", target.host); put("reason", "RECEIVE_TIMEOUT")
                })
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    view.stopLoading()
                    try {
                        if (navigationStarted) {
                            for (url in visited) url.toHttpUrlOrNull()?.let {
                                http.cookieJar.importBrowserCookies(key, it, cookies.getCookie(url))
                            }
                            cookies.flush()
                        }
                    } finally { view.destroy() }
                }
            }
        }
    }
}
