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
import com.hentaipark.hentai_park.miuix.model.ChapterItem
import com.hentaipark.hentai_park.miuix.model.HistoryRecord
import com.hentaipark.hentai_park.miuix.model.VideoSourceItem
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkConfirmationAction
import com.hentaipark.hentai_park.miuix.ui.components.LiveChatDialog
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
    onEnded: (() -> Unit)? = null,
    trailingLabel: String? = null,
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
    var chapters by remember { mutableStateOf<List<ChapterItem>>(emptyList()) }
    var playingChapterId by remember { mutableStateOf<String?>(null) }
    var showChat by remember { mutableStateOf(false) }
    var liveChatAvailable by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordStatus by remember { mutableStateOf<String?>(null) }
    val recordJob = remember { androidx.compose.runtime.mutableStateOf<kotlinx.coroutines.Job?>(null) }

    val player = remember {
        ExoPlayer.Builder(context).build().apply {
            playWhenReady = true
        }
    }
    var positionMs by remember { mutableLongStateOf(0L) }

    val resumeFrom = remember(sourceKey, workId) {
        historyDoc.records.firstOrNull { it.sourceKey == sourceKey && it.id == workId }?.page?.toLong() ?: 0L
    }

    LaunchedEffect(sourceKey, workId, playingChapterId) {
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
                chapters = detail.chapters.filter { it.id.isNotBlank() }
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
            var list = container.jsEngine.videos(src.key, src.file, workId, playingChapterId)
            liveChatAvailable = container.jsEngine.cachedManifest(src.key)?.capabilities?.liveChat == true
            if (list.isEmpty() && playingChapterId == null) {
                list = container.jsEngine.webVideo(src.key, src.file, workId)
            }
            list
        }.onSuccess { list ->
            sources = list
            selected = list.indexOfFirst { it.preferred }.takeIf { it >= 0 } ?: 0
            loading = false
            if (list.isEmpty()) {
                error = IllegalStateException(
                    if (playingChapterId != null) "该选集没有可播放的线路" else "站点未返回可播放的视频地址",
                )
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
        if (playingChapterId == null && resumeFrom > 0) player.seekTo(resumeFrom * 1000)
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
            recordJob.value?.cancel()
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
                        chapterId = playingChapterId,
                        chapterTitle = chapters.firstOrNull { it.id == playingChapterId }?.title
                            ?: "播放至 ${pos / 1000} 秒",
                        page = (pos / 1000).toInt(),
                    ),
                )
            }
        }
    }

    // 播放结束回调（连播用）：轮询播放器状态，结束后触发一次
    LaunchedEffect(player, sources) {
        if (onEnded == null || sources.isEmpty()) return@LaunchedEffect
        while (true) {
            kotlinx.coroutines.delay(500)
            if (player.playbackState == Player.STATE_ENDED) {
                onEnded?.invoke()
                break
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

            if (chapters.size > 1) {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(chapters, key = { it.id }) { chapter ->
                        ParkTagPill(
                            text = chapter.title,
                            selected = playingChapterId == chapter.id,
                            onClick = {
                                if (playingChapterId != chapter.id) {
                                    playingChapterId = chapter.id
                                }
                            },
                        )
                    }
                }
            }

            if (liveChatAvailable) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                ) {
                    ParkTagPill(
                        text = "直播弹幕",
                        selected = showChat,
                        onClick = { showChat = true },
                    )
                }
            }

            val playable = sources.getOrNull(selected)
            if (playable != null && playable.url.contains(".m3u8", ignoreCase = true)) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ParkTagPill(
                        text = if (recording) "停止录制" else "录制直播",
                        selected = recording,
                        onClick = {
                            if (recording) {
                                recordJob.value?.cancel()
                                recording = false
                                recordStatus = "已停止录制"
                            } else {
                                recording = true
                                recordStatus = "录制中…"
                                val file = java.io.File(
                                    container.downloadsDir,
                                    "${sourceKey}_${workId}_live_${System.currentTimeMillis()}.ts",
                                )
                                recordJob.value = scope.launch {
                                    runCatching {
                                        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                                            com.hentaipark.hentai_park.miuix.data.LiveRecorder.record(
                                                url = playable.url,
                                                headers = playable.headers,
                                                target = file,
                                            ) { segments, bytes ->
                                                recordStatus = "录制中：$segments 片 / ${bytes / 1024 / 1024} MB"
                                            }
                                        }
                                    }.onSuccess { done ->
                                        recordStatus = "已保存 ${done.segments} 片（${done.bytes / 1024 / 1024} MB）到 ${done.file.name}"
                                    }.onFailure { err ->
                                        if (err is kotlinx.coroutines.CancellationException) {
                                            recordStatus = "已停止录制"
                                        } else {
                                            recordStatus = "录制失败：${err.message}"
                                        }
                                    }
                                    recording = false
                                }
                            }
                        },
                    )
                    if (recordStatus != null) {
                        Text(
                            text = recordStatus.orEmpty(),
                            style = MiuixTheme.textStyles.footnote2,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            }

            if (showChat) {
                val src = entry
                if (src != null) {
                    LiveChatDialog(
                        container = container,
                        sourceKey = sourceKey,
                        scriptPath = src.file,
                        roomId = workId,
                        onDismiss = { showChat = false },
                    )
                }
            }

            if (trailingLabel != null) {
                Text(
                    text = "连播：$trailingLabel，播放结束后自动切换下一部",
                    style = MiuixTheme.textStyles.footnote2,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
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

