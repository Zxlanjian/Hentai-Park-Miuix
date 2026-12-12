package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.add
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.SourceIndexEntry
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkCoverImage
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkCoverTile
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.Filter
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.TopDownloads
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

private data class ShelfState(
    val loading: Boolean = false,
    val items: List<WorkItem> = emptyList(),
    val error: String? = null,
)

private val twoDCategories = setOf("doujin", "anime", "illustration", "game", "other")
private val threeDCategories = setOf("gallery", "aiDrama", "jav", "adult", "shortvideo", "recording", "live", "novel")

@Composable
fun HomeScreen(
    container: AppContainer,
    shellBottomPadding: PaddingValues,
    onOpenSearch: () -> Unit,
    onOpenRankings: () -> Unit,
    onOpenSites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allSources by container.sourceIndex.collectAsState()
    val historyDoc by container.history.collectAsState()

    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    var isRefreshing by remember { mutableStateOf(false) }
    val shelfStates = remember { mutableStateMapOf<String, ShelfState>() }

    val visibleSources = remember(allSources, settings.enabledSources, settings.homeDimension, settings.homeMedia) {
        allSources.filter { src ->
            if (src.metadataOnly) return@filter false
            if (settings.enabledSources.isNotEmpty() && src.key !in settings.enabledSources) return@filter false
            val dimOk = when (settings.homeDimension) {
                "twoD" -> src.category in twoDCategories
                "threeD" -> src.category in threeDCategories
                else -> true
            }
            val mediaOk = when (settings.homeMedia) {
                "image" -> src.type == "comic"
                "video" -> src.type == "video"
                "voice" -> src.type == "voice"
                "other" -> src.type !in listOf("comic", "video", "voice")
                else -> true
            }
            dimOk && mediaOk
        }.take(6)
    }

    fun loadShelf(entry: SourceIndexEntry, force: Boolean = false) {
        val current = shelfStates[entry.key]
        if (!force && (current?.loading == true || current?.items?.isNotEmpty() == true)) return
        shelfStates[entry.key] = ShelfState(loading = true)
        scope.launch {
            runCatching {
                container.jsEngine.loadFeed(entry.key, entry.file, null, 1)
            }.onSuccess { page ->
                shelfStates[entry.key] = ShelfState(loading = false, items = page.items.take(12))
            }.onFailure { err ->
                shelfStates[entry.key] = ShelfState(loading = false, error = err.message ?: "加载失败")
            }
        }
    }

    LaunchedEffect(visibleSources) {
        visibleSources.forEach { loadShelf(it) }
    }

    val domains = listOf(
        "all" to "全部",
        "twoD" to "二次元",
        "threeD" to "三次元",
    )
    val mediaFilters = listOf(
        "all" to "全媒体",
        "image" to "图文",
        "video" to "视频",
        "voice" to "音声",
    )

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "发现",
                largeTitle = "Hentai Park",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                actions = {
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.TopDownloads,
                        contentDescription = "排行榜",
                        onClick = onOpenRankings,
                        glassContext = glassActive,
                    )
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Search,
                        contentDescription = "聚合搜索",
                        onClick = onOpenSearch,
                        glassContext = glassActive,
                    )
                },
            )
        },
        popupHost = {},
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val bottomPad = shellBottomPadding.calculateBottomPadding()
        val combinedPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = bottomPad + 16.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            PullToRefresh(
                isRefreshing = isRefreshing,
                onRefresh = {
                    isRefreshing = true
                    scope.launch {
                        visibleSources.forEach { loadShelf(it, force = true) }
                        isRefreshing = false
                    }
                },
                contentPadding = combinedPadding,
            ) {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(combinedPadding)
                        .scrollEndHaptic()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = combinedPadding,
                    overscrollEffect = null,
                ) {
                    // Search Pill Card
                    item(key = "search_entry") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            onClick = onOpenSearch,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Text(
                                    text = "聚合搜索全部站点、标签、作者或直链 ID…",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Dimension + Media Pills
                    item(key = "dimension_filters") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 12.dp),
                        ) {
                            items(domains, key = { "dim_${it.first}" }) { (key, label) ->
                                ParkTagPill(
                                    text = label,
                                    selected = settings.homeDimension == key,
                                    onClick = {
                                        scope.launch {
                                            container.updateSettings { it.copy(homeDimension = key) }
                                        }
                                    },
                                )
                            }
                            items(mediaFilters, key = { "media_${it.first}" }) { (key, label) ->
                                ParkTagPill(
                                    text = label,
                                    selected = settings.homeMedia == key,
                                    onClick = {
                                        scope.launch {
                                            container.updateSettings { it.copy(homeMedia = key) }
                                        }
                                    },
                                )
                            }
                        }
                    }

                    // Continue Watching / History Row
                    if (historyDoc.records.isNotEmpty() && settings.dataSavingMode == "off") {
                        item(key = "history_header") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "继续阅读",
                                    style = MiuixTheme.textStyles.subtitle,
                                    color = MiuixTheme.colorScheme.onBackground,
                                )
                                TextButton(
                                    text = "全部 (${historyDoc.records.size})",
                                    onClick = onOpenHistory,
                                )
                            }
                        }
                        item(key = "history_row") {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.padding(bottom = 12.dp),
                            ) {
                                items(historyDoc.records.take(10), key = { it.compositeId }) { rec ->
                                    Column(
                                        modifier = Modifier
                                            .width(96.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { onOpenDetail(rec.sourceKey, rec.id) },
                                    ) {
                                        ParkCoverImage(
                                            url = rec.cover,
                                            blurred = settings.blurCovers,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(128.dp)
                                                .clip(RoundedCornerShape(10.dp)),
                                        )
                                        Spacer(Modifier.height(4.dp))
                                        Text(
                                            text = rec.title,
                                            style = MiuixTheme.textStyles.footnote1,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // All Sites Shortcut Card
                    item(key = "sites_directory") {
                        SmallTitle(text = "站点目录 (${allSources.size})")
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                            insideMargin = PaddingValues(14.dp),
                            onClick = onOpenSites,
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "浏览全部 ${allSources.size} 个源插件",
                                        style = MiuixTheme.textStyles.headline2,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                    Text(
                                        text = "已启用 ${settings.enabledSources.size} 个首页书架源 · 点击管理或直接进入",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                )
                            }
                        }
                    }

                    // Horizontal Feed Shelves per Enabled Source
                    items(visibleSources, key = { "shelf_${it.key}" }) { src ->
                        val st = shelfStates[src.key] ?: ShelfState()
                        Column(modifier = Modifier.padding(bottom = 16.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(
                                        text = src.name,
                                        style = MiuixTheme.textStyles.headline1,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MiuixTheme.colorScheme.onBackground,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    ParkTagPill(text = src.category)
                                }
                                TextButton(
                                    text = "进入",
                                    onClick = { onOpenSource(src.key) },
                                )
                            }

                            when {
                                st.loading && st.items.isEmpty() -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(160.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        InfiniteProgressIndicator()
                                    }
                                }
                                st.error != null && st.items.isEmpty() -> {
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp),
                                        insideMargin = PaddingValues(14.dp),
                                        onClick = { loadShelf(src, force = true) },
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        ) {
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Refresh),
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp),
                                            )
                                            Text(
                                                text = "加载失败（${st.error}）· 点击重试",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                    }
                                }
                                else -> {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 12.dp),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        items(st.items, key = { it.compositeId }) { item ->
                                            val tileWidth = if (item.coverAspect > 1.1) 186.dp else 112.dp
                                            WorkCoverTile(
                                                item = item,
                                                blurred = settings.blurCovers,
                                                width = tileWidth,
                                                onClick = { onOpenDetail(item.sourceKey, item.id) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
