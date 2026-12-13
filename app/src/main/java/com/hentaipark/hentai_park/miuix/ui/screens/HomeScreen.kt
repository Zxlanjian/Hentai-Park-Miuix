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
import androidx.compose.foundation.layout.width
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
import com.hentaipark.hentai_park.miuix.ui.components.ParkCoverImage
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
import top.yukonga.miuix.kmp.basic.TextButton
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
    onOpenReverseSearch: () -> Unit,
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

    val displayedPlugins: List<InstalledPluginRecord> = remember(selectedDomainKey, orderedDomains) {
        if (selectedDomainKey == null) {
            orderedDomains.flatMap { (cat, list) ->
                if (expandedDomains[cat.key] == true) list else list.take(1)
            }
        } else {
            orderedDomains.firstOrNull { it.first.key == selectedDomainKey }?.second.orEmpty()
        }
    }

    fun loadShelf(entry: InstalledPluginRecord, force: Boolean = false): Job? {
        if (settings.dataSavingMode != "off") return null
        val current = shelfStates[entry.key]
        if (!force && (current?.loading == true || current?.items?.isNotEmpty() == true)) return null
        shelfJobs[entry.key]?.cancel()
        shelfStates[entry.key] = ShelfState(loading = true)
        val job = scope.launch {
            runCatching {
                container.jsEngine.loadFeed(entry.key, entry.file.ifBlank { "${entry.key}.js" }, null, 1)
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

                    item(key = "reverse_search_entry") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 10.dp),
                            insideMargin = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            onClick = onOpenReverseSearch,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Search),
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MiuixTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "图片反搜：用图片找出处",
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
                    if (selectedDomainKey == null) {
                        item(key = "sites_directory") {
                            SmallTitle(text = "全部站点 (${allPlugins.size})")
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
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = cat.label,
                                    style = MiuixTheme.textStyles.title4,
                                    color = MiuixTheme.colorScheme.onBackground,
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                    if (selectedDomainKey == null && list.size > 1) {
                                        val isExp = expandedDomains[cat.key] == true
                                        Text(
                                            text = if (isExp) "收起" else "展开 (${list.size})",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { expandedDomains[cat.key] = !isExp }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
                                        )
                                    }
                                    if (selectedDomainKey == null) {
                                        Text(
                                            text = "进入域 ›",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { selectedDomainKey = cat.key }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                                    onClick = { onOpenSource(src.key) },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(src.name, style = MiuixTheme.textStyles.headline2)
                                        Text("进入站点 →", style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.primary)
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
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f),
                                        ) {
                                            Text(
                                                text = src.name,
                                                style = MiuixTheme.textStyles.headline2,
                                                fontWeight = FontWeight.SemiBold,
                                                color = MiuixTheme.colorScheme.onBackground,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            ParkTagPill(text = "v${src.version}")
                                        }
                                        Text(
                                            text = "进入 ›",
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(50))
                                                .clickable { onOpenSource(src.key) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp),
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
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp),
                                                insideMargin = PaddingValues(14.dp),
                                                onClick = {
                                                    val url = (st.error as? com.hentaipark.hentai_park.miuix.model.SourceCallException)?.confirmationUrl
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
                                                        text = "加载失败（${st.error?.message}）· " +
                                                            if ((st.error as? com.hentaipark.hentai_park.miuix.model.SourceCallException)?.confirmationUrl != null) "去确认" else "点击重试",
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
    }
}

