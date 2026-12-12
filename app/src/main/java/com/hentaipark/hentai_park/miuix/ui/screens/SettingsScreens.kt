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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.BuildConfig
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.model.AccentPreset
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextButton
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.glass.GlassDropdownPreference
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.BackupData
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.GlobalVpn
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.PrivacySecurity
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SliderPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.symbol.VariableSymbol
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun SettingsScreen(
    container: AppContainer,
    shellBottomPadding: PaddingValues,
    onOpenSection: (String) -> Unit,
    onOpenSites: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allSources by container.sourceIndex.collectAsState()
    val scope = rememberCoroutineScope()

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val themeLabels = listOf("跟随系统", "浅色", "深色")
    val accentLabels = AccentPreset.entries.map { it.label }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "我的",
                largeTitle = "我的",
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
                item(key = "incognito_card") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = "无痕模式",
                            summary = "开启后不记录阅读历史与断点进度",
                            checked = settings.incognito,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(incognito = checked) } }
                            },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Hide) },
                        )
                    }
                }

                item(key = "group_use") {
                    SmallTitle(text = "使用")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "外观与 Miuix OS4 动效",
                            summary = "${themeLabels.getOrElse(settings.themeMode) { "跟随系统" }} · ${
                                if (settings.useGlassEffect) "Glass 毛玻璃已开启" else "普通实色"
                            }",
                            onClick = { onOpenSection("appearance") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Theme) },
                        )
                        ArrowPreference(
                            title = "阅读器设置",
                            summary = when (settings.readerMode) {
                                1 -> "从左向右翻页"
                                2 -> "从右向左翻页"
                                else -> "条漫纵向滚动"
                            } + " · 预加载 ${settings.preloadPages} 页",
                            onClick = { onOpenSection("reading") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Book) },
                        )
                        ArrowPreference(
                            title = "书架与下载",
                            summary = if (settings.downloadWifiOnly) "仅 Wi-Fi 下载" else "允许移动网络下载",
                            onClick = { onOpenSection("shelf") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Download) },
                        )
                    }
                }

                item(key = "group_network_privacy") {
                    SmallTitle(text = "连接与隐私")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "网络与代理",
                            summary = settings.proxy.ifBlank { "直连 · 图片并发 ${settings.imageConcurrency}" },
                            onClick = { onOpenSection("network") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.GlobalVpn) },
                        )
                        ArrowPreference(
                            title = "隐私与安全",
                            summary = buildString {
                                append(if (settings.blurCovers) "封面模糊已开启" else "封面正常显示")
                                if (settings.secureScreen) append(" · 禁止截屏")
                            },
                            onClick = { onOpenSection("privacy") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.PrivacySecurity) },
                        )
                    }
                }

                item(key = "group_data") {
                    SmallTitle(text = "数据与关于")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "站点管理",
                            summary = "共 ${allSources.size} 个内置插件，首页已启用 ${settings.enabledSources.size} 个",
                            onClick = onOpenSites,
                            startAction = { SettingIcon(MiuixIcons.Symbol.Settings) },
                        )
                        ArrowPreference(
                            title = "存储与缓存清理",
                            summary = "清理封面缓存、浏览历史或离线文件",
                            onClick = { onOpenSection("storage") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.BackupData) },
                        )
                        ArrowPreference(
                            title = "关于 Hentai Park Miuix",
                            summary = "v${BuildConfig.VERSION_NAME} · Miuix 0.9.5-rc05",
                            onClick = { onOpenSection("about") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Info) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsDetailScreen(
    section: String,
    container: AppContainer,
    onBack: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && backdrop != null
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    var showProxyDialog by remember { mutableStateOf(false) }
    var snackbarNote by remember { mutableStateOf<String?>(null) }

    val sectionTitle = when (section) {
        "appearance" -> "外观与动效"
        "reading" -> "阅读器"
        "shelf" -> "书架与下载"
        "network" -> "网络与代理"
        "privacy" -> "隐私与安全"
        "storage" -> "存储与缓存"
        "about" -> "关于"
        else -> "设置"
    }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = sectionTitle,
                largeTitle = sectionTitle,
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
                when (section) {
                    "appearance" -> {
                        item(key = "app_theme") {
                            SmallTitle(text = "主题与色彩")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                val themeItems = listOf("跟随系统", "浅色", "深色")
                                if (glassActive && backdrop != null) {
                                    GlassDropdownPreference(
                                        title = "深浅色模式",
                                        items = themeItems,
                                        selectedIndex = settings.themeMode.coerceIn(0, 2),
                                        onSelectedIndexChange = { idx ->
                                            scope.launch { container.updateSettings { it.copy(themeMode = idx) } }
                                        },
                                        backdrop = backdrop,
                                    )
                                } else {
                                    OverlayDropdownPreference(
                                        title = "深浅色模式",
                                        items = themeItems,
                                        selectedIndex = settings.themeMode.coerceIn(0, 2),
                                        onSelectedIndexChange = { idx ->
                                            scope.launch { container.updateSettings { it.copy(themeMode = idx) } }
                                        },
                                    )
                                }
                                SwitchPreference(
                                    title = "Miuix OS4 Glass 毛玻璃",
                                    summary = "在顶栏、底栏与分页标签启用实时 Backdrop 模糊与光影描边",
                                    checked = settings.useGlassEffect,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(useGlassEffect = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "Monet 动态取色",
                                    summary = "使用种子色生成 Miuix Monet 色阶",
                                    checked = settings.useMonet,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(useMonet = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "OLED 纯黑深色背景",
                                    summary = "深色模式下将背景替换为纯黑",
                                    checked = settings.pureBlackDark,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(pureBlackDark = checked) } }
                                    },
                                )
                            }
                        }
                        item(key = "accent_color") {
                            SmallTitle(text = "强调色预设")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                AccentPreset.entries.forEachIndexed { idx, preset ->
                                    top.yukonga.miuix.kmp.preference.RadioButtonPreference(
                                        title = preset.label,
                                        selected = settings.accentColorIndex == idx,
                                        onClick = {
                                            scope.launch { container.updateSettings { it.copy(accentColorIndex = idx) } }
                                        },
                                        endActions = {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(Color(preset.colorLong)),
                                            )
                                        },
                                    )
                                }
                            }
                        }
                    }

                    "reading" -> {
                        item(key = "reader_prefs") {
                            SmallTitle(text = "漫画与图集阅读")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                val modeItems = listOf("条漫纵向滚动", "普通从左向右", "日漫从右向左")
                                OverlayDropdownPreference(
                                    title = "默认阅读模式",
                                    items = modeItems,
                                    selectedIndex = settings.readerMode.coerceIn(0, 2),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(readerMode = idx) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "阅读时保持屏幕常亮",
                                    checked = settings.keepScreenOn,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(keepScreenOn = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "点击边缘翻页",
                                    checked = settings.tapToPage,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(tapToPage = checked) } }
                                    },
                                )
                                SliderPreference(
                                    title = "预加载页数 (${settings.preloadPages})",
                                    value = settings.preloadPages / 10f,
                                    onValueChange = { v ->
                                        val pages = (v * 10f).toInt().coerceIn(0, 10)
                                        scope.launch { container.updateSettings { it.copy(preloadPages = pages) } }
                                    },
                                )
                            }
                        }
                    }

                    "shelf" -> {
                        item(key = "shelf_prefs") {
                            SmallTitle(text = "收藏与离线下载")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SwitchPreference(
                                    title = "仅在 Wi-Fi 下下载",
                                    checked = settings.downloadWifiOnly,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(downloadWifiOnly = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "收藏时以网格展示书架",
                                    checked = settings.libraryDisplayGrid,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(libraryDisplayGrid = checked) } }
                                    },
                                )
                            }
                        }
                    }

                    "network" -> {
                        item(key = "net_prefs") {
                            SmallTitle(text = "HTTP 与图片请求")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                ArrowPreference(
                                    title = "HTTP 代理服务器",
                                    summary = settings.proxy.ifBlank { "未设置（点击输入 host:port）" },
                                    onClick = { showProxyDialog = true },
                                )
                                SliderPreference(
                                    title = "图片并发数 (${settings.imageConcurrency})",
                                    value = ((settings.imageConcurrency - 2) / 10f).coerceIn(0f, 1f),
                                    onValueChange = { v ->
                                        val c = (2 + (v * 10f).toInt()).coerceIn(2, 12)
                                        scope.launch { container.updateSettings { it.copy(imageConcurrency = c) } }
                                    },
                                )
                            }
                        }
                    }

                    "privacy" -> {
                        item(key = "priv_prefs") {
                            SmallTitle(text = "遮罩与安全")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SwitchPreference(
                                    title = "模糊所有作品封面",
                                    summary = "公共场合防窥视，进入阅读器后不受影响",
                                    checked = settings.blurCovers,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(blurCovers = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "阻止系统截屏与最近任务预览",
                                    summary = "启用 Window FLAG_SECURE",
                                    checked = settings.secureScreen,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(secureScreen = checked) } }
                                    },
                                )
                            }
                        }
                    }

                    "storage" -> {
                        item(key = "storage_prefs") {
                            SmallTitle(text = "缓存与本地记录")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                ArrowPreference(
                                    title = "清空图片磁盘缓存",
                                    summary = "释放 Coil 缓存缩略图与预览图",
                                    onClick = {
                                        scope.launch {
                                            container.clearImageCache()
                                            snackbarNote = "已清理图片缓存"
                                        }
                                    },
                                    startAction = { SettingIcon(MiuixIcons.Symbol.Clear) },
                                )
                                ArrowPreference(
                                    title = "清空阅读历史",
                                    summary = "仅移除继续阅读记录，不影响收藏",
                                    onClick = {
                                        scope.launch {
                                            container.clearHistory()
                                            snackbarNote = "已清空阅读历史"
                                        }
                                    },
                                )
                            }
                            if (snackbarNote != null) {
                                Text(
                                    text = snackbarNote!!,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                                )
                            }
                        }
                    }

                    else -> {
                        item(key = "about_card") {
                            SmallTitle(text = "项目信息")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                insideMargin = PaddingValues(16.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "Hentai Park Miuix",
                                        style = MiuixTheme.textStyles.title3,
                                    )
                                    Text(
                                        text = "版本 ${BuildConfig.VERSION_NAME} · 包名 ${BuildConfig.APPLICATION_ID}",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    Text(
                                        text = "基于 HentaiPark v0.15.6 原项目布局与 JS 插件契约，采用原生 Kotlin + Jetpack Compose + Miuix 0.9.5-rc05 (HyperOS 4 Glass 风格) 重构。保留本地作者收藏、跨站聚合搜索、独立站点 Cookie 隔离与原版双包并存。",
                                        style = MiuixTheme.textStyles.body2,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val proxyDraft = rememberTextFieldState(settings.proxy)
    OverlayDialog(
        show = showProxyDialog,
        title = "HTTP 代理地址",
        summary = "例如 127.0.0.1:7890，留空表示直连",
        onDismissRequest = { showProxyDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            TextField(
                state = proxyDraft,
                label = "host:port",
                useLabelAsPlaceholder = true,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                TextButton(
                    text = "取消",
                    onClick = { showProxyDialog = false },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "保存",
                    onClick = {
                        val nextProxy = proxyDraft.text.toString().trim()
                        scope.launch { container.updateSettings { it.copy(proxy = nextProxy) } }
                        showProxyDialog = false
                    },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun SettingIcon(symbol: VariableSymbol) {
    Icon(
        painter = rememberSymbolPainter(symbol),
        contentDescription = null,
        modifier = Modifier
            .padding(end = 8.dp)
            .size(22.dp),
        tint = MiuixTheme.colorScheme.onBackground,
    )
}
