package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.InstalledPluginRecord
import com.hentaipark.hentai_park.miuix.model.SourceCategory
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkInlineAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkCoverTile
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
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
    val error: Throwable? = null,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(
    container: AppContainer,
    accountRevision: Int = 0,
    onOpenVerify: (String, String) -> Unit,
    shellBottomPadding: PaddingValues,
    onOpenSearch: () -> Unit,
    onOpenRankings: () -> Unit,
    onOpenSites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allPlugins by container.plugins.collectAsState()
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
    var selectedDomainKey by remember { mutableStateOf<String?>(null) } // null = 全部
    val expandedDomains = remember { mutableStateMapOf<String, Boolean>() }
    val shelfStates = remember { mutableStateMapOf<String, ShelfState>() }
    val shelfJobs = remember { mutableMapOf<String, Job>() }

    // 与原版 ContentDimension.includes + ContentMedia.includes 保持完全一致
    // 关键修复：Pixiv(category="other") 属于 dimension=null, media="other"，无论选二次元/三次元/全部都应保留
    fun categoryMatchesFilters(cat: SourceCategory): Boolean {
        val dimOk = when (settings.homeDimension) {
            "twoD" -> cat.dimension == null || cat.dimension == "twoD"
            "threeD" -> cat.dimension == null || cat.dimension == "threeD"
            else -> true
        }
        val mediaOk = when (settings.homeMedia) {
            "all" -> true
            else -> cat.media == settings.homeMedia
        }
        val interestingOk = settings.homeCategories.isEmpty() || cat.key in settings.homeCategories
        return dimOk && mediaOk && interestingOk
    }

    val browsablePlugins = remember(allPlugins, settings.enabledSources, settings.homeDimension, settings.homeMedia, settings.homeCategories) {
        allPlugins.filter { p ->
            if (p.metadataOnly || p.reverseSearchCategory != null) return@filter false
            if (!p.enabled && p.key !in settings.enabledSources) return@filter false
            val cat = SourceCategory.byKey(p.category)
            categoryMatchesFilters(cat)
        }
    }

    val orderedDomains = remember(settings.domainOrder, browsablePlugins) {
        val byCat = browsablePlugins.groupBy { it.category }
        val baseOrder = settings.domainOrder + SourceCategory.defaultOrderKeys.filterNot { it in settings.domainOrder }
        baseOrder.mapNotNull { key ->
            val list = byCat[key]
            if (list.isNullOrEmpty()) null else SourceCategory.byKey(key) to list
        }
    }

    val displayedPlugins = if (selectedDomainKey == null) {
        orderedDomains.flatMap { (cat, list) ->
            if (expandedDomains[cat.key] == true) list else list.take(1)
        }
    } else {
        orderedDomains.firstOrNull { it.first.key == selectedDomainKey }?.second.orEmpty()
    }

    fun loadShelf(entry: InstalledPluginRecord, force: Boolean = false): Job? {
        if (settings.dataSavingMode != "off") return null
        val current = shelfStates[entry.key]
        if (!force && (current?.loading == true || current?.items?.isNotEmpty() == true)) return null
        shelfJobs[entry.key]?.cancel()
        shelfStates[entry.key] = ShelfState(loading = true)
        val job = scope.launch {
            runCatching {
                container.jsEngine.loadFeed(
                    entry.key,
                    entry.file.ifBlank { "${entry.key}.js" },
                    null,
                    1,
                    forceRefresh = force,
                )
            }.onSuccess { page ->
                shelfStates[entry.key] = ShelfState(loading = false, items = page.items.take(12))
            }.onFailure { err ->
                if (err is CancellationException) throw err
                shelfStates[entry.key] = ShelfState(loading = false, error = err)
            }
        }
        shelfJobs[entry.key] = job
        return job
    }

    LaunchedEffect(displayedPlugins, settings.dataSavingMode, accountRevision) {
        displayedPlugins.forEach { loadShelf(it, force = accountRevision > 0) }
    }

    val domains = listOf("all" to "全部", "twoD" to "二次元", "threeD" to "三次元")
    val mediaFilters = listOf("all" to "全媒体", "image" to "图片", "video" to "视频", "voice" to "音声", "other" to "社区/其他")

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "发现",
                largeTitle = "Hentai Park",
                expandable = false,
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
            top = innerPadding.calculateTopPadding() + 6.dp,
            bottom = bottomPad + 20.dp,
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
                        try {
                            displayedPlugins.mapNotNull { loadShelf(it, force = true) }.joinAll()
                        } finally {
                            isRefreshing = false
                        }
                    }
                },
                contentPadding = combinedPadding,
                topAppBarScrollBehavior = scrollBehavior,
                refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", "刷新结束"),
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
                                .padding(bottom = 10.dp),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 12.dp),
                            showIndication = true,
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
                                    text = "搜索全部站点、标签、作者或直链 ID",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }

                    // Dimension + Media Filters
                    item(key = "dimension_filters") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 8.dp),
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

                    // Discovery Domain Cards Bar (全部 | 本子 | 二次元美图 | 创作社区...)
                    item(key = "domain_nav_bar") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.padding(bottom = 12.dp),
                        ) {
                            item(key = "dom_all") {
                                ParkTagPill(
                                    text = "全部分类",
                                    selected = selectedDomainKey == null,
                                    onClick = { selectedDomainKey = null },
                                )
                            }
                            items(orderedDomains, key = { "dom_${it.first.key}" }) { (cat, list) ->
                                ParkTagPill(
                                    text = "${cat.label} (${list.size})",
                                    selected = selectedDomainKey == cat.key,
                                    onClick = { selectedDomainKey = cat.key },
                                )
                            }
                        }
                    }

                    // Continue Watching / History Row
                    if (selectedDomainKey == null && historyDoc.records.isNotEmpty() && settings.dataSavingMode == "off") {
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
                                    modifier = Modifier.weight(1f),
                                    style = MiuixTheme.textStyles.subtitle,
                                    color = MiuixTheme.colorScheme.onBackground,
                                )
                                ParkInlineAction(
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
                                    WorkCoverTile(
                                        item = WorkItem(
                                            sourceKey = rec.sourceKey,
                                            id = rec.id,
                                            title = rec.title,
                                            cover = rec.cover,
                                            coverAspect = rec.coverAspect,
                                        ),
                                        blurred = settings.blurCovers,
                                        width = 96.dp,
                                        onClick = { onOpenDetail(rec.sourceKey, rec.id) },
                                    )
                                }
                            }
                        }
                    }

                    // All Sites Shortcut Card
                    if (selectedDomainKey == null) {
                        item(key = "sites_directory") {
                            SmallTitle(text = "全部站点 (${allPlugins.size})")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                insideMargin = PaddingValues(14.dp),
                                showIndication = true,
                                onClick = onOpenSites,
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "站点管理与分类目录",
                                            style = MiuixTheme.textStyles.headline2,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        Text(
                                            text = "已启用 ${browsablePlugins.size} 个源（含 Pixiv 等创作社区）",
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
                    }

                    // Shelves grouped by domainOrder (or single selected domain)
                    val domainsToShow = if (selectedDomainKey == null) {
                        orderedDomains
                    } else {
                        orderedDomains.filter { it.first.key == selectedDomainKey }
                    }

                    domainsToShow.forEach { (cat, list) ->
                        item(key = "dom_hdr_${cat.key}") {
                            FlowRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = cat.label,
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    style = MiuixTheme.textStyles.title4,
                                    color = MiuixTheme.colorScheme.onBackground,
                                )
                                if (selectedDomainKey == null) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        if (list.size > 1) {
                                            val isExp = expandedDomains[cat.key] == true
                                            ParkInlineAction(
                                                text = if (isExp) "收起" else "展开 (${list.size})",
                                                onClick = { expandedDomains[cat.key] = !isExp },
                                                primary = false,
                                            )
                                        }
                                        ParkInlineAction(
                                            text = "进入分类",
                                            onClick = { selectedDomainKey = cat.key },
                                        )
                                    }
                                }
                            }
                        }

                        val visibleInDomain = if (selectedDomainKey != null || expandedDomains[cat.key] == true) {
                            list
                        } else {
                            list.take(1)
                        }

                        items(visibleInDomain, key = { "shelf_${cat.key}_${it.key}" }) { src ->
                            if (settings.dataSavingMode != "off") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    insideMargin = PaddingValues(14.dp),
                                    showIndication = true,
                                    onClick = { onOpenSource(src.key) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = src.name,
                                            modifier = Modifier.weight(1f),
                                            style = MiuixTheme.textStyles.headline2,
                                        )
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.ChevronForward),
                                            contentDescription = "进入站点",
                                            modifier = Modifier.size(20.dp),
                                            tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
                                        )
                                    }
                                }
                            } else {
                                val st = shelfStates[src.key] ?: ShelfState()
                                Column(modifier = Modifier.padding(bottom = 14.dp)) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 4.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = src.name,
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                                style = MiuixTheme.textStyles.headline2,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onBackground,
                                            )
                                            ParkTagPill(
                                                text = "v${src.version}",
                                                modifier = Modifier.align(Alignment.CenterVertically),
                                            )
                                        }
                                        ParkInlineAction(
                                            text = "进入站点",
                                            onClick = { onOpenSource(src.key) },
                                        )
                                    }

                                    when {
                                        st.loading && st.items.isEmpty() -> {
                                            Box(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .height(150.dp),
                                                contentAlignment = Alignment.Center,
                                            ) {
                                                InfiniteProgressIndicator()
                                            }
                                        }
                                        st.error != null && st.items.isEmpty() -> {
                                            val url = (st.error as? com.hentaipark.hentai_park.miuix.model.SourceCallException)?.confirmationUrl
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp),
                                                insideMargin = PaddingValues(14.dp),
                                                showIndication = true,
                                                onClick = {
                                                    if (url != null) onOpenVerify(src.key, url)
                                                    else loadShelf(src, force = true)
                                                },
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
                                                        text = "加载失败（${st.error.message}）",
                                                        modifier = Modifier.weight(1f),
                                                        style = MiuixTheme.textStyles.footnote1,
                                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                    Text(
                                                        text = if (url != null) "去确认" else "点击重试",
                                                        style = MiuixTheme.textStyles.footnote1,
                                                        color = MiuixTheme.colorScheme.primary,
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
    }
}
