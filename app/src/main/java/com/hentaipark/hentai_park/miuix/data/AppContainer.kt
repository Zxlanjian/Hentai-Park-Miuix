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
import com.hentaipark.hentai_park.miuix.model.LibraryDocument
import com.hentaipark.hentai_park.miuix.model.PageImage
import com.hentaipark.hentai_park.miuix.model.SourceIndexEntry
import com.hentaipark.hentai_park.miuix.model.SourceIndexFile
import com.hentaipark.hentai_park.miuix.model.WorkDetail
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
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

class AppContainer(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val dataDir = File(context.filesDir, "park_data").apply { mkdirs() }
    val downloadsDir = File(context.filesDir, "park_downloads").apply { mkdirs() }

    val httpService = HttpService()
    val jsEngine = JsSourceEngine(context, httpService)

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

    private val _sourceIndex = MutableStateFlow<List<SourceIndexEntry>>(emptyList())
    val sourceIndex: StateFlow<List<SourceIndexEntry>> = _sourceIndex.asStateFlow()

    suspend fun initialize() {
        val loadedSettings = settingsStore.load()
        _settings.value = loadedSettings
        httpService.updateProxy(loadedSettings.proxy)

        _library.value = libraryStore.load()
        _authorFavorites.value = authorFavStore.load()
        _history.value = historyStore.load()
        _downloads.value = downloadsStore.load()

        val indexText = runCatching {
            context.assets.open("sources/index.json").bufferedReader().use { it.readText() }
        }.getOrNull()
        if (!indexText.isNullOrBlank()) {
            runCatching {
                json.decodeFromString(SourceIndexFile.serializer(), indexText)
            }.onSuccess { parsed ->
                _sourceIndex.value = parsed.sources.filter { it.reverseSearchCategory == null }
            }
        }
    }

    fun findSource(key: String): SourceIndexEntry? = _sourceIndex.value.firstOrNull { it.key == key }

    suspend fun updateSettings(transform: (AppSettingsData) -> AppSettingsData) {
        val updated = transform(_settings.value)
        _settings.value = updated
        httpService.updateProxy(updated.proxy)
        settingsStore.save(updated)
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

    suspend fun removeFavorites(ids: Set<String>) {
        val next = _library.value.copy(
            works = _library.value.works.filterNot { it.compositeId in ids },
        )
        _library.value = next
        libraryStore.save(next)
    }

    suspend fun addCategory(name: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val doc = _library.value
        val cat = FavoriteCategory(
            id = "cat_${System.currentTimeMillis()}",
            name = trimmed,
            sortOrder = doc.categories.size,
        )
        val next = doc.copy(categories = doc.categories + cat)
        _library.value = next
        libraryStore.save(next)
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

    suspend fun clearImageCache() = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
    }
}
