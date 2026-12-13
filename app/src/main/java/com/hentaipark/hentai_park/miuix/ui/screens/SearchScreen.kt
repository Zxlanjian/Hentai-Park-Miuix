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
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.TextFieldState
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
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkListCard
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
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

    var aggregate by remember { mutableStateOf(initialSourceKey == null) }
    var activeSourceKey by remember {
        mutableStateOf(initialSourceKey ?: settings.enabledSources.firstOrNull() ?: "nhentai")
    }
    var loading by remember { mutableStateOf(false) }
    var results by remember { mutableStateOf<List<WorkItem>>(emptyList()) }
    var page by remember { mutableIntStateOf(1) }
    var hasNext by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var failedSources by remember { mutableStateOf<List<String>>(emptyList()) }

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

    suspend fun runSingle(keyword: String, pageIndex: Int, append: Boolean) {
        val entry = container.findSource(activeSourceKey) ?: return
        if (append) loading = true else loading = true
        error = null
        runCatching {
            container.jsEngine.search(
                key = entry.key,
                scriptPath = entry.file,
                keyword = keyword,
                page = pageIndex,
                filters = parsedFilters,
            )
        }.onSuccess { pageResult ->
            results = if (append) results + pageResult.items else pageResult.items
            hasNext = pageResult.hasNext || (pageResult.totalPages != null && pageIndex < pageResult.totalPages)
            page = pageIndex
            failedSources = emptyList()
            loading = false
        }.onFailure { err ->
            error = err
            loading = false
        }
    }

    suspend fun runAggregate(keyword: String) {
        loading = true
        error = null
        results = emptyList()
        val keys = settings.enabledSources.ifEmpty { allSources.filter { !it.metadataOnly }.map { it.key } }
            .filter { it != "pixiv" }
            .take(10)
        val merged = coroutineScope {
            keys.map { key ->
                async {
                    val entry = container.findSource(key) ?: return@async key to emptyList<WorkItem>()
                    runCatching {
                        container.jsEngine.search(entry.key, entry.file, keyword, 1, null).items
                    }.getOrNull().orEmpty().let { key to it }
                }
            }.awaitAll()
        }
        results = merged.flatMap { it.second }
        failedSources = merged.filter { it.second.isEmpty() }.map { it.first }
        page = 1
        hasNext = false
        loading = false
    }

    fun executeSearch(keyword: String) {
        suggestions = emptyList()
        if (keyword.isNotBlank()) {
            scope.launch {
                container.updateSettings { current ->
                    val next = (current.searchHistory.filterNot { it.equals(keyword, ignoreCase = true) } + keyword)
                        .takeLast(60)
                    current.copy(searchHistory = next)
                }
            }
        }
        scope.launch {
            if (aggregate) runAggregate(keyword) else runSingle(keyword, 1, append = false)
        }
    }

    LaunchedEffect(initialKeyword, initialSourceKey, filtersJson, accountRevision) {
        if (initialKeyword.isNotBlank() || parsedFilters != null || accountRevision > 0) {
            executeSearch(queryState.text.toString().trim())
        }
    }

    // 输入联想（带防抖）
    LaunchedEffect(queryState.text.toString(), activeSourceKey, aggregate) {
        val keyword = queryState.text.toString().trim()
        if (aggregate || keyword.length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        val entry = container.findSource(activeSourceKey) ?: return@LaunchedEffect
        delay(350)
        suggestions = runCatching {
            container.jsEngine.searchSuggestions(entry.key, entry.file, keyword, container.dictionaryWords())
        }.getOrNull().orEmpty().take(10)
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = if (aggregate) "聚合搜索" else "站点搜索",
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

                if (suggestions.isNotEmpty()) {
                    item(key = "suggestions") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(suggestions, key = { "sug_$it" }) { word ->
                                ParkTagPill(text = word, onClick = {
                                    queryState.edit { replace(0, length, word) }
                                    executeSearch(word)
                                })
                            }
                        }
                    }
                }

                if (queryState.text.toString().isBlank() && settings.searchHistory.isNotEmpty()) {
                    item(key = "history_words") {
                        val words = remember(settings.searchHistory) {
                            settings.searchHistory
                                .groupingBy { it }
                                .eachCount()
                                .entries
                                .sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenByDescending { it.key })
                                .take(16)
                        }
                        Column {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "最近搜索",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.weight(1f),
                                )
                                TextButton(
                                    text = "清空",
                                    onClick = {
                                        scope.launch {
                                            container.updateSettings { it.copy(searchHistory = emptyList()) }
                                        }
                                    },
                                )
                            }
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(words, key = { "his_${it.key}" }) { entry ->
                                    ParkTagPill(
                                        text = if (entry.value > 1) "${entry.key} (${entry.value})" else entry.key,
                                        onClick = {
                                            queryState.edit { replace(0, length, entry.key) }
                                            executeSearch(entry.key)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "mode_selector") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ParkTagPill(
                            text = "聚合搜索",
                            selected = aggregate,
                            onClick = { aggregate = true },
                        )
                        ParkTagPill(
                            text = "单站点",
                            selected = !aggregate,
                            onClick = { aggregate = false },
                        )
                    }
                }

                if (!aggregate) {
                    item(key = "source_selector") {
                        val selectable = allSources.filter { !it.metadataOnly }.take(24)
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
                        if (failedSources.isNotEmpty() && aggregate) {
                            item(key = "failed") {
                                Text(
                                    text = "部分站点未返回结果：${failedSources.joinToString("、")}",
                                    style = MiuixTheme.textStyles.footnote2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                )
                            }
                        }
                        items(results, key = { it.compositeId }) { item ->
                            WorkListCard(
                                item = item,
                                blurred = settings.blurCovers,
                                trailingTag = item.sourceKey,
                                onClick = { onOpenDetail(item.sourceKey, item.id) },
                            )
                        }
                        if (hasNext && !aggregate) {
                            item(key = "more") {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Button(
                                        onClick = {
                                            scope.launch {
                                                runSingle(queryState.text.toString().trim(), page + 1, append = true)
                                            }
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

