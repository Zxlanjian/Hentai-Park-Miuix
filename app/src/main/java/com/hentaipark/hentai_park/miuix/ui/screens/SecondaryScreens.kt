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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.SourceManifest
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkCoverTile
import com.hentaipark.hentai_park.miuix.ui.components.WorkListCard
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SearchScreen(
    initialSourceKey: String?,
    initialKeyword: String,
    filtersJson: String?,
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
    var results by remember { mutableStateOf<List<WorkItem>>(emptyList()) }
    var error by remember { mutableStateOf<String?>(null) }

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
        loading = true
        error = null
        scope.launch {
            runCatching {
                container.jsEngine.search(
                    key = entry.key,
                    scriptPath = entry.file,
                    keyword = keyword,
                    page = 1,
                    filters = parsedFilters,
                )
            }.onSuccess { page ->
                results = page.items
                loading = false
            }.onFailure { err ->
                error = err.message ?: "搜索失败"
                loading = false
            }
        }
    }

    LaunchedEffect(initialKeyword, initialSourceKey, filtersJson) {
        if (initialKeyword.isNotBlank() || parsedFilters != null) {
            executeSearch(initialKeyword)
        }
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
                    val selectable = allSources.filter { !it.metadataOnly }.take(20)
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        items(selectable, key = { it.key }) { src ->
                            ParkTagPill(
                                text = src.name,
                                selected = activeSourceKey == src.key,
                                onClick = {
                                    activeSourceKey = src.key
                                    val q = queryState.text.toString().trim()
                                    if (q.isNotBlank() || parsedFilters != null) {
                                        executeSearch(q)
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
                    error != null -> {
                        item(key = "err") {
                            Text(
                                text = "搜索失败：$error",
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
    onBack: () -> Unit,
    onOpenSearch: (String) -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val entry = remember(sourceKey) { container.findSource(sourceKey) }
    val scope = rememberCoroutineScope()

    var manifest by remember { mutableStateOf<SourceManifest?>(null) }
    var selectedFeedKey by remember { mutableStateOf<String?>(null) }
    var items by remember { mutableStateOf<List<WorkItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }

    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null

    fun load(feedKey: String?, targetPage: Int) {
        val src = entry ?: return
        loading = true
        error = null
        scope.launch {
            runCatching {
                val m = container.jsEngine.ensureLoaded(src.key, src.file)
                manifest = m
                val fk = feedKey ?: m.defaultFeed ?: m.feeds.firstOrNull()?.key
                selectedFeedKey = fk
                container.jsEngine.loadFeed(src.key, src.file, fk, targetPage)
            }.onSuccess { wp ->
                items = if (targetPage == 1) wp.items else items + wp.items
                page = targetPage
                loading = false
            }.onFailure { err ->
                error = err.message ?: "加载失败"
                loading = false
            }
        }
    }

    LaunchedEffect(sourceKey) {
        load(null, 1)
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = manifest?.name ?: entry?.name ?: sourceKey,
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Search,
                        contentDescription = "站点内搜索",
                        onClick = { onOpenSearch(sourceKey) },
                        glassContext = glassActive,
                    )
                },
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
            val feeds = manifest?.feeds.orEmpty()
            if (feeds.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(feeds, key = { it.key }) { f ->
                        ParkTagPill(
                            text = f.name,
                            selected = selectedFeedKey == f.key,
                            onClick = { load(f.key, 1) },
                        )
                    }
                }
            }

            when {
                loading && items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InfiniteProgressIndicator()
                    }
                }
                error != null && items.isEmpty() -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("加载失败：$error", color = MiuixTheme.colorScheme.error)
                            Button(
                                onClick = { load(selectedFeedKey, 1) },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text("重试", color = MiuixTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
                else -> {
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(112.dp),
                        modifier = Modifier
                            .fillMaxSize()
                            .scrollEndHaptic()
                            .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                            .nestedScroll(scrollBehavior.nestedScrollConnection),
                        contentPadding = PaddingValues(
                            start = 12.dp,
                            end = 12.dp,
                            top = 8.dp,
                            bottom = innerPadding.calculateBottomPadding() + 24.dp,
                        ),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        items(items, key = { it.compositeId }) { item ->
                            WorkCoverTile(
                                item = item,
                                blurred = settings.blurCovers,
                                onClick = { onOpenDetail(item.sourceKey, item.id) },
                            )
                        }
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
) {
    val settings by container.settings.collectAsState()
    val allSources by container.sourceIndex.collectAsState()
    val scope = rememberCoroutineScope()
    val queryState = rememberTextFieldState()

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val q = queryState.text.toString().trim().lowercase()
    val filtered = remember(allSources, q) {
        if (q.isBlank()) allSources
        else allSources.filter {
            it.name.lowercase().contains(q) ||
                it.key.lowercase().contains(q) ||
                it.category.lowercase().contains(q)
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "站点目录",
                largeTitle = "站点目录 (${allSources.size})",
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
                item(key = "site_filter") {
                    TextField(
                        state = queryState,
                        label = "筛选站点名称或分类",
                        useLabelAsPlaceholder = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                    )
                }

                items(filtered, key = { it.key }) { src ->
                    val enabled = src.key in settings.enabledSources
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        onClick = { onOpenSource(src.key) },
                    ) {
                        Column {
                            SwitchPreference(
                                title = src.name,
                                summary = "${src.type} · ${src.category} · v${src.version}" +
                                    if (src.description.isNotBlank()) "\n${src.description}" else "",
                                checked = enabled,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        container.updateSettings { cur ->
                                            val next = if (checked) {
                                                (cur.enabledSources + src.key).distinct()
                                            } else {
                                                cur.enabledSources - src.key
                                            }
                                            cur.copy(enabledSources = next)
                                        }
                                    }
                                },
                            )
                        }
                    }
                }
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
