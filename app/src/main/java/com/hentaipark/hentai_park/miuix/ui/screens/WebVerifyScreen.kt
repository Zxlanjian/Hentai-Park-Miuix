package com.hentaipark.hentai_park.miuix.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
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
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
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
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import okhttp3.Cookie
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var currentUrl by remember { mutableStateOf(targetUrl) }
    var statusMsg by remember { mutableStateOf<String?>(null) }
    var submitting by remember { mutableStateOf(false) }

    DisposableEffect(Unit) {
        onDispose {
            webViewRef?.destroy()
        }
    }

    fun finishAndImport() {
        if (submitting) return
        submitting = true
        val wv = webViewRef
        scope.launch {
            runCatching {
                val manifest = entry?.let {
                    container.jsEngine.ensureLoaded(it.key, it.file.ifBlank { "${it.key}.js" })
                }
                val cookieUrl = manifest?.account?.cookieUrl?.takeIf { it.isNotBlank() } ?: currentUrl
                val cm = CookieManager.getInstance()
                cm.flush()

                // Collect cookies across currentUrl, cookieUrl, targetUrl, and declared domains (supports HttpOnly + subdomain cookies)
                val urlsToCheck = buildList {
                    add(cookieUrl)
                    add(currentUrl)
                    add(targetUrl)
                    manifest?.domains?.forEach { dom ->
                        val clean = dom.trim().removePrefix(".")
                        if (clean.isNotEmpty()) {
                            add("https://$clean/")
                            add("https://www.$clean/")
                        }
                    }
                }.distinct()

                val values = mutableMapOf<String, String>()
                for (u in urlsToCheck) {
                    val raw = cm.getCookie(u) ?: continue
                    val parsedList = mutableListOf<Cookie>()
                    val httpU = u.toHttpUrlOrNull()
                    raw.split(";").forEach { part ->
                        val idx = part.indexOf('=')
                        if (idx > 0) {
                            val k = part.substring(0, idx).trim()
                            val v = part.substring(idx + 1).trim()
                            if (k.isNotEmpty()) {
                                values[k] = v
                                if (httpU != null) {
                                    Cookie.parse(httpU, "$k=$v; Path=/")?.let(parsedList::add)
                                }
                            }
                        }
                    }
                    if (httpU != null && parsedList.isNotEmpty()) {
                        container.httpService.cookieJar.saveCookies(sourceKey, httpU, parsedList)
                    }
                }

                // Ensure cookieUrl also gets the merged cookie map
                val targetCookieHttpUrl = cookieUrl.toHttpUrlOrNull()
                if (targetCookieHttpUrl != null && values.isNotEmpty()) {
                    val merged = values.entries.mapNotNull { (k, v) ->
                        Cookie.parse(targetCookieHttpUrl, "$k=$v; Path=/")
                    }
                    container.httpService.cookieJar.saveCookies(sourceKey, targetCookieHttpUrl, merged)
                }

                // Read declared localStorageKeys from WebView if needed
                val lsKeys = manifest?.account?.localStorageKeys.orEmpty()
                if (lsKeys.isNotEmpty() && wv != null) {
                    val lsMap = kotlinx.coroutines.suspendCancellableCoroutine<Map<String, String>> { cont ->
                        val keysJson = lsKeys.joinToString(",") { "\"$it\"" }
                        wv.evaluateJavascript(
                            "(function(){var ks=[$keysJson],out={};ks.forEach(function(k){try{var v=localStorage.getItem(k);if(v)out[k]=v;}catch(_){}});return JSON.stringify(out);})();",
                        ) { raw ->
                            val map = runCatching {
                                val cleaned = raw?.removeSurrounding("\"")?.replace("\\\"", "\"")?.replace("\\\\", "\\") ?: "{}"
                                val obj = kotlinx.serialization.json.Json.parseToJsonElement(cleaned) as? kotlinx.serialization.json.JsonObject
                                obj?.entries?.mapNotNull { (k, v) ->
                                    (v as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { k to it }
                                }?.toMap() ?: emptyMap()
                            }.getOrElse { emptyMap() }
                            if (cont.isActive) cont.resume(map) {}
                        }
                    }
                    values.putAll(lsMap)
                }

                wv?.settings?.userAgentString?.takeIf { it.isNotBlank() }?.let { ua ->
                    container.httpService.userAgent = ua
                }
                if (isLoginMode && entry != null) {
                    val missingReq = manifest?.account?.requiredCookies.orEmpty()
                        .filter { values[it].isNullOrBlank() }
                    if (values.isEmpty() || missingReq.isNotEmpty()) {
                        val hint = if (missingReq.isNotEmpty()) "缺少关键 Cookie: ${missingReq.joinToString()}" else "未检测到登录 Cookie"
                        error("$hint，请先完成网站登录并跳转到主站后再点完成")
                    }
                    container.jsEngine.accountLogin(
                        entry.key,
                        entry.file.ifBlank { "${entry.key}.js" },
                        values,
                    )
                }
            }.onSuccess {
                onDone(true)
            }.onFailure { err ->
                submitting = false
                statusMsg = err.message ?: "验证失败"
            }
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
                    TextButton(
                        text = if (submitting) "校验中…" else "完成",
                        onClick = { finishAndImport() },
                        colors = ButtonDefaults.textButtonColorsPrimary(),
                    )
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
            if (statusMsg != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MiuixTheme.colorScheme.errorContainer)
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = statusMsg!!,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f),
                    )
                }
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
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!url.isNullOrBlank()) {
                                        currentUrl = url
                                        CookieManager.getInstance().flush()
                                    }
                                }
                            }
                            loadUrl(targetUrl)
                        }
                    },
                )
            }
        }
    }
}
