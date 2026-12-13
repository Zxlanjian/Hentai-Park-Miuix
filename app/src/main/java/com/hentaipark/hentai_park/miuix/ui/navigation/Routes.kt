package com.hentaipark.hentai_park.miuix.ui.navigation

import kotlinx.serialization.Serializable
import top.yukonga.miuix.kmp.nav.core.NavKey

@Serializable
sealed interface Route : NavKey {
    @Serializable
    data object Shell : Route

    @Serializable
    data class Detail(val sourceKey: String, val workId: String) : Route

    @Serializable
    data class Reader(
        val sourceKey: String,
        val workId: String,
        val chapterId: String? = null,
        val title: String = "",
    ) : Route

    @Serializable
    data class SourceBrowse(val sourceKey: String) : Route

    @Serializable
    data class Voice(
        val sourceKey: String,
        val workId: String,
        val title: String = "",
    ) : Route

    data class Video(
        val sourceKey: String,
        val workId: String,
        val title: String = "",
    ) : Route

    @Serializable
    data class Novel(
        val sourceKey: String,
        val workId: String,
        val chapterId: String? = null,
        val title: String = "",
    ) : Route

    @Serializable
    data class Search(
        val sourceKey: String? = null,
        val initialKeyword: String = "",
        val filtersJson: String? = null,
    ) : Route

    @Serializable
    data object Rankings : Route

    @Serializable
    data object Sites : Route

    @Serializable
    data object History : Route

    @Serializable
    data class SettingsDetail(val section: String) : Route

    @Serializable
    data object CategoryManage : Route

    @Serializable
    data object DomainOrder : Route

    @Serializable
    data class SourceSettings(val sourceKey: String) : Route

    @Serializable
    data class WebVerify(
        val sourceKey: String,
        val url: String,
        val isLogin: Boolean = true,
    ) : Route

    @Serializable
    data object Blocklist : Route

    @Serializable
    data object Subscriptions : Route

    @Serializable
    data object Storage : Route

    @Serializable
    data object Backup : Route

    @Serializable
    data object Logs : Route

    @Serializable
    data object Dictionary : Route

    @Serializable
    data object Tavern : Route

    @Serializable
    data class TavernChat(val characterId: String, val title: String = "") : Route

    data class ReverseSearch(val unused: Unit = Unit) : Route

    data class AuthorWorks(
        val sourceKey: String,
        val author: String,
        val keyword: String = "",
        val filtersJson: String? = null,
    ) : Route

    data class Playlist(
        val sourceKey: String,
        val ids: List<String>,
        val startIndex: Int = 0,
        val title: String = "",
    ) : Route
}

enum class MainTab(val title: String) {
    DISCOVER("发现"),
    SHELF("收藏"),
    DOWNLOADS("下载"),
    ME("我的"),
}

