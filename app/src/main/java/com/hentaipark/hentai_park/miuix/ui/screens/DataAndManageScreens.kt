package com.hentaipark.hentai_park.miuix.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.data.BackupOptions
import com.hentaipark.hentai_park.miuix.data.SubscriptionUpdateResult
import com.hentaipark.hentai_park.miuix.model.BackupFileInfo
import com.hentaipark.hentai_park.miuix.model.BlockPresetState
import com.hentaipark.hentai_park.miuix.model.SourceCategory
import com.hentaipark.hentai_park.miuix.model.SourceManifest
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkBarIconButton
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Add
import top.yukonga.miuix.kmp.icon.symbol.Delete
import top.yukonga.miuix.kmp.icon.symbol.Refresh
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun formatBytes(bytes: Long): String {
    if (bytes < 1024) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024) return "%.1f KB".format(kb)
    val mb = kb / 1024.0
    if (mb < 1024) return "%.1f MB".format(mb)
    return "%.2f GB".format(mb / 1024.0)
}

private fun latestCheckLabel(last: Long): String {
    if (last <= 0L) return "尚未检查过"
    val fmt = SimpleDateFormat("MM-dd HH:mm", Locale.getDefault())
    val minutes = ((System.currentTimeMillis() - last) / 60_000).coerceAtLeast(0)
    val ago = when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes} 分钟前"
        minutes < 1440 -> "${minutes / 60} 小时前"
        else -> "${minutes / 1440} 天前"
    }
    return "上次检查：${fmt.format(Date(last))}（$ago）"
}
private fun formatTime(ms: Long): String {
    if (ms <= 0L) return "从未"
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(ms))
}

@Composable
fun BackupScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()

    var backups by remember { mutableStateOf(container.backupService.listBackups()) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var selectedBackup by remember { mutableStateOf<BackupFileInfo?>(null) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    var optLibrary by remember { mutableStateOf(true) }
    var optSettings by remember { mutableStateOf(true) }
    var optSources by remember { mutableStateOf(true) }
    var optCredentials by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            runCatching {
                val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                    ?: error("无法读取所选文件")
                container.backupService.restoreFromBytes(bytes)
            }.onSuccess { sum ->
                statusBanner = "已恢复：收藏 ${sum.importedWorks} 部 · 作者 ${sum.importedAuthors} 位 · 历史 ${sum.importedHistory} 条 · 站点 ${sum.importedSources} 个"
            }.onFailure { err ->
                statusBanner = "恢复失败：${err.message}"
            }
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "备份与恢复",
                largeTitle = "备份与恢复",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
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
                if (statusBanner != null) {
                    item(key = "banner") {
                        Text(
                            text = statusBanner!!,
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                        )
                    }
                }

                item(key = "actions") {
                    SmallTitle(text = "操作")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "创建备份 (.parkbak)",
                            summary = "导出收藏、作者收藏、历史、设置与站点配置",
                            onClick = { showCreateDialog = true },
                        )
                        ArrowPreference(
                            title = "从文件恢复",
                            summary = "选择原版或本版的 .parkbak 备份文件进行合并恢复",
                            onClick = { importLauncher.launch(arrayOf("*/*")) },
                        )
                    }
                }

                item(key = "auto_backup") {
                    SmallTitle(text = "自动备份")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        val hours = listOf(0, 12, 24, 72, 168)
                        val hourLabels = listOf("关闭", "每 12 小时", "每天", "每 3 天", "每周")
                        OverlayDropdownPreference(
                            title = "自动备份频率",
                            items = hourLabels,
                            selectedIndex = hours.indexOf(settings.autoBackupHours).coerceAtLeast(0),
                            onSelectedIndexChange = { idx ->
                                scope.launch { container.updateSettings { it.copy(autoBackupHours = hours[idx]) } }
                            },
                        )
                        val keeps = listOf(1, 2, 3, 5, 10)
                        val keepLabels = listOf("保留 1 份", "保留 2 份", "保留 3 份", "保留 5 份", "保留 10 份")
                        OverlayDropdownPreference(
                            title = "自动备份保留份数",
                            items = keepLabels,
                            selectedIndex = keeps.indexOf(settings.autoBackupKeep).coerceAtLeast(2),
                            onSelectedIndexChange = { idx ->
                                scope.launch { container.updateSettings { it.copy(autoBackupKeep = keeps[idx]) } }
                            },
                        )
                        ArrowPreference(
                            title = "上次自动备份",
                            summary = formatTime(settings.lastAutoBackup),
                            onClick = {},
                        )
                        ArrowPreference(
                            title = "备份目录",
                            summary = container.backupService.backupsDir.absolutePath,
                            onClick = {},
                        )
                    }
                }

                item(key = "local_list_hdr") {
                    SmallTitle(text = "本机备份 (${backups.size})")
                }

                if (backups.isEmpty()) {
                    item(key = "empty_bak") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp),
                        ) {
                            Text(
                                text = "暂无本地 .parkbak 备份文件",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                } else {
                    items(backups, key = { it.path }) { info ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            insideMargin = PaddingValues(14.dp),
                            onClick = { selectedBackup = info },
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(info.name, style = MiuixTheme.textStyles.headline2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(
                                        text = "${if (info.origin == "automatic") "自动" else "手动"} · ${formatBytes(info.sizeBytes)} · ${formatTime(info.createdAt)}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Text("操作", style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }

    OverlayDialog(
        show = showCreateDialog,
        title = "选择备份内容",
        onDismissRequest = { showCreateDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CheckboxPreference(title = "书架收藏、作者收藏、订阅与历史", checked = optLibrary, onCheckedChange = { optLibrary = it })
            CheckboxPreference(title = "应用设置", checked = optSettings, onCheckedChange = { optSettings = it })
            CheckboxPreference(title = "站点配置与启用状态", checked = optSources, onCheckedChange = { optSources = it })
            CheckboxPreference(
                title = "包含账号凭据（不加密）",
                checked = optCredentials,
                enabled = optSources,
                onCheckedChange = { optCredentials = it },
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = { showCreateDialog = false }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "立即创建",
                    onClick = {
                        showCreateDialog = false
                        scope.launch {
                            runCatching {
                                container.backupService.createBackup(
                                    BackupOptions(optLibrary, optSettings, optSources, optCredentials, automatic = false),
                                )
                            }.onSuccess { file ->
                                backups = container.backupService.listBackups()
                                statusBanner = "已创建备份：${file.name}"
                            }.onFailure { err ->
                                statusBanner = "创建备份失败：${err.message}"
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    OverlayDialog(
        show = selectedBackup != null,
        title = selectedBackup?.name ?: "",
        summary = "选择要对该备份执行的操作",
        onDismissRequest = { selectedBackup = null },
    ) {
        val target = selectedBackup
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                onClick = {
                    if (target != null) {
                        selectedBackup = null
                        scope.launch {
                            runCatching {
                                val bytes = File(target.path).readBytes()
                                container.backupService.restoreFromBytes(bytes)
                            }.onSuccess { sum ->
                                statusBanner = "已从 ${target.name} 恢复：收藏 ${sum.importedWorks} 部 · 作者 ${sum.importedAuthors} 位 · 历史 ${sum.importedHistory} 条"
                            }.onFailure { err ->
                                statusBanner = "恢复失败：${err.message}"
                            }
                        }
                    }
                },
                colors = ButtonDefaults.buttonColorsPrimary(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("合并恢复到此设备", color = MiuixTheme.colorScheme.onPrimary)
            }
            TextButton(
                text = "分享 / 另存为",
                onClick = {
                    if (target != null) {
                        selectedBackup = null
                        runCatching {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.files",
                                File(target.path),
                            )
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "application/octet-stream"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "分享备份文件"))
                        }.onFailure { err ->
                            statusBanner = "分享失败：${err.message}"
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
            TextButton(
                text = "删除此备份",
                onClick = {
                    if (target != null) {
                        File(target.path).delete()
                        backups = container.backupService.listBackups()
                        selectedBackup = null
                        statusBanner = "已删除 ${target.name}"
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
fun StorageScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val allPlugins by container.plugins.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    var summaryMap by remember { mutableStateOf(container.getStorageSummary()) }
    var note by remember { mutableStateOf<String?>(null) }
    var showClearCookieDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "存储",
                largeTitle = "存储",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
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
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                if (note != null) {
                    item(key = "note") {
                        Text(note!!, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.primary, modifier = Modifier.padding(16.dp))
                    }
                }
                item(key = "sizes") {
                    SmallTitle(text = "空间占用")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "图片与媒体缓存",
                            summary = "${formatBytes(summaryMap["imageCache"] ?: 0L)}（点击清除）",
                            onClick = {
                                scope.launch {
                                    container.clearImageCache()
                                    summaryMap = container.getStorageSummary()
                                    note = "已清理图片缓存"
                                }
                            },
                        )
                        ArrowPreference(
                            title = "离线下载文件",
                            summary = "${formatBytes(summaryMap["downloads"] ?: 0L)} · ${container.downloadsDir.absolutePath}",
                            onClick = {},
                        )
                        ArrowPreference(
                            title = "本地备份文件 (.parkbak)",
                            summary = formatBytes(summaryMap["backups"] ?: 0L),
                            onClick = {},
                        )
                        ArrowPreference(
                            title = "书库与设置数据",
                            summary = formatBytes(summaryMap["data"] ?: 0L),
                            onClick = {},
                        )
                    }
                }

                item(key = "site_cookies") {
                    SmallTitle(text = "站点数据")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "清除某个站点的 Cookie",
                            summary = "按站点分区清理登录状态与验证 Cookie",
                            onClick = { showClearCookieDialog = true },
                        )
                    }
                }
            }
        }
    }

    OverlayDialog(
        show = showClearCookieDialog,
        title = "选择要清除 Cookie 的站点",
        onDismissRequest = { showClearCookieDialog = false },
    ) {
        LazyColumn(modifier = Modifier.height(320.dp)) {
            items(allPlugins.take(40), key = { it.key }) { p ->
                ArrowPreference(
                    title = p.name,
                    summary = p.key,
                    onClick = {
                        scope.launch {
                            container.clearSourceCookies(p.key)
                            note = "已清除 ${p.name} 的 Cookie"
                            showClearCookieDialog = false
                        }
                    },
                )
            }
        }
    }
}

@Composable
fun CategoryManageScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val libraryDoc by container.library.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    var showAdd by remember { mutableStateOf(false) }
    var renameTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "管理分类",
                largeTitle = "管理分类",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    ParkBarIconButton(
                        symbol = MiuixIcons.Symbol.Add,
                        contentDescription = "新建分类",
                        onClick = { showAdd = true },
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                itemsIndexed(libraryDoc.categories, key = { _, c -> c.id }) { idx, cat ->
                    val count = libraryDoc.works.count { it.categoryId == cat.id }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        insideMargin = PaddingValues(14.dp),
                        onClick = { renameTarget = cat.id to cat.name },
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.name, style = MiuixTheme.textStyles.headline2)
                                Text("$count 部作品", style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            if (idx > 0) {
                                TextButton(text = "上移", onClick = { scope.launch { container.moveCategoryOrder(cat.id, -1) } })
                            }
                            if (cat.id != "default") {
                                IconButton(onClick = { scope.launch { container.deleteCategory(cat.id) } }) {
                                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete), contentDescription = "删除", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val addState = rememberTextFieldState()
    OverlayDialog(show = showAdd, title = "新建分类", onDismissRequest = { showAdd = false }) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(state = addState, label = "分类名称", useLabelAsPlaceholder = true)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = { showAdd = false }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "添加",
                    onClick = {
                        scope.launch { container.addCategory(addState.text.toString()) }
                        showAdd = false
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    val renameState = rememberTextFieldState(renameTarget?.second ?: "")
    OverlayDialog(show = renameTarget != null, title = "重命名分类", onDismissRequest = { renameTarget = null }) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(state = renameState, label = "新名称", useLabelAsPlaceholder = true)
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = { renameTarget = null }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "保存",
                    onClick = {
                        renameTarget?.let { (id, _) ->
                            scope.launch { container.renameCategory(id, renameState.text.toString()) }
                        }
                        renameTarget = null
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
fun DomainOrderScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()

    val ordered = remember(settings.domainOrder) {
        (settings.domainOrder + SourceCategory.defaultOrderKeys.filterNot { it in settings.domainOrder })
            .distinct()
            .map { SourceCategory.byKey(it) }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "分类顺序",
                largeTitle = "分类顺序",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    TextButton(
                        text = "恢复默认",
                        onClick = {
                            scope.launch {
                                container.updateSettings { it.copy(domainOrder = SourceCategory.defaultOrderKeys) }
                            }
                        },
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                itemsIndexed(ordered, key = { _, c -> c.key }) { idx, cat ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.label, style = MiuixTheme.textStyles.headline2)
                                Text(cat.key, style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            if (idx > 0) {
                                TextButton(
                                    text = "上移",
                                    onClick = {
                                        val list = ordered.map { it.key }.toMutableList()
                                        val item = list.removeAt(idx)
                                        list.add(idx - 1, item)
                                        scope.launch { container.updateSettings { it.copy(domainOrder = list) } }
                                    },
                                )
                            }
                            if (idx < ordered.lastIndex) {
                                TextButton(
                                    text = "下移",
                                    onClick = {
                                        val list = ordered.map { it.key }.toMutableList()
                                        val item = list.removeAt(idx)
                                        list.add(idx + 1, item)
                                        scope.launch { container.updateSettings { it.copy(domainOrder = list) } }
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BlocklistScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    val tagInput = rememberTextFieldState()

    val presetsMeta = listOf(
        "ai" to "AI 生成",
        "guro" to "重口 / 猎奇",
        "loli" to "未成年女孩",
        "shota" to "未成年男孩",
        "futa" to "扶她",
        "ntr" to "NTR / 出轨",
        "incest" to "乱伦",
        "gay" to "男同性恋",
        "lesbian" to "女同性恋",
        "furry" to "Furry / 兽人",
    )

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "内容过滤",
                largeTitle = "内容过滤",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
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
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                item(key = "custom_tags") {
                    SmallTitle(text = "自定义屏蔽标签 (${settings.blockedTags.size})")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                TextField(
                                    state = tagInput,
                                    label = "输入标签 / title:词 / regex:正则",
                                    useLabelAsPlaceholder = true,
                                    modifier = Modifier.weight(1f),
                                )
                                Button(
                                    onClick = {
                                        val raw = tagInput.text.toString().trim()
                                        if (raw.isNotEmpty()) {
                                            scope.launch {
                                                container.updateSettings { s ->
                                                    s.copy(blockedTags = (s.blockedTags + raw).distinct())
                                                }
                                            }
                                            tagInput.edit { replace(0, length, "") }
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                ) {
                                    Text("添加", color = MiuixTheme.colorScheme.onPrimary)
                                }
                            }
                            if (settings.blockedTags.isNotEmpty()) {
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    settings.blockedTags.forEach { tag ->
                                        ParkTagPill(
                                            text = "$tag ×",
                                            onClick = {
                                                scope.launch {
                                                    container.updateSettings { s -> s.copy(blockedTags = s.blockedTags - tag) }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "presets_hdr") {
                    SmallTitle(text = "预设屏蔽组")
                }

                items(presetsMeta, key = { it.first }) { (id, title) ->
                    val state = settings.blockPresets[id] ?: BlockPresetState()
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Column {
                            SwitchPreference(
                                title = title,
                                checked = state.on,
                                onCheckedChange = { checked ->
                                    scope.launch {
                                        container.updateSettings { s ->
                                            val next = s.blockPresets.toMutableMap()
                                            next[id] = state.copy(on = checked)
                                            s.copy(blockPresets = next)
                                        }
                                    }
                                },
                            )
                            if (state.on) {
                                SwitchPreference(
                                    title = "同时匹配标题",
                                    checked = state.title,
                                    onCheckedChange = { checked ->
                                        scope.launch {
                                            container.updateSettings { s ->
                                                val next = s.blockPresets.toMutableMap()
                                                next[id] = state.copy(title = checked)
                                                s.copy(blockPresets = next)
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
}

@Composable
fun SubscriptionsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val subsDoc by container.subscriptions.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()
    var checking by remember { mutableStateOf(false) }
    var checkStatus by remember { mutableStateOf<String?>(null) }
    var updateResults by remember { mutableStateOf<List<SubscriptionUpdateResult>>(emptyList()) }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "订阅与通知",
                largeTitle = "订阅与通知",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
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
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                item(key = "subs_settings") {
                    SmallTitle(text = "检查策略与通知")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        val hours = listOf(0, 1, 3, 6, 12, 24)
                        val hourLabels = listOf("关闭", "每 1 小时", "每 3 小时", "每 6 小时", "每 12 小时", "每 24 小时")
                        OverlayDropdownPreference(
                            title = "自动检查订阅更新",
                            items = hourLabels,
                            selectedIndex = hours.indexOf(settings.subscriptionUpdateHours).coerceAtLeast(3),
                            onSelectedIndexChange = { idx ->
                                scope.launch { container.updateSettings { it.copy(subscriptionUpdateHours = hours[idx]) } }
                            },
                        )
                        SwitchPreference(
                            title = "订阅系统通知",
                            checked = settings.subscriptionNotifications,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(subscriptionNotifications = checked) } }
                            },
                        )
                        if (settings.subscriptionNotifications) {
                            SwitchPreference(
                                title = "通知中显示内容标题",
                                checked = settings.subscriptionNotificationPreview,
                                onCheckedChange = { checked ->
                                    scope.launch { container.updateSettings { it.copy(subscriptionNotificationPreview = checked) } }
                                },
                            )
                        }
                    }
                }

                item(key = "subs_check") {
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
                            Column(modifier = Modifier.weight(1f)) {
                                Text("立即检查全部订阅", style = MiuixTheme.textStyles.headline2)
                                Text(
                                    text = checkStatus ?: latestCheckLabel(settings.lastSubscriptionCheck),
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                            Button(
                                onClick = {
                                    if (checking) return@Button
                                    checking = true
                                    checkStatus = "正在检查…"
                                    scope.launch {
                                        val results = runCatching {
                                            container.updateService.checkAll(notify = true)
                                        }.getOrElse { emptyList() }
                                        updateResults = results.filter { it.fresh.isNotEmpty() }
                                        checking = false
                                        checkStatus = buildString {
                                            append("检查完成：")
                                            append(if (updateResults.isEmpty()) "没有新内容" else "${updateResults.size} 个订阅有更新")
                                        }
                                        container.updateSettings { it.copy(lastSubscriptionCheck = System.currentTimeMillis()) }
                                    }
                                },
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            ) {
                                if (checking) {
                                    InfiniteProgressIndicator(modifier = Modifier.size(18.dp))
                                } else {
                                    Text("检查", color = MiuixTheme.colorScheme.onPrimary)
                                }
                            }
                        }
                    }
                }

                if (updateResults.isNotEmpty()) {
                    item(key = "subs_updates_hdr") {
                        SmallTitle(text = "本次检查的新内容")
                    }
                    items(updateResults, key = { "upd_" + it.item.sourceKey + it.item.target }) { result ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Column {
                                Text(result.headline, style = MiuixTheme.textStyles.headline2)
                                Text(
                                    text = result.fresh.take(3).joinToString("、") { it.title },
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    maxLines = 2,
                                )
                            }
                        }
                    }
                }
                item(key = "subs_list_hdr") {
                    SmallTitle(text = "已订阅目标 (${subsDoc.items.size})")
                }
                if (subsDoc.items.isEmpty()) {
                    item(key = "empty_subs") {
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp),
                            insideMargin = PaddingValues(16.dp),
                        ) {
                            Text(
                                text = "暂无订阅记录",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                } else {
                    items(subsDoc.items, key = { "${it.sourceKey}::${it.target}" }) { sub ->
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 4.dp),
                            insideMargin = PaddingValues(14.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.label, style = MiuixTheme.textStyles.headline2)
                                    Text("${sub.sourceKey} · ${sub.dimension}", style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                                }
                                IconButton(onClick = { scope.launch { container.toggleSubscription(sub) } }) {
                                    Icon(painter = rememberSymbolPainter(MiuixIcons.Symbol.Delete), contentDescription = "取消订阅", modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LogsScreen(
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "运行日志",
                largeTitle = "运行日志",
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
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
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                item(key = "log_switches") {
                    SmallTitle(text = "日志采集选项")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = "Debug 详细日志",
                            checked = settings.debugLogging,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(debugLogging = checked) } }
                            },
                        )
                        SwitchPreference(
                            title = "长效日志持久化",
                            checked = settings.persistentLogging,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(persistentLogging = checked) } }
                            },
                        )
                        SwitchPreference(
                            title = "脱敏模式",
                            summary = "隐藏请求目标域名与敏感头信息",
                            checked = settings.logRedacted,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(logRedacted = checked) } }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SourceSettingsScreen(
    sourceKey: String,
    container: AppContainer,
    accountRevision: Int = 0,
    onBack: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenWebLogin: (sourceKey: String, url: String, isLogin: Boolean) -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allPlugins by container.plugins.collectAsState()
    val plugin = remember(allPlugins, sourceKey) { allPlugins.firstOrNull { it.key == sourceKey } }
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val backdrop = rememberParkBackdrop()

    var manifest by remember { mutableStateOf<SourceManifest?>(null) }
    var accountStatus by remember { mutableStateOf<com.hentaipark.hentai_park.miuix.model.AccountStatus?>(null) }
    var statusText by remember { mutableStateOf<String?>(null) }
    var showLoginDialog by remember { mutableStateOf(false) }

    LaunchedEffect(sourceKey, accountRevision) {
        plugin?.let { p ->
            runCatching {
                val m = container.jsEngine.ensureLoaded(p.key, p.file.ifBlank { "${p.key}.js" })
                manifest = m
                if (m.account != null) {
                    accountStatus = container.jsEngine.accountStatus(p.key, p.file.ifBlank { "${p.key}.js" })
                }
            }
        }
    }

    fun savePluginSetting(key: String, value: String) {
        scope.launch {
            runCatching {
                container.updateSettings { s ->
                    val values = s.sourceSettings[sourceKey].orEmpty() + (key to value)
                    s.copy(sourceSettings = s.sourceSettings + (sourceKey to values))
                }
            }.onFailure { statusText = it.message ?: "插件设置保存失败" }
        }
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = plugin?.name ?: sourceKey,
                expandable = false,
                backdrop = backdrop,
                scrollBehavior = scrollBehavior,
                onBack = onBack,
                actions = {
                    TextButton(text = "浏览", onClick = { onOpenSource(sourceKey) })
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
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .consumeWindowInsets(contentPadding)
                    .scrollEndHaptic()
                    .overScrollVertical(onOffsetChanged = { scrollBehavior.state.overscrollOffset = it })
                    .nestedScroll(scrollBehavior.nestedScrollConnection),
                contentPadding = contentPadding,
            ) {
                if (statusText != null) {
                    item(key = "st") {
                        Text(statusText!!, style = MiuixTheme.textStyles.footnote1, color = MiuixTheme.colorScheme.primary, modifier = Modifier.padding(16.dp))
                    }
                }
                item(key = "info") {
                    SmallTitle(text = "站点信息")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                        insideMargin = PaddingValues(14.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = "${plugin?.name ?: sourceKey} (${SourceCategory.byKey(plugin?.category ?: "other").label})",
                                style = MiuixTheme.textStyles.headline2,
                            )
                            Text(
                                text = "版本 v${plugin?.version ?: "0.0.1"} · 来源：${plugin?.origin ?: "builtin"}",
                                style = MiuixTheme.textStyles.footnote1,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            plugin?.sha256?.takeIf { it.isNotBlank() }?.let {
                                Text("SHA-256: ${it.take(12)}…", style = MiuixTheme.textStyles.footnote2, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                            }
                            if (!plugin?.description.isNullOrBlank()) {
                                Text(plugin!!.description, style = MiuixTheme.textStyles.body2)
                            }
                        }
                    }
                }

                val pluginSettings = manifest?.settings.orEmpty()
                if (pluginSettings.isNotEmpty()) {
                    item(key = "plugin_cfg") {
                        SmallTitle(text = "插件设置")
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                        ) {
                            val savedMap = settings.sourceSettings[sourceKey].orEmpty()
                            pluginSettings.forEach { def ->
                                val curVal = savedMap[def.key] ?: def.defaultValue.orEmpty()
                                when (def.type) {
                                    "switch" -> SwitchPreference(
                                        title = def.label.ifBlank { def.key },
                                        checked = curVal == "true",
                                        onCheckedChange = { c ->
                                            savePluginSetting(def.key, c.toString())
                                        },
                                    )
                                    "select" -> {
                                        val labels = def.options.map { it.label }
                                        val vals = def.options.map { it.value }
                                        if (labels.isNotEmpty()) {
                                            OverlayDropdownPreference(
                                                title = def.label.ifBlank { def.key },
                                                items = labels,
                                                selectedIndex = vals.indexOf(curVal).coerceAtLeast(0),
                                                onSelectedIndexChange = { idx ->
                                                    savePluginSetting(def.key, vals[idx])
                                                },
                                            )
                                        }
                                    }
                                    else -> androidx.compose.runtime.key(sourceKey, def.key, curVal) {
                                        val input = rememberTextFieldState(curVal)
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            TextField(
                                                state = input,
                                                label = def.label.ifBlank { def.key },
                                                useLabelAsPlaceholder = true,
                                            )
                                            TextButton(
                                                text = "保存",
                                                onClick = { savePluginSetting(def.key, input.text.toString()) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                val accDef = manifest?.account
                if (accDef != null) {
                    item(key = "account_card") {
                        SmallTitle(text = accDef.title ?: "站点账号")
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp)
                                .padding(bottom = 12.dp),
                        ) {
                            val st = accountStatus
                            if (st?.loggedIn == true) {
                                ArrowPreference(
                                    title = st.name.ifBlank { "已登录" },
                                    summary = "点击退出当前站点账号并清除 Cookie",
                                    onClick = {
                                        val p = plugin ?: return@ArrowPreference
                                        scope.launch {
                                            container.jsEngine.accountLogout(p.key, p.file.ifBlank { "${p.key}.js" })
                                            accountStatus = com.hentaipark.hentai_park.miuix.model.AccountStatus(loggedIn = false)
                                            statusText = "已退出账号"
                                        }
                                    },
                                )
                            } else {
                                if (!accDef.loginUrl.isNullOrBlank()) {
                                    ArrowPreference(
                                        title = "网页登录",
                                        summary = accDef.hint ?: "在内置浏览器中登录并自动导入 Cookie",
                                        onClick = {
                                            onOpenWebLogin(sourceKey, accDef.loginUrl, true)
                                        },
                                    )
                                }
                                ArrowPreference(
                                    title = if (accDef.type == "cookies") "手动填入 Cookie / 凭据" else "账号密码登录",
                                    summary = if (accDef.fields.isNotEmpty()) {
                                        accDef.fields.joinToString(" / ") { it.label.ifBlank { it.key } }
                                    } else {
                                        "填入 Cookie 值完成登录"
                                    },
                                    onClick = { showLoginDialog = true },
                                )
                            }
                        }
                    }
                }

                item(key = "maintenance") {
                    SmallTitle(text = "维护")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        val homepageUrl = manifest?.homepage
                        if (!homepageUrl.isNullOrBlank()) {
                            ArrowPreference(
                                title = "打开站点验证页 (Cloudflare / 年龄确认)",
                                summary = homepageUrl,
                                onClick = { onOpenWebLogin(sourceKey, homepageUrl, false) },
                            )
                        }
                        ArrowPreference(
                            title = "清除此站点 Cookie",
                            onClick = {
                                scope.launch {
                                    container.clearSourceCookies(sourceKey)
                                    statusText = "已清除此站点的 Cookie"
                                }
                            },
                        )
                        if (plugin?.origin == "official") {
                            ArrowPreference(
                                title = "恢复内置版本",
                                onClick = {
                                    scope.launch {
                                        container.restoreBuiltinPlugin(sourceKey)
                                        statusText = "已恢复内置版本"
                                    }
                                },
                            )
                        }
                        if (plugin?.origin == "url") {
                            ArrowPreference(
                                title = "卸载此第三方站点",
                                onClick = {
                                    scope.launch {
                                        container.removeCustomOrOfficialPlugin(sourceKey)
                                        onBack()
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    val accDef = manifest?.account
    val fieldStates = remember(accDef) {
        (accDef?.fields?.takeIf { it.isNotEmpty() } ?: listOf(
            com.hentaipark.hentai_park.miuix.model.AccountFieldDef("cookie", "Cookie / PHPSESSID", "粘贴 Cookie 值"),
        )).associate { it.key to androidx.compose.foundation.text.input.TextFieldState() }
    }
    OverlayDialog(
        show = showLoginDialog && accDef != null,
        title = accDef?.title ?: "登录 ${plugin?.name ?: sourceKey}",
        summary = accDef?.hint,
        onDismissRequest = { showLoginDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val defs = accDef?.fields?.takeIf { it.isNotEmpty() } ?: listOf(
                com.hentaipark.hentai_park.miuix.model.AccountFieldDef("cookie", "Cookie 值", "粘贴登录凭据"),
            )
            defs.forEach { f ->
                val state = fieldStates[f.key] ?: return@forEach
                TextField(
                    state = state,
                    label = f.label.ifBlank { f.key },
                    useLabelAsPlaceholder = true,
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(text = "取消", onClick = { showLoginDialog = false }, modifier = Modifier.weight(1f))
                TextButton(
                    text = "登录",
                    onClick = {
                        val values = fieldStates.mapValues { it.value.text.toString().trim() }
                        showLoginDialog = false
                        val p = plugin ?: return@TextButton
                        scope.launch {
                            runCatching {
                                container.jsEngine.accountLogin(p.key, p.file.ifBlank { "${p.key}.js" }, values)
                            }.onSuccess { name ->
                                accountStatus = container.jsEngine.accountStatus(p.key, p.file.ifBlank { "${p.key}.js" })
                                statusText = if (name.isNotBlank()) "登录成功：$name" else "登录成功"
                            }.onFailure { err ->
                                statusText = "登录失败：${err.message}"
                            }
                        }
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}



