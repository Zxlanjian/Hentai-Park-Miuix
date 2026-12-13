package com.hentaipark.hentai_park.miuix.ui.screens

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.os.Message
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.coroutines.resume

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebVerifyScreen(
    sourceKey: String,
    targetUrl: String,
    isLoginMode: Boolean,
    container: AppContainer,
    onDone: (Boolean) -> Unit,
) {
    val entry = remember(sourceKey) { container.findSource(sourceKey) }
    val scope = rememberCoroutineScope()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null

    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var popupWebView by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var pageProgress by remember { mutableFloatStateOf(0f) }
    var isLoading by remember { mutableStateOf(true) }
    var navGeneration by remember { mutableIntStateOf(0) }
    var checking by remember { mutableStateOf(false) }
    var completed by remember { mutableStateOf(false) }
    var browserReady by remember { mutableStateOf(false) }
    var statusMsg by remember { mutableStateOf(if (isLoginMode) "请在页面中登录；看到账号或主页后将自动识别，也可点「完成」" else "完成站点验证后请点击右上角「完成」") }
    var isErrorBanner by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            popupWebView?.destroy()
            webViewRef?.destroy()
        }
    }

    fun allowedSourceHost(url: String?, declaredDomains: List<String>): Boolean {
        if (url.isNullOrBlank()) return false
        val httpUrl = url.toHttpUrlOrNull() ?: return false
        if (httpUrl.scheme != "https") return false
        val host = httpUrl.host.lowercase()
        return declaredDomains.any { d ->
            val clean = d.trim().lowercase().removePrefix(".")
            clean.isNotEmpty() && (host == clean || host.endsWith(".$clean"))
        }
    }

    suspend fun attemptCheck(manual: Boolean) {
        if (!isLoginMode && !manual) return
        if (checking || completed || !browserReady) return
        val wv = webViewRef ?: return
        if (popupWebView != null) {
            if (manual) {
                isErrorBanner = true
                statusMsg = "请先关闭第三方授权窗口，再点击完成"
            }
            return
        }
        checking = true
        val gen = navGeneration
        try {
            val manifest = entry?.let {
                container.jsEngine.ensureLoaded(it.key, it.file.ifBlank { "${it.key}.js" })
            }
            val declaredDomains = manifest?.domains.orEmpty()
            val account = manifest?.account
            check(!isLoginMode || account != null) { "源站未声明账号登录能力" }
            val activeUrl = currentUrl

            // OAuth pages never supply source credentials, even for a manual check.
            val sourceDomains = declaredDomains.ifEmpty {
                listOfNotNull((account?.cookieUrl ?: targetUrl).toHttpUrlOrNull()?.host)
            }
            if (isLoading || pageProgress < 1f || !allowedSourceHost(activeUrl, sourceDomains)) {
                if (manual) {
                    isErrorBanner = true
                    statusMsg = "请先完成授权并返回源站，等待页面加载完成后重试"
                }
                return
            }
            if (!manual && (activeUrl.contains("accounts.", true) || activeUrl.contains("/login", true))) {
                return
            }
            val cookieUrl = account?.cookieUrl?.takeIf { it.isNotBlank() } ?: activeUrl
            check(allowedSourceHost(cookieUrl, sourceDomains)) { "登录 Cookie 地址不属于源站域名" }
            val cm = CookieManager.getInstance()
            cm.flush()
            if (Regex("""(?i)(just a moment|attention required|checking your browser)""")
                    .containsMatchIn(wv.title.orEmpty())) {
                if (manual) {
                    isErrorBanner = true
                    statusMsg = "站点验证尚未通过，请先在页面完成验证"
                }
                return
            }
            val urlsToCheck = buildList {
                add(activeUrl)
                add(cookieUrl)
                add(targetUrl)
                declaredDomains.forEach { domain ->
                    val clean = domain.trim().lowercase().removePrefix("*.").removePrefix(".")
                    if (clean.isNotEmpty()) {
                        add("https://$clean/")
                        if (!clean.startsWith("www.")) add("https://www.$clean/")
                    }
                }
            }.filter { allowedSourceHost(it, sourceDomains) }.distinct()
            val values = mutableMapOf<String, String>()
            for (u in urlsToCheck) {
                val httpUrl = u.toHttpUrlOrNull() ?: continue
                val imported = container.httpService.cookieJar.importBrowserCookies(sourceKey, httpUrl, cm.getCookie(u))
                // Only declared source-domain URLs are queried; OAuth pages aren't in this list.
                imported.forEach { (name, value) -> values.putIfAbsent(name, value) }
            }

            // Read declared localStorageKeys if any
            val lsKeys = account?.localStorageKeys.orEmpty()
            if (lsKeys.isNotEmpty()) {
                val lsMap = suspendCancellableCoroutine<Map<String, String>> { cont ->
                    val keysJson = lsKeys.joinToString(",") { JsonPrimitive(it).toString() }
                    val origin = cookieUrl.toHttpUrlOrNull()!!.let {
                        JsonPrimitive("${it.scheme}://${it.host}:${it.port}").toString()
                    }
                    wv.evaluateJavascript(
                        "(function(){var out={};if(new URL(location.href).origin!==new URL($origin).origin)return JSON.stringify(out);var ks=[$keysJson];ks.forEach(function(k){try{var v=localStorage.getItem(k);if(v)out[k]=v;}catch(_){}});return JSON.stringify(out);})();",
                    ) { raw ->
                        val map = runCatching {
                            val unquoted = Json.decodeFromString(String.serializer(), raw ?: "\"{}\"")
                            val obj = Json.parseToJsonElement(unquoted) as? JsonObject
                            obj?.entries?.mapNotNull { (k, v) ->
                                (v as? JsonPrimitive)?.content?.let { k to it }
                            }?.toMap() ?: emptyMap()
                        }.getOrElse { emptyMap() }
                        if (cont.isActive) cont.resume(map)
                    }
                }
                values.putAll(lsMap)
            }

            if (gen != navGeneration || isLoading || popupWebView != null) return

            if (!isLoginMode) {
                val conf = manifest?.confirmation
                if (conf != null) {
                    val stateRaw = suspendCancellableCoroutine<String> { cont ->
                        val gate = JsonPrimitive(conf.gateSelector).toString()
                        val readySelector = JsonPrimitive(conf.readySelector).toString()
                        wv.evaluateJavascript(
                            """
                            (function() {
                                var visible = function(el) { return !!el && el.getClientRects().length > 0 &&
                                    getComputedStyle(el).display !== 'none' && getComputedStyle(el).visibility !== 'hidden'; };
                                var gates = $gate ? Array.prototype.slice.call(document.querySelectorAll($gate)).filter(visible) : [];
                                var ready = $readySelector ? !!document.querySelector($readySelector) : (document.body && document.body.innerText.length > 40);
                                return JSON.stringify({gate: gates.length > 0, ready: !!ready});
                            })();
                            """.trimIndent(),
                        ) { raw -> if (cont.isActive) cont.resume(raw ?: "null") }
                    }
                    val state = runCatching {
                        val unquoted = Json.decodeFromString(String.serializer(), stateRaw)
                        Json.parseToJsonElement(unquoted) as? JsonObject
                    }.getOrNull()
                    if (state?.get("gate")?.jsonPrimitive?.content == "true") {
                        isErrorBanner = true
                        statusMsg = "请先在页面完成年龄确认，再点击完成"
                        return
                    }
                    if (conf.readySelector.isNotBlank() && state?.get("ready")?.jsonPrimitive?.content != "true") {
                        isErrorBanner = true
                        statusMsg = "页面尚未显示确认后的内容，请完成确认并等待页面加载"
                        return
                    }
                    val missing = conf.requiredCookies.filter { values[it].isNullOrBlank() }
                    if (missing.isNotEmpty()) {
                        isErrorBanner = true
                        statusMsg = "尚未获取到确认 Cookie (${missing.joinToString()})，请完成站点确认后重试"
                        return
                    }
                }
                wv.settings.userAgentString?.takeIf { it.isNotBlank() }?.let { container.httpService.userAgent = it }
                for (u in listOf(activeUrl, cookieUrl).distinct()) {
                    val httpUrl = u.toHttpUrlOrNull() ?: continue
                    if (allowedSourceHost(u, sourceDomains)) {
                        container.httpService.cookieJar.importBrowserCookies(sourceKey, httpUrl, cm.getCookie(u))
                    }
                }
                container.jsEngine.invalidateRuntime(sourceKey)
                completed = true
                onDone(true)
                return
            }

            val reqCookies = account?.requiredCookies.orEmpty()
            val hasLs = lsKeys.isEmpty() || lsKeys.any { !values[it].isNullOrBlank() }
            val ready = values.isNotEmpty() && hasLs && reqCookies.all { !values[it].isNullOrBlank() }
            if (!ready) {
                if (manual) {
                    val missing = reqCookies.filter { values[it].isNullOrBlank() }
                    isErrorBanner = true
                    statusMsg = if (missing.isNotEmpty()) {
                        "尚未获取到登录凭证 (${missing.joinToString()})，请确认已登录并跳转到主站后重试"
                    } else {
                        "尚未检测到登录 Cookie，请完成登录后再点完成"
                    }
                }
                return
            }

            wv.settings.userAgentString?.takeIf { it.isNotBlank() }?.let { ua ->
                container.httpService.userAgent = ua
            }
            if (entry != null) {
                if (manual) {
                    isErrorBanner = false
                    statusMsg = "正在校验账号登录状态…"
                }
                container.jsEngine.accountLogin(entry.key, entry.file.ifBlank { "${entry.key}.js" }, values)
                val st = container.jsEngine.accountStatus(entry.key, entry.file.ifBlank { "${entry.key}.js" })
                if (!st.loggedIn) {
                    error("尚未识别到登录，请确认网页已显示个人账号后再点完成")
                }
            }
            if (gen != navGeneration || isLoading || popupWebView != null) return
            completed = true
            onDone(true)
        } catch (t: Throwable) {
            if (t is CancellationException) throw t
            if (manual && gen == navGeneration && !isLoading) {
                isErrorBanner = true
                statusMsg = "登录校验失败：${t.message ?: t.javaClass.simpleName}"
            }
        } finally {
            checking = false
        }
    }

    // Original WebVerifyPage behavior: poll every 1500ms so login succeeds automatically right after redirect!
    LaunchedEffect(sourceKey, isLoginMode) {
        if (!isLoginMode) return@LaunchedEffect
        while (!completed) {
            delay(1500)
            attemptCheck(manual = false)
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = if (isLoginMode) "${entry?.name ?: sourceKey} 登录" else "站点验证",
                expandable = false,
                backdrop = backdrop,
                onBack = { onDone(false) },
                actions = {
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = "刷新",
                        onClick = { webViewRef?.reload() },
                        glassContext = glassActive,
                    )
                    TextButton(
                        text = if (checking) "校验中" else "完成",
                        onClick = { scope.launch { attemptCheck(manual = true) } },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
                },
                bottomContent = {
                    if (pageProgress in 0.01f..0.99f) {
                        LinearProgressIndicator(
                            progress = pageProgress,
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                        )
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MiuixTheme.colorScheme.surface)
                .padding(top = innerPadding.calculateTopPadding(), bottom = innerPadding.calculateBottomPadding()),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        if (isErrorBanner) MiuixTheme.colorScheme.errorContainer
                        else MiuixTheme.colorScheme.primaryContainer,
                    )
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = statusMsg,
                    style = MiuixTheme.textStyles.footnote1,
                    color = if (isErrorBanner) MiuixTheme.colorScheme.onErrorContainer else MiuixTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.weight(1f),
                )
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            webViewRef = this
                            val cm = CookieManager.getInstance()
                            cm.setAcceptCookie(true)
                            cm.setAcceptThirdPartyCookies(this, true)
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.useWideViewPort = true
                            settings.loadWithOverviewMode = true
                            settings.setSupportMultipleWindows(true)
                            settings.javaScriptCanOpenWindowsAutomatically = true
                            settings.userAgentString = container.httpService.userAgent

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    pageProgress = (newProgress / 100f).coerceIn(0f, 1f)
                                }

                                override fun onCreateWindow(
                                    view: WebView?,
                                    isDialog: Boolean,
                                    isUserGesture: Boolean,
                                    resultMsg: Message?,
                                ): Boolean {
                                    val transport = resultMsg?.obj as? WebView.WebViewTransport ?: return false
                                    val child = WebView(ctx).apply {
                                        CookieManager.getInstance().setAcceptCookie(true)
                                        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        webChromeClient = object : WebChromeClient() {
                                            override fun onCloseWindow(window: WebView?) {
                                                popupWebView?.destroy()
                                                popupWebView = null
                                                scope.launch { attemptCheck(manual = false) }
                                            }
                                        }
                                        webViewClient = object : WebViewClient() {
                                            override fun onPageFinished(v: WebView?, u: String?) {
                                                CookieManager.getInstance().flush()
                                            }
                                        }
                                    }
                                    popupWebView = child
                                    transport.webView = child
                                    resultMsg.sendToTarget()
                                    return true
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                                    navGeneration++
                                    isLoading = true
                                    pageProgress = 0f
                                    if (!url.isNullOrBlank()) currentUrl = url
                                }

                                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                    if (request?.isForMainFrame == true) {
                                        navGeneration++
                                        isLoading = true
                                    }
                                    return false
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    isLoading = false
                                    pageProgress = 1f
                                    if (!url.isNullOrBlank()) currentUrl = url
                                    CookieManager.getInstance().flush()
                                    scope.launch { attemptCheck(manual = false) }
                                }
                            }
                            // Await CookieManager callbacks before the first request.
                            val browser = this
                            scope.launch {
                                try {
                                    val manifest = entry?.let {
                                        container.jsEngine.ensureLoaded(it.key, it.file.ifBlank { "${it.key}.js" })
                                    }
                                    val domains = manifest?.domains.orEmpty().ifEmpty {
                                        listOfNotNull((manifest?.account?.cookieUrl ?: targetUrl).toHttpUrlOrNull()?.host)
                                    }
                                    val cookies = container.httpService.cookieJar.browserCookies(sourceKey)
                                    for (cookie in cookies) {
                                        val origin = "https://${cookie.domain.removePrefix(".")}${cookie.path}"
                                        if (!allowedSourceHost(origin, domains)) continue
                                        val accepted = suspendCancellableCoroutine<Boolean> { cont ->
                                            cm.setCookie(origin, cookie.toString()) { ok ->
                                                if (cont.isActive) cont.resume(ok)
                                            }
                                        }
                                        check(accepted) { "浏览器拒绝恢复源站 Cookie" }
                                    }
                                    cm.flush()
                                    browserReady = true
                                    browser.loadUrl(targetUrl)
                                } catch (t: Throwable) {
                                    if (t is CancellationException) throw t
                                    isErrorBanner = true
                                    statusMsg = "恢复登录会话失败：${t.message ?: t.javaClass.simpleName}"
                                }
                            }
                        }
                    },
                )

                // Render OAuth popup WebView on top when triggered (e.g., Google / X / Apple sign-in inside Pixiv)
                if (popupWebView != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(MiuixTheme.colorScheme.surface),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MiuixTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 12.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("第三方授权窗口", style = MiuixTheme.textStyles.footnote1)
                            TextButton(
                                text = "关闭弹窗",
                                onClick = {
                                    popupWebView?.destroy()
                                    popupWebView = null
                                    scope.launch { attemptCheck(manual = false) }
                                },
                            )
                        }
                        AndroidView(
                            modifier = Modifier.weight(1f).fillMaxWidth(),
                            factory = { popupWebView!! },
                        )
                    }
                }
            }
        }
    }
}
