package com.hentaipark.hentai_park.miuix.ui.screens

import android.view.ViewGroup
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.ui.PlayerView
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.HistoryRecord
import com.hentaipark.hentai_park.miuix.model.VideoSourceItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme

@OptIn(androidx.media3.common.util.UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    sourceKey: String,
    workId: String,
    title: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenVerify: (String, String) -> Unit,
) {
    val context = LocalContext.current
    val settings by container.settings.collectAsState()
    val historyDoc by container.history.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()

    val entry = remember(sourceKey) { container.findSource(sourceKey) }

    var sources by remember { mutableStateOf<List<VideoSourceItem>>(emptyList()) }
    var selected by remember { mutableStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<Throwable?>(null) }
    var workTitle by remember { mutableStateOf(title) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }
    var positionMs by remember { mutableLongStateOf(0L) }

    val resumeFrom = remember(sourceKey, workId) {
        historyDoc.records.firstOrNull { it.sourceKey == sourceKey && it.id == workId }?.page?.toLong() ?: 0L
    }

    LaunchedEffect(sourceKey, workId) {
        val src = entry ?: run {
            loading = false
            error = IllegalStateException("找不到插件: $sourceKey")
            return@LaunchedEffect
        }
        loading = true
        error = null
        runCatching {
            val detail = runCatching { container.jsEngine.detail(src.key, src.file, workId) }.getOrNull()
            if (detail != null) {
                workTitle = detail.title
                container.recordHistory(
                    HistoryRecord(
                        sourceKey = detail.sourceKey,
                        id = detail.id,
                        title = detail.title,
                        cover = detail.cover,
                        coverAspect = detail.coverAspect,
                    ),
                )
            }
            var list = container.jsEngine.videos(src.key, src.file, workId)
            if (list.isEmpty()) {
                list = container.jsEngine.webVideo(src.key, src.file, workId)
            }
            list
        }.onSuccess { list ->
            sources = list
            selected = list.indexOfFirst { it.preferred }.takeIf { it >= 0 } ?: 0
            loading = false
            if (list.isEmpty()) {
                error = IllegalStateException("站点未返回可播放的视频地址")
            }
        }.onFailure { err ->
            error = err
            loading = false
        }
    }

    LaunchedEffect(sources, selected) {
        val item = sources.getOrNull(selected) ?: return@LaunchedEffect
        val headers = item.headers.toMutableMap()
        if (headers.keys.none { it.equals("Referer", true) }) {
            headers["Referer"] = item.url.substringBefore("/", item.url)
        }
        val http = DefaultHttpDataSource.Factory()
            .setDefaultRequestProperties(headers)
            .setAllowCrossProtocolRedirects(true)
        val dataSource = DefaultDataSource.Factory(context, http)
        val mediaSource = DefaultMediaSourceFactory(dataSource)
            .createMediaSource(MediaItem.fromUri(item.url))
        player.setMediaSource(mediaSource)
        player.prepare()
        if (resumeFrom > 0) player.seekTo(resumeFrom * 1000)
        player.play()
    }

    DisposableEffect(Unit) {
        val listener = object : Player.Listener {
            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int,
            ) {
                positionMs = newPosition.positionMs
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    // 播放进度保存（每 10 秒写回历史）
    LaunchedEffect(player) {
        while (true) {
            kotlinx.coroutines.delay(10_000)
            val pos = player.currentPosition
            if (pos <= 0) continue
            runCatching {
                container.recordHistory(
                    HistoryRecord(
                        sourceKey = sourceKey,
                        id = workId,
                        title = workTitle,
                        chapterTitle = "播放至 ${pos / 1000} 秒",
                        page = (pos / 1000).toInt(),
                    ),
                )
            }
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = workTitle.ifBlank { "视频" },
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
                .background(Color.Black)
                .padding(top = innerPadding.calculateTopPadding()),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                when {
                    loading -> InfiniteProgressIndicator()
                    error != null -> Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = "视频加载失败：${error?.message}",
                            color = MiuixTheme.colorScheme.error,
                        )
                        ParkConfirmationAction(error, sourceKey, onOpenVerify)
                    }
                    else -> AndroidView(
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                this.player = player
                                layoutParams = ViewGroup.LayoutParams(
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                    ViewGroup.LayoutParams.MATCH_PARENT,
                                )
                                useController = true
                            }
                        },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }

            if (sources.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(sources.indices.toList(), key = { it }) { idx ->
                        ParkTagPill(
                            text = sources[idx].label.ifBlank { sources[idx].quality.ifBlank { "线路 ${idx + 1}" } },
                            selected = selected == idx,
                            onClick = {
                                if (selected != idx) {
                                    selected = idx
                                }
                            },
                        )
                    }
                }
            }

            Text(
                text = "支持拖动进度条；返回时自动保存播放位置",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            if (!settings.keepScreenOn) {
                Text(
                    text = "提示：已关闭常亮，播放时屏幕可能自动熄灭",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

