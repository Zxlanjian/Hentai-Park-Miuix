package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.SourceManifest
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkCoverTile
import com.hentaipark.hentai_park.miuix.ui.components.WorkListCard
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SearchScreen(
    initialSourceKey: String?,
    initialKeyword: String,
    filtersJson: String?,
    accountRevision: Int = 0,
    onOpenVerify: (String, String) -> Unit,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allSources by container.sourceIndex.collectAsState()
    val scope = rememberCoroutineScope()
    val queryState = rememberTextFieldState(initialKeyword)

    var activeSourceKey by remember { mutableStateOf(initialSourceKey ?: settings.enabledSources.firstOrNull() ?: "nhentai") }
    var loading by remember { mutableStateOf(false) }
    val results = remember { mutableStateListOf<WorkItem>() }
    val resultKeys = remember { PageAccumulator<WorkItem, String> { it.compositeId } }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var page by remember { mutableIntStateOf(1) }
    var searchRequestVersion by remember { mutableIntStateOf(0) }
    var submittedKeyword by remember { mutableStateOf(initialKeyword.trim()) }
    var hasNext by remember { mutableStateOf(false) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var loadingMore by remember { mutableStateOf(false) }
    var loadMoreError by remember { mutableStateOf<Throwable?>(null) }

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val parsedFilters = remember(filtersJson) {
        if (filtersJson.isNullOrBlank()) null
        else runCatching { Json.decodeFromString(JsonObject.serializer(), filtersJson) }.getOrNull()
    }

    fun executeSearch(keyword: String) {
        val entry = container.findSource(activeSourceKey) ?: return
        val requestVersion = ++searchRequestVersion
        submittedKeyword = keyword
        loading = true
        error = null
        loadingMore = false
        loadMoreError = null
        hasNext = false
        nextCursor = null
        page = 1
        scope.launch {
            runCatching {
                container.jsEngine.search(
                    key = entry.key,
                    scriptPath = entry.file,
                    keyword = keyword,
                    page = 1,
                    filters = parsedFilters,
                )
            }.onSuccess { pageResult ->
                if (requestVersion != searchRequestVersion) return@onSuccess
                results.clear()
                resultKeys.clear()
                results.addAll(resultKeys.append(pageResult.items))
                page = pageResult.page
                nextCursor = pageResult.cursor
                hasNext = pageResult.hasNext
                loading = false
            }.onFailure { err ->
                if (requestVersion != searchRequestVersion) return@onFailure
                error = err
                loading = false
            }
        }
    }

    fun loadMore() {
        val entry = container.findSource(activeSourceKey) ?: return
        if (loading || loadingMore || !hasNext) return
        val cursor = nextCursor
        val nextPage = page + 1
        val requestVersion = searchRequestVersion
        val keyword = submittedKeyword
        loadingMore = true
        loadMoreError = null
        scope.launch {
            runCatching {
                container.jsEngine.search(
                    key = entry.key,
                    scriptPath = entry.file,
                    keyword = keyword,
                    page = nextPage,
                    cursor = cursor,
                    filters = parsedFilters,
                )
            }.onSuccess { result ->
                if (requestVersion != searchRequestVersion) return@onSuccess
                val added = resultKeys.append(result.items)
                val appended = added.isNotEmpty()
                results.addAll(added)
                page = result.page
                nextCursor = result.cursor
                hasNext = result.hasNext && appended
                loadingMore = false
            }.onFailure { err ->
                if (requestVersion != searchRequestVersion) return@onFailure
                loadMoreError = err
                loadingMore = false
            }
        }
    }

    LaunchedEffect(initialKeyword, initialSourceKey, filtersJson, accountRevision) {
        if (initialKeyword.isNotBlank() || parsedFilters != null || accountRevision > 0) {
            executeSearch(queryState.text.toString().trim())
        }
    }

    LaunchedEffect(listState, results.size, hasNext, loading, loadingMore, loadMoreError) {
        snapshotFlow {
            val layout = listState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) to layout.totalItemsCount
        }.distinctUntilChanged().collect { (lastVisibleIndex, totalItemsCount) ->
            if (hasNext && !loading && !loadingMore && loadMoreError == null &&
                results.isNotEmpty() && lastVisibleIndex >= totalItemsCount - 3) {
                loadMore()
            }
        }
    }

    val selectableSources = remember(allSources) {
        allSources.asSequence().filter { !it.metadataOnly }.take(20).toList()
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = if (initialSourceKey != null) "站点搜索" else "聚合搜索",
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                onBack = onBack,
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 20.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
                overscrollEffect = null,
            ) {
                item(key = "search_input") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextField(
                            state = queryState,
                            label = "输入关键词、标签或作者",
                            useLabelAsPlaceholder = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = { executeSearch(queryState.text.toString().trim()) },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text("搜索", color = MiuixTheme.colorScheme.onPrimary)
                        }
                    }
                }

                item(key = "source_selector") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(selectableSources, key = { it.key }) { src ->
                            ParkTagPill(
                                text = src.name,
                                selected = activeSourceKey == src.key,
                                onClick = {
                                    activeSourceKey = src.key
                                    val q = queryState.text.toString().trim()
                                    if (q.isNotBlank() || parsedFilters != null) {
                                        executeSearch(q)
                                    } else {
                                        searchRequestVersion++
                                        loading = false
                                        loadingMore = false
                                        loadMoreError = null
                                        results.clear()
                                        resultKeys.clear()
                                        error = null
                                        hasNext = false
                                        nextCursor = null
                                        page = 1
                                    }
                                },
                            )
                        }
                    }
                }

                when {
                    loading -> {
                        item(key = "loading") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 48.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                InfiniteProgressIndicator()
                            }
                        }
                    }
                    error != null && results.isEmpty() -> {
                        item(key = "err") {
                            ParkConfirmationAction(error, activeSourceKey, onOpenVerify)
                            Text(
                                text = "搜索失败：${error?.message}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.error,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                    results.isEmpty() -> {
                        item(key = "empty") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 64.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "选择站点并输入关键词开始检索",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                    else -> {
                        items(results, key = { it.compositeId }) { item ->
                            WorkListCard(
                                item = item,
                                blurred = settings.blurCovers,
                                trailingTag = item.sourceKey,
                                onClick = { onOpenDetail(item.sourceKey, item.id) },
                            )
                        }
                        if (loadingMore) {
                            item(key = "more_loading") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    InfiniteProgressIndicator()
                                }
                            }
                        }
                        if (loadMoreError != null) {
                            item(key = "more_error") {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "加载更多失败：${loadMoreError?.message}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.error,
                                    )
                                    TextButton(text = "重试", onClick = { loadMore() })
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SourceBrowseScreen(
    sourceKey: String,
    container: AppContainer,
    accountRevision: Int = 0,
    onBack: () -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenDetail: (String, String) -> Unit,
    onOpenSourceSettings: (String) -> Unit,
    onOpenWebLogin: (sourceKey: String, url: String, isLogin: Boolean) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val entry = remember(sourceKey) { container.findSource(sourceKey) }
    val scope = rememberCoroutineScope()

    var manifest by remember { mutableStateOf<SourceManifest?>(null) }
    var selectedFeedKey by remember { mutableStateOf<String?>(null) }
    val items = remember { mutableStateListOf<WorkItem>() }
    val itemKeys = remember { PageAccumulator<WorkItem, String> { it.compositeId } }
    var page by remember { mutableIntStateOf(1) }
    var failedPage by remember { mutableIntStateOf(1) }
    var requestVersion by remember { mutableIntStateOf(0) }
    var hasNext by remember { mutableStateOf(false) }
    var nextCursor by remember { mutableStateOf<String?>(null) }
    var loadingPage by remember { mutableIntStateOf(1) }
    var savingGenre by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }

    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val gridState = rememberLazyGridState()
    val isScrolled by remember {
        derivedStateOf { gridState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f }
    }
    val glassActive = LocalGlassEnabled.current && backdrop != null

    fun load(feedKey: String?, targetPage: Int, forceRefresh: Boolean = false, newGenre: String? = null) {
        val firstPage = targetPage == 1
        if (savingGenre || (!firstPage && loadingPage != 0)) return
        val version = ++requestVersion
        val cursor = if (firstPage) null else nextCursor
        if (firstPage) {
            gridState.requestScrollToItem(0)
            nextCursor = null
            hasNext = false
            page = 1
            if (feedKey != selectedFeedKey || newGenre != null) {
                items.clear()
                itemKeys.clear()
            }
            selectedFeedKey = feedKey
        }
        loadingPage = targetPage
        savingGenre = newGenre != null
        error = null
        scope.launch {
            try {
                val src = entry ?: error("未找到站点：$sourceKey")
                val script = src.file.ifBlank { "${src.key}.js" }
                val m = container.jsEngine.ensureLoaded(src.key, script)
                if (version != requestVersion) return@launch
                manifest = m
                val fk = feedKey ?: m.defaultFeed ?: m.feeds.firstOrNull()?.key
                selectedFeedKey = fk
                if (newGenre != null) {
                    container.updateSettings { current ->
                        val values = current.sourceSettings[sourceKey].orEmpty() + ("genre" to newGenre)
                        current.copy(sourceSettings = current.sourceSettings + (sourceKey to values))
                    }
                    savingGenre = false
                }
                val wp = container.jsEngine.loadFeed(src.key, script, fk, targetPage, cursor, forceRefresh)
                if (version != requestVersion) return@launch
                if (firstPage) {
                    gridState.requestScrollToItem(0)
                    itemKeys.clear()
                    items.clear()
                }
                val added = itemKeys.append(wp.items)
                items.addAll(added)
                page = targetPage
                nextCursor = wp.cursor
                hasNext = wp.hasNext && added.isNotEmpty()
            } catch (err: Exception) {
                ensureActive()
                if (version != requestVersion) return@launch
                failedPage = targetPage
                error = err
                if (firstPage) gridState.requestScrollToItem(0)
            } finally {
                if (version == requestVersion) {
                    savingGenre = false
                    loadingPage = 0
                }
            }
        }
    }

    fun refresh() {
        if (loadingPage != 1) load(selectedFeedKey, 1, forceRefresh = true)
    }

    LaunchedEffect(sourceKey, accountRevision) {
        load(selectedFeedKey, 1)
    }

    LaunchedEffect(gridState) {
        snapshotFlow {
            val layout = gridState.layoutInfo
            val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
            if (loadingPage == 0 && hasNext && error == null && last >= 0 &&
                layout.totalItemsCount == items.size && last >= items.size - 5
            ) page + 1 else null
        }.collect { next -> if (next != null) load(selectedFeedKey, next) }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = manifest?.name ?: entry?.name ?: sourceKey,
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                onBack = onBack,
                actions = {
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Refresh,
                        contentDescription = "刷新",
                        onClick = ::refresh,
                        glassContext = glassActive,
                    )
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Search,
                        contentDescription = "站点内搜索",
                        onClick = { onOpenSearch(sourceKey) },
                        glassContext = glassActive,
                    )
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Settings,
                        contentDescription = "站点设置与账号",
                        onClick = { onOpenSourceSettings(sourceKey) },
                        glassContext = glassActive,
                    )
                },
                bottomContent = {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        val m = manifest
                        val genre = m?.browseGenre
                        if (m != null && genre != null) {
                            val current = m.selectedGenre(settings.sourceSettings[sourceKey]?.get(genre.key))
                            OverlayDropdownPreference(
                                title = "默认类型",
                                items = genre.options.map { it.label.ifBlank { it.value } },
                                selectedIndex = genre.options.indexOfFirst { it == current }.coerceAtLeast(0),
                                onSelectedIndexChange = { index ->
                                    val value = genre.options[index].value
                                    if (value != current?.value) {
                                        load(selectedFeedKey, 1, forceRefresh = true, newGenre = value)
                                    }
                                },
                            )
                        }
                        val feeds = m?.feeds.orEmpty()
                        if (feeds.size > 1) {
                            TabRow(
                                tabs = feeds.map { it.name.ifBlank { it.key } },
                                selectedTabIndex = feeds.indexOfFirst { it.key == selectedFeedKey }.coerceAtLeast(0),
                                onTabSelected = { index ->
                                    val key = feeds[index].key
                                    if (key != selectedFeedKey) load(key, 1)
                                },
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                itemSpacing = 6.dp,
                            )
                        }
                    }
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface)
        ) {
            val padding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = innerPadding.calculateTopPadding() + 6.dp,
                bottom = innerPadding.calculateBottomPadding() + 24.dp,
            )
            val failure = error
            val errorPanel: @Composable () -> Unit = {
                Card(modifier = Modifier.fillMaxWidth(), insideMargin = PaddingValues(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val reason = when {
                            failedPage > 1 -> "加载更多失败"
                            items.isNotEmpty() -> "刷新失败，已保留原列表"
                            else -> "加载失败"
                        }
                        Text(
                            text = "$reason：${failure?.message.orEmpty()}",
                            style = MiuixTheme.textStyles.body2,
                            color = MiuixTheme.colorScheme.error,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ParkConfirmationAction(failure, sourceKey) { key, url -> onOpenWebLogin(key, url, false) }
                            TextButton(text = "重试", onClick = {
                                load(selectedFeedKey, failedPage, forceRefresh = failedPage == 1)
                            })
                        }
                    }
                }
            }
            PullToRefresh(
                isRefreshing = loadingPage == 1 && items.isNotEmpty(),
                onRefresh = ::refresh,
                contentPadding = padding,
                topAppBarScrollBehavior = scrollBehavior,
                refreshTexts = listOf("下拉刷新", "松开刷新", "正在刷新…", if (failure == null) "刷新完成" else "刷新失败"),
            ) {
                LazyVerticalGrid(
                    columns = GridCells.Adaptive(112.dp),
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEndHaptic()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = padding,
                    overscrollEffect = null,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (failure != null && failedPage == 1) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "first_page_error") { errorPanel() }
                    }
                    items(items, key = { it.compositeId }) { item ->
                        WorkCoverTile(
                            item = item,
                            blurred = settings.blurCovers,
                            onClick = { onOpenDetail(item.sourceKey, item.id) },
                        )
                    }
                    if (failure != null && failedPage > 1) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "more_error") { errorPanel() }
                    }
                    if (loadingPage > 1) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "loading_more") {
                            Box(Modifier.fillMaxWidth().padding(vertical = 12.dp), contentAlignment = Alignment.Center) {
                                InfiniteProgressIndicator()
                            }
                        }
                    }
                }
            }
            if (items.isEmpty() && failure == null) {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    if (loadingPage != 0) {
                        InfiniteProgressIndicator()
                    } else {
                        Text("暂无内容", color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }
        }
    }
}

@Composable
fun SitesScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenSourceSettings: (String) -> Unit,
    onOpenDomainOrder: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allPlugins by container.plugins.collectAsState()
    val lastCheck by container.lastSourceCheck.collectAsState()
    val scope = rememberCoroutineScope()
    val queryState = rememberTextFieldState()

    var selectedCategory by remember { mutableStateOf("all") }
    var checkingUpdates by remember { mutableStateOf(false) }
    var applyingUpdates by remember { mutableStateOf(false) }
    var showInstallDialog by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val orderedCategories = remember(settings.domainOrder) {
        (settings.domainOrder + com.hentaipark.hentai_park.miuix.model.SourceCategory.defaultOrderKeys.filterNot { it in settings.domainOrder })
            .distinct()
            .map { com.hentaipark.hentai_park.miuix.model.SourceCategory.byKey(it) }
    }

    val q = queryState.text.toString().trim().lowercase()
    val filtered = remember(allPlugins, selectedCategory, q) {
        allPlugins.filter { p ->
            val catOk = when (selectedCategory) {
                "all" -> true
                "metadata" -> p.metadataOnly
                "reverse" -> p.reverseSearchCategory != null
                else -> p.category == selectedCategory && !p.metadataOnly && p.reverseSearchCategory == null
            }
            val qOk = q.isBlank() ||
                p.name.lowercase().contains(q) ||
                p.key.lowercase().contains(q) ||
                p.category.lowercase().contains(q)
            catOk && qOk
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "站点管理",
                largeTitle = "站点 (${allPlugins.size})",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                onBack = onBack,
                actions = {
                    ParkBarIconButton(
                        symbol = top.yukonga.miuix.kmp.icon.MiuixIcons.Symbol.Add,
                        contentDescription = "安装第三方站点",
                        onClick = { showInstallDialog = true },
                        glassContext = glassActive,
                    )
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 24.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
                overscrollEffect = null,
            ) {
                if (statusBanner != null) {
                    item(key = "sites_banner") {
                        Text(
                            text = statusBanner!!,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }

                // 检查更新与分类顺序卡片
                item(key = "sites_tools") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                    ) {
                        SwitchPreference(
                            title = "启动时检查插件更新",
                            checked = settings.autoSourceUpdates,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(autoSourceUpdates = checked) } }
                            },
                        )
                        top.yukonga.miuix.kmp.preference.ArrowPreference(
                            title = if (checkingUpdates) "正在检查官方插件仓库…" else "立即检查插件更新",
                            summary = lastCheck?.let {
                                if (it.updates.isEmpty()) "所有官方插件已是最新" else "发现 ${it.updates.size} 个更新（点击下方应用）"
                            } ?: "比对官方 3 个仓库通道与 SHA-256",
                            onClick = {
                                if (checkingUpdates) return@ArrowPreference
                                checkingUpdates = true
                                scope.launch {
                                    runCatching { container.checkPluginUpdatesNow() }
                                        .onSuccess { res ->
                                            statusBanner = if (res.updates.isEmpty()) {
                                                "检查完成：全部官方插件均为最新版"
                                            } else {
                                                "发现 ${res.updates.size} 个插件更新"
                                            }
                                        }
                                        .onFailure { err ->
                                            statusBanner = "检查失败：${err.message}"
                                        }
                                    checkingUpdates = false
                                }
                            },
                        )
                        val pendingUpdates = lastCheck?.updates.orEmpty()
                        if (pendingUpdates.isNotEmpty()) {
                            top.yukonga.miuix.kmp.preference.ArrowPreference(
                                title = if (applyingUpdates) "正在更新 ${pendingUpdates.size} 个插件…" else "立即应用 ${pendingUpdates.size} 个插件更新",
                                summary = pendingUpdates.joinToString(", ") { "${it.name} ${it.currentVersion}→${it.newVersion}" },
                                onClick = {
                                    if (applyingUpdates) return@ArrowPreference
                                    applyingUpdates = true
                                    scope.launch {
                                        var okCount = 0
                                        pendingUpdates.forEach { cand ->
                                            runCatching { container.sourceUpdater.applyUpdate(cand) }
                                                .onSuccess { okCount++ }
                                        }
                                        statusBanner = "已更新 $okCount / ${pendingUpdates.size} 个插件"
                                        container.checkPluginUpdatesNow()
                                        applyingUpdates = false
                                    }
                                },
                            )
                        }
                        top.yukonga.miuix.kmp.preference.ArrowPreference(
                            title = "分类顺序",
                            summary = "调整 17 个内容分类的先后顺序",
                            onClick = onOpenDomainOrder,
                        )
                        top.yukonga.miuix.kmp.preference.ArrowPreference(
                            title = "恢复站点默认顺序",
                            onClick = {
                                scope.launch {
                                    container.resetPluginOrder()
                                    statusBanner = "已恢复站点默认顺序"
                                }
                            },
                        )
                    }
                }

                item(key = "site_filter") {
                    TextField(
                        state = queryState,
                        label = "筛选站点名称或分类",
                        useLabelAsPlaceholder = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 8.dp),
                    )
                }

                item(key = "cat_chips") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        item(key = "cat_all") {
                            ParkTagPill(text = "全部", selected = selectedCategory == "all", onClick = { selectedCategory = "all" })
                        }
                        items(orderedCategories, key = { "cat_${it.key}" }) { cat ->
                            ParkTagPill(text = cat.label, selected = selectedCategory == cat.key, onClick = { selectedCategory = cat.key })
                        }
                        item(key = "cat_meta") {
                            ParkTagPill(text = "资料源", selected = selectedCategory == "metadata", onClick = { selectedCategory = "metadata" })
                        }
                        item(key = "cat_rev") {
                            ParkTagPill(text = "以图搜图", selected = selectedCategory == "reverse", onClick = { selectedCategory = "reverse" })
                        }
                    }
                }

                items(filtered, key = { it.key }) { src ->
                    val catLabel = com.hentaipark.hentai_park.miuix.model.SourceCategory.byKey(src.category).label
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        onClick = { onOpenSourceSettings(src.key) },
                    ) {
                        Column {
                            SwitchPreference(
                                title = src.name,
                                summary = "$catLabel · ${src.type} · v${src.version} · ${src.origin}" +
                                    if (src.description.isNotBlank()) "\n${src.description}" else "",
                                checked = src.enabled,
                                onCheckedChange = { checked ->
                                    scope.launch { container.setPluginEnabled(src.key, checked) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    val urlState = rememberTextFieldState()
    top.yukonga.miuix.kmp.overlay.OverlayDialog(
        show = showInstallDialog,
        title = "安装第三方站点插件",
        summary = "输入 .js 插件直链地址",
        onDismissRequest = { showInstallDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(state = urlState, label = "https://.../source.js", useLabelAsPlaceholder = true)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = { showInstallDialog = false }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "安装",
                    onClick = {
                        val u = urlState.text.toString().trim()
                        showInstallDialog = false
                        if (u.isNotBlank()) {
                            scope.launch {
                                runCatching { container.sourceUpdater.installFromUrl(u) }
                                    .onSuccess { entry -> statusBanner = "已安装插件：${entry.name} (${entry.version})" }
                                    .onFailure { err -> statusBanner = "安装失败：${err.message}" }
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun RankingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allSources by container.sourceIndex.collectAsState()
    val candidates = remember(allSources) {
        allSources.filter { it.key in listOf("pixiv", "nhentai", "hanime1", "missav", "ehentai", "jm") }
    }
    var selectedKey by remember { mutableStateOf("pixiv") }
    var items by remember { mutableStateOf<List<WorkItem>>(emptyList()) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f }
    }

    LaunchedEffect(selectedKey) {
        val entry = container.findSource(selectedKey) ?: return@LaunchedEffect
        loading = true
        error = null
        runCatching {
            val m = container.jsEngine.ensureLoaded(entry.key, entry.file)
            val rankKey = m.rankings.firstOrNull()?.key
            if (rankKey != null) {
                val res = container.jsEngine.invoke(
                    entry.key,
                    entry.file,
                    "ranking",
                    listOf(kotlinx.serialization.json.JsonPrimitive(rankKey)),
                )
                val obj = res as? JsonObject
                val arr = obj?.get("items") as? kotlinx.serialization.json.JsonArray
                if (arr != null) {
                    arr.mapNotNull { el ->
                        val o = el as? JsonObject ?: return@mapNotNull null
                        val id = (o["id"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: return@mapNotNull null
                        WorkItem(
                            sourceKey = entry.key,
                            id = id,
                            title = (o["title"] as? kotlinx.serialization.json.JsonPrimitive)?.content ?: id,
                            cover = (o["cover"] as? kotlinx.serialization.json.JsonPrimitive)?.content,
                            imageHeaders = m.imageHeaders,
                        )
                    }
                } else {
                    container.jsEngine.loadFeed(entry.key, entry.file, null, 1).items
                }
            } else {
                container.jsEngine.loadFeed(entry.key, entry.file, null, 1).items
            }
        }.onSuccess {
            items = it
            loading = false
        }.onFailure {
            error = it.message ?: "加载排行失败"
            loading = false
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "排行榜",
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                onBack = onBack,
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface)
                .padding(top = innerPadding.calculateTopPadding() + 4.dp),
        ) {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(candidates, key = { it.key }) { src ->
                    ParkTagPill(
                        text = src.name,
                        selected = selectedKey == src.key,
                        onClick = { selectedKey = src.key },
                    )
                }
            }
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InfiniteProgressIndicator()
                }
                error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("排行加载失败：$error", color = MiuixTheme.colorScheme.error)
                }
                else -> LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .scrollEndHaptic()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 24.dp),
                ) {
                    items(items, key = { it.compositeId }) { item ->
                        WorkListCard(
                            item = item,
                            blurred = settings.blurCovers,
                            trailingTag = item.sourceKey,
                            onClick = { onOpenDetail(item.sourceKey, item.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val historyDoc by container.history.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "阅读历史",
                largeTitle = "阅读历史",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    TextButton(
                        text = "清空",
                        onClick = { scope.launch { container.clearHistory() } },
                    )
                },
            )
        },
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val contentPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = innerPadding.calculateBottomPadding() + 24.dp,
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            if (historyDoc.records.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "暂无阅读历史",
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .consumeWindowInsets(contentPadding)
                        .scrollEndHaptic()
                        .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = contentPadding,
                ) {
                    items(historyDoc.records, key = { it.compositeId }) { rec ->
                        WorkListCard(
                            item = WorkItem(
                                sourceKey = rec.sourceKey,
                                id = rec.id,
                                title = rec.title,
                                subtitle = rec.chapterTitle ?: "上次阅读",
                                cover = rec.cover,
                                coverAspect = rec.coverAspect,
                            ),
                            blurred = settings.blurCovers,
                            trailingTag = rec.sourceKey,
                            onClick = { onOpenDetail(rec.sourceKey, rec.id) },
                        )
                    }
                }
            }
        }
    }
}
