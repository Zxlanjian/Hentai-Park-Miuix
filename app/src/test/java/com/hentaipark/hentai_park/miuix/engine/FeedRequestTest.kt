package com.hentaipark.hentai_park.miuix.engine

import com.hentaipark.hentai_park.miuix.model.FeedDef
import com.hentaipark.hentai_park.miuix.model.FilterDef
import com.hentaipark.hentai_park.miuix.model.OptionChoice
import com.hentaipark.hentai_park.miuix.model.SourceManifest
import com.hentaipark.hentai_park.miuix.model.SourceSettingDef
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class FeedRequestTest {
    private val genre = SourceSettingDef(
        key = "genre", type = "select", defaultValue = "全部",
        options = listOf("全部", "3DCG").map { OptionChoice(it, it) },
    )
    private val quality = SourceSettingDef("quality", "select", defaultValue = "1080")
    private val site = SourceManifest(
        key = "hanime1", name = "Hanime1", settings = listOf(genre, quality),
        feeds = listOf(
            FeedDef("category", "分类", options = listOf(FilterDef("genre", "类型", defaultJson = JsonPrimitive("全部")))),
            FeedDef("ranking", "排行榜", options = listOf(FilterDef("period", "周期", defaultJson = JsonPrimitive("本週排行")))),
            FeedDef("latest", "最新上市"), FeedDef("uploads", "最新上传"),
        ),
    )

    @Test
    fun movesOnlyTheSupportedGenreAndPreservesSavedChoices() {
        assertEquals(genre, site.browseGenre)
        assertEquals(listOf(quality), site.pluginSettings)
        assertEquals("全部", site.selectedGenre(null)?.value)
        assertEquals("全部", site.selectedGenre("removed")?.value)
        assertEquals("3DCG", site.selectedGenre("3DCG")?.value)
        val other = site.copy(key = "other")
        assertNull(other.browseGenre)
        assertEquals(other.settings, other.pluginSettings)
        assertEquals(JsonPrimitive("全部"), other.feedRequest("category", 1, null, "3DCG", false).getValue("options").jsonObject["genre"])
    }

    @Test
    fun allFeedsKeepTheGenreAndRankingPeriodAcrossPages() {
        for (feed in site.feeds) {
            for (page in 1..2) {
                val options = site.feedRequest(feed.key, page, null, "3DCG", false).getValue("options").jsonObject
                assertEquals(JsonPrimitive("3DCG"), options["genre"])
                if (feed.key == "ranking") assertEquals(JsonPrimitive("本週排行"), options["period"])
            }
        }
    }

    @Test
    fun refreshStartsAtPageOneWithoutAStaleCursorAndDoesNotAffectPagination() {
        val refresh = site.feedRequest("latest", 1, "stale", "全部", true)
        assertEquals(JsonPrimitive(1), refresh["page"])
        assertEquals(JsonPrimitive(true), refresh["forceRefresh"])
        assertFalse("cursor" in refresh)
        val next = site.feedRequest("latest", 2, "next", "全部", true)
        assertEquals(JsonPrimitive("next"), next["cursor"])
        assertFalse("forceRefresh" in next)
        assertFalse("forceRefresh" in site.feedRequest("latest", 1, null, null, false))
    }
}
