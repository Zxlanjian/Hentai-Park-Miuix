package com.hentaipark.hentai_park.miuix.engine

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.hentaipark.hentai_park.miuix.model.ConfirmationDef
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
import java.util.UUID

internal fun isAllowedBrowserSourceUrl(url: HttpUrl, domains: List<String>): Boolean =
    url.scheme == "https" && url.port == 443 &&
        url.username.isEmpty() && url.password.isEmpty() && domains.any {
            val host = it.lowercase().removePrefix("*.").removePrefix(".")
            host.isNotEmpty() && (url.host == host || url.host.endsWith(".$host"))
        }

/**
 * Browser transport for source requests.
 *
 * GET text reads navigate the hidden WebView directly to the requested URL, so
 * redirects, Cloudflare challenges and site age gates run in the real page
 * context instead of being replayed through fetch(). POST/API calls still use
 * same-origin fetch() from the source origin.
 */
class BrowserSourceFetcher(
    private val context: Context,
    private val http: HttpService,
    private val adultConfirmed: () -> Boolean = { true },
) {
    private val mutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    @SuppressLint("SetJavaScriptEnabled")
    suspend fun request(
        key: String,
        payload: JsonObject,
        domains: List<String>,
        confirmation: ConfirmationDef?,
    ): JsonObject = mutex.withLock {
        val target = payload["url"]?.jsonPrimitive?.content?.toHttpUrlOrNull()
            ?: throw TransportException("CONFIG", "Invalid browser URL", null)
        fun fail(message: String): Nothing = throw TransportException("UNSUPPORTED", message, target.toString())
        fun allowed(url: HttpUrl): Boolean = isAllowedBrowserSourceUrl(url, domains)

        val origin = payload["origin"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            ?.toHttpUrlOrNull() ?: target.newBuilder().encodedPath("/").query(null).fragment(null).build()
        if (!allowed(target) || !allowed(origin) || origin.port != target.port) {
            fail("Browser request must use a declared HTTPS origin")
        }
        if (payload["connectAddress"] != null || payload["bodyBase64"] != null) {
            fail("Browser request options are not supported")
        }
        if (payload["followRedirects"]?.jsonPrimitive?.booleanOrNull == false) {
            fail("Browser requests do not support disabled redirects")
        }
        val method = (payload["method"]?.jsonPrimitive?.content ?: "GET").uppercase()
        if (method !in listOf("GET", "HEAD", "POST", "PUT", "PATCH", "DELETE", "OPTIONS")) {
            fail("Unsupported browser method: $method")
        }
        val body = payload["body"]
        if (body != null && (body !is JsonPrimitive || !body.isString || method in listOf("GET", "HEAD"))) {
            fail("Unsupported browser body")
        }
        val headers = payload["headers"] as? JsonObject ?: buildJsonObject {}
        val forbidden = setOf("cookie", "host", "content-length", "connection", "proxy-authorization")
        if (headers.keys.any { it.lowercase() in forbidden || it.startsWith("proxy-", true) }) {
            fail("Browser fetch cannot preserve forbidden headers")
        }
        // The browser owns these; never forward values that would be silently dropped.
        val strippedHeaders = headers.filterKeys {
            it.lowercase() !in setOf("user-agent", "referer", "accept-encoding", "origin")
        }
        val responseType = (payload["responseType"]?.jsonPrimitive?.content ?: "text").lowercase()
        val simpleHeaders = headers.keys.all {
            val name = it.lowercase()
            name in setOf("user-agent", "cookie", "referer", "accept-encoding") ||
                (name == "accept" && headers[it]?.jsonPrimitive?.content?.contains("text/html", true) == true)
        }
        val documentMode = method == "GET" && body == null && responseType != "base64" && simpleHeaders
        val refresh = method == "GET" && (payload["forceRefresh"] as? JsonPrimitive)?.booleanOrNull == true

        withContext(Dispatchers.Main.immediate) {
            val view = WebView(context)
            val cookies = CookieManager.getInstance()
            val visited = linkedSetOf(target.toString(), origin.toString())
            var navigationStarted = false
            val ready = CompletableDeferred<Unit>()
            var currentUrl = if (documentMode) target.toString() else origin.toString()

            suspend fun evaluate(script: String): String {
                val result = CompletableDeferred<String>()
                view.evaluateJavascript(script) { result.complete(it ?: "null") }
                return result.await()
            }

            suspend fun pageSnapshot(): JsonObject {
                val gate = JsonPrimitive(confirmation?.gateSelector.orEmpty()).toString()
                val readySelector = JsonPrimitive(confirmation?.readySelector.orEmpty()).toString()
                val raw = evaluate(
                    """
                    (function() {
                        var visible = function(el) { return !!el && el.getClientRects().length > 0 &&
                            getComputedStyle(el).display !== 'none' && getComputedStyle(el).visibility !== 'hidden'; };
                        var gateSelector = $gate;
                        var readySelector = $readySelector;
                        var gates = gateSelector ? Array.prototype.slice.call(document.querySelectorAll(gateSelector)).filter(visible) : [];
                        var ready = readySelector ? !!document.querySelector(readySelector) : document.body && document.body.innerText.length > 40;
                        return JSON.stringify({
                            url: location.href,
                            title: document.title || '',
                            html: document.documentElement ? document.documentElement.outerHTML : '',
                            gate: gates.length > 0,
                            ready: !!ready
                        });
                    })();
                    """.trimIndent(),
                )
                val encoded = json.parseToJsonElement(raw) as? JsonPrimitive
                return encoded?.contentOrNull?.let { json.parseToJsonElement(it) as? JsonObject } ?: buildJsonObject {}
            }

            try {
                withTimeout(35_000) {
                    view.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        allowFileAccess = false
                        allowContentAccess = false
                        javaScriptCanOpenWindowsAutomatically = false
                        setSupportMultipleWindows(false)
                        mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        cacheMode = if (refresh) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
                        userAgentString = http.userAgent
                    }
                    cookies.setAcceptThirdPartyCookies(view, false)
                    cookies.setAcceptCookie(true)
                    for (cookie in http.cookieJar.browserCookies(key)) {
                        val host = cookie.domain.removePrefix(".")
                        val url = "https://$host${cookie.path}".toHttpUrlOrNull() ?: continue
                        if (!allowed(url)) continue
                        val installed = CompletableDeferred<Boolean>()
                        cookies.setCookie(url.toString(), cookie.toString()) { installed.complete(it) }
                        if (!installed.await()) fail("Unable to install browser cookies")
                    }
                    view.webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            if (request?.isForMainFrame != true) return false
                            val url = request?.url?.toString()?.toHttpUrlOrNull()
                            if (url == null || !allowed(url)) {
                                ready.completeExceptionally(
                                    TransportException("UNSUPPORTED", "Browser navigation blocked", request?.url?.toString()),
                                )
                                return true
                            }
                            return false
                        }

                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            val scheme = request?.url?.scheme?.lowercase()
                            if (scheme == "https" || scheme == "http" || scheme == "data" || scheme == "about") return null
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }

                        override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                            if (request?.isForMainFrame != true) return
                            ready.completeExceptionally(
                                TransportException(
                                    "NETWORK", error?.description?.toString() ?: "Browser request failed",
                                    request.url?.toString(),
                                ),
                            )
                        }

                        override fun onPageFinished(view: WebView?, url: String?) {
                            val parsed = url?.toHttpUrlOrNull() ?: return
                            if (!allowed(parsed)) {
                                ready.completeExceptionally(
                                    TransportException("CONFIG", "Browser page left the declared domain", url),
                                )
                                return
                            }
                            currentUrl = parsed.toString()
                            visited.add(parsed.toString())
                            if (!ready.isCompleted) ready.complete(Unit)
                        }
                    }

                    navigationStarted = true
                    view.loadUrl(if (documentMode) target.toString() else origin.newBuilder().encodedPath("/").query(null).fragment(null).build().toString())
                    ready.await()

                    if (documentMode) {
                        delay(250)
                        val snapshot = pageSnapshot()
                        val html = snapshot["html"]?.jsonPrimitive?.content ?: ""
                        val finalUrl = snapshot["url"]?.jsonPrimitive?.contentOrNull ?: currentUrl
                        if (looksLikeChallenge(html)) {
                            throw TransportException(
                                "CLOUDFLARE", "Cloudflare 验证：${target.host}", target.toString(),
                                buildJsonObject {
                                    put("transport", JsonPrimitive("browser"))
                                    put("host", JsonPrimitive(target.host))
                                    put("reason", JsonPrimitive("NETWORK"))
                                },
                            )
                        }
                        if (snapshot["gate"]?.jsonPrimitive?.booleanOrNull == true) {
                            throw TransportException("CONFIRM_REQUIRED", "请在浏览器中手动确认年龄", target.toString())
                        }
                        if (html.length < 200) fail("Browser page returned no usable document")
                        return@withTimeout buildJsonObject {
                            put("status", JsonPrimitive(200))
                            put("url", JsonPrimitive(finalUrl))
                            put("headers", buildJsonObject { put("content-type", JsonPrimitive("text/html")) })
                            put("body", JsonPrimitive(html))
                        }
                    }

                    val options = buildJsonObject {
                        put("method", method)
                        put("headers", JsonObject(strippedHeaders))
                        put("credentials", "include")
                        put("redirect", "follow")
                        if (refresh) put("cache", "reload")
                        if (body != null) put("body", body)
                    }
                    val marker = "__parkFetch" + UUID.randomUUID().toString().replace("-", "")
                    val gate = JsonPrimitive(confirmation?.gateSelector.orEmpty()).toString()
                    val readySelector = JsonPrimitive(confirmation?.readySelector.orEmpty()).toString()
                    evaluate(
                        """
                        (function(){var k=${JsonPrimitive(marker)}; window[k]=null;
                        fetch(${JsonPrimitive(target.toString())}, $options).then(async function(r){
                            if(r.type==='opaque'||r.type==='opaqueredirect') throw new Error('Opaque response is unsupported');
                            var h={};r.headers.forEach(function(v,k){h[k]=v});
                            var b;
                            if(${JsonPrimitive(responseType == "base64")}) {
                                var a=new Uint8Array(await r.arrayBuffer()),s='';for(var i=0;i<a.length;i++)s+=String.fromCharCode(a[i]);b=btoa(s);
                            } else b=await r.text();
                            var ageGate=false, ageContent=true;
                            var gateSelector=$gate, readySelector=$readySelector;
                            if(!${JsonPrimitive(responseType == "base64")} && (h['content-type']||'').indexOf('text/html')>=0){
                                try { var d=new DOMParser().parseFromString(b,'text/html');
                                    ageGate=!!(gateSelector && d.querySelector(gateSelector));
                                    ageContent=!readySelector || !!d.querySelector(readySelector);
                                } catch(_) {}
                            }
                            window[k]={status:r.status,url:r.url,headers:h,body:b,ageGate:ageGate,ageContent:ageContent};
                        }).catch(function(e){window[k]={error:'Browser fetch failed (network, CORS or redirect); no response fabricated: '+String(e.message||e)}});})()
                        """.trimIndent(),
                    )
                    while (true) {
                        val raw = evaluate("JSON.stringify(window[${JsonPrimitive(marker)}])")
                        val encoded = json.parseToJsonElement(raw) as? JsonPrimitive
                        val result = encoded?.contentOrNull?.let { json.parseToJsonElement(it) } as? JsonObject
                        if (result != null) {
                            result["error"]?.let { throw TransportException("NETWORK", it.jsonPrimitive.content, target.toString()) }
                            val resultUrl = result["url"]?.jsonPrimitive?.content?.toHttpUrlOrNull()
                            if (resultUrl == null || !allowed(resultUrl)) fail("Browser response URL blocked")
                            visited.add(resultUrl.toString())
                            if (result["ageGate"]?.jsonPrimitive?.booleanOrNull == true) {
                                throw TransportException("CONFIRM_REQUIRED", "请在浏览器中手动确认年龄", target.toString())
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
                    put("transport", JsonPrimitive("browser")); put("host", JsonPrimitive(target.host)); put("reason", JsonPrimitive("RECEIVE_TIMEOUT"))
                })
            } finally {
                withContext(NonCancellable + Dispatchers.Main.immediate) {
                    view.stopLoading()
                    try {
                        if (navigationStarted) {
                            for (url in visited) {
                                url.toHttpUrlOrNull()?.let {
                                    http.cookieJar.importBrowserCookies(key, it, cookies.getCookie(url))
                                }
                            }
                            cookies.flush()
                        }
                    } finally {
                        view.destroy()
                    }
                }
            }
        }
    }

    private fun looksLikeChallenge(html: String): Boolean =
        Regex("""(?i)(just a moment|attention required|__cf_chl_|cf-challenge|checking your browser)""").containsMatchIn(html)
}
