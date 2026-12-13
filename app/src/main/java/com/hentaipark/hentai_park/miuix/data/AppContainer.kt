package com.hentaipark.hentai_park.miuix.data

import android.content.Context
import com.hentaipark.hentai_park.miuix.engine.HttpService
import com.hentaipark.hentai_park.miuix.engine.JsSourceEngine
import com.hentaipark.hentai_park.miuix.model.AppSettingsData
import com.hentaipark.hentai_park.miuix.model.AuthorFavorite
import com.hentaipark.hentai_park.miuix.model.AuthorFavoritesDocument
import com.hentaipark.hentai_park.miuix.model.DownloadStatus
import com.hentaipark.hentai_park.miuix.model.DownloadTaskItem
import com.hentaipark.hentai_park.miuix.model.DownloadsDocument
import com.hentaipark.hentai_park.miuix.model.FavoriteCategory
import com.hentaipark.hentai_park.miuix.model.FavoriteWork
import com.hentaipark.hentai_park.miuix.model.HistoryDocument
import com.hentaipark.hentai_park.miuix.model.HistoryRecord
import com.hentaipark.hentai_park.miuix.model.InstalledPluginRecord
import com.hentaipark.hentai_park.miuix.model.LibraryDocument
import com.hentaipark.hentai_park.miuix.model.PageImage
import com.hentaipark.hentai_park.miuix.model.SourceCategory
import com.hentaipark.hentai_park.miuix.model.SourceIndexEntry
import com.hentaipark.hentai_park.miuix.model.SourceIndexFile
import com.hentaipark.hentai_park.miuix.model.SubscriptionItem
import com.hentaipark.hentai_park.miuix.model.SubscriptionsDocument
import com.hentaipark.hentai_park.miuix.model.WorkDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File
import java.util.UUID

class JsonStore<T>(
    private val file: File,
    private val defaultProvider: () -> T,
    private val serializer: kotlinx.serialization.KSerializer<T>,
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = false
    }
    private val mutex = Mutex()

    suspend fun load(): T = withContext(Dispatchers.IO) {
        mutex.withLock {
            if (!file.exists()) return@withLock defaultProvider()
            runCatching {
                json.decodeFromString(serializer, file.readText())
            }.getOrElse { defaultProvider() }
        }
    }

    suspend fun save(value: T) = withContext(Dispatchers.IO) {
        mutex.withLock {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.encodeToString(serializer, value))
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }
}

@Serializable
private data class PluginsRegistryDocument(
    val version: Int = 1,
    val plugins: List<InstalledPluginRecord> = emptyList(),
)

class AppContainer(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val dataDir = File(context.filesDir, "park_data").apply { mkdirs() }
    val downloadsDir = File(context.filesDir, "park_downloads").apply { mkdirs() }

    val httpService = HttpService()
    val jsEngine = JsSourceEngine(
        context = context,
        httpService = httpService,
        sourceSettings = { key -> settings.value.sourceSettings[key].orEmpty() },
        adultConfirmed = { settings.value.adultConfirmed },
    )
    val backupService by lazy { BackupService(context, this) }
    val sourceUpdater by lazy { SourceUpdaterService(context, httpService, this) }

    private val settingsStore = JsonStore(
        File(dataDir, "settings.json"),
        { AppSettingsData() },
        AppSettingsData.serializer(),
    )
    private val libraryStore = JsonStore(
        File(dataDir, "library.json"),
        { LibraryDocument() },
        LibraryDocument.serializer(),
    )
    private val authorFavStore = JsonStore(
        File(dataDir, "author_favorites.json"),
        { AuthorFavoritesDocument() },
        AuthorFavoritesDocument.serializer(),
    )
    private val historyStore = JsonStore(
        File(dataDir, "history.json"),
        { HistoryDocument() },
        HistoryDocument.serializer(),
    )
    private val downloadsStore = JsonStore(
        File(dataDir, "downloads.json"),
        { DownloadsDocument() },
        DownloadsDocument.serializer(),
    )
    private val subscriptionsStore = JsonStore(
        File(dataDir, "subscriptions.json"),
        { SubscriptionsDocument() },
        SubscriptionsDocument.serializer(),
    )
    private val pluginsStore = JsonStore(
        File(dataDir, "plugins_registry.json"),
        { PluginsRegistryDocument() },
        PluginsRegistryDocument.serializer(),
    )

    private val _settings = MutableStateFlow(AppSettingsData())
    val settings: StateFlow<AppSettingsData> = _settings.asStateFlow()

    private val _library = MutableStateFlow(LibraryDocument())
    val library: StateFlow<LibraryDocument> = _library.asStateFlow()

    private val _authorFavorites = MutableStateFlow(AuthorFavoritesDocument())
    val authorFavorites: StateFlow<AuthorFavoritesDocument> = _authorFavorites.asStateFlow()

    private val _history = MutableStateFlow(HistoryDocument())
    val history: StateFlow<HistoryDocument> = _history.asStateFlow()

    private val _downloads = MutableStateFlow(DownloadsDocument())
    val downloads: StateFlow<DownloadsDocument> = _downloads.asStateFlow()

    private val _subscriptions = MutableStateFlow(SubscriptionsDocument())
    val subscriptions: StateFlow<SubscriptionsDocument> = _subscriptions.asStateFlow()

    private val _sourceIndex = MutableStateFlow<List<SourceIndexEntry>>(emptyList())
    val sourceIndex: StateFlow<List<SourceIndexEntry>> = _sourceIndex.asStateFlow()

    private val _plugins = MutableStateFlow<List<InstalledPluginRecord>>(emptyList())
    val plugins: StateFlow<List<InstalledPluginRecord>> = _plugins.asStateFlow()

    private val _lastSourceCheck = MutableStateFlow<SourceCheckResult?>(null)
    val lastSourceCheck: StateFlow<SourceCheckResult?> = _lastSourceCheck.asStateFlow()

    suspend fun initialize() {
        httpService.cookieJar.initStorage(File(dataDir, "cookies"))
        val loadedSettings = settingsStore.load()
        _settings.value = loadedSettings
        httpService.updateProxy(loadedSettings.proxy)

        _library.value = libraryStore.load()
        _authorFavorites.value = authorFavStore.load()
        _history.value = historyStore.load()
        _downloads.value = downloadsStore.load()
        _subscriptions.value = subscriptionsStore.load()

        val indexText = runCatching {
            context.assets.open("sources/index.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        val builtinEntries = if (!indexText.isNullOrBlank()) {
            runCatching {
                json.decodeFromString(SourceIndexFile.serializer(), indexText).sources
            }.getOrElse { emptyList() }
        } else {
            emptyList()
        }
        _sourceIndex.value = builtinEntries.filter { it.reverseSearchCategory == null }

        val savedReg = pluginsStore.load().plugins.associateBy { it.key }
        val merged = mutableListOf<InstalledPluginRecord>()
        builtinEntries.forEachIndexed { idx, entry ->
            val existing = savedReg[entry.key]
            val enabled = existing?.enabled ?: (entry.key in loadedSettings.enabledSources)
            merged.add(
                InstalledPluginRecord(
                    key = entry.key,
                    name = entry.name,
                    version = existing?.version ?: entry.version,
                    type = entry.type,
                    category = entry.category,
                    description = entry.description,
                    origin = existing?.origin ?: "builtin",
                    sourceUrl = existing?.sourceUrl ?: entry.url,
                    sha256 = existing?.sha256 ?: entry.sha256,
                    enabled = enabled,
                    order = existing?.order ?: idx,
                    file = entry.file,
                    metadataOnly = entry.metadataOnly,
                    reverseSearchCategory = entry.reverseSearchCategory,
                ),
            )
        }
        // Append custom URL plugins not in builtin
        savedReg.values.filter { r -> builtinEntries.none { it.key == r.key } }.forEach { r ->
            merged.add(r)
        }
        val sorted = merged.sortedBy { it.order }
        _plugins.value = sorted
        pluginsStore.save(PluginsRegistryDocument(plugins = sorted))

        // Auto-backup check on startup
        if (loadedSettings.autoBackupHours > 0) {
            val intervalMs = loadedSettings.autoBackupHours * 3600_000L
            if (System.currentTimeMillis() - loadedSettings.lastAutoBackup >= intervalMs) {
                runCatching {
                    backupService.createBackup(BackupOptions(automatic = true))
                    updateSettings { it.copy(lastAutoBackup = System.currentTimeMillis()) }
                }
            }
        }
        // Auto source update check (12h cadence matching original)
        if (loadedSettings.autoSourceUpdates) {
            val intervalMs = 12 * 3600_000L
            if (System.currentTimeMillis() - loadedSettings.lastSourceUpdate >= intervalMs) {
                runCatching {
                    val res = sourceUpdater.checkUpdates()
                    _lastSourceCheck.value = res
                }
            }
        }
    }

    fun findSource(key: String): SourceIndexEntry? {
        val plugin = _plugins.value.firstOrNull { it.key == key }
        if (plugin != null) {
            return SourceIndexEntry(
                key = plugin.key,
                name = plugin.name,
                version = plugin.version,
                type = plugin.type,
                category = plugin.category,
                file = plugin.file.ifBlank { "${plugin.key}.js" },
                description = plugin.description,
                metadataOnly = plugin.metadataOnly,
                reverseSearchCategory = plugin.reverseSearchCategory,
                sha256 = plugin.sha256,
                url = plugin.sourceUrl,
            )
        }
        return _sourceIndex.value.firstOrNull { it.key == key }
    }

    suspend fun checkPluginUpdatesNow(): SourceCheckResult {
        val res = sourceUpdater.checkUpdates()
        _lastSourceCheck.value = res
        return res
    }

    suspend fun updatePluginRecord(
        key: String,
        newVersion: String,
        origin: String,
        url: String?,
        sha256: String?,
    ) {
        val updated = _plugins.value.map { p ->
            if (p.key == key) p.copy(version = newVersion, origin = origin, sourceUrl = url, sha256 = sha256) else p
        }
        _plugins.value = updated
        pluginsStore.save(PluginsRegistryDocument(plugins = updated))
    }

    suspend fun upsertCustomPlugin(entry: SourceIndexEntry) {
        val cur = _plugins.value.toMutableList()
        val existingIdx = cur.indexOfFirst { it.key == entry.key }
        val rec = InstalledPluginRecord(
            key = entry.key,
            name = entry.name,
            version = entry.version,
            type = entry.type,
            category = entry.category,
            description = entry.description,
            origin = "url",
            sourceUrl = entry.url,
            sha256 = entry.sha256,
            enabled = true,
            order = if (existingIdx >= 0) cur[existingIdx].order else cur.size,
            file = entry.file,
            metadataOnly = entry.metadataOnly,
        )
        if (existingIdx >= 0) cur[existingIdx] = rec else cur.add(rec)
        _plugins.value = cur
        pluginsStore.save(PluginsRegistryDocument(plugins = cur))
        updateSettings { s -> s.copy(enabledSources = (s.enabledSources + entry.key).distinct()) }
    }

    suspend fun setPluginEnabled(key: String, enabled: Boolean) {
        val updated = _plugins.value.map { if (it.key == key) it.copy(enabled = enabled) else it }
        _plugins.value = updated
        pluginsStore.save(PluginsRegistryDocument(plugins = updated))
        updateSettings { cur ->
            val next = if (enabled) (cur.enabledSources + key).distinct() else (cur.enabledSources - key)
            cur.copy(enabledSources = next)
        }
    }

    suspend fun movePluginOrder(key: String, delta: Int) {
        val list = _plugins.value.toMutableList()
        val idx = list.indexOfFirst { it.key == key }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (idx == target) return
        val item = list.removeAt(idx)
        list.add(target, item)
        val reindexed = list.mapIndexed { i, p -> p.copy(order = i) }
        _plugins.value = reindexed
        pluginsStore.save(PluginsRegistryDocument(plugins = reindexed))
    }

    suspend fun resetPluginOrder() {
        val builtinKeys = _sourceIndex.value.mapIndexed { i, e -> e.key to i }.toMap()
        val sorted = _plugins.value.sortedBy { builtinKeys[it.key] ?: Int.MAX_VALUE }
            .mapIndexed { i, p -> p.copy(order = i) }
        _plugins.value = sorted
        pluginsStore.save(PluginsRegistryDocument(plugins = sorted))
    }

    suspend fun removeCustomOrOfficialPlugin(key: String) {
        val target = _plugins.value.firstOrNull { it.key == key } ?: return
        File(File(context.filesDir, "source_overrides"), "$key.js").delete()
        jsEngine.invalidateRuntime(key)
        if (target.origin == "url") {
            val next = _plugins.value.filterNot { it.key == key }
            _plugins.value = next
            pluginsStore.save(PluginsRegistryDocument(plugins = next))
        } else {
            val next = _plugins.value.map { if (it.key == key) it.copy(enabled = false) else it }
            _plugins.value = next
            pluginsStore.save(PluginsRegistryDocument(plugins = next))
        }
        updateSettings { s ->
            s.copy(
                enabledSources = s.enabledSources - key,
                disabledOfficialSources = (s.disabledOfficialSources + key).distinct(),
            )
        }
    }

    suspend fun restoreBuiltinPlugin(key: String) {
        File(File(context.filesDir, "source_overrides"), "$key.js").delete()
        jsEngine.invalidateRuntime(key)
        val builtin = _sourceIndex.value.firstOrNull { it.key == key } ?: return
        val next = _plugins.value.map {
            if (it.key == key) it.copy(version = builtin.version, origin = "builtin", sha256 = builtin.sha256) else it
        }
        _plugins.value = next
        pluginsStore.save(PluginsRegistryDocument(plugins = next))
    }

    suspend fun updateSettings(transform: (AppSettingsData) -> AppSettingsData) {
        val previous = _settings.value
        val updated = transform(previous)
        _settings.value = updated
        httpService.updateProxy(updated.proxy)
        settingsStore.save(updated)
        (previous.sourceSettings.keys + updated.sourceSettings.keys).forEach { key ->
            val values = updated.sourceSettings[key].orEmpty()
            if (previous.sourceSettings[key] != updated.sourceSettings[key]) {
                jsEngine.updateSettings(key, values)
            }
        }
    }

    suspend fun toggleFavorite(detail: WorkDetail, categoryId: String = "default"): Boolean {
        val doc = _library.value
        val exists = doc.works.any { it.sourceKey == detail.sourceKey && it.id == detail.id }
        val updatedWorks = if (exists) {
            doc.works.filterNot { it.sourceKey == detail.sourceKey && it.id == detail.id }
        } else {
            val item = FavoriteWork(
                sourceKey = detail.sourceKey,
                id = detail.id,
                title = detail.title,
                subtitle = detail.subtitle,
                cover = detail.cover,
                coverAspect = detail.coverAspect,
                categoryId = categoryId,
                authors = detail.authors,
            )
            listOf(item) + doc.works
        }
        val next = doc.copy(works = updatedWorks)
        _library.value = next
        libraryStore.save(next)
        return !exists
    }

    suspend fun addCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val doc = _library.value
        if (doc.categories.any { it.name == trimmed }) return
        val cat = FavoriteCategory(
            id = "cat_${System.currentTimeMillis()}",
            name = trimmed,
            sortOrder = doc.categories.size,
        )
        val next = doc.copy(categories = doc.categories + cat)
        _library.value = next
        libraryStore.save(next)
    }

    suspend fun renameCategory(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val next = _library.value.copy(
            categories = _library.value.categories.map { if (it.id == id) it.copy(name = trimmed) else it },
        )
        _library.value = next
        libraryStore.save(next)
    }

    suspend fun deleteCategory(id: String) {
        if (id == "default") return
        val doc = _library.value
        val next = doc.copy(
            categories = doc.categories.filterNot { it.id == id },
            works = doc.works.map { if (it.categoryId == id) it.copy(categoryId = "default") else it },
        )
        _library.value = next
        libraryStore.save(next)
    }

    suspend fun moveCategoryOrder(id: String, delta: Int) {
        val list = _library.value.categories.toMutableList()
        val idx = list.indexOfFirst { it.id == id }
        if (idx < 0) return
        val target = (idx + delta).coerceIn(0, list.lastIndex)
        if (idx == target) return
        val item = list.removeAt(idx)
        list.add(target, item)
        val reindexed = list.mapIndexed { i, c -> c.copy(sortOrder = i) }
        val next = _library.value.copy(categories = reindexed)
        _library.value = next
        libraryStore.save(next)
    }

    suspend fun mergeLibrary(newCats: List<FavoriteCategory>, newWorks: List<FavoriteWork>): Int {
        val doc = _library.value
        val cats = doc.categories.toMutableList()
        newCats.forEach { nc ->
            if (cats.none { it.name == nc.name }) {
                cats.add(nc.copy(sortOrder = cats.size))
            }
        }
        val existingIds = doc.works.map { it.compositeId }.toMutableSet()
        val mergedWorks = doc.works.toMutableList()
        var added = 0
        newWorks.forEach { nw ->
            if (existingIds.add(nw.compositeId)) {
                mergedWorks.add(nw)
                added++
            }
        }
        val next = doc.copy(categories = cats, works = mergedWorks)
        _library.value = next
        libraryStore.save(next)
        return added
    }

    suspend fun mergeAuthorFavorites(authors: List<AuthorFavorite>): Int {
        val doc = _authorFavorites.value
        val existing = doc.authors.map { it.identity }.toMutableSet()
        val merged = doc.authors.toMutableList()
        var added = 0
        authors.forEach { a ->
            if (existing.add(a.identity)) {
                merged.add(a)
                added++
            }
        }
        val next = doc.copy(authors = merged)
        _authorFavorites.value = next
        authorFavStore.save(next)
        return added
    }

    suspend fun mergeHistory(records: List<HistoryRecord>): Int {
        val doc = _history.value
        val byId = doc.records.associateBy { it.compositeId }.toMutableMap()
        var added = 0
        records.forEach { r ->
            val cur = byId[r.compositeId]
            if (cur == null || r.updatedAt > cur.updatedAt) {
                byId[r.compositeId] = r
                added++
            }
        }
        val next = HistoryDocument(records = byId.values.sortedByDescending { it.updatedAt }.take(200))
        _history.value = next
        historyStore.save(next)
        return added
    }

    suspend fun mergeSubscriptions(items: List<SubscriptionItem>) {
        val doc = _subscriptions.value
        val existing = doc.items.map { "${it.sourceKey}::${it.target}::${it.dimension}" }.toSet()
        val merged = doc.items + items.filter { "${it.sourceKey}::${it.target}::${it.dimension}" !in existing }
        val next = SubscriptionsDocument(items = merged)
        _subscriptions.value = next
        subscriptionsStore.save(next)
    }

    suspend fun toggleSubscription(item: SubscriptionItem) {
        val doc = _subscriptions.value
        val exists = doc.items.any { it.sourceKey == item.sourceKey && it.target == item.target }
        val nextList = if (exists) {
            doc.items.filterNot { it.sourceKey == item.sourceKey && it.target == item.target }
        } else {
            listOf(item) + doc.items
        }
        val next = SubscriptionsDocument(items = nextList)
        _subscriptions.value = next
        subscriptionsStore.save(next)
    }

    suspend fun toggleAuthorFavorite(author: AuthorFavorite): Boolean {
        val doc = _authorFavorites.value
        val exists = doc.authors.any { it.identity == author.identity }
        val updated = if (exists) {
            doc.authors.filterNot { it.identity == author.identity }
        } else {
            listOf(author) + doc.authors
        }
        val next = doc.copy(authors = updated)
        _authorFavorites.value = next
        authorFavStore.save(next)
        return !exists
    }

    suspend fun removeAuthorFavorite(identity: String) {
        val next = _authorFavorites.value.copy(
            authors = _authorFavorites.value.authors.filterNot { it.identity == identity },
        )
        _authorFavorites.value = next
        authorFavStore.save(next)
    }

    suspend fun recordHistory(record: HistoryRecord) {
        if (_settings.value.incognito) return
        val filtered = _history.value.records.filterNot { it.compositeId == record.compositeId }
        val next = HistoryDocument(records = (listOf(record) + filtered).take(120))
        _history.value = next
        historyStore.save(next)
    }

    suspend fun clearHistory() {
        val next = HistoryDocument(records = emptyList())
        _history.value = next
        historyStore.save(next)
    }

    suspend fun enqueueDownload(
        sourceKey: String,
        workId: String,
        title: String,
        cover: String?,
        chapterId: String?,
        chapterTitle: String?,
        pages: List<PageImage>,
    ) {
        val taskId = UUID.randomUUID().toString()
        val taskDir = File(downloadsDir, "${sourceKey}_${workId}_${chapterId ?: "main"}")
        taskDir.mkdirs()

        val initial = DownloadTaskItem(
            taskId = taskId,
            sourceKey = sourceKey,
            workId = workId,
            title = title,
            cover = cover,
            chapterId = chapterId,
            chapterTitle = chapterTitle,
            status = DownloadStatus.RUNNING,
            completedPages = 0,
            totalPages = pages.size,
            localDir = taskDir.absolutePath,
        )
        updateTask(initial)

        withContext(Dispatchers.IO) {
            var completed = 0
            try {
                for ((idx, page) in pages.withIndex()) {
                    val req = Request.Builder().url(page.url).apply {
                        page.headers.forEach { (k, v) -> header(k, v) }
                    }.build()
                    httpService.mediaClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) error("HTTP ${resp.code}")
                        val bytes = resp.body?.bytes() ?: error("Empty image")
                        val ext = when {
                            page.url.contains(".png", true) -> "png"
                            page.url.contains(".webp", true) -> "webp"
                            else -> "jpg"
                        }
                        File(taskDir, "${idx.toString().padStart(4, '0')}.$ext").writeBytes(bytes)
                    }
                    completed++
                    updateTask(initial.copy(completedPages = completed, status = DownloadStatus.RUNNING))
                }
                updateTask(initial.copy(completedPages = completed, status = DownloadStatus.COMPLETED))
            } catch (t: Throwable) {
                updateTask(
                    initial.copy(
                        completedPages = completed,
                        status = DownloadStatus.FAILED,
                        errorMessage = t.message,
                    ),
                )
            }
        }
    }

    private suspend fun updateTask(item: DownloadTaskItem) {
        val cur = _downloads.value.tasks.filterNot { it.taskId == item.taskId }
        val next = DownloadsDocument(tasks = listOf(item) + cur)
        _downloads.value = next
        downloadsStore.save(next)
    }

    suspend fun removeDownloadTask(taskId: String) {
        val target = _downloads.value.tasks.firstOrNull { it.taskId == taskId }
        if (target != null && target.localDir.isNotBlank()) {
            withContext(Dispatchers.IO) { File(target.localDir).deleteRecursively() }
        }
        val next = DownloadsDocument(tasks = _downloads.value.tasks.filterNot { it.taskId == taskId })
        _downloads.value = next
        downloadsStore.save(next)
    }

    fun getStorageSummary(): Map<String, Long> {
        fun dirSize(f: File): Long {
            if (!f.exists()) return 0L
            if (f.isFile) return f.length()
            return f.listFiles()?.sumOf { dirSize(it) } ?: 0L
        }
        return mapOf(
            "imageCache" to dirSize(context.cacheDir),
            "downloads" to dirSize(downloadsDir),
            "backups" to dirSize(backupService.backupsDir),
            "data" to dirSize(dataDir),
        )
    }

    suspend fun clearImageCache() = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }

    suspend fun clearSourceCookies(key: String) {
        httpService.cookieJar.clear(key, null)
    }
}
