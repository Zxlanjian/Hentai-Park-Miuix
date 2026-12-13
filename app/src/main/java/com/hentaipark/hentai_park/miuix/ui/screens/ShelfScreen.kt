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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.WorkItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.parkGridCells
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkCoverTile
import com.hentaipark.hentai_park.miuix.ui.components.WorkListCard
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.TabRow
import top.yukonga.miuix.kmp.basic.TabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.GridView
import top.yukonga.miuix.kmp.icon.symbol.ListView
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import androidx.compose.foundation.text.input.rememberTextFieldState
import top.yukonga.miuix.kmp.basic.ButtonDefaults

@Composable
fun ShelfScreen(
    container: AppContainer,
    shellBottomPadding: PaddingValues,
    onOpenDetail: (String, String) -> Unit,
    onOpenAuthorSearch: (sourceKey: String, keyword: String, filtersJson: String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val libraryDoc by container.library.collectAsState()
    val authorFavDoc by container.authorFavorites.collectAsState()
    val scope = rememberCoroutineScope()

    var selectedSegment by remember { mutableIntStateOf(0) } // 0=收藏夹, 1=更新, 2=作者
    var selectedCategoryId by remember { mutableStateOf("all") }
    var showAddCategoryDialog by remember { mutableStateOf(false) }

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val segments = listOf("收藏夹", "更新", "作者")

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "收藏",
                largeTitle = "收藏",
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                actions = {
                    if (selectedSegment == 0) {
                        ParkBarIconButton(
                            symbol = if (settings.libraryDisplayGrid) MiuixIcons.Symbol.ListView else MiuixIcons.Symbol.GridView,
                            contentDescription = "切换视图",
                            onClick = {
                                scope.launch {
                                    container.updateSettings { it.copy(libraryDisplayGrid = !it.libraryDisplayGrid) }
                                }
                            },
                            glassContext = glassActive,
                        )
                        ParkBarIconButton(
                            symbol = MiuixIcons.Symbol.Add,
                            contentDescription = "新建分类",
                            onClick = { showAddCategoryDialog = true },
                            glassContext = glassActive,
                        )
                    }
                },
                bottomContent = {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 10.dp),
                    ) {
                        if (glassActive && backdrop != null) {
                            GlassSegmentedTabRow(
                                tabs = segments,
                                selectedIndex = selectedSegment,
                                onSelect = { selectedSegment = it },
                                backdrop = backdrop,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        } else {
                            TabRow(
                                tabs = segments,
                                selectedTabIndex = selectedSegment,
                                onTabSelected = { selectedSegment = it },
                                colors = TabRowDefaults.tabRowColors(
                                    backgroundColor = if (backdrop != null) Color.Transparent else MiuixTheme.colorScheme.surface,
                                ),
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                },
            )
        },
        popupHost = {},
        contentWindowInsets = WindowInsets.systemBars
            .union(WindowInsets.displayCutout)
            .only(WindowInsetsSides.Horizontal),
    ) { innerPadding ->
        val combinedPadding = PaddingValues(
            top = innerPadding.calculateTopPadding() + 8.dp,
            bottom = shellBottomPadding.calculateBottomPadding() + 16.dp,
        )

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier)
                .background(MiuixTheme.colorScheme.surface),
        ) {
            when (selectedSegment) {
                0 -> {
                    val filteredWorks = remember(libraryDoc.works, selectedCategoryId) {
                        if (selectedCategoryId == "all") {
                            libraryDoc.works
                        } else {
                            libraryDoc.works.filter { it.categoryId == selectedCategoryId }
                        }
                    }
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .consumeWindowInsets(combinedPadding),
                    ) {
                        Spacer(Modifier.height(combinedPadding.calculateTopPadding()))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            item(key = "cat_all") {
                                ParkTagPill(
                                    text = "全部 (${libraryDoc.works.size})",
                                    selected = selectedCategoryId == "all",
                                    onClick = { selectedCategoryId = "all" },
                                )
                            }
                            items(libraryDoc.categories, key = { it.id }) { cat ->
                                val cnt = libraryDoc.works.count { it.categoryId == cat.id }
                                ParkTagPill(
                                    text = "${cat.name} ($cnt)",
                                    selected = selectedCategoryId == cat.id,
                                    onClick = { selectedCategoryId = cat.id },
                                )
                            }
                        }

                        if (filteredWorks.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(bottom = combinedPadding.calculateBottomPadding()),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = "暂无收藏作品，浏览作品详情页即可加入收藏",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        } else if (settings.libraryDisplayGrid) {
                            LazyVerticalGrid(
                                columns = parkGridCells(settings.gridColumns),
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEndHaptic()
                                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                contentPadding = PaddingValues(
                                    start = 12.dp,
                                    end = 12.dp,
                                    top = 8.dp,
                                    bottom = combinedPadding.calculateBottomPadding(),
                                ),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(filteredWorks, key = { it.compositeId }) { fav ->
                                    WorkCoverTile(
                                        item = WorkItem(
                                            sourceKey = fav.sourceKey,
                                            id = fav.id,
                                            title = fav.title,
                                            subtitle = fav.subtitle,
                                            cover = fav.cover,
                                            coverAspect = fav.coverAspect,
                                            authors = fav.authors,
                                            badge = fav.sourceKey,
                                        ),
                                        blurred = settings.blurCovers,
                                        onClick = { onOpenDetail(fav.sourceKey, fav.id) },
                                    )
                                }
                            }
                        } else {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .scrollEndHaptic()
                                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                                contentPadding = PaddingValues(
                                    top = 8.dp,
                                    bottom = combinedPadding.calculateBottomPadding(),
                                ),
                                overscrollEffect = null,
                            ) {
                                items(filteredWorks, key = { it.compositeId }) { fav ->
                                    WorkListCard(
                                        item = WorkItem(
                                            sourceKey = fav.sourceKey,
                                            id = fav.id,
                                            title = fav.title,
                                            subtitle = fav.subtitle,
                                            cover = fav.cover,
                                            coverAspect = fav.coverAspect,
                                            authors = fav.authors,
                                        ),
                                        blurred = settings.blurCovers,
                                        trailingTag = fav.sourceKey,
                                        onClick = { onOpenDetail(fav.sourceKey, fav.id) },
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    val updatedWorks = libraryDoc.works.filter { it.unreadCount > 0 }
                    if (updatedWorks.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(combinedPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(
                                    text = "暂无未读章节更新",
                                    style = MiuixTheme.textStyles.headline2,
                                )
                                Text(
                                    text = "收藏连载作品后将在此汇集新章节",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    } else {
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
                            items(updatedWorks, key = { it.compositeId }) { fav ->
                                WorkListCard(
                                    item = WorkItem(
                                        sourceKey = fav.sourceKey,
                                        id = fav.id,
                                        title = fav.title,
                                        subtitle = "新章节 ${fav.unreadCount}",
                                        cover = fav.cover,
                                        coverAspect = fav.coverAspect,
                                        authors = fav.authors,
                                    ),
                                    blurred = settings.blurCovers,
                                    trailingTag = fav.sourceKey,
                                    onClick = { onOpenDetail(fav.sourceKey, fav.id) },
                                )
                            }
                        }
                    }
                }

                else -> {
                    if (authorFavDoc.authors.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(combinedPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(horizontal = 32.dp),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Profile),
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Text(
                                    text = "还没有本地收藏的作者",
                                    style = MiuixTheme.textStyles.headline2,
                                )
                                Text(
                                    text = "在支持单作者检索的作品详情页点击「收藏作者」，即可在本地保存作者入口并一键筛选作品。",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    } else {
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
                            items(authorFavDoc.authors, key = { it.identity }) { author ->
                                val sourceName = container.findSource(author.sourceKey)?.name ?: author.sourceKey
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 5.dp),
                                    insideMargin = PaddingValues(14.dp),
                                    onClick = {
                                        onOpenAuthorSearch(
                                            author.sourceKey,
                                            author.keyword,
                                            author.filters.toString(),
                                        )
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(40.dp)
                                                .clip(RoundedCornerShape(10.dp))
                                                .background(MiuixTheme.colorScheme.primaryContainer),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Profile),
                                                contentDescription = null,
                                                modifier = Modifier.size(20.dp),
                                                tint = MiuixTheme.colorScheme.onPrimaryContainer,
                                            )
                                        }
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = author.displayName,
                                                style = MiuixTheme.textStyles.headline2,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                            Text(
                                                text = "$sourceName · ${author.authorId}",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        IconButton(
                                            onClick = {
                                                scope.launch { container.removeAuthorFavorite(author.identity) }
                                            },
                                        ) {
                                            Icon(
                                                painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                                contentDescription = "移除作者收藏",
                                                modifier = Modifier.size(20.dp),
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantActions,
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

    val catNameState = rememberTextFieldState()
    OverlayDialog(
        show = showAddCategoryDialog,
        title = "新建收藏分类",
        onDismissRequest = { showAddCategoryDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(
                state = catNameState,
                label = "分类名称",
                useLabelAsPlaceholder = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(
                    text = "取消",
                    onClick = { showAddCategoryDialog = false },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "确定",
                    onClick = {
                        val name = catNameState.text.toString()
                        scope.launch { container.addCategory(name) }
                        showAddCategoryDialog = false
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}


