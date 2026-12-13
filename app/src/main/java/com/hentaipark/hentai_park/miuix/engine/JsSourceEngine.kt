package com.hentaipark.hentai_park.miuix.engine

import android.annotation.SuppressLint
import android.content.Context
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import com.hentaipark.hentai_park.miuix.model.AuthorSearchSpec
import com.hentaipark.hentai_park.miuix.model.ChapterItem
import com.hentaipark.hentai_park.miuix.model.CommentItem
import com.hentaipark.hentai_park.miuix.model.FeedDef
import com.hentaipark.hentai_park.miuix.model.FilterDef
import com.hentaipark.hentai_park.miuix.model.MagnetResource
import com.hentaipark.hentai_park.miuix.model.OptionChoice
import com.hentaipark.hentai_park.miuix.model.PageImage
import com.hentaipark.hentai_park.miuix.model.RankingDef
import com.hentaipark.hentai_park.miuix.model.SourceCapabilities
import com.hentaipark.hentai_park.miuix.model.SourceManifest
import com.hentaipark.hentai_park.miuix.model.TagGroup
import com.hentaipark.hentai_park.miuix.model.TagRef
import com.hentaipark.hentai_park.miuix.model.VideoSourceItem
import com.hentaipark.hentai_park.miuix.model.WorkDetail
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.model.WorkPage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class JsSourceEngine(
    private val context: Context,
    private val httpService: HttpService,
    private val sourceSettings: (String) -> Map<String, String> = { emptyMap() },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val runtimes = ConcurrentHashMap<String, SourceRuntime>()
    private val loadMutex = Mutex()
    private val browserFetcher = BrowserSourceFetcher(context, httpService)
    private val runtimeJs: String by lazy {
        context.assets.open("runtime/park_runtime.js").bufferedReader().use { it.readText() }
    }
    private val stateDir: File by lazy {
        File(context.filesDir, "source_state").apply { mkdirs() }
    }

    private class SourceRuntime(
        val key: String,
        val webView: WebView,
        val pendingCalls: ConcurrentHashMap<String, CompletableDeferred<JsonElement>>,
        var manifest: SourceManifest,
    )

    private val overrideDir: File by lazy {
        File(context.filesDir, "source_overrides").apply { mkdirs() }
    }

    fun invalidateRuntime(key: String) {
        runtimes.remove(key)?.webView?.let { wv ->
            scope.launch(Dispatchers.Main.immediate) { wv.destroy() }
        }
    }

    /** 已加载插件的清单；未加载时返回 null（用于同步读取能力标记）。 */
    fun cachedManifest(key: String): SourceManifest? = runtimes[key]?.manifest

    suspend fun ensureLoaded(key: String, scriptPath: String): SourceManifest {
        runtimes[key]?.let { return it.manifest }
        return loadMutex.withLock {
            runtimes[key]?.let { return@withLock it.manifest }
            val scriptCode = withContext(Dispatchers.IO) {
                val overrideFile = File(overrideDir, "$key.js")
                if (overrideFile.exists()) {
                    overrideFile.readText()
                } else {
                    context.assets.open("sources/$scriptPath").bufferedReader().use { it.readText() }
                }
            }
            val runtime = createRuntime(key, scriptCode)
            runtimes[key] = runtime
            runtime.manifest
        }
    }

    suspend fun invoke(
        key: String,
        scriptPath: String,
        methodPath: String,
        args: List<JsonElement> = emptyList(),
    ): JsonElement {
        ensureLoaded(key, scriptPath)
        val runtime = runtimes[key] ?: error("Source runtime missing: $key")
        val callId = UUID.randomUUID().toString()
        val deferred = CompletableDeferred<JsonElement>()
        runtime.pendingCalls[callId] = deferred

        val argsJson = JsonArray(args).toString()
        val invocationId = UUID.randomUUID().toString().take(8)
        val js = """
            (function() {
                var cid = ${JsonPrimitive(callId)};
                Promise.resolve().then(function() {
                    return Park.invoke(${JsonPrimitive(key)}, ${JsonPrimitive(methodPath)}, $argsJson, ${JsonPrimitive(invocationId)});
                }).then(function(res) {
                    if (window.__AndroidHost && window.__AndroidHost.onCallResult) {
                        window.__AndroidHost.onCallResult(cid, JSON.stringify(res || { ok: false, error: { message: 'empty' } }));
                    }
                }).catch(function(err) {
                    if (window.__AndroidHost && window.__AndroidHost.onCallResult) {
                        window.__AndroidHost.onCallResult(cid, JSON.stringify({ ok: false, error: { code: 'PARSE', message: String(err && err.message || err) } }));
                    }
                });
            })();
        """.trimIndent()

        withContext(Dispatchers.Main.immediate) {
            runtime.webView.evaluateJavascript(js, null)
        }

        val envelope = try {
            withTimeout(35_000) { deferred.await() }.jsonObject
        } finally {
            runtime.pendingCalls.remove(callId)
        }
        val ok = envelope["ok"]?.jsonPrimitive?.booleanOrNull ?: false
        if (!ok) {
            val errObj = envelope["error"] as? JsonObject
            val code = errObj?.get("code")?.jsonPrimitive?.content ?: "ERROR"
            val msg = errObj?.get("message")?.jsonPrimitive?.content ?: "Plugin call failed"
            throw com.hentaipark.hentai_park.miuix.model.SourceCallException(
                code, msg, (errObj?.get("url") as? JsonPrimitive)?.contentOrNull,
            )
        }
        return envelope["value"] ?: JsonNull
    }

    suspend fun updateSettings(key: String, values: Map<String, String>) {
        val runtime = runtimes[key] ?: return
        val encoded = JsonObject(values.mapValues { JsonPrimitive(it.value) })
        val applied = CompletableDeferred<Unit>()
        withContext(Dispatchers.Main.immediate) {
            runtime.webView.evaluateJavascript(
                "Park.updateSettings(${JsonPrimitive(key)}, window.__parkNormalizeSettings(${JsonPrimitive(key)}, $encoded));",
            ) { applied.complete(Unit) }
        }
        withTimeout(5_000) { applied.await() }
    }

    suspend fun accountLogin(key: String, scriptPath: String, values: Map<String, String>): String {
        val obj = buildJsonObject {
            values.forEach { (k, v) -> put(k, JsonPrimitive(v)) }
        }
        val res = invoke(key, scriptPath, "account.login", listOf(obj))
        val name = (res as? JsonObject)?.get("name")?.jsonPrimitive?.content ?: ""
        return name
    }

    suspend fun accountLogout(key: String, scriptPath: String) {
        runCatching { invoke(key, scriptPath, "account.logout", emptyList()) }
        httpService.cookieJar.clear(key, null)
    }

    suspend fun accountStatus(key: String, scriptPath: String): com.hentaipark.hentai_park.miuix.model.AccountStatus {
        val manifest = ensureLoaded(key, scriptPath)
        if (manifest.account == null) return com.hentaipark.hentai_park.miuix.model.AccountStatus()
        val res = invoke(key, scriptPath, "account.status", emptyList())
        val obj = res as? JsonObject
            ?: error("account.status 返回格式错误：应为对象")
        return com.hentaipark.hentai_park.miuix.model.AccountStatus(
            loggedIn = (obj["loggedIn"] as? JsonPrimitive)?.booleanOrNull
                ?: error("account.status 返回格式错误：缺少 loggedIn 布尔值"),
            configured = obj["configured"]?.jsonPrimitive?.booleanOrNull ?: false,
            name = obj["name"]?.jsonPrimitive?.content ?: "",
        )
    }

    suspend fun textChapter(key: String, scriptPath: String, workId: String, chapterId: String?): Pair<String, List<String>> {
        val args = if (chapterId != null) {
            listOf(JsonPrimitive(workId), JsonPrimitive(chapterId))
        } else {
            listOf(JsonPrimitive(workId))
        }
        val res = invoke(key, scriptPath, "textChapter", args).jsonObject
        val title = res["title"]?.jsonPrimitive?.content ?: ""
        val paragraphs = (res["paragraphs"] as? JsonArray)?.mapNotNull {
            (it as? JsonPrimitive)?.content
        } ?: emptyList()
        return title to paragraphs
    }

    suspend fun loadFeed(
        key: String,
        scriptPath: String,
        feedKey: String?,
        page: Int = 1,
        cursor: String? = null,
    ): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val effectiveFeed = feedKey ?: manifest.defaultFeed ?: manifest.feeds.firstOrNull()?.key ?: "latest"
        val req = buildJsonObject {
            put("page", JsonPrimitive(page))
            if (!cursor.isNullOrBlank()) put("cursor", JsonPrimitive(cursor))
        }
        val value = invoke(key, scriptPath, "feed", listOf(JsonPrimitive(effectiveFeed), req))
        return parseWorkPage(value, key, manifest.imageHeaders, page)
    }

    suspend fun search(
        key: String,
        scriptPath: String,
        keyword: String,
        page: Int = 1,
        cursor: String? = null,
        filters: JsonObject? = null,
    ): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val req = buildJsonObject {
            put("keyword", JsonPrimitive(keyword))
            put("page", JsonPrimitive(page))
            if (!cursor.isNullOrBlank()) put("cursor", JsonPrimitive(cursor))
            put("filters", JsonObject(buildMap {
                manifest.searchFilters.forEach { filter ->
                    filter.defaultJson?.let { put(filter.key, it) }
                }
                filters?.let { putAll(it) }
            }))
        }
        val value = invoke(key, scriptPath, "search", listOf(req))
        return parseWorkPage(value, key, manifest.imageHeaders, page)
    }

    suspend fun detail(key: String, scriptPath: String, workId: String): WorkDetail {
        val manifest = ensureLoaded(key, scriptPath)
        val value = invoke(key, scriptPath, "detail", listOf(JsonPrimitive(workId)))
        return parseWorkDetail(value.jsonObject, key, manifest.imageHeaders)
    }

    suspend fun chapter(key: String, scriptPath: String, workId: String, chapterId: String?): List<PageImage> {
        val manifest = ensureLoaded(key, scriptPath)
        val args = if (chapterId != null && chapterId != workId) {
            listOf(JsonPrimitive(workId), JsonPrimitive(chapterId))
        } else {
            listOf(JsonPrimitive(chapterId ?: workId))
        }
        val value = invoke(key, scriptPath, "chapter", args).jsonObject
        val pagesArr = value["pages"] as? JsonArray ?: return emptyList()
        return pagesArr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val hdrs = parseHeadersMap(obj["headers"]) + manifest.imageHeaders
            PageImage(
                url = url,
                fallbacks = (obj["fallbacks"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
                headers = hdrs,
                width = obj["width"]?.jsonPrimitive?.intOrNull,
                height = obj["height"]?.jsonPrimitive?.intOrNull,
            )
        }
    }

    suspend fun comments(key: String, scriptPath: String, workId: String, page: Int = 1): List<CommentItem> {
        val req = buildJsonObject { put("page", JsonPrimitive(page)) }
        val value = invoke(key, scriptPath, "comments", listOf(JsonPrimitive(workId), req))
        val items = when (value) {
            is JsonArray -> value
            is JsonObject -> (value["items"] as? JsonArray) ?: (value["comments"] as? JsonArray) ?: JsonArray(emptyList())
            else -> JsonArray(emptyList())
        }
        return items.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            CommentItem(
                id = obj["id"]?.jsonPrimitive?.content ?: "",
                author = obj["author"]?.jsonPrimitive?.content ?: obj["username"]?.jsonPrimitive?.content ?: "匿名",
                avatar = obj["avatar"]?.jsonPrimitive?.content,
                content = obj["content"]?.jsonPrimitive?.content ?: obj["text"]?.jsonPrimitive?.content ?: "",
                time = obj["time"]?.jsonPrimitive?.content ?: obj["createdAt"]?.jsonPrimitive?.content,
                likes = obj["likes"]?.jsonPrimitive?.intOrNull,
            )
        }
    }

    suspend fun videos(
        key: String,
        scriptPath: String,
        id: String,
        episodeId: String? = null,
    ): List<VideoSourceItem> {
        val manifest = ensureLoaded(key, scriptPath)
        val args = buildList {
            add(JsonPrimitive(id))
            if (!episodeId.isNullOrBlank()) add(JsonPrimitive(episodeId))
        }
        val value = invoke(key, scriptPath, "videos", args)
        val arr = (value as? JsonArray) ?: ((value as? JsonObject)?.get("sources") as? JsonArray) ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            VideoSourceItem(
                quality = obj["quality"]?.jsonPrimitive?.content ?: "",
                label = obj["label"]?.jsonPrimitive?.content ?: obj["quality"]?.jsonPrimitive?.content ?: "默认",
                url = url,
                format = obj["format"]?.jsonPrimitive?.content,
                headers = parseHeadersMap(obj["headers"]) + manifest.imageHeaders,
                preferred = obj["preferred"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }

    suspend fun liveChat(key: String, scriptPath: String, roomId: String): JsonObject {
        ensureLoaded(key, scriptPath)
        return invoke(key, scriptPath, "liveChat", listOf(JsonPrimitive(roomId))).jsonObject
    }

    suspend fun liveChatEvent(
        key: String,
        scriptPath: String,
        state: JsonObject,
        event: JsonObject,
    ): JsonObject {
        ensureLoaded(key, scriptPath)
        return invoke(key, scriptPath, "liveChatEvent", listOf(state, event)).jsonObject
    }

    suspend fun webVideo(key: String, scriptPath: String, workId: String): List<VideoSourceItem> {
        val manifest = ensureLoaded(key, scriptPath)
        val value = invoke(key, scriptPath, "webVideo", listOf(JsonPrimitive(workId)))
        val arr = (value as? JsonArray) ?: ((value as? JsonObject)?.get("sources") as? JsonArray) ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val url = obj["url"]?.jsonPrimitive?.content ?: return@mapNotNull null
            VideoSourceItem(
                quality = obj["quality"]?.jsonPrimitive?.content ?: "",
                label = obj["label"]?.jsonPrimitive?.content ?: obj["quality"]?.jsonPrimitive?.content ?: "默认",
                url = url,
                format = obj["format"]?.jsonPrimitive?.content,
                headers = parseHeadersMap(obj["headers"]) + manifest.imageHeaders,
                preferred = obj["preferred"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }
    }

    suspend fun ranking(
        key: String,
        scriptPath: String,
        rankingKey: String,
        page: Int = 1,
        cursor: String? = null,
        filters: JsonObject? = null,
    ): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val req = buildJsonObject {
            put("page", JsonPrimitive(page))
            if (!cursor.isNullOrBlank()) put("cursor", JsonPrimitive(cursor))
            if (filters != null) put("filters", filters)
        }
        val value = invoke(key, scriptPath, "ranking", listOf(JsonPrimitive(rankingKey), req))
        return parseWorkPage(value, key, manifest.imageHeaders, page)
    }

    suspend fun rankingOptions(key: String, scriptPath: String, rankingKey: String): List<FilterDef> {
        val value = invoke(key, scriptPath, "rankingOptions", listOf(JsonPrimitive(rankingKey)))
        return parseFilterDefs(value)
    }

    suspend fun filterOptions(key: String, scriptPath: String, request: JsonObject): List<FilterDef> {
        val value = invoke(key, scriptPath, "filterOptions", listOf(request))
        return parseFilterDefs(value)
    }

    suspend fun searchSuggestions(
        key: String,
        scriptPath: String,
        keyword: String,
        dictionary: List<String> = emptyList(),
    ): List<String> {
        val req = buildJsonObject {
            put("dictionary", JsonArray(dictionary.map { JsonPrimitive(it) }))
        }
        val value = invoke(key, scriptPath, "searchSuggestions", listOf(JsonPrimitive(keyword), req))
        val arr = (value as? JsonArray) ?: ((value as? JsonObject)?.get("items") as? JsonArray) ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            when (elem) {
                is JsonPrimitive -> elem.content?.takeIf { it.isNotBlank() }
                is JsonObject -> elem["keyword"]?.jsonPrimitive?.content
                    ?: elem["text"]?.jsonPrimitive?.content
                    ?: elem["word"]?.jsonPrimitive?.content
                else -> null
            }
        }.distinct()
    }

    suspend fun related(key: String, scriptPath: String, workId: String, page: Int = 1, cursor: String? = null): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val req = buildJsonObject {
            put("page", JsonPrimitive(page))
            if (!cursor.isNullOrBlank()) put("cursor", JsonPrimitive(cursor))
        }
        val value = invoke(key, scriptPath, "related", listOf(JsonPrimitive(workId), req))
        return parseWorkPage(value, key, manifest.imageHeaders, page)
    }

    /** 以图搜出处：图片以 base64 交给插件，返回匹配数组或 {matches:[...]}。 */
    suspend fun reverseSearch(
        key: String,
        scriptPath: String,
        base64: String,
        mimeType: String,
    ): JsonElement = invoke(
        key,
        scriptPath,
        "reverseSearch",
        listOf(
            buildJsonObject {
                put("base64", JsonPrimitive(base64))
                put("mimeType", JsonPrimitive(mimeType))
            },
        ),
    ) ?: JsonNull

    suspend fun gameResources(key: String, scriptPath: String, workId: String): JsonArray =
        invoke(key, scriptPath, "gameResources", listOf(JsonPrimitive(workId))) as? JsonArray ?: JsonArray(emptyList())

    suspend fun resolveGameResource(
        key: String,
        scriptPath: String,
        workId: String,
        resourceId: String,
        channelId: String,
    ): JsonObject = invoke(
        key,
        scriptPath,
        "resolveGameResource",
        listOf(JsonPrimitive(workId), JsonPrimitive(resourceId), JsonPrimitive(channelId)),
    ).jsonObject

    suspend fun voiceResource(
        key: String,
        scriptPath: String,
        workId: String,
        nodeId: String,
    ): JsonObject = invoke(
        key,
        scriptPath,
        "voiceResource",
        listOf(JsonPrimitive(workId), JsonPrimitive(nodeId)),
    ).jsonObject

    suspend fun thumbnails(key: String, scriptPath: String, workId: String, page: Int): List<String> {
        val value = invoke(key, scriptPath, "thumbnails", listOf(JsonPrimitive(workId), JsonPrimitive(page)))
        val arr = (value as? JsonArray)
            ?: ((value as? JsonObject)?.get("thumbnails") as? JsonArray)
            ?: ((value as? JsonObject)?.get("items") as? JsonArray)
            ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            when (elem) {
                is JsonPrimitive -> elem.content?.takeIf { it.isNotBlank() }
                is JsonObject -> elem["url"]?.jsonPrimitive?.content
                    ?: elem["src"]?.jsonPrimitive?.content
                else -> null
            }
        }
    }

    suspend fun interact(key: String, scriptPath: String, workId: String, type: String, value: Boolean = true): Boolean {
        val work = buildJsonObject { put("id", JsonPrimitive(workId)) }
        val change = buildJsonObject {
            put("type", JsonPrimitive(type))
            put("value", JsonPrimitive(value))
        }
        val res = invoke(key, scriptPath, "interaction", listOf(work, change))
        return (res as? JsonObject)?.get("value")?.jsonPrimitive?.booleanOrNull ?: true
    }

    suspend fun randomWork(key: String, scriptPath: String): WorkItem? {
        val manifest = ensureLoaded(key, scriptPath)
        val value = invoke(key, scriptPath, "random", listOf(JsonObject(emptyMap())))
        val obj = value as? JsonObject ?: return null
        val candidate = (obj["work"] as? JsonObject) ?: obj
        return parseWorkItem(candidate, key, manifest.imageHeaders)
    }

    suspend fun metadataSearch(
        key: String,
        scriptPath: String,
        query: String,
        category: String? = null,
    ): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val req = buildJsonObject {
            if (!category.isNullOrBlank()) put("category", JsonPrimitive(category))
        }
        val value = invoke(key, scriptPath, "metadataSearch", listOf(JsonPrimitive(query), req))
        return parseWorkPage(value, key, manifest.imageHeaders, 1)
    }

    suspend fun metadataDetail(key: String, scriptPath: String, workId: String): WorkDetail {
        val manifest = ensureLoaded(key, scriptPath)
        val value = invoke(key, scriptPath, "metadataDetail", listOf(JsonPrimitive(workId)))
        return parseWorkDetail(value.jsonObject, key, manifest.imageHeaders)
    }

    suspend fun metadataMagnets(key: String, scriptPath: String, workId: String): List<MagnetResource> {
        val value = invoke(key, scriptPath, "metadataMagnets", listOf(JsonPrimitive(workId)))
        val arr = (value as? JsonArray)
            ?: ((value as? JsonObject)?.get("resources") as? JsonArray)
            ?: ((value as? JsonObject)?.get("items") as? JsonArray)
            ?: JsonArray(emptyList())
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val magnetsArr = obj["magnets"] as? JsonArray ?: JsonArray(emptyList())
            MagnetResource(
                title = obj["title"]?.jsonPrimitive?.content
                    ?: obj["name"]?.jsonPrimitive?.content.orEmpty(),
                size = obj["size"]?.jsonPrimitive?.content,
                magnet = magnetsArr.firstOrNull()?.let { m ->
                    (m as? JsonObject)?.get("link")?.jsonPrimitive?.content
                        ?: (m as? JsonObject)?.get("magnet")?.jsonPrimitive?.content
                        ?: (m as? JsonPrimitive)?.content
                },
            )
        }
    }

    suspend fun subscriptionTargets(key: String, scriptPath: String, params: JsonObject): JsonObject {
        val value = invoke(key, scriptPath, "subscription.targets", listOf(params))
        return value as? JsonObject ?: JsonObject(emptyMap())
    }

    suspend fun subscriptionQuery(key: String, scriptPath: String, dimension: String, target: String): JsonObject {
        val req = buildJsonObject {
            put("dimension", JsonPrimitive(dimension))
            put("target", JsonPrimitive(target))
        }
        val value = invoke(key, scriptPath, "updateSubscriptions.query", listOf(req))
        return value as? JsonObject ?: JsonObject(emptyMap())
    }

    suspend fun subscriptionPosts(
        key: String,
        scriptPath: String,
        target: String,
        cursor: String? = null,
    ): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val req = buildJsonObject {
            if (!cursor.isNullOrBlank()) put("cursor", JsonPrimitive(cursor))
        }
        val value = invoke(key, scriptPath, "subscription.posts", listOf(JsonPrimitive(target), req))
        return parseWorkPage(value, key, manifest.imageHeaders, 1)
    }

    suspend fun subscriptionMedia(
        key: String,
        scriptPath: String,
        scope: JsonObject,
        page: Int = 1,
        cursor: String? = null,
    ): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val req = buildJsonObject {
            put("page", JsonPrimitive(page))
            put("cursor", if (cursor.isNullOrBlank()) JsonNull else JsonPrimitive(cursor))
        }
        val value = invoke(key, scriptPath, "subscription.media", listOf(scope, req))
        return parseWorkPage(value, key, manifest.imageHeaders, page)
    }

    suspend fun resolveLink(key: String, scriptPath: String, ref: JsonElement): JsonElement? {
        val value = invoke(key, scriptPath, "resolveLink", listOf(ref))
        return value.takeUnless { it is JsonNull }
    }

    suspend fun searchLink(key: String, scriptPath: String, url: String, options: JsonObject?): WorkPage {
        val manifest = ensureLoaded(key, scriptPath)
        val value = invoke(key, scriptPath, "searchLink", listOf(JsonPrimitive(url), options ?: JsonObject(emptyMap())))
        return parseWorkPage(value, key, manifest.imageHeaders, 1)
    }

    suspend fun resolveContentLink(key: String, scriptPath: String, raw: String): JsonElement? {
        val value = invoke(key, scriptPath, "resolveContentLink", listOf(JsonPrimitive(raw)))
        return value.takeUnless { it is JsonNull }
    }

    suspend fun voiceDirectory(
        key: String,
        scriptPath: String,
        workId: String,
        folderId: String,
        page: Int = 1,
    ): JsonObject {
        val req = buildJsonObject { put("page", JsonPrimitive(page)) }
        val value = invoke(key, scriptPath, "voiceDirectory", listOf(JsonPrimitive(workId), JsonPrimitive(folderId), req))
        return value as? JsonObject ?: JsonObject(emptyMap())
    }

    private fun parseFilterDefs(value: JsonElement): List<FilterDef> {
        val arr = (value as? JsonArray)
            ?: ((value as? JsonObject)?.get("options") as? JsonArray)
            ?: ((value as? JsonObject)?.get("filters") as? JsonArray)
            ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val key = obj["key"]?.jsonPrimitive?.content ?: obj["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val options = (obj["options"] as? JsonArray)?.mapNotNull { opt ->
                when (opt) {
                    is JsonPrimitive -> OptionChoice(opt.content, opt.content)
                    is JsonObject -> {
                        val v = opt["value"]?.jsonPrimitive?.content ?: return@mapNotNull null
                        OptionChoice(v, opt["label"]?.jsonPrimitive?.content ?: v)
                    }
                    else -> null
                }
            }.orEmpty()
            FilterDef(
                key = key,
                name = obj["name"]?.jsonPrimitive?.content ?: obj["label"]?.jsonPrimitive?.content ?: key,
                type = obj["type"]?.jsonPrimitive?.content ?: "select",
                defaultValue = obj["default"]?.jsonPrimitive?.content
                    ?: obj["defaultValue"]?.jsonPrimitive?.content,
                options = options,
            )
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun createRuntime(key: String, scriptCode: String): SourceRuntime = withContext(Dispatchers.Main.immediate) {
        val pendingCalls = ConcurrentHashMap<String, CompletableDeferred<JsonElement>>()
        val readyDeferred = CompletableDeferred<JsonObject>()
        val webView = WebView(context)
        val declaredDomains = java.util.concurrent.atomic.AtomicReference<List<String>>(emptyList())
        val settings = webView.settings
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.domStorageEnabled = false
        settings.databaseEnabled = false
        settings.blockNetworkImage = true
        settings.blockNetworkLoads = true
        settings.cacheMode = WebSettings.LOAD_NO_CACHE

        val bridge = object {
            @JavascriptInterface
            fun onDeclaredDomains(domainsJson: String) {
                declaredDomains.set(json.parseToJsonElement(domainsJson).jsonArray.map { it.jsonPrimitive.content })
            }

            @JavascriptInterface
            fun onCallResult(callId: String, payloadJson: String) {
                val parsed = runCatching { json.parseToJsonElement(payloadJson) }
                    .getOrElse { buildJsonObject { put("ok", JsonPrimitive(false)) } }
                pendingCalls.remove(callId)?.complete(parsed)
            }

            @JavascriptInterface
            fun onNativeBridge(callId: String, handler: String, payloadJson: String) {
                scope.launch(Dispatchers.IO) {
                    val resultJson = try {
                        val payload = runCatching { json.parseToJsonElement(payloadJson) }.getOrNull()
                        val res: JsonElement = when (handler) {
                            "park_request", "park_chat_request" -> {
                                val obj = payload?.jsonObject ?: buildJsonObject {}
                                when (obj["mode"]?.jsonPrimitive?.content ?: "native") {
                                    "browser" -> browserFetcher.request(key, obj, declaredDomains.get())
                                    "native", "auto" -> httpService.sourceRequest(key, obj)
                                    else -> throw TransportException("UNSUPPORTED", "Unsupported request mode", obj["url"]?.jsonPrimitive?.content)
                                }
                            }
                            "park_crypto" -> {
                                val obj = payload?.jsonObject
                                val op = obj?.get("op")?.jsonPrimitive?.content ?: ""
                                CryptoBridge.handle(op, obj?.get("args"))
                            }
                            "park_cookies" -> {
                                val obj = payload?.jsonObject
                                val op = obj?.get("op")?.jsonPrimitive?.content ?: "get"
                                val args = obj?.get("args") as? JsonObject
                                val urlStr = args?.get("url")?.jsonPrimitive?.content ?: ""
                                when (op) {
                                    "get" -> {
                                        val map = httpService.cookieJar.getMap(key, urlStr)
                                        buildJsonObject {
                                            map.forEach { (ck, cv) -> put(ck, JsonPrimitive(cv)) }
                                        }
                                    }
                                    "clear" -> {
                                        httpService.cookieJar.clear(key, urlStr.ifBlank { null })
                                        JsonPrimitive(true)
                                    }
                                    "set" -> {
                                        val httpUrl = urlStr.toHttpUrlOrNull()
                                        val cookiesVal = args?.get("cookies")
                                        if (httpUrl != null) {
                                            val parsed = when (cookiesVal) {
                                                is JsonArray -> cookiesVal.mapNotNull { c ->
                                                    okhttp3.Cookie.parse(httpUrl, c.jsonPrimitive.content)
                                                }
                                                is JsonObject -> cookiesVal.entries.mapNotNull { (ck, cv) ->
                                                    val domain = httpUrl.host.let { h ->
                                                        val parts = h.split(".")
                                                        if (parts.size >= 2) "${parts[parts.size - 2]}.${parts[parts.size - 1]}" else h
                                                    }
                                                    okhttp3.Cookie.Builder()
                                                        .name(ck)
                                                        .value(cv.jsonPrimitive.content)
                                                        .domain(domain)
                                                        .path("/")
                                                        .expiresAt(System.currentTimeMillis() + 365L * 86400_000L)
                                                        .build()
                                                }
                                                else -> emptyList()
                                            }
                                            if (parsed.isNotEmpty()) {
                                                httpService.cookieJar.saveCookies(key, httpUrl, parsed)
                                            }
                                        }
                                        JsonPrimitive(true)
                                    }
                                    else -> JsonNull
                                }
                            }
                            "park_persist" -> {
                                val obj = payload?.jsonObject
                                val data = obj?.get("data")
                                if (data != null) {
                                    File(stateDir, "$key.json").writeText(data.toString())
                                }
                                JsonPrimitive(true)
                            }
                            "park_log" -> {
                                Log.d("ParkSource[$key]", payloadJson.take(300))
                                JsonNull
                            }
                            else -> JsonNull
                        }
                        buildJsonObject { put("__value", res) }.toString()
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        val requestUrl = runCatching {
                            json.parseToJsonElement(payloadJson).jsonObject["url"]?.jsonPrimitive?.content
                        }.getOrNull()
                        val structured = t as? TransportException
                        val reason = when (t) {
                            is java.net.UnknownHostException -> "DNS"
                            is javax.net.ssl.SSLPeerUnverifiedException -> "TLS_CERTIFICATE"
                            is javax.net.ssl.SSLException -> "TLS_HANDSHAKE"
                            is java.net.SocketTimeoutException -> "RECEIVE_TIMEOUT"
                            is java.net.ConnectException -> "CONNECTION"
                            else -> "NETWORK"
                        }
                        buildJsonObject {
                            put("__error", buildJsonObject {
                                put("message", JsonPrimitive(t.message ?: t.toString()))
                                put("code", JsonPrimitive(structured?.code ?: if (handler == "park_crypto") "CONFIG" else "NETWORK"))
                                (structured?.url ?: requestUrl)?.let { put("url", JsonPrimitive(it)) }
                                put("diagnostics", structured?.diagnostics ?: buildJsonObject {
                                    put("transport", JsonPrimitive("native"))
                                    requestUrl?.toHttpUrlOrNull()?.host?.let { put("host", JsonPrimitive(it)) }
                                    put("reason", JsonPrimitive(reason))
                                })
                            })
                        }.toString()
                    }
                    withContext(Dispatchers.Main.immediate) {
                        webView.evaluateJavascript(
                            "window.__resolveNative(${JsonPrimitive(callId)}, ${JsonPrimitive(resultJson)});",
                            null,
                        )
                    }
                }
            }

            @JavascriptInterface
            fun onSetupReady(manifestJson: String) {
                runCatching { json.parseToJsonElement(manifestJson).jsonObject }
                    .onSuccess { readyDeferred.complete(it) }
                    .onFailure { readyDeferred.completeExceptionally(it) }
            }
        }

        webView.addJavascriptInterface(bridge, "__AndroidHost")

        val bootstrap = """
            (function() {
                var nativeWaiters = {};
                window.__resolveNative = function(id, jsonStr) {
                    var w = nativeWaiters[id];
                    if (!w) return;
                    delete nativeWaiters[id];
                    try {
                        var parsed = JSON.parse(jsonStr);
                        if (parsed && parsed.__error) {
                            var err = new Error(parsed.__error.message || 'native error');
                            Object.assign(err, parsed.__error);
                            w.reject(err);
                        } else {
                            w.resolve(parsed ? parsed.__value : null);
                        }
                    } catch (e) {
                        w.reject(e);
                    }
                };
                function callNative(handler, payload) {
                    return new Promise(function(resolve, reject) {
                        var id = 'n_' + Math.random().toString(36).slice(2) + '_' + Date.now();
                        nativeWaiters[id] = { resolve: resolve, reject: reject };
                        window.__AndroidHost.onNativeBridge(id, handler, JSON.stringify(payload || {}));
                    });
                }
                window.Park = window.Park || {};
                window.Park.__native = {
                    request: function(o) { return callNative('park_request', o); },
                    chatRequest: function(o) { return callNative('park_chat_request', o); },
                    crypto: function(op, args) { return callNative('park_crypto', { op: op, args: args }); },
                    cookies: function(op, args) { return callNative('park_cookies', { op: op, args: args }); },
                    persist: function(k, data, flush) { return callNative('park_persist', { key: k, data: data, flush: !!flush }); },
                    log: function(k, level, message) {
                        try { window.__AndroidHost.onNativeBridge('', 'park_log', JSON.stringify({ key: k, level: level, message: message })); } catch(_) {}
                    }
                };
            })();
        """.trimIndent()

        val savedState = withContext(Dispatchers.IO) {
            val f = File(stateDir, "$key.json")
            if (f.exists()) runCatching { f.readText() }.getOrElse { "{}" } else "{}"
        }

        val originUrl = "https://${key.replace('_', '-')}.source.park.invalid/"
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true

            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val u = request?.url?.toString() ?: return null
                if (u == originUrl) return null
                return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                val setupScript = """
                    $bootstrap
                    $runtimeJs
                    $scriptCode
                    (function() {
                        function normalizeSettings(key, values) {
                            var defs = (Park.manifest(key) || {}).settings || [];
                            var result = {};
                            defs.forEach(function(def) {
                                if (!Object.prototype.hasOwnProperty.call(values, def.key)) return;
                                var value = values[def.key];
                                result[def.key] = def.type === 'switch' || typeof def.default === 'boolean' ? value === 'true' :
                                    typeof def.default === 'number' ? Number(value) : value;
                            });
                            return result;
                        }
                        window.__parkNormalizeSettings = normalizeSettings;
                        var pending = Park.__pending;
                        var sourceKey = (pending && pending.key) || ${JsonPrimitive(key)};
                        window.__AndroidHost.onDeclaredDomains(JSON.stringify((Park.manifest(sourceKey) || {}).domains || []));
                        var savedState = $savedState;
                        savedState = {
                            data: savedState || {},
                            settings: normalizeSettings(sourceKey, ${JsonObject(sourceSettings(key).mapValues { JsonPrimitive(it.value) })})
                        };
                        Promise.resolve().then(function() {
                            return Park.setup(sourceKey, savedState || {}, { waitForInit: true });
                        }).then(function(manifest) {
                            window.__AndroidHost.onSetupReady(JSON.stringify(manifest || { key: sourceKey, name: sourceKey }));
                        }).catch(function(err) {
                            window.__AndroidHost.onSetupReady(JSON.stringify(Object.assign({}, Park.manifest(sourceKey), { _error: String(err) })));
                        });
                    })();
                """.trimIndent()
                webView.evaluateJavascript(setupScript, null)
            }
        }

        val html = """<!doctype html><html><head><meta http-equiv="Content-Security-Policy" content="default-src 'none'; script-src 'unsafe-inline' 'unsafe-eval'; connect-src 'none'; img-src 'none';"></head><body></body></html>"""
        webView.loadDataWithBaseURL(originUrl, html, "text/html", "utf-8", null)

        try {
            // loadMutex remains held until init finishes, bounding initialization concurrency to one.
            val manifestJson = withTimeout(30_000) { readyDeferred.await() }
            // Keep the manifest available for manual login/confirmation even if init failed.
            // Park.invoke still awaits the rejected init promise and reports its structured error.
            val manifest = parseManifest(manifestJson, key)
            SourceRuntime(key, webView, pendingCalls, manifest)
        } catch (t: Throwable) {
            webView.destroy()
            throw t
        }
    }

    private fun parseManifest(obj: JsonObject, fallbackKey: String): SourceManifest {
        val feeds = (obj["feeds"] as? JsonArray)?.mapNotNull { el ->
            val f = el as? JsonObject ?: return@mapNotNull null
            val feedKey = f["key"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val feedLabel = f["label"]?.jsonPrimitive?.content
                ?: f["name"]?.jsonPrimitive?.content
                ?: feedKey
            FeedDef(
                key = feedKey,
                name = feedLabel,
                subtitle = f["subtitle"]?.jsonPrimitive?.content,
            )
        } ?: emptyList()

        val rankings = (obj["rankings"] as? JsonArray)?.mapNotNull { el ->
            val r = el as? JsonObject ?: return@mapNotNull null
            val rankKey = r["key"]?.jsonPrimitive?.content ?: return@mapNotNull null
            val rankLabel = r["label"]?.jsonPrimitive?.content
                ?: r["name"]?.jsonPrimitive?.content
                ?: rankKey
            RankingDef(
                key = rankKey,
                name = rankLabel,
            )
        } ?: emptyList()

        val filters = (obj["searchFilters"] as? JsonArray)?.mapNotNull { el ->
            val f = el as? JsonObject ?: return@mapNotNull null
            val optList = (f["values"] as? JsonArray) ?: (f["options"] as? JsonArray)
            val opts = optList?.mapNotNull { o ->
                val oo = o as? JsonObject ?: return@mapNotNull null
                OptionChoice(
                    value = oo["value"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    label = oo["label"]?.jsonPrimitive?.content ?: "",
                )
            } ?: emptyList()
            FilterDef(
                key = f["key"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                name = f["label"]?.jsonPrimitive?.content ?: f["name"]?.jsonPrimitive?.content ?: "",
                type = f["type"]?.jsonPrimitive?.content ?: "select",
                defaultValue = (f["default"] as? JsonPrimitive)?.content ?: (f["defaultValue"] as? JsonPrimitive)?.content,
                defaultJson = f["default"] ?: f["defaultValue"],
                options = opts,
            )
        } ?: emptyList()

        val sourceSettings = (obj["settings"] as? JsonArray)?.mapNotNull { el ->
            val s = el as? JsonObject ?: return@mapNotNull null
            val optList = (s["options"] as? JsonArray) ?: (s["values"] as? JsonArray)
            val opts = optList?.mapNotNull { o ->
                val oo = o as? JsonObject ?: return@mapNotNull null
                OptionChoice(
                    value = oo["value"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    label = oo["label"]?.jsonPrimitive?.content ?: "",
                )
            } ?: emptyList()
            com.hentaipark.hentai_park.miuix.model.SourceSettingDef(
                key = s["key"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                type = s["type"]?.jsonPrimitive?.content ?: "text",
                label = s["label"]?.jsonPrimitive?.content ?: "",
                defaultValue = s["default"]?.jsonPrimitive?.content,
                options = opts,
            )
        } ?: emptyList()

        val accObj = obj["account"] as? JsonObject
        val accountDef = accObj?.let { a ->
            val fields = (a["fields"] as? JsonArray)?.mapNotNull { el ->
                val f = el as? JsonObject ?: return@mapNotNull null
                com.hentaipark.hentai_park.miuix.model.AccountFieldDef(
                    key = f["key"]?.jsonPrimitive?.content ?: return@mapNotNull null,
                    label = f["label"]?.jsonPrimitive?.content ?: "",
                    hint = f["hint"]?.jsonPrimitive?.content,
                    secret = f["secret"]?.jsonPrimitive?.booleanOrNull ?: (f["type"]?.jsonPrimitive?.content == "password"),
                    optional = f["optional"]?.jsonPrimitive?.booleanOrNull ?: false,
                )
            } ?: emptyList()
            com.hentaipark.hentai_park.miuix.model.AccountDef(
                type = a["type"]?.jsonPrimitive?.content ?: "cookies",
                title = a["title"]?.jsonPrimitive?.content,
                hint = a["hint"]?.jsonPrimitive?.content,
                loginUrl = a["loginUrl"]?.jsonPrimitive?.content,
                loginDomains = (a["loginDomains"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
                cookieUrl = a["cookieUrl"]?.jsonPrimitive?.content,
                requiredCookies = (a["requiredCookies"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
                localStorageKeys = (a["localStorageKeys"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
                fields = fields,
                required = a["required"]?.jsonPrimitive?.booleanOrNull ?: false,
            )
        }

        val capsObj = obj["capabilities"] as? JsonObject
        val caps = SourceCapabilities(
            search = capsObj?.get("search")?.jsonPrimitive?.booleanOrNull ?: false,
            detail = capsObj?.get("detail")?.jsonPrimitive?.booleanOrNull ?: false,
            chapter = capsObj?.get("chapter")?.jsonPrimitive?.booleanOrNull ?: false,
            videos = capsObj?.get("videos")?.jsonPrimitive?.booleanOrNull ?: false,
            webVideo = capsObj?.get("webVideo")?.jsonPrimitive?.booleanOrNull ?: false,
            textChapter = capsObj?.get("textChapter")?.jsonPrimitive?.booleanOrNull ?: false,
            comments = capsObj?.get("comments")?.jsonPrimitive?.booleanOrNull ?: false,
            related = capsObj?.get("related")?.jsonPrimitive?.booleanOrNull ?: false,
            thumbnails = capsObj?.get("thumbnails")?.jsonPrimitive?.booleanOrNull ?: false,
            searchSuggestions = capsObj?.get("searchSuggestions")?.jsonPrimitive?.booleanOrNull ?: false,
            rankings = capsObj?.get("rankings")?.jsonPrimitive?.booleanOrNull ?: rankings.isNotEmpty(),
            random = capsObj?.get("random")?.jsonPrimitive?.booleanOrNull ?: false,
            interaction = capsObj?.get("interaction")?.jsonPrimitive?.booleanOrNull ?: false,
            subscription = capsObj?.get("subscription")?.jsonPrimitive?.booleanOrNull ?: false,
            liveChat = capsObj?.get("liveChat")?.jsonPrimitive?.booleanOrNull ?: false,
            gameResources = capsObj?.get("gameResources")?.jsonPrimitive?.booleanOrNull ?: false,
            resolveGameResource = capsObj?.get("resolveGameResource")?.jsonPrimitive?.booleanOrNull ?: false,
            reverseSearch = capsObj?.get("reverseSearch")?.jsonPrimitive?.booleanOrNull ?: false,
        )

        return SourceManifest(
            key = obj["key"]?.jsonPrimitive?.content ?: fallbackKey,
            name = obj["name"]?.jsonPrimitive?.content ?: fallbackKey,
            version = obj["version"]?.jsonPrimitive?.content ?: "0.0.1",
            type = obj["type"]?.jsonPrimitive?.content ?: "comic",
            category = obj["category"]?.jsonPrimitive?.content ?: "other",
            color = obj["color"]?.jsonPrimitive?.content,
            description = obj["description"]?.jsonPrimitive?.content ?: "",
            homepage = obj["homepage"]?.jsonPrimitive?.content,
            domains = (obj["domains"] as? JsonArray)?.mapNotNull { it.jsonPrimitive.content } ?: emptyList(),
            language = obj["language"]?.jsonPrimitive?.content,
            defaultFeed = obj["defaultFeed"]?.jsonPrimitive?.content,
            feeds = feeds,
            rankings = rankings,
            searchHint = obj["searchHint"]?.jsonPrimitive?.content,
            searchFilters = filters,
            settings = sourceSettings,
            account = accountDef,
            capabilities = caps,
            imageHeaders = parseHeadersMap(obj["imageHeaders"]),
            metadataOnly = obj["metadataOnly"]?.jsonPrimitive?.booleanOrNull ?: false,
        )
    }

    private fun parseWorkPage(elem: JsonElement, sourceKey: String, headers: Map<String, String>, reqPage: Int): WorkPage {
        val obj = elem as? JsonObject ?: return WorkPage()
        val rawItems = mutableListOf<JsonObject>()
        (obj["items"] as? JsonArray)?.forEach { (it as? JsonObject)?.let(rawItems::add) }
        if (rawItems.isEmpty()) {
            (obj["sections"] as? JsonArray)?.forEach { sec ->
                ((sec as? JsonObject)?.get("items") as? JsonArray)?.forEach {
                    (it as? JsonObject)?.let(rawItems::add)
                }
            }
        }
        val items = rawItems.mapNotNull { parseWorkItem(it, sourceKey, headers) }
        return WorkPage(
            items = items,
            page = (obj["page"] as? JsonPrimitive)?.intOrNull ?: reqPage,
            totalPages = (obj["totalPages"] as? JsonPrimitive)?.intOrNull,
            hasNext = (obj["hasNext"] as? JsonPrimitive)?.booleanOrNull ?: false,
            cursor = (obj["cursor"] as? JsonPrimitive)?.contentOrNull,
        )
    }

    private val JsonElement?.strOrNull: String?
        get() = (this as? JsonPrimitive)?.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content

    private val JsonElement?.intOrNullSafe: Int?
        get() = (this as? JsonPrimitive)?.intOrNull

    private val JsonElement?.doubleOrNullSafe: Double?
        get() = (this as? JsonPrimitive)?.doubleOrNull

    private val JsonElement?.boolOrNullSafe: Boolean?
        get() = (this as? JsonPrimitive)?.booleanOrNull

    private fun parseWorkItem(obj: JsonObject, sourceKey: String, headers: Map<String, String>): WorkItem? {
        val id = obj["id"].strOrNull ?: return null
        val title = obj["title"].strOrNull ?: id
        return WorkItem(
            sourceKey = sourceKey,
            id = id,
            title = title,
            subtitle = obj["subtitle"].strOrNull,
            cover = obj["cover"].strOrNull,
            coverAspect = obj["coverAspect"].doubleOrNullSafe ?: 0.72,
            pages = obj["pages"].intOrNullSafe,
            likes = obj["likes"].intOrNullSafe,
            views = obj["views"].intOrNullSafe,
            language = obj["language"].strOrNull,
            category = obj["category"].strOrNull,
            badge = obj["badge"].strOrNull,
            duration = obj["duration"].strOrNull,
            uploaded = obj["uploaded"].strOrNull,
            authors = parseStringList(obj["authors"]),
            tags = parseStringList(obj["tags"]),
            mediaKind = obj["mediaKind"].strOrNull,
            imageHeaders = headers,
        )
    }

    private fun parseWorkDetail(obj: JsonObject, sourceKey: String, headers: Map<String, String>): WorkDetail {
        val id = obj["id"].strOrNull ?: ""
        val authors = parseStringList(obj["authors"])
        val authorSearchObj = obj["authorSearch"] as? JsonObject
        val authorSearch = authorSearchObj?.let {
            AuthorSearchSpec(
                keyword = it["keyword"].strOrNull ?: "",
                filters = it["filters"] as? JsonObject,
                url = it["url"].strOrNull,
            )
        }
        val tagGroups = (obj["tags"] as? JsonArray)?.mapNotNull { el ->
            val g = el as? JsonObject ?: return@mapNotNull null
            val tags = (g["tags"] as? JsonArray)?.mapNotNull { t ->
                when (t) {
                    is JsonPrimitive -> t.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content?.let { TagRef(name = it) }
                    is JsonObject -> TagRef(
                        name = t["name"].strOrNull ?: return@mapNotNull null,
                        keyword = t["keyword"].strOrNull ?: t["name"].strOrNull ?: "",
                        count = t["count"].strOrNull,
                        searchTerm = t["searchTerm"].strOrNull,
                        filters = t["filters"] as? JsonObject,
                    )
                    else -> null
                }
            } ?: emptyList()
            TagGroup(
                namespace = g["namespace"].strOrNull ?: "",
                label = g["label"].strOrNull ?: g["namespace"].strOrNull ?: "",
                tags = tags,
            )
        } ?: emptyList()

        val chapters = (obj["chapters"] as? JsonArray)?.mapNotNull { el ->
            val c = el as? JsonObject ?: return@mapNotNull null
            ChapterItem(
                id = c["id"].strOrNull ?: return@mapNotNull null,
                title = c["title"].strOrNull ?: "",
                subtitle = c["subtitle"].strOrNull,
                uploaded = c["uploaded"].strOrNull,
                duration = c["duration"].strOrNull,
            )
        } ?: emptyList()

        val thumbs = (obj["thumbnails"] as? JsonArray)?.mapNotNull { el ->
            when (el) {
                is JsonPrimitive -> el.takeIf { it !is kotlinx.serialization.json.JsonNull }?.content
                is JsonObject -> el["url"].strOrNull
                else -> null
            }
        } ?: emptyList()

        val related = (obj["related"] as? JsonArray)?.mapNotNull {
            (it as? JsonObject)?.let { itemObj -> parseWorkItem(itemObj, sourceKey, headers) }
        } ?: emptyList()

        return WorkDetail(
            sourceKey = sourceKey,
            id = id,
            title = obj["title"].strOrNull ?: id,
            subtitle = obj["subtitle"].strOrNull,
            cover = obj["cover"].strOrNull,
            type = obj["type"].strOrNull ?: "comic",
            coverAspect = obj["coverAspect"].doubleOrNullSafe ?: 0.72,
            url = obj["url"].strOrNull,
            description = obj["description"].strOrNull,
            category = obj["category"].strOrNull,
            language = obj["language"].strOrNull,
            pages = obj["pages"].intOrNullSafe,
            likes = obj["likes"].intOrNullSafe,
            views = obj["views"].intOrNullSafe,
            uploaded = obj["uploaded"].strOrNull,
            size = obj["size"].strOrNull,
            uploader = obj["uploader"].strOrNull,
            duration = obj["duration"].strOrNull,
            badge = obj["badge"].strOrNull,
            authors = authors,
            authorSearch = authorSearch,
            tagGroups = tagGroups,
            chapters = chapters,
            singleChapterId = obj["singleChapterId"].strOrNull,
            thumbnails = thumbs,
            related = related,
            commentsCount = obj["commentsCount"].intOrNullSafe,
            imageHeaders = headers,
        )
    }

    private fun parseStringList(el: JsonElement?): List<String> {
        val arr = el as? JsonArray ?: return emptyList()
        return arr.mapNotNull {
            when (it) {
                is JsonPrimitive -> it.contentOrNull
                is JsonObject -> it["name"].strOrNull
                else -> null
            }
        }
    }

    private fun parseHeadersMap(el: JsonElement?): Map<String, String> {
        val obj = el as? JsonObject ?: return emptyMap()
        return obj.mapNotNull { (k, v) ->
            (v as? JsonPrimitive)?.contentOrNull?.let { k to it }
        }.toMap()
    }
}

