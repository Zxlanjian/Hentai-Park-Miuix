package com.hentaipark.hentai_park.miuix.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.DownloadStatus
import com.hentaipark.hentai_park.miuix.model.DownloadTaskItem
import androidx.compose.ui.platform.LocalContext
import androidx.documentfile.provider.DocumentFile
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkCoverImage
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun DownloadsScreen(
    container: AppContainer,
    shellBottomPadding: PaddingValues,
    onOpenDetail: (String, String) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val downloadsDoc by container.downloads.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var exportTask by remember { mutableStateOf<DownloadTaskItem?>(null) }
    var pendingPdfTask by remember { mutableStateOf<DownloadTaskItem?>(null) }

    fun runExport(uri: android.net.Uri?, asPdf: Boolean) {
        val task = exportTask
        exportTask = null
        if (uri == null || task == null) return
        scope.launch {
            runCatching {
                val files = container.localChapterFiles(task.sourceKey, task.workId, task.chapterId)
                    ?: error("本地图片缺失")
                val stream = context.contentResolver.openOutputStream(uri)
                    ?: error("无法写入目标文件")
                stream.use { out ->
                    if (asPdf) {
                        container.exportService.exportPdf(files, out)
                    } else {
                        container.exportService.exportCbz(files, out)
                    }
                }
            }
        }
    }

    val cbzLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> runExport(uri, asPdf = false) }
    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf"),
    ) { uri -> runExport(uri, asPdf = true) }

    val pdfTreeLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree(),
    ) { uri ->
        val task = pendingPdfTask
        pendingPdfTask = null
        if (uri == null || task == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val files = container.localChapterFiles(task.sourceKey, task.workId, task.chapterId)
                    ?: error("本地图片缺失")
                val dir = DocumentFile.fromTreeUri(context, uri) ?: error("无法访问所选目录")
                val base = "${task.title}_${task.chapterTitle ?: "chapter"}"
                    .replace(Regex("""[/\\:*?"<>|]"""), "_")
                container.exportService.exportPdfSplit(
                    files = files,
                    pagesPerFile = settings.pdfPagesPerFile,
                    baseName = base,
                ) { name ->
                    val doc = dir.createFile("application/pdf", name) ?: error("无法创建 $name")
                    context.contentResolver.openOutputStream(doc.uri) ?: error("无法写入 $name")
                }
            }
        }
    }

    var filterStatus by remember { mutableStateOf("ALL") }
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val filteredTasks = remember(downloadsDoc.tasks, filterStatus) {
        when (filterStatus) {
            "RUNNING" -> downloadsDoc.tasks.filter { it.status == DownloadStatus.RUNNING || it.status == DownloadStatus.QUEUED }
            "COMPLETED" -> downloadsDoc.tasks.filter { it.status == DownloadStatus.COMPLETED }
            "FAILED" -> downloadsDoc.tasks.filter { it.status == DownloadStatus.FAILED }
            else -> downloadsDoc.tasks
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "下载",
                largeTitle = "下载",
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isScrolled,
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
                item(key = "filter_pills") {
                    val filters = listOf(
                        "ALL" to "全部 (${downloadsDoc.tasks.size})",
                        "RUNNING" to "进行中",
                        "COMPLETED" to "已完成",
                        "FAILED" to "失败",
                    )
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(bottom = 8.dp),
                    ) {
                        items(filters, key = { it.first }) { (key, label) ->
                            ParkTagPill(
                                text = label,
                                selected = filterStatus == key,
                                onClick = { filterStatus = key },
                            )
                        }
                    }
                }

                if (filteredTasks.isEmpty()) {
                    item(key = "empty_downloads") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 80.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = rememberSymbolPainter(MiuixIcons.Symbol.Download),
                                    contentDescription = null,
                                    modifier = Modifier.size(36.dp),
                                    tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                Text(
                                    text = "暂无下载任务",
                                    style = MiuixTheme.textStyles.headline2,
                                )
                                Text(
                                    text = "在作品详情页点击「下载」可离线缓存章节图集",
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                } else {
                    items(filteredTasks, key = { it.taskId }) { task ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 5.dp),
                            insideMargin = PaddingValues(12.dp),
                            onClick = { onOpenDetail(task.sourceKey, task.workId) },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                ParkCoverImage(
                                    url = task.cover,
                                    blurred = settings.blurCovers,
                                    modifier = Modifier
                                        .width(56.dp)
                                        .height(74.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                )
                                Spacer(Modifier.width(12.dp))
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = task.title,
                                        style = MiuixTheme.textStyles.headline2,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val subtitle = buildString {
                                        append(task.sourceKey)
                                        task.chapterTitle?.let { append(" · ").append(it) }
                                    }
                                    Text(
                                        text = subtitle,
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    val progress = if (task.totalPages > 0) {
                                        (task.completedPages.toFloat() / task.totalPages).coerceIn(0f, 1f)
                                    } else {
                                        0f
                                    }
                                    LinearProgressIndicator(progress = progress)
                                    val statusLabel = when (task.status) {
                                        DownloadStatus.COMPLETED -> "已完成 (${task.completedPages}/${task.totalPages})"
                                        DownloadStatus.FAILED -> "失败: ${task.errorMessage ?: "未知错误"}"
                                        DownloadStatus.RUNNING -> "下载中 ${task.completedPages}/${task.totalPages}"
                                        DownloadStatus.PAUSED -> "已暂停"
                                        DownloadStatus.QUEUED -> "排队中"
                                    }
                                    Text(
                                        text = statusLabel,
                                        style = MiuixTheme.textStyles.footnote2,
                                        color = if (task.status == DownloadStatus.FAILED) {
                                            MiuixTheme.colorScheme.error
                                        } else {
                                            MiuixTheme.colorScheme.onSurfaceVariantSummary
                                        },
                                    )
                                }
                                if (task.status == DownloadStatus.COMPLETED && task.chapterId != null) {
                                    TextButton(
                                        text = "CBZ",
                                        onClick = {
                                            exportTask = task
                                            cbzLauncher.launch("${task.title}_${task.chapterTitle ?: "chapter"}.cbz")
                                        },
                                    )
                                    TextButton(
                                        text = if (settings.pdfPagesPerFile > 0) "PDF 分卷" else "PDF",
                                        onClick = {
                                            if (settings.pdfPagesPerFile > 0) {
                                                pendingPdfTask = task
                                                pdfTreeLauncher.launch(null)
                                            } else {
                                                exportTask = task
                                                pdfLauncher.launch("${task.title}_${task.chapterTitle ?: "chapter"}.pdf")
                                            }
                                        },
                                    )
                                }
                                if (task.status == DownloadStatus.RUNNING || task.status == DownloadStatus.QUEUED) {
                                    TextButton(
                                        text = "暂停",
                                        onClick = { container.pauseDownload(task.taskId) },
                                    )
                                } else {
                                    TextButton(
                                        text = if (task.status == DownloadStatus.FAILED) "重试" else "继续",
                                        onClick = { scope.launch { runCatching { container.resumeDownload(task.taskId) } } },
                                    )
                                }
                                IconButton(
                                    onClick = { scope.launch { container.removeDownloadTask(task.taskId) } },
                                ) {
                                    Icon(
                                        painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete),
                                        contentDescription = "删除下载",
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






