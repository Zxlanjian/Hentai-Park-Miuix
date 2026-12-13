package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.FilterDef
import com.hentaipark.hentai_park.miuix.model.RankingDef
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkListCard
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun RankingsScreen(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allSources by container.sourceIndex.collectAsState()
    val candidates = remember(allSources) { allSources.filter { !it.metadataOnly } }
    val scope = rememberCoroutineScope()

    var selectedKey by remember { mutableStateOf("") }
    var rankingDefs by remember { mutableStateOf<List<RankingDef>>(emptyList()) }
    var rankingKey by remember { mutableStateOf("") }
    var filterDefs by remember { mutableStateOf<List<FilterDef>>(emptyList()) }
    var activeFilters by remember { mutableStateOf<JsonObject>(JsonObject(emptyMap())) }
    var items by remember { mutableStateOf<List<WorkItem>>(emptyList()) }
    var page by remember { mutableStateOf(1) }
    var hasNext by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }

    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val listState = rememberLazyListState()
    val isScrolled by remember {
        derivedStateOf { listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f }
    }

    LaunchedEffect(candidates) {
        if (selectedKey.isEmpty() && candidates.isNotEmpty()) selectedKey = candidates.first().key
    }

    suspend fun loadRanking(entryKey: String, rankKey: String?, pageIndex: Int, append: Boolean) {
        val entry = container.findSource(entryKey) ?: return
        if (append) loadingMore = true else loading = true
        error = null
        runCatching {
            val manifest = container.jsEngine.ensureLoaded(entry.key, entry.file)
            val effectiveKey = rankKey ?: manifest.rankings.firstOrNull()?.key.orEmpty()
            container.jsEngine.ranking(
                entry.key,
                entry.file,
                effectiveKey,
                pageIndex,
                null,
                activeFilters,
            )
        }.onSuccess { result ->
            items = if (append) items + result.items else result.items
            hasNext = result.hasNext || (result.totalPages != null && pageIndex < result.totalPages)
            page = pageIndex
            loading = false
            loadingMore = false
        }.onFailure {
            error = it
            loading = false
            loadingMore = false
        }
    }

    // 切换站点：读取排行定义与筛选
    LaunchedEffect(selectedKey) {
        if (selectedKey.isBlank()) return@LaunchedEffect
        val entry = container.findSource(selectedKey) ?: return@LaunchedEffect
        loading = true
        items = emptyList()
        error = null
        runCatching {
            val manifest = container.jsEngine.ensureLoaded(entry.key, entry.file)
            val defs = manifest.rankings
            val firstKey = defs.firstOrNull()?.key.orEmpty()
            val opts = if (firstKey.isNotBlank()) {
                runCatching { container.jsEngine.rankingOptions(entry.key, entry.file, firstKey) }.getOrNull().orEmpty()
            } else emptyList()
            Triple(defs, firstKey, opts)
        }.onSuccess { (defs, firstKey, opts) ->
            rankingDefs = defs
            rankingKey = firstKey
            filterDefs = opts
            activeFilters = JsonObject(emptyMap())
            if (firstKey.isNotBlank()) {
                loadRanking(selectedKey, firstKey, 1, append = false)
            } else {
                loading = false
            }
        }.onFailure {
            error = it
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

            if (rankingDefs.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(rankingDefs, key = { it.key }) { def ->
                        ParkTagPill(
                            text = def.name.ifBlank { def.key },
                            selected = rankingKey == def.key,
                            onClick = {
                                if (rankingKey != def.key) {
                                    rankingKey = def.key
                                    scope.launch {
                                        loading = true
                                        val entry = container.findSource(selectedKey) ?: return@launch
                                        filterDefs = runCatching {
                                            container.jsEngine.rankingOptions(entry.key, entry.file, def.key)
                                        }.getOrNull().orEmpty()
                                        activeFilters = JsonObject(emptyMap())
                                        loadRanking(selectedKey, def.key, 1, append = false)
                                    }
                                }
                            },
                        )
                    }
                }
            }

            if (filterDefs.isNotEmpty()) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(filterDefs, key = { it.key }) { def ->
                        val current = (activeFilters[def.key] as? JsonPrimitive)?.content
                        ParkTagPill(
                            text = def.options.firstOrNull { it.value == current }?.label
                                ?: def.name.ifBlank { def.key },
                            selected = current != null && current == def.defaultValue,
                            onClick = {
                                val idx = def.options.indexOfFirst { it.value == current }
                                val next = if (idx >= 0 && idx < def.options.lastIndex) def.options[idx + 1] else def.options.firstOrNull()
                                activeFilters = buildJsonObject {
                                    activeFilters.forEach { (k, v) -> if (k != def.key) put(k, v) }
                                    next?.let { put(def.key, JsonPrimitive(it.value)) }
                                }
                                scope.launch { loadRanking(selectedKey, rankingKey, 1, append = false) }
                            },
                        )
                    }
                }
            }

            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    InfiniteProgressIndicator()
                }
                error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "排行加载失败：${error?.message ?: "未知错误"}",
                            color = MiuixTheme.colorScheme.error,
                        )
                        Button(
                            onClick = {
                                scope.launch { loadRanking(selectedKey, rankingKey, 1, append = false) }
                            },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) { Text("重试", color = MiuixTheme.colorScheme.onPrimary) }
                    }
                }
                items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "该站点没有可用的排行榜",
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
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
                    if (hasNext) {
                        item(key = "load-more") {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 12.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (loadingMore) {
                                    InfiniteProgressIndicator()
                                } else {
                                    Button(
                                        onClick = {
                                            scope.launch { loadRanking(selectedKey, rankingKey, page + 1, append = true) }
                                        },
                                        colors = ButtonDefaults.buttonColorsPrimary(),
                                    ) { Text("加载更多", color = MiuixTheme.colorScheme.onPrimary) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}



