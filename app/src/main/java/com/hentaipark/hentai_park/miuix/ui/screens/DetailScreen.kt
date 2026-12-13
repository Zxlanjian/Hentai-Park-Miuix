package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.AuthorFavorite
import com.hentaipark.hentai_park.miuix.model.CommentItem
import com.hentaipark.hentai_park.miuix.model.HistoryRecord
import com.hentaipark.hentai_park.miuix.model.WorkDetail
import com.hentaipark.hentai_park.miuix.ui.components.GameResourcesDialog
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkCoverImage
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.components.WorkCoverTile
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassBottomSheet
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.Bookmarked
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.FavoritesFill
import top.yukonga.miuix.kmp.icon.symbol.More
import top.yukonga.miuix.kmp.icon.symbol.Play
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DetailScreen(
    sourceKey: String,
    workId: String,
    accountRevision: Int = 0,
    onOpenVerify: (String, String) -> Unit,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenReader: (sourceKey: String, workId: String, chapterId: String?, title: String) -> Unit,
    onOpenVideo: (sourceKey: String, workId: String, title: String) -> Unit = { _, _, _ -> },
    onOpenNovel: (sourceKey: String, workId: String, chapterId: String?, title: String) -> Unit = { _, _, _, _ -> },
    onOpenVoice: (sourceKey: String, workId: String, title: String) -> Unit = { _, _, _ -> },
    onOpenAuthorWorks: (
        sourceKey: String,
        author: String,
        keyword: String,
        filtersJson: String?,
    ) -> Unit = { _, _, _, _ -> },

    onOpenSource: (String) -> Unit,
    onOpenSearch: (sourceKey: String, keyword: String, filtersJson: String?) -> Unit,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val libraryDoc by container.library.collectAsState()
    val authorFavDoc by container.authorFavorites.collectAsState()
    val historyDoc by container.history.collectAsState()
    val scope = rememberCoroutineScope()

    val sourceEntry = remember(sourceKey) { container.findSource(sourceKey) }
    var detail by remember { mutableStateOf<WorkDetail?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var reverseChapters by remember { mutableStateOf(false) }
    var showCommentsSheet by remember { mutableStateOf(false) }
    var comments by remember { mutableStateOf<List<CommentItem>>(emptyList()) }
    var commentsLoading by remember { mutableStateOf(false) }
    var commentsPage by remember { mutableIntStateOf(1) }
    var commentsHasMore by remember { mutableStateOf(false) }
    var commentsLoadingMore by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var gameCapable by remember(sourceKey) { mutableStateOf(false) }
    var showGameResources by remember { mutableStateOf(false) }

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    LaunchedEffect(sourceKey) {
        gameCapable = runCatching {
            container.jsEngine.cachedManifest(sourceKey)?.capabilities?.resolveGameResource == true
        }.getOrDefault(false)
    }

    fun loadDetail() {
        val entry = sourceEntry ?: run {
            loading = false
            error = IllegalStateException("找不到插件: $sourceKey")
            return
        }
        loading = true
        error = null
        scope.launch {
            runCatching {
                container.jsEngine.detail(sourceKey, entry.file, workId)
            }.onSuccess { d ->
                detail = d
                loading = false
            }.onFailure { err ->
                error = err
                loading = false
            }
        }
    }

    LaunchedEffect(sourceKey, workId, accountRevision) {
        loadDetail()
    }

    fun loadComments(page: Int, append: Boolean) {
        val entry = sourceEntry ?: return
        val work = detail ?: return
        if (append) {
            commentsLoadingMore = true
        } else {
            commentsLoading = true
        }
        scope.launch {
            runCatching {
                container.jsEngine.comments(work.sourceKey, entry.file, work.id, page)
            }.onSuccess { page_ ->
                comments = if (append) comments + page_ else page_
                commentsPage = page
                commentsHasMore = page_.isNotEmpty()
            }.onFailure { err ->
                if (append) {
                    statusBanner = "加载更多评论失败：${err.message}"
                    commentsHasMore = false
                } else {
                    comments = emptyList()
                }
            }
            commentsLoading = false
            commentsLoadingMore = false
        }
    }

    val isFavorited = remember(libraryDoc.works, sourceKey, workId) {
        libraryDoc.works.any { it.sourceKey == sourceKey && it.id == workId }
    }

    val authorCandidate = remember(detail) {
        detail?.let { AuthorFavorite.fromDetail(it) }
    }
    val isAuthorFavorited = remember(authorFavDoc.authors, authorCandidate) {
        authorCandidate != null && authorFavDoc.authors.any { it.identity == authorCandidate.identity }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = detail?.title ?: (sourceEntry?.name ?: "作品详情"),
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                onBack = onBack,
                actions = {
                    if (detail != null) {
                        ParkBarIconButton(
                            symbol = if (isFavorited) MiuixIcons.Symbol.Bookmarked else MiuixIcons.Symbol.Bookmark,
                            contentDescription = if (isFavorited) "取消收藏" else "收藏作品",
                            onClick = {
                                val d = detail ?: return@ParkBarIconButton
                                scope.launch {
                                    val added = container.toggleFavorite(d)
                                    statusBanner = if (added) "已加入书架收藏" else "已移出书架"
                                }
                            },
                            glassContext = glassActive,
                        )
                    }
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
            when {
                loading -> {
                    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        InfiniteProgressIndicator()
                    }
                }
                error != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "加载详情失败：${error?.message}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.error,
                            )
                            ParkConfirmationAction(error, sourceKey, onOpenVerify)
                            Button(
                                onClick = { loadDetail() },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                Text("重试", color = MiuixTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
                detail != null -> {
                    val d = detail!!
                    val chapters = if (reverseChapters) d.chapters.reversed() else d.chapters
                    val startChapterId = d.singleChapterId ?: d.chapters.firstOrNull()?.id
                    val resumeChapterId = remember(historyDoc.records, sourceKey, workId) {
                        historyDoc.records.firstOrNull { it.sourceKey == sourceKey && it.id == workId }?.chapterId
                    }
                    val effectiveChapterId = resumeChapterId ?: startChapterId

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
                            item(key = "status_banner") {
                                Text(
                                    text = statusBanner!!,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                )
                            }
                        }

                        // Header Card (Cover + Metadata)
                        item(key = "header") {
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                insideMargin = PaddingValues(14.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    if (!d.cover.isNullOrBlank()) {
                                        val aspect = d.coverAspect.toFloat().coerceIn(0.55f, 1.4f)
                                        ParkCoverImage(
                                            url = d.cover,
                                            headers = d.imageHeaders,
                                            contentDescription = d.title,
                                            blurred = settings.blurCovers,
                                            modifier = Modifier
                                                .width(116.dp)
                                                .aspectRatio(aspect)
                                                .clip(RoundedCornerShape(12.dp)),
                                        )
                                    }
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        Text(
                                            text = d.title,
                                            style = MiuixTheme.textStyles.title4,
                                            color = MiuixTheme.colorScheme.onSurface,
                                        )
                                        if (!d.subtitle.isNullOrBlank()) {
                                            Text(
                                                text = d.subtitle,
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                maxLines = 2,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        ParkTagPill(
                                            text = sourceEntry?.name ?: sourceKey,
                                            onClick = { onOpenSource(sourceKey) },
                                        )
                                        val metaPieces = buildList {
                                            d.pages?.let { add("${it} 页") }
                                            d.likes?.let { add("♥ $it") }
                                            d.views?.let { add("👁 $it") }
                                            d.language?.takeIf { it.isNotBlank() }?.let { add(it) }
                                            d.uploaded?.takeIf { it.isNotBlank() }?.let { add(it) }
                                        }
                                        if (metaPieces.isNotEmpty()) {
                                            Text(
                                                text = metaPieces.joinToString(" · "),
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (gameCapable) {
                            item(key = "games") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .padding(bottom = 12.dp),
                                    insideMargin = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = "游戏资源",
                                                style = MiuixTheme.textStyles.subtitle,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "插件提供了该作品的网盘或直链资源，可查看版本、平台、提取码与解压密码。",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                        TextButton(text = "查看", onClick = { showGameResources = true })
                                    }
                                }
                            }
                        }

                        if (d.voiceRoot != null) {
                            item(key = "voice") {
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .padding(bottom = 12.dp),
                                    insideMargin = PaddingValues(14.dp),
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(
                                            modifier = Modifier.weight(1f),
                                            verticalArrangement = Arrangement.spacedBy(3.dp),
                                        ) {
                                            Text(
                                                text = "语音与视频目录",
                                                style = MiuixTheme.textStyles.subtitle,
                                                fontWeight = FontWeight.SemiBold,
                                            )
                                            Text(
                                                text = "按插件提供的目录浏览音声、字幕与视频片段，可直接播放。",
                                                style = MiuixTheme.textStyles.footnote1,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                        TextButton(
                                            text = "查看",
                                            onClick = { onOpenVoice(d.sourceKey, d.id, d.title) },
                                        )
                                    }
                                }
                            }
                        }

                        // Action Bar (Primary Read + Favorite + Download + Comments)
                        item(key = "actions") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Button(
                                    onClick = {
                                        scope.launch {
                                            container.recordHistory(
                                                HistoryRecord(
                                                    sourceKey = d.sourceKey,
                                                    id = d.id,
                                                    title = d.title,
                                                    cover = d.cover,
                                                    coverAspect = d.coverAspect,
                                                    chapterId = effectiveChapterId,
                                                ),
                                            )
                                        }
                                        when {
                                            d.type == "video" -> onOpenVideo(d.sourceKey, d.id, d.title)
                                            d.type == "novel" ->
                                                onOpenNovel(d.sourceKey, d.id, effectiveChapterId, d.title)
                                            else -> onOpenReader(d.sourceKey, d.id, effectiveChapterId, d.title)
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Play),
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp),
                                            tint = MiuixTheme.colorScheme.onPrimary,
                                        )
                                        Text(
                                            text = when {
                                                d.type == "video" -> "立即播放"
                                                resumeChapterId != null -> "继续阅读"
                                                else -> "开始阅读"
                                            },
                                            color = MiuixTheme.colorScheme.onPrimary,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                val added = container.toggleFavorite(d)
                                                statusBanner = if (added) "已收藏作品" else "已取消收藏"
                                            }
                                        },
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(
                                                if (isFavorited) MiuixIcons.Symbol.Bookmarked else MiuixIcons.Symbol.Bookmark,
                                            ),
                                            contentDescription = "收藏",
                                            modifier = Modifier.size(22.dp),
                                            tint = if (isFavorited) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    IconButton(
                                        onClick = {
                                            val entry = sourceEntry ?: return@IconButton
                                            statusBanner = "正在解析下载内容…"
                                            scope.launch {
                                                runCatching {
                                                    if (d.type == "video") {
                                                        val sources = container.jsEngine.videos(d.sourceKey, entry.file, d.id)
                                                        val v = sources.firstOrNull() ?: error("没有可下载的视频源")
                                                        container.enqueueVideoDownload(
                                                            sourceKey = d.sourceKey,
                                                            workId = d.id,
                                                            title = d.title,
                                                            cover = d.cover,
                                                            url = v.url,
                                                            headers = v.headers.ifEmpty { d.imageHeaders },
                                                            label = v.label.ifBlank { v.quality }.ifBlank { "video" },
                                                        )
                                                        return@runCatching
                                                    }
                                                    val pages = container.jsEngine.chapter(
                                                        d.sourceKey,
                                                        entry.file,
                                                        d.id,
                                                        startChapterId,
                                                    )
                                                    container.enqueueDownload(
                                                        sourceKey = d.sourceKey,
                                                        workId = d.id,
                                                        title = d.title,
                                                        cover = d.cover,
                                                        chapterId = startChapterId,
                                                        chapterTitle = d.chapters.firstOrNull()?.title,
                                                        pages = pages,
                                                    )
                                                }.onSuccess {
                                                    statusBanner = "已添加到下载队列"
                                                }.onFailure { err ->
                                                    statusBanner = "下载失败: ${err.message}"
                                                }
                                            }
                                        },
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                                            contentDescription = "下载",
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }

                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    IconButton(
                                        onClick = {
                                            showCommentsSheet = true
                                            commentsPage = 1
                                            commentsHasMore = false
                                            loadComments(1, append = false)
                                        },
                                    ) {
                                        Icon(
                                            painter = rememberSymbolPainter(MiuixIcons.Symbol.More),
                                            contentDescription = "评论",
                                            modifier = Modifier.size(22.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Author Row + Local Author Favorite Entry
                        if (d.authors.isNotEmpty() || authorCandidate != null) {
                            item(key = "authors") {
                                SmallTitle(text = "作者")
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .padding(bottom = 12.dp),
                                    insideMargin = PaddingValues(14.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp),
                                        ) {
                                            d.authors.forEach { authorName ->
                                                ParkTagPill(
                                                    text = authorName,
                                                    onClick = {
                                                        onOpenAuthorWorks(
                                                            sourceKey,
                                                            authorName,
                                                            d.authorSearch?.keyword?.ifBlank { authorName } ?: authorName,
                                                            d.authorSearch?.filters?.toString(),
                                                        )
                                                    },
                                                )
                                            }
                                        }
                                        if (authorCandidate != null) {
                                            TextButton(
                                                text = if (isAuthorFavorited) "已收藏作者（点击取消）" else "收藏作者到本地书架",
                                                onClick = {
                                                    scope.launch {
                                                        val added = container.toggleAuthorFavorite(authorCandidate)
                                                        statusBanner = if (added) "已本地收藏作者 ${authorCandidate.displayName}" else "已取消作者收藏"
                                                    }
                                                },
                                                colors = if (isAuthorFavorited) {
                                                    ButtonDefaults.textButtonColors()
                                                } else {
                                                    ButtonDefaults.textButtonColorsPrimary()
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Description
                        if (!d.description.isNullOrBlank()) {
                            item(key = "description") {
                                SmallTitle(text = "简介")
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .padding(bottom = 12.dp),
                                    insideMargin = PaddingValues(14.dp),
                                ) {
                                    Text(
                                        text = d.description,
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurface,
                                    )
                                }
                            }
                        }

                        // Tag Groups
                        if (d.tagGroups.isNotEmpty()) {
                            item(key = "tags") {
                                SmallTitle(text = "标签")
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp)
                                        .padding(bottom = 12.dp),
                                    insideMargin = PaddingValues(14.dp),
                                ) {
                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                        d.tagGroups.forEach { group ->
                                            if (group.label.isNotBlank()) {
                                                Text(
                                                    text = group.label,
                                                    style = MiuixTheme.textStyles.footnote1,
                                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                )
                                            }
                                            FlowRow(
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                            ) {
                                                group.tags.forEach { tag ->
                                                    val label = if (!tag.count.isNullOrBlank()) "${tag.name} (${tag.count})" else tag.name
                                                    ParkTagPill(
                                                        text = label,
                                                        onClick = {
                                                            onOpenSearch(
                                                                sourceKey,
                                                                tag.searchTerm ?: tag.keyword,
                                                                tag.filters?.toString(),
                                                            )
                                                        },
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Chapters List
                        if (chapters.isNotEmpty()) {
                            item(key = "chapters_header") {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = "章节 (${chapters.size})",
                                        style = MiuixTheme.textStyles.subtitle,
                                    )
                                    TextButton(
                                        text = if (reverseChapters) "倒序" else "正序",
                                        onClick = { reverseChapters = !reverseChapters },
                                    )
                                }
                            }
                            items(chapters, key = { "ch_${it.id}" }) { ch ->
                                Card(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 4.dp),
                                    insideMargin = PaddingValues(14.dp),
                                    onClick = {
                                        scope.launch {
                                            container.recordHistory(
                                                HistoryRecord(
                                                    sourceKey = d.sourceKey,
                                                    id = d.id,
                                                    title = d.title,
                                                    cover = d.cover,
                                                    coverAspect = d.coverAspect,
                                                    chapterId = ch.id,
                                                    chapterTitle = ch.title,
                                                ),
                                            )
                                        }
                                        onOpenReader(d.sourceKey, d.id, ch.id, "${d.title} - ${ch.title}")
                                    },
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = ch.title.ifBlank { ch.id },
                                            style = MiuixTheme.textStyles.body1,
                                            modifier = Modifier.weight(1f),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        ch.uploaded?.let {
                                            Text(
                                                text = it,
                                                style = MiuixTheme.textStyles.footnote2,
                                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        // Related Works
                        if (d.related.isNotEmpty()) {
                            item(key = "related_header") {
                                SmallTitle(text = "相关推荐")
                            }
                            item(key = "related_row") {
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    items(d.related, key = { it.compositeId }) { rel ->
                                        WorkCoverTile(
                                            item = rel,
                                            blurred = settings.blurCovers,
                                            width = 112.dp,
                                            onClick = { onOpenDetail(rel.sourceKey, rel.id) },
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

    if (showGameResources) {
        GameResourcesDialog(
            container = container,
            sourceKey = sourceKey,
            scriptPath = sourceEntry?.file.orEmpty(),
            workId = workId,
            onDismiss = { showGameResources = false },
        )
    }

    GlassBottomSheet(
        show = showCommentsSheet,
        onDismissRequest = { showCommentsSheet = false },
        backdrop = backdrop,
        title = "评论",
        progressiveBlur = true,
    ) { sheetPadding ->
        if (commentsLoading) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .padding(sheetPadding),
                contentAlignment = Alignment.Center,
            ) {
                InfiniteProgressIndicator()
            }
        } else if (comments.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(160.dp)
                    .padding(sheetPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "暂无评论",
                    style = MiuixTheme.textStyles.body2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
        } else {
            LazyColumn(
                contentPadding = sheetPadding,
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                items(comments, key = { it.id.ifBlank { it.author + it.content.hashCode() } }) { c ->
                    GlassCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = c.author,
                                    style = MiuixTheme.textStyles.subtitle,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                c.time?.let {
                                    Text(
                                        text = it,
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                            Text(
                                text = c.content,
                                style = MiuixTheme.textStyles.body2,
                            )
                        }
                    }
                }

                if (commentsHasMore) {
                    item(key = "comments_more") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (commentsLoadingMore) {
                                InfiniteProgressIndicator()
                            } else {
                                TextButton(
                                    text = "加载更多评论",
                                    onClick = { loadComments(commentsPage + 1, append = true) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}




