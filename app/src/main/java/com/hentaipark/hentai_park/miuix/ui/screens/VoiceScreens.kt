package com.hentaipark.hentai_park.miuix.ui.screens

import android.view.ViewGroup
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.VoiceNodeEntry
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 站点语音目录：插件 `voiceDirectory` 返回目录/音频节点，`voiceResource` 解析可播放地址。
 * 音频用 media3 在弹层内播放。
 */
@Composable
fun VoiceScreen(
    sourceKey: String,
    workId: String,
    title: String,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf { listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f }
    }
    val sourceEntry = remember(sourceKey) { container.findSource(sourceKey) }

    var stack by remember { mutableStateOf<List<VoiceNodeEntry>>(emptyList()) }
    var nodes by remember { mutableStateOf<List<VoiceNodeEntry>>(emptyList()) }
    var hasNext by remember { mutableStateOf(false) }
    var page by remember { mutableIntStateOf(1) }
    var loading by remember { mutableStateOf(true) }
    var loadingMore by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var playback by remember { mutableStateOf<VoicePlayback?>(null) }

    val currentDir = stack.lastOrNull()?.id ?: workId

    fun load(resetPage: Boolean) {
        val entry = sourceEntry ?: run {
            loading = false
            error = "找不到插件: $sourceKey"
            return
        }
        val targetPage = if (resetPage) 1 else page
        scope.launch {
            if (resetPage) loading = true else loadingMore = true
            error = null
            runCatching {
                container.jsEngine.voiceDirectory(sourceKey, entry.file, workId, currentDir, targetPage)
            }.onSuccess { payload ->
                val items = payload["items"]?.jsonArray
                    ?.mapNotNull { el -> el as? JsonObject }
                    ?.map { obj ->
                        VoiceNodeEntry(
                            id = obj["id"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            name = obj["name"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                            type = obj["type"]?.jsonPrimitive?.contentOrNull ?: "file",
                            subtitleIds = obj["subtitleIds"]?.jsonArray
                                ?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList(),
                        )
                    }
                    ?.filter { it.id.isNotBlank() }
                    ?: emptyList()
                nodes = if (resetPage) items else nodes + items
                hasNext = payload["hasNext"]?.jsonPrimitive?.contentOrNull == "true"
                page = targetPage + 1
            }.onFailure { err ->
                error = err.message ?: "加载失败"
            }
            loading = false
            loadingMore = false
        }
    }

    LaunchedEffect(currentDir) {
        load(resetPage = true)
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = stack.lastOrNull()?.name?.ifBlank { title } ?: title,
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
                onBack = onBack,
            )
        },
    ) { contentPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(contentPadding),
        ) {
            when {
                loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator()
                }
                error != null -> Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        text = error!!,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.error,
                    )
                    TextButton(text = "重试", onClick = { load(resetPage = true) }, modifier = Modifier.padding(top = 8.dp))
                }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    if (stack.isNotEmpty()) {
                        item(key = "up") {
                            TextButton(
                                text = "返回上级目录",
                                onClick = { stack = stack.dropLast(1) },
                            )
                        }
                    }
                    items(nodes, key = { it.id }) { node ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (node.type == "directory") {
                                        stack = stack + node
                                    } else {
                                        val entry = sourceEntry ?: return@clickable
                                        scope.launch {
                                            runCatching {
                                                val json = container.jsEngine.voiceResource(
                                                    sourceKey, entry.file, workId, node.id,
                                                )
                                                val url = json["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                                if (url.isBlank()) error("资源地址为空") else
                                                    playback = VoicePlayback(url, node.name.ifBlank { node.id })
                                            }.onFailure { error = it.message ?: "解析失败" }
                                        }
                                    }
                                },
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = node.name.ifBlank { node.id },
                                        style = MiuixTheme.textStyles.body1,
                                    )
                                    Text(
                                        text = when (node.type) {
                                            "directory" -> "目录"
                                            "audio" -> "音频"
                                            "video" -> "视频"
                                            "subtitle" -> "字幕"
                                            "image" -> "图片"
                                            else -> node.type
                                        },
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                if (node.type == "directory") {
                                    Text(
                                        text = "›",
                                        style = MiuixTheme.textStyles.title3,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                } else {
                                    TextButton(
                                        text = "播放",
                                        onClick = {
                                            val entry = sourceEntry ?: return@TextButton
                                            scope.launch {
                                                runCatching {
                                                    val json = container.jsEngine.voiceResource(
                                                        sourceKey, entry.file, workId, node.id,
                                                    )
                                                    val url = json["url"]?.jsonPrimitive?.contentOrNull.orEmpty()
                                                    if (url.isBlank()) error("资源地址为空") else
                                                        playback = VoicePlayback(url, node.name.ifBlank { node.id })
                                                }.onFailure { error = it.message ?: "解析失败" }
                                            }
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (hasNext) {
                        item(key = "more") {
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                TextButton(
                                    text = if (loadingMore) "加载中…" else "加载更多",
                                    onClick = { if (!loadingMore) load(resetPage = false) },
                                )
                            }
                        }
                    }
                    if (nodes.isEmpty()) {
                        item(key = "empty") {
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(160.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    "该目录为空",
                                    style = MiuixTheme.textStyles.body2,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
            val playbackState = playback
            if (playbackState != null) {
                VoicePlaybackDialog(
                    url = playbackState.url,
                    title = playbackState.title,
                    onDismiss = { playback = null },
                )
            }
        }
    }
}

private data class VoicePlayback(val url: String, val title: String)

@Composable
private fun VoicePlaybackDialog(url: String, title: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val player = remember(url) {
        ExoPlayer.Builder(context).build().apply { playWhenReady = true }
    }
    DisposableEffect(player) {
        onDispose { player.release() }
    }
    LaunchedEffect(url) {
        player.setMediaItem(MediaItem.fromUri(url))
        player.prepare()
    }
    Dialog(onDismissRequest = onDismiss) {
        Card(insideMargin = PaddingValues(14.dp)) {
            Text(title, style = MiuixTheme.textStyles.headline1, maxLines = 2)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(200.dp)
                    .padding(top = 10.dp),
            ) {
                AndroidView(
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
                    update = { it.player = player },
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(text = "关闭", onClick = onDismiss)
            }
        }
    }
}
