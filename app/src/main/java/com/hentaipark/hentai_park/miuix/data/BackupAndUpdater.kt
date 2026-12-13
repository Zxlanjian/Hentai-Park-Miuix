package com.hentaipark.hentai_park.miuix.data

import android.content.Context
import com.hentaipark.hentai_park.miuix.engine.HttpService
import com.hentaipark.hentai_park.miuix.model.AppSettingsData
import com.hentaipark.hentai_park.miuix.model.AuthorFavorite
import com.hentaipark.hentai_park.miuix.model.AuthorFavoritesDocument
import com.hentaipark.hentai_park.miuix.model.BackupFileInfo
import com.hentaipark.hentai_park.miuix.model.FavoriteCategory
import com.hentaipark.hentai_park.miuix.model.FavoriteWork
import com.hentaipark.hentai_park.miuix.model.HistoryRecord
import com.hentaipark.hentai_park.miuix.model.InstalledPluginRecord
import com.hentaipark.hentai_park.miuix.model.LibraryDocument
import com.hentaipark.hentai_park.miuix.model.SourceIndexEntry
import com.hentaipark.hentai_park.miuix.model.SourceIndexFile
import com.hentaipark.hentai_park.miuix.model.SourceUpdateCandidate
import com.hentaipark.hentai_park.miuix.model.SubscriptionItem
import com.hentaipark.hentai_park.miuix.model.SubscriptionsDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

data class BackupOptions(
    val library: Boolean = true,
    val settings: Boolean = true,
    val sources: Boolean = true,
    val credentials: Boolean = false,
    val automatic: Boolean = false,
)

data class RestoreSummary(
    val importedWorks: Int,
    val importedAuthors: Int,
    val importedHistory: Int,
    val importedSettings: Boolean,
    val importedSources: Int,
    val skippedNotes: List<String> = emptyList(),
)

data class SourceCheckResult(
    val updates: List<SourceUpdateCandidate>,
    val removedKeys: List<String>,
    val checkedAt: Long,
)

class BackupService(
    private val context: Context,
    private val container: AppContainer,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true; prettyPrint = false }
    val backupsDir: File by lazy {
        File(context.filesDir, "park_backups").apply { mkdirs() }
    }

    fun listBackups(): List<BackupFileInfo> {
        val files = backupsDir.listFiles { f -> f.isFile && f.name.endsWith(".parkbak") } ?: return emptyList()
        return files.sortedByDescending { it.name }.map { file ->
            val meta = runCatching {
                GZIPInputStream(file.inputStream()).use { gz ->
                    val text = gz.bufferedReader().readText()
                    val obj = json.parseToJsonElement(text).jsonObject
                    val created = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: file.lastModified()
                    val origin = obj["origin"]?.jsonPrimitive?.content ?: "manual"
                    created to origin
                }
            }.getOrElse { file.lastModified() to "unknown" }
            BackupFileInfo(
                name = file.name,
                path = file.absolutePath,
                sizeBytes = file.length(),
                createdAt = meta.first,
                origin = meta.second,
            )
        }
    }

    suspend fun createBackup(options: BackupOptions): File = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val settingsData = container.settings.value
        val libraryDoc = container.library.value
        val authorFavDoc = container.authorFavorites.value
        val historyDoc = container.history.value
        val subsDoc = container.subscriptions.value
        val plugins = container.plugins.value

        val root = buildJsonObject {
            put("format", JsonPrimitive("parkbak"))
            put("version", JsonPrimitive(1))
            put("createdAt", JsonPrimitive(now))
            put("origin", JsonPrimitive(if (options.automatic) "automatic" else "manual"))

            if (options.settings) {
                val settingsElem = json.encodeToJsonElement(AppSettingsData.serializer(), settingsData).jsonObject
                val filtered = buildJsonObject {
                    val localOnly = setOf("adultConfirmed", "appLock", "appLockAfter", "lastAutoBackup", "lastSourceUpdate")
                    settingsElem.forEach { (k, v) ->
                        if (k !in localOnly) put(k, v)
                    }
                }
                put("settings", filtered)
            }

            if (options.library) {
                put("subscriptions", buildJsonObject {
                    put("items", json.encodeToJsonElement(
                        kotlinx.serialization.builtins.ListSerializer(SubscriptionItem.serializer()),
                        subsDoc.items,
                    ))
                })
                put("authorFavorites", json.encodeToJsonElement(AuthorFavoritesDocument.serializer(), authorFavDoc))
                put("library", buildJsonObject {
                    put("categories", buildJsonArray {
                        libraryDoc.categories.forEach { cat ->
                            add(buildJsonObject {
                                put("id", JsonPrimitive(cat.id))
                                put("name", JsonPrimitive(cat.name))
                                put("sort", JsonPrimitive(cat.sortOrder))
                            })
                        }
                    })
                    put("works", buildJsonArray {
                        libraryDoc.works.forEach { w ->
                            val catName = libraryDoc.categories.firstOrNull { it.id == w.categoryId }?.name ?: "默认收藏"
                            add(buildJsonObject {
                                put("source", JsonPrimitive(w.sourceKey))
                                put("id", JsonPrimitive(w.id))
                                put("favorite", JsonPrimitive(true))
                                put("favoritedAt", JsonPrimitive(w.addedAt))
                                put("categories", buildJsonArray { add(JsonPrimitive(catName)) })
                                put("item", buildJsonObject {
                                    put("id", JsonPrimitive(w.id))
                                    put("title", JsonPrimitive(w.title))
                                    w.subtitle?.let { put("subtitle", JsonPrimitive(it)) }
                                    w.cover?.let { put("cover", JsonPrimitive(it)) }
                                    put("coverAspect", JsonPrimitive(w.coverAspect))
                                    put("authors", buildJsonArray { w.authors.forEach { a -> add(JsonPrimitive(a)) } })
                                })
                            })
                        }
                    })
                    put("history", buildJsonArray {
                        historyDoc.records.forEach { h ->
                            add(buildJsonObject {
                                put("source", JsonPrimitive(h.sourceKey))
                                put("workId", JsonPrimitive(h.id))
                                put("time", JsonPrimitive(h.updatedAt))
                                h.chapterId?.let { put("chapterId", JsonPrimitive(it)) }
                                h.chapterTitle?.let { put("chapterTitle", JsonPrimitive(it)) }
                                put("page", JsonPrimitive(h.page))
                                put("pageCount", JsonPrimitive(h.totalPages))
                                put("item", buildJsonObject {
                                    put("id", JsonPrimitive(h.id))
                                    put("title", JsonPrimitive(h.title))
                                    h.cover?.let { put("cover", JsonPrimitive(it)) }
                                    put("coverAspect", JsonPrimitive(h.coverAspect))
                                })
                            })
                        }
                    })
                })
            }

            if (options.sources) {
                put("sources", buildJsonObject {
                    put("removedOfficial", buildJsonArray {
                        settingsData.disabledOfficialSources.forEach { add(JsonPrimitive(it)) }
                    })
                    put("sources", buildJsonArray {
                        plugins.forEach { p ->
                            add(buildJsonObject {
                                put("key", JsonPrimitive(p.key))
                                put("origin", JsonPrimitive(p.origin))
                                p.sourceUrl?.let { put("url", JsonPrimitive(it)) }
                                put("enabled", JsonPrimitive(p.enabled))
                                put("order", JsonPrimitive(p.order))
                            })
                        }
                    })
                })
            }
        }

        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(now))
        var target = File(backupsDir, "hentaipark_${stamp}.parkbak")
        var seq = 2
        while (target.exists()) {
            target = File(backupsDir, "hentaipark_${stamp}_${seq.toString().padStart(6, '0')}.parkbak")
            seq++
        }

        val tmp = File(backupsDir, "${target.name}.tmp")
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gz ->
            gz.write(root.toString().toByteArray(Charsets.UTF_8))
        }
        tmp.writeBytes(baos.toByteArray())
        if (!tmp.renameTo(target)) {
            tmp.copyTo(target, overwrite = true)
            tmp.delete()
        }

        if (options.automatic) {
            pruneAutoBackups(settingsData.autoBackupKeep.coerceIn(1, 50))
        }
        target
    }

    private fun pruneAutoBackups(keep: Int) {
        val autoFiles = listBackups().filter { it.origin == "automatic" }
        autoFiles.drop(keep).forEach { info ->
            runCatching { File(info.path).delete() }
        }
    }

    suspend fun restoreFromBytes(rawBytes: ByteArray): RestoreSummary = withContext(Dispatchers.IO) {
        val plainText = GZIPInputStream(ByteArrayInputStream(rawBytes)).use { it.bufferedReader().readText() }
        val root = json.parseToJsonElement(plainText).jsonObject
        val format = root["format"]?.jsonPrimitive?.content ?: error("无效备份格式（缺少 format 字段）")
        if (format != "parkbak") error("不支持的备份格式: $format")
        val version = root["version"]?.jsonPrimitive?.intOrNull ?: 0
        if (version < 1 || version > 1) error("不兼容的备份版本: $version")

        var importedSettings = false
        var importedWorks = 0
        var importedAuthors = 0
        var importedHistory = 0
        var importedSources = 0
        val skipped = mutableListOf<String>()

        // 1. Settings
        val settingsObj = root["settings"] as? JsonObject
        if (settingsObj != null) {
            runCatching {
                val cur = container.settings.value
                val decoded = json.decodeFromJsonElement(AppSettingsData.serializer(), settingsObj)
                container.updateSettings {
                    decoded.copy(
                        adultConfirmed = cur.adultConfirmed,
                        onboarded = cur.onboarded || decoded.onboarded,
                        appLock = cur.appLock,
                        appLockAfter = cur.appLockAfter,
                        lastAutoBackup = cur.lastAutoBackup,
                        lastSourceUpdate = cur.lastSourceUpdate,
                    )
                }
                importedSettings = true
            }
        }

        // 2. Author Favorites (Miuix extension or cross-version)
        val afObj = root["authorFavorites"] as? JsonObject
        if (afObj != null) {
            runCatching {
                val doc = json.decodeFromJsonElement(AuthorFavoritesDocument.serializer(), afObj)
                if (doc.authors.isNotEmpty()) {
                    importedAuthors = container.mergeAuthorFavorites(doc.authors)
                }
            }
        }

        // 3. Subscriptions
        val subsArr = (root["subscriptions"] as? JsonObject)?.get("items") as? JsonArray
        if (subsArr != null) {
            val items = subsArr.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val src = o["source"]?.jsonPrimitive?.content ?: o["sourceKey"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val target = o["target"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val label = o["label"]?.jsonPrimitive?.content ?: target
                SubscriptionItem(
                    sourceKey = src,
                    target = target,
                    label = label,
                    dimension = o["dimension"]?.jsonPrimitive?.content ?: "posts",
                    enabled = o["enabled"]?.jsonPrimitive?.booleanOrNull ?: true,
                    notify = o["notify"]?.jsonPrimitive?.booleanOrNull ?: true,
                )
            }
            if (items.isNotEmpty()) {
                container.mergeSubscriptions(items)
            }
        }

        // 4. Library (categories, works, history)
        val libObj = root["library"] as? JsonObject
        if (libObj != null) {
            val catNames = mutableListOf<FavoriteCategory>()
            (libObj["categories"] as? JsonArray)?.forEachIndexed { idx, el ->
                val c = el as? JsonObject ?: return@forEachIndexed
                val name = c["name"]?.jsonPrimitive?.content ?: return@forEachIndexed
                val id = c["id"]?.jsonPrimitive?.content ?: "cat_$name"
                catNames.add(FavoriteCategory(id = id, name = name, sortOrder = c["sort"]?.jsonPrimitive?.intOrNull ?: idx))
            }

            val works = mutableListOf<FavoriteWork>()
            (libObj["works"] as? JsonArray)?.forEach { el ->
                val w = el as? JsonObject ?: return@forEach
                val fav = w["favorite"]?.jsonPrimitive?.booleanOrNull ?: true
                if (!fav) return@forEach
                val source = w["source"]?.jsonPrimitive?.content ?: return@forEach
                val id = w["id"]?.jsonPrimitive?.content ?: return@forEach
                val itemObj = w["item"] as? JsonObject
                val title = itemObj?.get("title")?.jsonPrimitive?.content ?: id
                val cover = itemObj?.get("cover")?.jsonPrimitive?.content
                val aspect = itemObj?.get("coverAspect")?.jsonPrimitive?.doubleOrNull ?: 0.72
                val catName = (w["categories"] as? JsonArray)?.firstOrNull()?.jsonPrimitive?.content
                val catId = catNames.firstOrNull { it.name == catName }?.id ?: "default"
                works.add(
                    FavoriteWork(
                        sourceKey = source,
                        id = id,
                        title = title,
                        subtitle = itemObj?.get("subtitle")?.jsonPrimitive?.content,
                        cover = cover,
                        coverAspect = aspect,
                        categoryId = catId,
                        addedAt = w["favoritedAt"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                    ),
                )
            }

            val history = mutableListOf<HistoryRecord>()
            (libObj["history"] as? JsonArray)?.forEach { el ->
                val h = el as? JsonObject ?: return@forEach
                val source = h["source"]?.jsonPrimitive?.content ?: return@forEach
                val workId = h["workId"]?.jsonPrimitive?.content ?: return@forEach
                val itemObj = h["item"] as? JsonObject
                history.add(
                    HistoryRecord(
                        sourceKey = source,
                        id = workId,
                        title = itemObj?.get("title")?.jsonPrimitive?.content ?: workId,
                        cover = itemObj?.get("cover")?.jsonPrimitive?.content,
                        coverAspect = itemObj?.get("coverAspect")?.jsonPrimitive?.doubleOrNull ?: 0.72,
                        chapterId = h["chapterId"]?.jsonPrimitive?.content,
                        chapterTitle = h["chapterTitle"]?.jsonPrimitive?.content,
                        page = h["page"]?.jsonPrimitive?.intOrNull ?: 0,
                        totalPages = h["pageCount"]?.jsonPrimitive?.intOrNull ?: 0,
                        updatedAt = h["time"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis(),
                    ),
                )
            }

            importedWorks = container.mergeLibrary(catNames, works)
            importedHistory = container.mergeHistory(history)
        }

        // 5. Sources state
        val sourcesObj = root["sources"] as? JsonObject
        val srcArr = sourcesObj?.get("sources") as? JsonArray
        if (srcArr != null) {
            val enabledKeys = mutableListOf<String>()
            val disabledKeys = mutableListOf<String>()
            srcArr.forEach { el ->
                val o = el as? JsonObject ?: return@forEach
                val k = o["key"]?.jsonPrimitive?.content ?: return@forEach
                val en = o["enabled"]?.jsonPrimitive?.booleanOrNull ?: true
                if (en) enabledKeys.add(k) else disabledKeys.add(k)
                importedSources++
            }
            if (enabledKeys.isNotEmpty()) {
                container.updateSettings { s ->
                    s.copy(enabledSources = (s.enabledSources + enabledKeys - disabledKeys.toSet()).distinct())
                }
            }
        }

        if (root.containsKey("tavern")) {
            skipped.add("酒馆角色与会话暂未在本版迁移")
        }

        RestoreSummary(
            importedWorks = importedWorks,
            importedAuthors = importedAuthors,
            importedHistory = importedHistory,
            importedSettings = importedSettings,
            importedSources = importedSources,
            skippedNotes = skipped,
        )
    }
}

class SourceUpdaterService(
    private val context: Context,
    private val httpService: HttpService,
    private val container: AppContainer,
) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val overrideDir: File by lazy {
        File(context.filesDir, "source_overrides").apply { mkdirs() }
    }

    private val repoChannels = listOf(
        "sources" to "https://raw.githubusercontent.com/twobirdsfly/Hentai-Park/sources/index.json",
        "reverse-search" to "https://raw.githubusercontent.com/twobirdsfly/Hentai-Park/reverse-search/index.json",
        "metadata" to "https://raw.githubusercontent.com/twobirdsfly/Hentai-Park/metadata/index.json",
    )

    suspend fun checkUpdates(): SourceCheckResult = withContext(Dispatchers.IO) {
        val currentPlugins = container.plugins.value.associateBy { it.key }
        val candidates = mutableListOf<SourceUpdateCandidate>()
        val remoteKeys = mutableSetOf<String>()
        var allChannelsOk = true

        for ((channel, indexUrl) in repoChannels) {
            val req = Request.Builder().url(indexUrl).header("User-Agent", httpService.userAgent).build()
            val bodyText = runCatching {
                httpService.mediaClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    resp.body?.string() ?: ""
                }
            }.getOrNull()

            if (bodyText.isNullOrBlank()) {
                allChannelsOk = false
                continue
            }

            val indexFile = runCatching {
                json.decodeFromString(SourceIndexFile.serializer(), bodyText)
            }.getOrNull()

            if (indexFile == null || indexFile.apiVersion != 2) {
                allChannelsOk = false
                continue
            }

            for (entry in indexFile.sources) {
                remoteKeys.add(entry.key)
                val local = currentPlugins[entry.key] ?: continue
                if (isNewerVersion(entry.version, local.version)) {
                    val dlUrl = entry.url ?: continue
                    val hash = entry.sha256 ?: ""
                    candidates.add(
                        SourceUpdateCandidate(
                            key = entry.key,
                            name = entry.name,
                            currentVersion = local.version,
                            newVersion = entry.version,
                            minAppVersion = entry.minAppVersion,
                            downloadUrl = dlUrl,
                            sha256 = hash,
                            channel = channel,
                        ),
                    )
                }
            }
        }

        val removed = if (allChannelsOk && remoteKeys.isNotEmpty()) {
            currentPlugins.values
                .filter { (it.origin == "builtin" || it.origin == "official") && it.key !in remoteKeys }
                .map { it.key }
        } else {
            emptyList()
        }

        val now = System.currentTimeMillis()
        container.updateSettings { it.copy(lastSourceUpdate = now) }
        SourceCheckResult(updates = candidates, removedKeys = removed, checkedAt = now)
    }

    suspend fun applyUpdate(candidate: SourceUpdateCandidate): Boolean = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(candidate.downloadUrl).header("User-Agent", httpService.userAgent).build()
        val bytes = httpService.mediaClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
            resp.body?.bytes() ?: error("空响应")
        }
        if (candidate.sha256.isNotBlank()) {
            val actual = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }
            if (!actual.equals(candidate.sha256, ignoreCase = true)) {
                error("SHA-256 校验失败: $actual")
            }
        }
        File(overrideDir, "${candidate.key}.js").writeBytes(bytes)
        container.jsEngine.invalidateRuntime(candidate.key)
        container.updatePluginRecord(candidate.key, candidate.newVersion, "official", candidate.downloadUrl, candidate.sha256)
        true
    }

    suspend fun installFromUrl(url: String): SourceIndexEntry = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url).header("User-Agent", httpService.userAgent).build()
        val code = httpService.mediaClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) error("HTTP ${resp.code}")
            resp.body?.string() ?: error("插件内容为空")
        }
        val keyMatch = Regex("""key\s*:\s*['"]([a-zA-Z0-9_-]+)['"]""").find(code)
        val nameMatch = Regex("""name\s*:\s*['"]([^'"]+)['"]""").find(code)
        val verMatch = Regex("""version\s*:\s*['"]([^'"]+)['"]""").find(code)
        val catMatch = Regex("""category\s*:\s*['"]([a-zA-Z0-9_-]+)['"]""").find(code)
        val typeMatch = Regex("""type\s*:\s*['"]([a-zA-Z0-9_-]+)['"]""").find(code)

        val key = keyMatch?.groupValues?.get(1) ?: "custom_${System.currentTimeMillis()}"
        val name = nameMatch?.groupValues?.get(1) ?: key
        val version = verMatch?.groupValues?.get(1) ?: "0.0.1"
        val category = catMatch?.groupValues?.get(1) ?: "other"
        val type = typeMatch?.groupValues?.get(1) ?: "comic"

        File(overrideDir, "$key.js").writeText(code)
        container.jsEngine.invalidateRuntime(key)
        val entry = SourceIndexEntry(
            key = key,
            name = name,
            version = version,
            type = type,
            category = category,
            file = "$key.js",
            url = url,
        )
        container.upsertCustomPlugin(entry)
        entry
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val r = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val l = local.split(".").map { it.toIntOrNull() ?: 0 }
        val len = maxOf(r.size, l.size)
        for (i in 0 until len) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
