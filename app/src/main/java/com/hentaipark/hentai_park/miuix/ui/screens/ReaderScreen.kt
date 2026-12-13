package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.PageImage
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Slider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Back
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ReaderScreen(
    sourceKey: String,
    workId: String,
    chapterId: String?,
    title: String,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val sourceEntry = remember(sourceKey) { container.findSource(sourceKey) }

    var pages by remember { mutableStateOf<List<PageImage>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var showChrome by remember { mutableStateOf(true) }
    var showModeSheet by remember { mutableStateOf(false) }
    var readerMode by remember(settings.readerMode) { mutableIntStateOf(settings.readerMode) }
    var currentPageIndex by remember { mutableIntStateOf(0) }

    val listState = rememberLazyListState()
    val pagerState = rememberPagerState(pageCount = { pages.size.coerceAtLeast(1) })

    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (readerMode == 0 && pages.isNotEmpty()) {
            currentPageIndex = listState.firstVisibleItemIndex
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        if (readerMode != 0 && pages.isNotEmpty()) {
            currentPageIndex = pagerState.currentPage
        }
    }

    fun loadChapter() {
        val entry = sourceEntry ?: run {
            loading = false
            error = "找不到插件: $sourceKey"
            return
        }
        loading = true
        error = null
        scope.launch {
            val local = container.localChapterFiles(sourceKey, workId, chapterId)
            if (local != null) {
                pages = local.map { f ->
                    PageImage(url = f.toURI().toString(), headers = emptyMap())
                }
                loading = false
                return@launch
            }
            runCatching {
                container.jsEngine.chapter(sourceKey, entry.file, workId, chapterId)
            }.onSuccess { result ->
                pages = result
                loading = false
            }.onFailure { err ->
                error = err.message ?: "加载失败"
                loading = false
            }
        }
    }

    LaunchedEffect(sourceKey, workId, chapterId) {
        loadChapter()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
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
                            text = "章节加载失败：$error",
                            color = Color.White,
                            style = MiuixTheme.textStyles.body2,
                        )
                        Button(
                            onClick = { loadChapter() },
                            colors = ButtonDefaults.buttonColorsPrimary(),
                        ) {
                            Text("重试", color = Color.White)
                        }
                    }
                }
            }
            pages.isEmpty() -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("没有可阅读的图片页", color = Color.White)
                }
            }
            readerMode == 0 -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { showChrome = !showChrome })
                        },
                ) {
                    itemsIndexed(pages, key = { idx, p -> "${idx}_${p.url}" }) { _, page ->
                        ReaderPageImage(
                            page = page,
                            contentScale = ContentScale.FillWidth,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
            else -> {
                val rtl = readerMode == 2
                HorizontalPager(
                    state = pagerState,
                    reverseLayout = rtl,
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(Unit) {
                            detectTapGestures(onTap = { showChrome = !showChrome })
                        },
                ) { idx ->
                    val page = pages[idx]
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        ReaderPageImage(
                            page = page,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }

        // Bottom-right persistent page badge
        if (pages.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(WindowInsets.navigationBars.asPaddingValues())
                    .padding(12.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = "${currentPageIndex + 1} / ${pages.size}",
                    style = MiuixTheme.textStyles.footnote2,
                    color = Color.White,
                )
            }
        }

        // Top & Bottom Floating Chrome
        AnimatedVisibility(
            visible = showChrome,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(WindowInsets.statusBars.asPaddingValues())
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Back),
                        contentDescription = "返回",
                        tint = Color.White,
                        modifier = Modifier.size(24.dp),
                    )
                }
                Text(
                    text = title.ifBlank { workId },
                    style = MiuixTheme.textStyles.headline2,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .weight(1f)
                        .padding(horizontal = 8.dp),
                )
                IconButton(onClick = { showModeSheet = true }) {
                    Icon(
                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Settings),
                        contentDescription = "阅读模式",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
        }

        AnimatedVisibility(
            visible = showChrome && pages.size > 1,
            enter = fadeIn(),
            exit = fadeOut(),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.72f))
                    .padding(WindowInsets.navigationBars.asPaddingValues())
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Slider(
                    value = if (pages.size <= 1) 0f else currentPageIndex.toFloat() / (pages.size - 1),
                    onValueChange = { fraction ->
                        val target = (fraction * (pages.size - 1)).toInt().coerceIn(0, pages.lastIndex)
                        currentPageIndex = target
                        scope.launch {
                            if (readerMode == 0) {
                                listState.scrollToItem(target)
                            } else {
                                pagerState.scrollToPage(target)
                            }
                        }
                    },
                )
            }
        }

        OverlayBottomSheet(
            show = showModeSheet,
            title = "阅读模式",
            onDismissRequest = { showModeSheet = false },
        ) {
            Column(modifier = Modifier.padding(bottom = 24.dp)) {
                listOf(
                    0 to "条漫纵向滚动",
                    1 to "普通从左向右翻页",
                    2 to "日漫从右向左翻页",
                ).forEach { (mode, label) ->
                    RadioButtonPreference(
                        title = label,
                        selected = readerMode == mode,
                        onClick = {
                            readerMode = mode
                            showModeSheet = false
                            scope.launch { container.updateSettings { it.copy(readerMode = mode) } }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderPageImage(
    page: PageImage,
    contentScale: ContentScale,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val req = remember(page.url, page.headers) {
        ImageRequest.Builder(context)
            .data(page.url)
            .apply {
                if (page.headers.isNotEmpty()) {
                    val nb = NetworkHeaders.Builder()
                    page.headers.forEach { (k, v) -> nb.set(k, v) }
                    httpHeaders(nb.build())
                }
            }
            .build()
    }
    AsyncImage(
        model = req,
        contentDescription = null,
        contentScale = contentScale,
        modifier = modifier,
    )
}

