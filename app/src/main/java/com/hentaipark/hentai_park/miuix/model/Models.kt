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
    val sha256: String? = null,
    val url: String? = null,
)

@Serializable
data class SourceIndexFile(
    val name: String = "",
    val apiVersion: Int = 2,
    val sources: List<SourceIndexEntry> = emptyList(),
)

enum class SourceCategory(
    val key: String,
    val label: String,
    val dimension: String?, // "twoD", "threeD", or null (shown in both)
    val media: String,      // "image", "video", "voice", "other"
) {
    FEED("feed", "吃瓜", null, "other"),
    GALLERY("gallery", "三次元美图", "threeD", "image"),
    ILLUSTRATION("illustration", "二次元美图", "twoD", "image"),
    DOUJIN("doujin", "本子", "twoD", "image"),
    ANIME("anime", "里番", "twoD", "video"),
    JAV("jav", "JAV", "threeD", "video"),
    ADULT("adult", "成人视频", "threeD", "video"),
    SHORTVIDEO("shortvideo", "短视频", "threeD", "video"),
    AI_DRAMA("aiDrama", "AI短剧", "threeD", "video"),
    RECORDING("recording", "录播", "threeD", "video"),
    LIVE("live", "直播", "threeD", "video"),
    ASMR("asmr", "音声", null, "voice"),
    NOVEL("novel", "小说", "threeD", "other"),
    TAVERN("tavern", "酒馆", null, "other"),
    ONLINE_GAME("onlineGame", "在线游戏", null, "other"),
    GAME("game", "游戏资源", "twoD", "other"),
    OTHER("other", "创作社区", null, "other");

    companion object {
        val defaultOrderKeys: List<String> = entries.map { it.key }
        fun byKey(key: String): SourceCategory = entries.firstOrNull { it.key == key } ?: OTHER
    }
}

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

class SourceCallException(val code: String, message: String, val url: String? = null) :
    IllegalStateException("[$code] $message") {
    val confirmationUrl: String?
        get() = url?.takeIf { code == "CONFIRM_REQUIRED" &&
            (it.startsWith("https://", true) || it.startsWith("http://", true)) }
}

@Serializable
data class FilterDef(
    val key: String,
    val name: String,
    val type: String = "select",
    val defaultValue: String? = null,
    val defaultJson: JsonElement? = null,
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
    val liveChat: Boolean = false,
    val gameResources: Boolean = false,
    val resolveGameResource: Boolean = false,
    val reverseSearch: Boolean = false,
)

@Serializable
data class SourceSettingDef(
    val key: String,
    val type: String = "text", // switch, select, text, password
    val label: String = "",
    val defaultValue: String? = null,
    val options: List<OptionChoice> = emptyList(),
)

@Serializable
data class AccountFieldDef(
    val key: String,
    val label: String = "",
    val hint: String? = null,
    val secret: Boolean = false,
    val optional: Boolean = false,
)

@Serializable
data class AccountDef(
    val type: String = "cookies", // cookies, password, session
    val title: String? = null,
    val hint: String? = null,
    val loginUrl: String? = null,
    val loginDomains: List<String> = emptyList(),
    val cookieUrl: String? = null,
    val requiredCookies: List<String> = emptyList(),
    val localStorageKeys: List<String> = emptyList(),
    val fields: List<AccountFieldDef> = emptyList(),
    val required: Boolean = false,
)

@Serializable
data class AccountStatus(
    val loggedIn: Boolean = false,
    val configured: Boolean = false,
    val name: String = "",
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
    val settings: List<SourceSettingDef> = emptyList(),
    val account: AccountDef? = null,
    val capabilities: SourceCapabilities = SourceCapabilities(),
    val imageHeaders: Map<String, String> = emptyMap(),
    val metadataOnly: Boolean = false,
)

@Serializable
data class InstalledPluginRecord(
    val key: String,
    val name: String,
    val version: String,
    val type: String,
    val category: String,
    val description: String = "",
    val origin: String = "builtin", // builtin, official, url
    val sourceUrl: String? = null,
    val sha256: String? = null,
    val enabled: Boolean = true,
    val order: Int = 0,
    val file: String = "",
    val metadataOnly: Boolean = false,
    val reverseSearchCategory: String? = null,
)

@Serializable
data class SourceUpdateCandidate(
    val key: String,
    val name: String,
    val currentVersion: String,
    val newVersion: String,
    val minAppVersion: String,
    val downloadUrl: String,
    val sha256: String,
    val channel: String,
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
    val type: String = "comic",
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
    val voiceRoot: VoiceNodeEntry? = null,
)

@Serializable
data class VoiceNodeEntry(
    val id: String,
    val name: String = "",
    val type: String = "directory",
    val subtitleIds: List<String> = emptyList(),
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
data class MagnetResource(
    val title: String = "",
    val size: String? = null,
    val magnet: String? = null,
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
data class SubscriptionItem(
    val sourceKey: String,
    val target: String,
    val label: String,
    val dimension: String = "posts",
    val enabled: Boolean = true,
    val notify: Boolean = true,
    val seenIds: List<String> = emptyList(),
    val lastChecked: Long = 0L,
)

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
data class SubscriptionsDocument(
    val version: Int = 1,
    val items: List<SubscriptionItem> = emptyList(),
)

@Serializable
data class BlockPresetState(
    val on: Boolean = false,
    val title: Boolean = false,
    val strong: Boolean = false,
)

@Serializable
data class BackupFileInfo(
    val name: String,
    val path: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val origin: String,
)

@Serializable
data class AppSettingsData(
    // 外观
    val themeMode: Int = 1, // 0=跟随, 1=浅色(白色), 2=深色
    val useMonet: Boolean = false,
    val accentColorIndex: Int = 0, // 0=陶土 0xFFC96442
    val useGlassEffect: Boolean = true,
    val pureBlackDark: Boolean = false,
    val language: String = "", // ""=跟随系统, zh-Hans, zh-Hant, ja, ko, en, es, ru, ar
    val homeCategories: List<String> = emptyList(), // 空列表=全部发现分类
    val gridColumns: Int = 0, // 0=自动, 2, 3, 4
    val refreshRate: Int = 0, // 0=自动最高刷新率
    val domainOrder: List<String> = SourceCategory.defaultOrderKeys,

    // 阅读与短视频
    val readerMode: Int = 0, // 0=条漫纵向, 1=LTR翻页, 2=RTL日漫翻页
    val keepScreenOn: Boolean = true,
    val dictionaryWords: List<String> = emptyList(),
    val novelFontSize: Int = 18,
    val novelLineHeight: Float = 1.8f,
    val volumeKeyPaging: Boolean = true,
    val tapToPage: Boolean = true,
    val preloadPages: Int = 4,
    val shortVideoPreloadCount: Int = 2,
    val shortVideoRetainedCount: Int = 2,

    // 书架与下载
    val libraryUpdateHours: Int = 0, // 0, 6, 12, 24, 48, 168
    val updateOnlyMultiChapter: Boolean = true,
    val updateSkipUnread: Boolean = false,
    val updateSkipNotStarted: Boolean = false,
    val askCategoryOnFavorite: Boolean = false,
    val libraryDisplayGrid: Boolean = true,
    val downloadWifiOnly: Boolean = false,
    val autoDownloadNew: Boolean = false,
    val deleteAfterRead: Boolean = false,
    val pdfPagesPerFile: Int = 0,
    val downloadSiteConcurrency: Int = 3,
    val downloadTaskConcurrency: Int = 1,
    val downloadConcurrency: Int = 3,

    // 搜索与翻译
    val autoTranslateContent: Boolean = false,
    val translateEngine: String = "google",
    val translateTargets: List<String> = listOf("zh-CN", "zh-TW", "ja", "ko", "en", "es", "ru", "ar"),
    val tagDownloadReminders: Boolean = true,

    // 网络
    val dataSavingMode: String = "off", // off, standard, super
    val proxy: String = "",
    val imageConcurrency: Int = 6,

    // 隐私与安全
    val adultConfirmed: Boolean = false,
    val onboarded: Boolean = false,
    val incognito: Boolean = false,
    val blurCovers: Boolean = false,
    val secureScreen: Boolean = false,
    val appLock: Boolean = false,
    val appLockAfter: Int = 0, // 0=立即, 60, 300, 900

    // 订阅与通知
    val subscriptionUpdateHours: Int = 6,
    val subscriptionNotifications: Boolean = false,
    val subscriptionNotificationPreview: Boolean = false,
    val lastSubscriptionCheck: Long = 0L,

    // 内容过滤
    val blockedTags: List<String> = emptyList(),
    val blockedWorks: Map<String, String> = emptyMap(),
    val blockedAuthors: Map<String, String> = emptyMap(),
    val blockPresets: Map<String, BlockPresetState> = emptyMap(),

    // 酒馆（AI 角色扮演）
    val tavernBaseUrl: String = "https://api.openai.com/v1",
    val tavernApiKey: String = "",
    val tavernModel: String = "gpt-4o-mini",

    // 站点、更新与备份
    val homeDimension: String = "all", // all, twoD, threeD
    val homeMedia: String = "all",     // all, image, video, voice, other
    val enabledSources: List<String> = listOf("nhentai", "pixiv", "jm", "ehentai", "wnacg", "danbooru", "hanime1", "missav", "hentaiasmr"),
    val disabledOfficialSources: List<String> = emptyList(),
    val autoSourceUpdates: Boolean = true,
    val autoAppUpdates: Boolean = true,
    val lastNotifiedAppVersion: String = "",
    val lastSourceUpdate: Long = 0L,
    val autoBackupHours: Int = 24, // 0, 12, 24, 72, 168
    val autoBackupKeep: Int = 3,   // 1, 2, 3, 5, 10
    val lastAutoBackup: Long = 0L,
    val debugLogging: Boolean = false,
    val persistentLogging: Boolean = false,
    val logRedacted: Boolean = true,
    val searchHistory: List<String> = emptyList(),
    // 图片反搜历史：filesDir/reverse_history 下的文件名，新的在前
    val reverseHistory: List<String> = emptyList(),

    /** 作者连播进度：键为 `sourceKey|作者`，值为上次播放到的作品序号。 */
    val playlistProgress: Map<String, Int> = emptyMap(),

    /** 用户通过 SAF 选定的导出目录（下载目录自定义），为空时只用内部目录。 */
    val downloadDirectory: String? = null,
    val sourceSettings: Map<String, Map<String, String>> = emptyMap(),
)

enum class AccentPreset(val label: String, val colorLong: Long) {
    TERRACOTTA("陶土", 0xFFC96442),
    AMBER("琥珀", 0xFFB8862F),
    MOSS("青苔", 0xFF5F8A62),
    INDIGO("靛蓝", 0xFF4F6FB8),
    PLUM("梅紫", 0xFF8A5C9E),
    SAKURA("樱粉", 0xFFC25878),
}



