package com.hentaipark.hentai_park.miuix.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

@Serializable
data class SourceIndexEntry(
    val key: String,
    val name: String,
    val version: String = "0.0.1",
    val minAppVersion: String = "0.1.0",
    val type: String = "comic",
    val category: String = "other",
    val file: String = "",
    val description: String = "",
    val metadataOnly: Boolean = false,
    val reverseSearchCategory: String? = null,
)

@Serializable
data class SourceIndexFile(
    val name: String = "",
    val apiVersion: Int = 2,
    val sources: List<SourceIndexEntry> = emptyList(),
)

@Serializable
data class FeedDef(
    val key: String,
    val name: String,
    val subtitle: String? = null,
)

@Serializable
data class RankingDef(
    val key: String,
    val name: String,
)

@Serializable
data class OptionChoice(
    val value: String,
    val label: String,
)

@Serializable
data class FilterDef(
    val key: String,
    val name: String,
    val type: String = "select",
    val defaultValue: String? = null,
    val options: List<OptionChoice> = emptyList(),
)

@Serializable
data class SourceCapabilities(
    val search: Boolean = false,
    val detail: Boolean = false,
    val chapter: Boolean = false,
    val videos: Boolean = false,
    val webVideo: Boolean = false,
    val textChapter: Boolean = false,
    val comments: Boolean = false,
    val related: Boolean = false,
    val thumbnails: Boolean = false,
    val searchSuggestions: Boolean = false,
    val rankings: Boolean = false,
    val random: Boolean = false,
    val interaction: Boolean = false,
    val subscription: Boolean = false,
)

@Serializable
data class SourceManifest(
    val key: String,
    val name: String,
    val version: String = "0.0.1",
    val type: String = "comic",
    val category: String = "other",
    val color: String? = null,
    val description: String = "",
    val homepage: String? = null,
    val domains: List<String> = emptyList(),
    val language: String? = null,
    val defaultFeed: String? = null,
    val feeds: List<FeedDef> = emptyList(),
    val rankings: List<RankingDef> = emptyList(),
    val searchHint: String? = null,
    val searchFilters: List<FilterDef> = emptyList(),
    val capabilities: SourceCapabilities = SourceCapabilities(),
    val imageHeaders: Map<String, String> = emptyMap(),
    val metadataOnly: Boolean = false,
)

@Serializable
data class WorkItem(
    val sourceKey: String = "",
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val cover: String? = null,
    val coverAspect: Double = 0.72,
    val pages: Int? = null,
    val likes: Int? = null,
    val views: Int? = null,
    val language: String? = null,
    val category: String? = null,
    val badge: String? = null,
    val duration: String? = null,
    val uploaded: String? = null,
    val authors: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val mediaKind: String? = null,
    val imageHeaders: Map<String, String> = emptyMap(),
) {
    val compositeId: String get() = "$sourceKey::$id"
}

@Serializable
data class TagRef(
    val name: String,
    val keyword: String = name,
    val count: String? = null,
    val searchTerm: String? = null,
    val filters: JsonObject? = null,
)

@Serializable
data class TagGroup(
    val namespace: String = "",
    val label: String = "",
    val tags: List<TagRef> = emptyList(),
)

@Serializable
data class ChapterItem(
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val uploaded: String? = null,
    val duration: String? = null,
)

@Serializable
data class AuthorSearchSpec(
    val keyword: String = "",
    val filters: JsonObject? = null,
    val url: String? = null,
)

@Serializable
data class WorkDetail(
    val sourceKey: String = "",
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val cover: String? = null,
    val coverAspect: Double = 0.72,
    val url: String? = null,
    val description: String? = null,
    val category: String? = null,
    val language: String? = null,
    val pages: Int? = null,
    val likes: Int? = null,
    val views: Int? = null,
    val uploaded: String? = null,
    val size: String? = null,
    val uploader: String? = null,
    val duration: String? = null,
    val badge: String? = null,
    val authors: List<String> = emptyList(),
    val authorSearch: AuthorSearchSpec? = null,
    val tagGroups: List<TagGroup> = emptyList(),
    val chapters: List<ChapterItem> = emptyList(),
    val singleChapterId: String? = null,
    val thumbnails: List<String> = emptyList(),
    val related: List<WorkItem> = emptyList(),
    val commentsCount: Int? = null,
    val imageHeaders: Map<String, String> = emptyMap(),
)

@Serializable
data class PageImage(
    val url: String,
    val fallbacks: List<String> = emptyList(),
    val headers: Map<String, String> = emptyMap(),
    val width: Int? = null,
    val height: Int? = null,
)

@Serializable
data class WorkPage(
    val items: List<WorkItem> = emptyList(),
    val page: Int = 1,
    val totalPages: Int? = null,
    val hasNext: Boolean = false,
    val cursor: String? = null,
)

@Serializable
data class CommentItem(
    val id: String = "",
    val author: String = "",
    val avatar: String? = null,
    val content: String = "",
    val time: String? = null,
    val likes: Int? = null,
)

@Serializable
data class VideoSourceItem(
    val quality: String = "",
    val label: String = "",
    val url: String = "",
    val format: String? = null,
    val headers: Map<String, String> = emptyMap(),
    val preferred: Boolean = false,
)

@Serializable
data class FavoriteWork(
    val sourceKey: String,
    val id: String,
    val title: String,
    val subtitle: String? = null,
    val cover: String? = null,
    val coverAspect: Double = 0.72,
    val categoryId: String = "default",
    val addedAt: Long = System.currentTimeMillis(),
    val lastReadChapterId: String? = null,
    val lastReadChapterTitle: String? = null,
    val lastReadPage: Int = 0,
    val unreadCount: Int = 0,
    val downloaded: Boolean = false,
    val authors: List<String> = emptyList(),
    val mediaKind: String? = null,
) {
    val compositeId: String get() = "$sourceKey::$id"
}

@Serializable
data class FavoriteCategory(
    val id: String,
    val name: String,
    val sortOrder: Int = 0,
)

@Serializable
data class AuthorFavorite(
    val sourceKey: String,
    val authorId: String,
    val displayName: String,
    val keyword: String,
    val filters: JsonObject,
    val addedAt: Long = System.currentTimeMillis(),
) {
    val identity: String get() = "$sourceKey::$authorId"

    companion object {
        fun fromDetail(detail: WorkDetail): AuthorFavorite? {
            if (detail.authors.size != 1) return null
            val displayName = detail.authors.first().trim()
            val search = detail.authorSearch ?: return null
            if (!search.url.isNullOrBlank()) return null
            val keyword = search.keyword.trim()
            val filters = search.filters ?: return null
            val rawId = filters["authorId"]?.toString()?.trim('"')?.trim() ?: ""
            if (displayName.isEmpty() || keyword.isEmpty() || rawId.isEmpty() || detail.sourceKey.isEmpty()) {
                return null
            }
            return AuthorFavorite(
                sourceKey = detail.sourceKey,
                authorId = rawId,
                displayName = displayName,
                keyword = keyword,
                filters = filters,
            )
        }
    }
}

@Serializable
data class HistoryRecord(
    val sourceKey: String,
    val id: String,
    val title: String,
    val cover: String? = null,
    val coverAspect: Double = 0.72,
    val chapterId: String? = null,
    val chapterTitle: String? = null,
    val page: Int = 0,
    val totalPages: Int = 0,
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val compositeId: String get() = "$sourceKey::$id"
}

@Serializable
data class DownloadTaskItem(
    val taskId: String,
    val sourceKey: String,
    val workId: String,
    val title: String,
    val cover: String? = null,
    val chapterId: String? = null,
    val chapterTitle: String? = null,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val completedPages: Int = 0,
    val totalPages: Int = 0,
    val errorMessage: String? = null,
    val localDir: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)

@Serializable
enum class DownloadStatus {
    QUEUED,
    RUNNING,
    PAUSED,
    COMPLETED,
    FAILED,
}

@Serializable
data class LibraryDocument(
    val version: Int = 1,
    val categories: List<FavoriteCategory> = listOf(FavoriteCategory("default", "默认收藏", 0)),
    val works: List<FavoriteWork> = emptyList(),
)

@Serializable
data class AuthorFavoritesDocument(
    val version: Int = 1,
    val authors: List<AuthorFavorite> = emptyList(),
)

@Serializable
data class HistoryDocument(
    val version: Int = 1,
    val records: List<HistoryRecord> = emptyList(),
)

@Serializable
data class DownloadsDocument(
    val version: Int = 1,
    val tasks: List<DownloadTaskItem> = emptyList(),
)

@Serializable
data class AppSettingsData(
    val themeMode: Int = 0, // 0=System, 1=Light, 2=Dark
    val useMonet: Boolean = false,
    val accentColorIndex: Int = 0, // 0=Terracotta 0xFFC96442
    val useGlassEffect: Boolean = true,
    val pureBlackDark: Boolean = false,
    val language: String = "zh-Hans",
    val adultConfirmed: Boolean = false,
    val onboarded: Boolean = false,
    val incognito: Boolean = false,
    val blurCovers: Boolean = false,
    val secureScreen: Boolean = false,
    val appLock: Boolean = false,
    val readerMode: Int = 0, // 0=Vertical, 1=PagedLTR, 2=PagedRTL
    val keepScreenOn: Boolean = true,
    val volumeKeyPaging: Boolean = true,
    val tapToPage: Boolean = true,
    val preloadPages: Int = 4,
    val dataSavingMode: String = "off",
    val proxy: String = "",
    val imageConcurrency: Int = 6,
    val downloadWifiOnly: Boolean = false,
    val askCategoryOnFavorite: Boolean = false,
    val libraryDisplayGrid: Boolean = true,
    val homeDimension: String = "all", // all, twoD, threeD
    val homeMedia: String = "all", // all, image, video, voice, other
    val enabledSources: List<String> = listOf("nhentai", "pixiv", "jm", "ehentai", "wnacg", "hanime1", "missav", "hentaiasmr", "danbooru"),
    val blockedTags: List<String> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val jsonExtras: Map<String, JsonElement> = emptyMap(),
)

enum class AccentPreset(val label: String, val colorLong: Long) {
    TERRACOTTA("陶土", 0xFFC96442),
    AMBER("琥珀", 0xFFB8862F),
    MOSS("青苔", 0xFF5F8A62),
    INDIGO("靛蓝", 0xFF4F6FB8),
    PLUM("梅紫", 0xFF8A5C9E),
    SAKURA("樱粉", 0xFFC25878),
}
