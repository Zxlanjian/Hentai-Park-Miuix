package com.hentaipark.hentai_park.miuix.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.hentaipark.hentai_park.miuix.BuildConfig
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.data.AppUpdateInfo
import com.hentaipark.hentai_park.miuix.data.DownloadExporter
import com.hentaipark.hentai_park.miuix.model.AccentPreset
import com.hentaipark.hentai_park.miuix.model.BlockPresetState
import com.hentaipark.hentai_park.miuix.model.SourceCategory
import com.hentaipark.hentai_park.miuix.ui.components.AppUpdateDialog
import com.hentaipark.hentai_park.miuix.ui.components.ParkAdaptiveTopBar
import com.hentaipark.hentai_park.miuix.ui.components.ParkTagPill
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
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
import top.yukonga.miuix.kmp.icon.symbol.Blocklist
import top.yukonga.miuix.kmp.icon.symbol.Book
import top.yukonga.miuix.kmp.icon.symbol.Clear
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Favorites
import top.yukonga.miuix.kmp.icon.symbol.GlobalVpn
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Info
import top.yukonga.miuix.kmp.icon.symbol.PrivacySecurity
import top.yukonga.miuix.kmp.icon.symbol.Search
import top.yukonga.miuix.kmp.icon.symbol.Settings
import top.yukonga.miuix.kmp.icon.symbol.ShortVideo
import top.yukonga.miuix.kmp.icon.symbol.Theme
import top.yukonga.miuix.kmp.overlay.OverlayDialog
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.CheckboxPreference
import top.yukonga.miuix.kmp.preference.OverlayDropdownPreference
import top.yukonga.miuix.kmp.preference.RadioButtonPreference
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
    onOpenBlocklist: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenTavern: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val allPlugins by container.plugins.collectAsState()
    val subsDoc by container.subscriptions.collectAsState()
    val scope = rememberCoroutineScope()

    val scrollBehavior = MiuixScrollBehavior()
    val listState = rememberLazyListState()
    val backdrop = rememberParkBackdrop()
    val isScrolled by remember {
        derivedStateOf {
            listState.canScrollBackward || scrollBehavior.state.overscrollOffset < -1f
        }
    }

    val themeLabels = listOf("跟随系统", "浅色", "深色")
    val langLabel = when (settings.language) {
        "zh-Hans" -> "简体中文"
        "zh-Hant" -> "繁體中文"
        "ja" -> "日本語"
        "ko" -> "한국어"
        "en" -> "English"
        "es" -> "Español"
        "ru" -> "Русский"
        "ar" -> "العربية"
        else -> "跟随系统"
    }
    val readerLabel = when (settings.readerMode) {
        1 -> "左右翻页"
        2 -> "日漫从右向左"
        else -> "上下滚动"
    }
    val enabledSitesCount = allPlugins.count { it.enabled && !it.metadataOnly && it.reverseSearchCategory == null }
    val activePresetsCount = settings.blockPresets.values.count { it.on }

    Scaffold(
        topBar = {
            ParkAdaptiveTopBar(
                title = "我的",
                largeTitle = "我的",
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
                // 顶层快捷开关：无痕模式
                item(key = "incognito_card") {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        SwitchPreference(
                            title = "无痕模式",
                            summary = "开启后暂停记录历史、阅读进度、已读状态及搜索历史",
                            checked = settings.incognito,
                            onCheckedChange = { checked ->
                                scope.launch { container.updateSettings { it.copy(incognito = checked) } }
                            },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Hide) },
                        )
                    }
                }

                // 分组 1：使用（外观、阅读、短视频、书架与下载、搜索与翻译）
                item(key = "group_use") {
                    SmallTitle(text = "使用")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "外观",
                            summary = "${themeLabels.getOrElse(settings.themeMode) { "深色" }} · $langLabel${if (settings.useGlassEffect) " · OS4 Glass" else ""}",
                            onClick = { onOpenSection("appearance") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Theme) },
                        )
                        ArrowPreference(
                            title = "阅读",
                            summary = "$readerLabel · 预加载 ${settings.preloadPages} 页",
                            onClick = { onOpenSection("reading") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Book) },
                        )
                        ArrowPreference(
                            title = "短视频",
                            summary = "预加载 ${settings.shortVideoPreloadCount} 条 · 保留已看 ${settings.shortVideoRetainedCount} 条",
                            onClick = { onOpenSection("shortVideo") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.ShortVideo) },
                        )
                        ArrowPreference(
                            title = "书架与下载",
                            summary = if (settings.libraryUpdateHours == 0) "不自动检查更新" else "每 ${settings.libraryUpdateHours} 小时检查更新",
                            onClick = { onOpenSection("shelf") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Download) },
                        )
                        ArrowPreference(
                            title = "搜索与翻译",
                            summary = if (settings.autoTranslateContent) "多语言搜索 · 自动翻译已开启" else "多语言搜索、内容翻译",
                            onClick = { onOpenSection("search") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Search) },
                        )
                        ArrowPreference(
                            title = "酒馆",
                            summary = "AI 角色扮演（OpenAI 兼容接口，本地存角色与对话）",
                            onClick = onOpenTavern,
                            startAction = { SettingIcon(MiuixIcons.Symbol.Favorites) },
                        )
                    }
                }

                // 分组 2：连接与隐私（网络、隐私与安全、订阅与通知、内容过滤）
                item(key = "group_network_privacy") {
                    SmallTitle(text = "连接与隐私")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "网络",
                            summary = if (settings.proxy.isBlank()) "未设置代理" else "代理 ${settings.proxy}",
                            onClick = { onOpenSection("network") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.GlobalVpn) },
                        )
                        ArrowPreference(
                            title = "隐私与安全",
                            summary = buildList {
                                if (settings.appLock) add("应用锁")
                                if (settings.blurCovers) add("模糊封面")
                                if (settings.secureScreen) add("防截屏")
                            }.ifEmpty { listOf("未开启防窥限制") }.joinToString(" · "),
                            onClick = { onOpenSection("privacy") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.PrivacySecurity) },
                        )
                        ArrowPreference(
                            title = "订阅与通知",
                            summary = if (settings.subscriptionUpdateHours > 0) "自动检查（${subsDoc.items.size} 项订阅）" else "已关闭",
                            onClick = onOpenSubscriptions,
                            startAction = { SettingIcon(MiuixIcons.Symbol.Favorites) },
                        )
                        ArrowPreference(
                            title = "内容过滤",
                            summary = if (activePresetsCount == 0 && settings.blockedTags.isEmpty()) {
                                "未屏蔽标签"
                            } else {
                                "已启用 $activePresetsCount 组预设 · ${settings.blockedTags.size} 条自定义"
                            },
                            onClick = onOpenBlocklist,
                            startAction = { SettingIcon(MiuixIcons.Symbol.Blocklist) },
                        )
                    }
                }

                // 分组 3：数据（站点、存储、备份、关于）
                item(key = "group_data") {
                    SmallTitle(text = "数据")
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(bottom = 12.dp),
                    ) {
                        ArrowPreference(
                            title = "站点",
                            summary = "$enabledSitesCount 个站点已启用",
                            onClick = onOpenSites,
                            startAction = { SettingIcon(MiuixIcons.Symbol.Settings) },
                        )
                        ArrowPreference(
                            title = "存储",
                            summary = "缓存、下载、数据库占用与清理",
                            onClick = onOpenStorage,
                            startAction = { SettingIcon(MiuixIcons.Symbol.Clear) },
                        )
                        ArrowPreference(
                            title = "备份",
                            summary = if (settings.autoBackupHours > 0) "自动备份已开启（每 ${settings.autoBackupHours}h）" else "自动备份已关闭",
                            onClick = onOpenBackup,
                            startAction = { SettingIcon(MiuixIcons.Symbol.BackupData) },
                        )
                        ArrowPreference(
                            title = "关于",
                            summary = "版本 v${BuildConfig.VERSION_NAME} · 更新、许可证与日志",
                            onClick = { onOpenSection("about") },
                            startAction = { SettingIcon(MiuixIcons.Symbol.Info) },
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsDetailScreen(
    section: String,
    container: AppContainer,
    onBack: () -> Unit,
    onOpenCategoryManage: () -> Unit,
    onOpenDomainOrder: () -> Unit,
    onOpenLogs: () -> Unit,
    onOpenDictionary: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val lastCheck by container.lastSourceCheck.collectAsState()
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
    var showHomeCategoriesDialog by remember { mutableStateOf(false) }
    var checkingSources by remember { mutableStateOf(false) }
    var updateMessage by remember { mutableStateOf<String?>(null) }
    var checkingAppUpdate by remember { mutableStateOf(false) }
    var appUpdateMessage by remember { mutableStateOf<String?>(null) }
    var appUpdateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    val settingsContext = LocalContext.current

    val sectionTitle = when (section) {
        "appearance" -> "外观"
        "reading" -> "阅读"
        "shortVideo" -> "短视频"
        "shelf" -> "书架与下载"
        "search" -> "搜索与翻译"
        "network" -> "网络"
        "privacy" -> "隐私与安全"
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
                            SmallTitle(text = "主题与风格")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                val themeItems = listOf("跟随系统", "浅色", "深色")
                                if (glassActive && backdrop != null) {
                                    GlassDropdownPreference(
                                        title = "主题",
                                        items = themeItems,
                                        selectedIndex = settings.themeMode.coerceIn(0, 2),
                                        onSelectedIndexChange = { idx ->
                                            scope.launch { container.updateSettings { it.copy(themeMode = idx) } }
                                        },
                                        backdrop = backdrop,
                                    )
                                } else {
                                    OverlayDropdownPreference(
                                        title = "主题",
                                        items = themeItems,
                                        selectedIndex = settings.themeMode.coerceIn(0, 2),
                                        onSelectedIndexChange = { idx ->
                                            scope.launch { container.updateSettings { it.copy(themeMode = idx) } }
                                        },
                                    )
                                }
                                val langCodes = listOf("", "zh-Hans", "zh-Hant", "ja", "ko", "en", "es", "ru", "ar")
                                val langNames = listOf("跟随系统", "简体中文", "繁體中文", "日本語", "한국어", "English", "Español", "Русский", "العربية")
                                OverlayDropdownPreference(
                                    title = "界面语言",
                                    items = langNames,
                                    selectedIndex = langCodes.indexOf(settings.language).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        val code = langCodes.getOrElse(idx) { "" }
                                        scope.launch { container.updateSettings { it.copy(language = code) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "Miuix OS4 Glass 毛玻璃",
                                    summary = "顶栏渐进模糊、毛玻璃底栏与分段标签特效",
                                    checked = settings.useGlassEffect,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(useGlassEffect = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "Monet 动态取色",
                                    summary = "使用当前强调色生成 Miuix Monet 色阶",
                                    checked = settings.useMonet,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(useMonet = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "OLED 纯黑深色背景",
                                    checked = settings.pureBlackDark,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(pureBlackDark = checked) } }
                                    },
                                )
                            }
                        }

                        item(key = "accent_color") {
                            SmallTitle(text = "强调色")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                AccentPreset.entries.forEachIndexed { idx, preset ->
                                    RadioButtonPreference(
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

                        item(key = "layout_appearance") {
                            SmallTitle(text = "发现页与排版")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                ArrowPreference(
                                    title = "发现页的分类",
                                    summary = if (settings.homeCategories.isEmpty()) {
                                        "全部分类"
                                    } else {
                                        "已选 ${settings.homeCategories.size} 个分类"
                                    },
                                    onClick = { showHomeCategoriesDialog = true },
                                )
                                ArrowPreference(
                                    title = "发现分类排序",
                                    summary = "调整发现页与站点目录中 17 个分类域的顺序",
                                    onClick = onOpenDomainOrder,
                                )
                                val colVals = listOf(0, 2, 3, 4)
                                val colLabels = listOf("自动", "2 列", "3 列", "4 列")
                                OverlayDropdownPreference(
                                    title = "每行封面数",
                                    items = colLabels,
                                    selectedIndex = colVals.indexOf(settings.gridColumns).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(gridColumns = colVals[idx]) } }
                                    },
                                )
                                val hzVals = listOf(0, 60, 90, 120)
                                val hzLabels = listOf("自动最高刷新率", "60 Hz", "90 Hz", "120 Hz")
                                OverlayDropdownPreference(
                                    title = "屏幕刷新率",
                                    items = hzLabels,
                                    selectedIndex = hzVals.indexOf(settings.refreshRate).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(refreshRate = hzVals[idx]) } }
                                    },
                                )
                            }
                        }
                    }

                    "reading" -> {
                        item(key = "reader_prefs") {
                            SmallTitle(text = "常规")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                val modeItems = listOf("上下滚动（条漫）", "左右翻页（从左到右）", "左右翻页（日漫，从右到左）")
                                OverlayDropdownPreference(
                                    title = "默认阅读模式",
                                    items = modeItems,
                                    selectedIndex = settings.readerMode.coerceIn(0, 2),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(readerMode = idx) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "点击屏幕边缘翻页",
                                    checked = settings.tapToPage,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(tapToPage = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "音量键翻页",
                                    checked = settings.volumeKeyPaging,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(volumeKeyPaging = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "阅读时保持屏幕常亮",
                                    checked = settings.keepScreenOn,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(keepScreenOn = checked) } }
                                    },
                                )
                            }
                            SmallTitle(text = "高级")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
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

                    "shortVideo" -> {
                        item(key = "sv_prefs") {
                            SmallTitle(text = "缓存策略")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SliderPreference(
                                    title = "预加载视频数 (${settings.shortVideoPreloadCount})",
                                    value = settings.shortVideoPreloadCount / 20f,
                                    onValueChange = { v ->
                                        val c = (v * 20f).toInt().coerceIn(0, 20)
                                        scope.launch { container.updateSettings { it.copy(shortVideoPreloadCount = c) } }
                                    },
                                )
                                SliderPreference(
                                    title = "保留已看视频数 (${settings.shortVideoRetainedCount})",
                                    value = settings.shortVideoRetainedCount / 5f,
                                    onValueChange = { v ->
                                        val c = (v * 5f).toInt().coerceIn(0, 5)
                                        scope.launch { container.updateSettings { it.copy(shortVideoRetainedCount = c) } }
                                    },
                                )
                            }
                        }
                    }

                    "shelf" -> {
                        item(key = "shelf_group") {
                            SmallTitle(text = "书架")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                val intervalVals = listOf(0, 6, 12, 24, 48, 168)
                                val intervalLabels = listOf("关闭", "每 6 小时", "每 12 小时", "每天", "每 2 天", "每周")
                                OverlayDropdownPreference(
                                    title = "更新检查间隔",
                                    items = intervalLabels,
                                    selectedIndex = intervalVals.indexOf(settings.libraryUpdateHours).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(libraryUpdateHours = intervalVals[idx]) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "只检查多章节作品",
                                    checked = settings.updateOnlyMultiChapter,
                                    enabled = settings.libraryUpdateHours > 0,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(updateOnlyMultiChapter = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "跳过有未读章节的作品",
                                    checked = settings.updateSkipUnread,
                                    enabled = settings.libraryUpdateHours > 0,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(updateSkipUnread = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "跳过还没开始读的作品",
                                    checked = settings.updateSkipNotStarted,
                                    enabled = settings.libraryUpdateHours > 0,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(updateSkipNotStarted = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "收藏时选择分类",
                                    checked = settings.askCategoryOnFavorite,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(askCategoryOnFavorite = checked) } }
                                    },
                                )
                                ArrowPreference(
                                    title = "管理分类",
                                    summary = "新建、重命名、删除与调整收藏夹分类顺序",
                                    onClick = onOpenCategoryManage,
                                )
                            }
                        }

                        item(key = "download_group") {
                            SmallTitle(text = "下载")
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
                                    title = "自动下载新章节",
                                    checked = settings.autoDownloadNew,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(autoDownloadNew = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "读完后删除",
                                    checked = settings.deleteAfterRead,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(deleteAfterRead = checked) } }
                                    },
                                )
                                val pdfVals = listOf(0, 100, 200, 300, 500)
                                val pdfLabels = listOf("单卷导出", "每卷 100 页", "每卷 200 页", "每卷 300 页", "每卷 500 页")
                                OverlayDropdownPreference(
                                    title = "PDF 分卷",
                                    summary = if (settings.pdfPagesPerFile > 0) {
                                        "导出时按 ${settings.pdfPagesPerFile} 页分卷写到所选目录"
                                    } else {
                                        "单文件导出；分卷时选择目录输出多个文件"
                                    },
                                    items = pdfLabels,
                                    selectedIndex = pdfVals.indexOf(settings.pdfPagesPerFile).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(pdfPagesPerFile = pdfVals[idx]) } }
                                    },
                                )
                                val ctx = LocalContext.current
                                var dirStatus by remember { mutableStateOf<String?>(null) }
                                val treeLauncher = rememberLauncherForActivityResult(
                                    contract = ActivityResultContracts.OpenDocumentTree(),
                                ) { uri ->
                                    if (uri == null) return@rememberLauncherForActivityResult
                                    runCatching {
                                        ctx.contentResolver.takePersistableUriPermission(
                                            uri,
                                            Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                                        )
                                    }
                                    scope.launch {
                                        container.updateSettings { it.copy(downloadDirectory = uri.toString()) }
                                    }
                                }
                                val dirUri = settings.downloadDirectory
                                ArrowPreference(
                                    title = "下载目录",
                                    summary = dirUri?.let { "外部目录：${Uri.parse(it).lastPathSegment ?: it}" }
                                        ?: "内部目录（未选择外部目录）",
                                    onClick = { treeLauncher.launch(null) },
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp)
                                        .padding(bottom = 12.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(onClick = { treeLauncher.launch(null) }) {
                                        Text("选择目录")
                                    }
                                    if (dirUri != null) {
                                        Button(
                                            onClick = {
                                                scope.launch {
                                                    dirStatus = "正在导出…"
                                                    val result = withContext(kotlinx.coroutines.Dispatchers.IO) {
                                                        runCatching {
                                                            DownloadExporter.export(
                                                                ctx,
                                                                Uri.parse(dirUri),
                                                                container.downloadsDir,
                                                            )
                                                        }
                                                    }
                                                    dirStatus = result.fold(
                                                        onSuccess = {
                                                            "已导出 ${it.files} 个文件（${it.bytes / 1024 / 1024} MB）到 ${it.folder}"
                                                        },
                                                        onFailure = { "导出失败：${it.message}" },
                                                    )
                                                }
                                            },
                                        ) {
                                            Text("导出下载")
                                        }
                                        Button(
                                            onClick = {
                                                dirStatus = null
                                                scope.launch {
                                                    container.updateSettings { it.copy(downloadDirectory = null) }
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(),
                                        ) {
                                            Text("清除")
                                        }
                                    }
                                }
                                if (dirStatus != null) {
                                    Text(
                                        text = dirStatus.orEmpty(),
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp),
                                    )
                                }
                            }
                        }

                        item(key = "download_concurrency") {
                            SmallTitle(text = "下载并发")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SliderPreference(
                                    title = "同时下载站点数 (${settings.downloadSiteConcurrency})",
                                    value = (settings.downloadSiteConcurrency - 1) / 7f,
                                    onValueChange = { v ->
                                        val c = (1 + (v * 7f).toInt()).coerceIn(1, 8)
                                        scope.launch { container.updateSettings { it.copy(downloadSiteConcurrency = c) } }
                                    },
                                )
                                SliderPreference(
                                    title = "每站同时下载作品数 (${settings.downloadTaskConcurrency})",
                                    value = (settings.downloadTaskConcurrency - 1) / 7f,
                                    onValueChange = { v ->
                                        val c = (1 + (v * 7f).toInt()).coerceIn(1, 8)
                                        scope.launch { container.updateSettings { it.copy(downloadTaskConcurrency = c) } }
                                    },
                                )
                                SliderPreference(
                                    title = "每个下载任务的并发页数 (${settings.downloadConcurrency})",
                                    value = (settings.downloadConcurrency - 1) / 7f,
                                    onValueChange = { v ->
                                        val c = (1 + (v * 7f).toInt()).coerceIn(1, 8)
                                        scope.launch { container.updateSettings { it.copy(downloadConcurrency = c) } }
                                    },
                                )
                            }
                        }
                    }

                    "search" -> {
                        item(key = "dict_entry") {
                            SmallTitle(text = "搜索联想")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                ArrowPreference(
                                    title = "词典",
                                    summary = "为搜索框提供本地联想词（${settings.dictionaryWords.size} 个）",
                                    onClick = onOpenDictionary,
                                )
                            }
                        }
                        item(key = "translate_section") {
                            SmallTitle(text = "内容翻译")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SwitchPreference(
                                    title = "自动翻译可见内容",
                                    checked = settings.autoTranslateContent,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(autoTranslateContent = checked) } }
                                    },
                                )
                                ArrowPreference(
                                    title = "翻译服务",
                                    summary = "谷歌翻译 (Google Translate)",
                                    onClick = {},
                                )
                            }

                            SmallTitle(text = "多语言搜索目标")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                insideMargin = PaddingValues(14.dp),
                            ) {
                                val allLangs = listOf(
                                    "zh-CN" to "简体中文",
                                    "zh-TW" to "繁體中文",
                                    "ja" to "日本語",
                                    "ko" to "한국어",
                                    "en" to "English",
                                    "es" to "Español",
                                    "ru" to "Русский",
                                    "ar" to "العربية",
                                )
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    allLangs.forEach { (code, label) ->
                                        val selected = code in settings.translateTargets
                                        ParkTagPill(
                                            text = label,
                                            selected = selected,
                                            onClick = {
                                                scope.launch {
                                                    container.updateSettings { cur ->
                                                        val next = if (selected) {
                                                            (cur.translateTargets - code).ifEmpty { listOf(code) }
                                                        } else {
                                                            (cur.translateTargets + code).distinct()
                                                        }
                                                        cur.copy(translateTargets = next)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }

                            SmallTitle(text = "官方标签翻译包")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SwitchPreference(
                                    title = "提醒下载标签词库",
                                    summary = "已内置 19 套常用站点标签翻译词库",
                                    checked = settings.tagDownloadReminders,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(tagDownloadReminders = checked) } }
                                    },
                                )
                            }
                        }
                    }

                    "network" -> {
                        item(key = "net_prefs") {
                            SmallTitle(text = "省流与代理")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                val modeKeys = listOf("off", "standard", "super")
                                val modeLabels = listOf("关闭", "普通省流（仅显示站点入口）", "超级省流（仅响应搜索）")
                                OverlayDropdownPreference(
                                    title = "省流量模式",
                                    items = modeLabels,
                                    selectedIndex = modeKeys.indexOf(settings.dataSavingMode).coerceAtLeast(0),
                                    onSelectedIndexChange = { idx ->
                                        scope.launch { container.updateSettings { it.copy(dataSavingMode = modeKeys[idx]) } }
                                    },
                                )
                                ArrowPreference(
                                    title = "HTTP 代理",
                                    summary = settings.proxy.ifBlank { "未设置（点击输入 host:port）" },
                                    onClick = { showProxyDialog = true },
                                )
                            }
                            SmallTitle(text = "高级")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SliderPreference(
                                    title = "每个站点的图片并发数 (${settings.imageConcurrency})",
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
                            SmallTitle(text = "隐私与锁定")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SwitchPreference(
                                    title = "模糊封面",
                                    summary = "公共场合防窥视，进入阅读器后不受影响",
                                    checked = settings.blurCovers,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(blurCovers = checked) } }
                                    },
                                )
                                SwitchPreference(
                                    title = "应用锁",
                                    checked = settings.appLock,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(appLock = checked) } }
                                    },
                                )
                                if (settings.appLock) {
                                    val lockTimes = listOf(0, 60, 300, 900)
                                    val lockLabels = listOf("立即", "1 分钟", "5 分钟", "15 分钟")
                                    OverlayDropdownPreference(
                                        title = "离开多久后重新锁定",
                                        items = lockTimes.indices.map { lockLabels[it] },
                                        selectedIndex = lockTimes.indexOf(settings.appLockAfter).coerceAtLeast(0),
                                        onSelectedIndexChange = { idx ->
                                            scope.launch { container.updateSettings { it.copy(appLockAfter = lockTimes[idx]) } }
                                        },
                                    )
                                }
                                SwitchPreference(
                                    title = "防截屏与多任务预览",
                                    summary = "启用 Window FLAG_SECURE",
                                    checked = settings.secureScreen,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(secureScreen = checked) } }
                                    },
                                )
                            }
                        }
                    }

                    else -> {
                        item(key = "about_card") {
                            SmallTitle(text = "应用信息")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                                insideMargin = PaddingValues(16.dp),
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Hentai Park Miuix", style = MiuixTheme.textStyles.title3)
                                    Text(
                                        text = "v${BuildConfig.VERSION_NAME} · 包名 ${BuildConfig.APPLICATION_ID} · AGPL-3.0-only",
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                    Text(
                                        text = "基于 HentaiPark v0.15.6 原版布局与 JS 插件协议，采用原生 Kotlin + Compose + Miuix 0.9.5-rc05 (HyperOS 4 Glass 风格) 完整重构。",
                                        style = MiuixTheme.textStyles.body2,
                                    )
                                }
                            }

                            SmallTitle(text = "更新")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                SwitchPreference(
                                    title = "启动时检查软件更新",
                                    checked = settings.autoAppUpdates,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(autoAppUpdates = checked) } }
                                    },
                                )
                                ArrowPreference(
                                    title = if (checkingAppUpdate) "正在检查软件更新…" else "立即检查软件更新",
                                    summary = appUpdateMessage
                                        ?: "从 GitHub Releases 获取最新版本信息，发现新版本后跳转下载",
                                    onClick = {
                                        if (checkingAppUpdate) return@ArrowPreference
                                        checkingAppUpdate = true
                                        appUpdateMessage = null
                                        scope.launch {
                                            runCatching {
                                                container.appUpdateChecker.check(BuildConfig.VERSION_NAME)
                                            }.onSuccess { info ->
                                                checkingAppUpdate = false
                                                if (info != null) {
                                                    appUpdateInfo = info
                                                    appUpdateMessage = "发现新版本 v${info.version}"
                                                } else {
                                                    appUpdateMessage = "当前已是最新版本 v${BuildConfig.VERSION_NAME}"
                                                }
                                            }.onFailure { err ->
                                                checkingAppUpdate = false
                                                appUpdateMessage = "检查失败：${err.message}"
                                            }
                                        }
                                    },
                                )
                                SwitchPreference(
                                    title = "启动时检查插件更新",
                                    checked = settings.autoSourceUpdates,
                                    onCheckedChange = { checked ->
                                        scope.launch { container.updateSettings { it.copy(autoSourceUpdates = checked) } }
                                    },
                                )
                                ArrowPreference(
                                    title = if (checkingSources) "正在检查插件更新…" else "立即检查插件更新",
                                    summary = updateMessage ?: lastCheck?.let {
                                        if (it.updates.isEmpty()) "所有插件均为最新" else "发现 ${it.updates.size} 个可更新插件"
                                    } ?: "从官方 3 个仓库通道校验插件版本与 SHA-256",
                                    onClick = {
                                        if (checkingSources) return@ArrowPreference
                                        checkingSources = true
                                        scope.launch {
                                            runCatching { container.checkPluginUpdatesNow() }
                                                .onSuccess { res ->
                                                    updateMessage = if (res.updates.isEmpty()) {
                                                        "检查完成：全部官方插件均为最新版"
                                                    } else {
                                                        "发现 ${res.updates.size} 个更新（请前往站点管理查看并应用）"
                                                    }
                                                }
                                                .onFailure { err ->
                                                    updateMessage = "检查失败：${err.message}"
                                                }
                                            checkingSources = false
                                        }
                                    },
                                )
                            }

                            SmallTitle(text = "诊断与许可")
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp)
                                    .padding(bottom = 12.dp),
                            ) {
                                ArrowPreference(
                                    title = "运行日志",
                                    summary = "Debug 开关、脱敏模式与诊断日志查看",
                                    onClick = onOpenLogs,
                                )
                                ArrowPreference(
                                    title = "开源许可证",
                                    summary = "GNU Affero General Public License v3.0 (AGPL-3.0-only)",
                                    onClick = {},
                                )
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

    OverlayDialog(
        show = showHomeCategoriesDialog,
        title = "发现页显示的分类",
        summary = "留空表示全部分类；点击切换需要显示的分类域",
        onDismissRequest = { showHomeCategoriesDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SourceCategory.entries.forEach { cat ->
                    val selected = cat.key in settings.homeCategories
                    ParkTagPill(
                        text = cat.label,
                        selected = selected,
                        onClick = {
                            scope.launch {
                                container.updateSettings { cur ->
                                    val next = if (selected) cur.homeCategories - cat.key else cur.homeCategories + cat.key
                                    cur.copy(homeCategories = next)
                                }
                            }
                        },
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextButton(
                    text = "全部显示",
                    onClick = {
                        scope.launch { container.updateSettings { it.copy(homeCategories = emptyList()) } }
                        showHomeCategoriesDialog = false
                    },
                    modifier = Modifier.weight(1f),
                )
                TextButton(
                    text = "完成",
                    onClick = { showHomeCategoriesDialog = false },
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    AppUpdateDialog(
        info = appUpdateInfo,
        onDismiss = { appUpdateInfo = null },
        onOpen = { url ->
            appUpdateInfo = null
            runCatching {
                settingsContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            }
        },
    )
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

