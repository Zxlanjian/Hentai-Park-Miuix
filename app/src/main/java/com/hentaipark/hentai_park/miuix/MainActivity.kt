package com.hentaipark.hentai_park.miuix

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.hentaipark.hentai_park.miuix.data.AppContainer
import com.hentaipark.hentai_park.miuix.data.AppUpdateInfo
import com.hentaipark.hentai_park.miuix.ui.components.AppUpdateDialog
import com.hentaipark.hentai_park.miuix.ui.navigation.MainTab
import com.hentaipark.hentai_park.miuix.ui.navigation.Route
import com.hentaipark.hentai_park.miuix.ui.screens.BackupScreen
import com.hentaipark.hentai_park.miuix.ui.screens.BlocklistScreen
import com.hentaipark.hentai_park.miuix.ui.screens.CategoryManageScreen
import com.hentaipark.hentai_park.miuix.ui.screens.DetailScreen
import com.hentaipark.hentai_park.miuix.ui.screens.DomainOrderScreen
import com.hentaipark.hentai_park.miuix.ui.screens.DownloadsScreen
import com.hentaipark.hentai_park.miuix.ui.screens.HistoryScreen
import com.hentaipark.hentai_park.miuix.ui.screens.HomeScreen
import com.hentaipark.hentai_park.miuix.ui.screens.LogsScreen
import com.hentaipark.hentai_park.miuix.ui.screens.OnboardingScreen
import com.hentaipark.hentai_park.miuix.ui.screens.RankingsScreen
import com.hentaipark.hentai_park.miuix.ui.screens.AuthorWorksScreen
import com.hentaipark.hentai_park.miuix.ui.screens.PlaylistPlayerScreen
import com.hentaipark.hentai_park.miuix.ui.screens.ReverseSearchScreen
import com.hentaipark.hentai_park.miuix.ui.screens.NovelReaderScreen
import com.hentaipark.hentai_park.miuix.ui.screens.ReaderScreen
import com.hentaipark.hentai_park.miuix.ui.screens.VideoPlayerScreen
import com.hentaipark.hentai_park.miuix.ui.screens.VoiceScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SearchScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SettingsDetailScreen
import com.hentaipark.hentai_park.miuix.ui.screens.DictionaryScreen
import com.hentaipark.hentai_park.miuix.ui.screens.TavernChatScreen
import com.hentaipark.hentai_park.miuix.ui.screens.TavernScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SettingsScreen
import com.hentaipark.hentai_park.miuix.ui.screens.ShelfScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SitesScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SourceBrowseScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SourceSettingsScreen
import com.hentaipark.hentai_park.miuix.ui.screens.StorageScreen
import com.hentaipark.hentai_park.miuix.ui.screens.SubscriptionsScreen
import com.hentaipark.hentai_park.miuix.ui.screens.WebVerifyScreen
import com.hentaipark.hentai_park.miuix.ui.theme.LocalGlassEnabled
import com.hentaipark.hentai_park.miuix.ui.theme.ParkMiuixTheme
import com.hentaipark.hentai_park.miuix.ui.theme.rememberParkBackdrop
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.FloatingNavigationBar
import top.yukonga.miuix.kmp.basic.FloatingNavigationBarItem
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.Bookmark
import top.yukonga.miuix.kmp.icon.symbol.Compass
import top.yukonga.miuix.kmp.icon.symbol.Download
import top.yukonga.miuix.kmp.icon.symbol.Hide
import top.yukonga.miuix.kmp.icon.symbol.Profile
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.nav.transition.NavTransitions
import top.yukonga.miuix.kmp.symbol.SymbolWeights
import top.yukonga.miuix.kmp.symbol.rememberSymbolPainter
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.springAnimateToPage

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }

        val container = (application as ParkApp).container
        setContent {
            val settings by container.settings.collectAsState()
            val scope = rememberCoroutineScope()

            LaunchedEffect(settings.secureScreen) {
                if (settings.secureScreen) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                }
            }

            ParkMiuixTheme(settings = settings) {
                val context = LocalContext.current
                var appUpdate by remember { mutableStateOf<AppUpdateInfo?>(null) }
                LaunchedEffect(settings.onboarded, settings.autoAppUpdates) {
                    if (settings.onboarded && settings.autoAppUpdates) {
                        val info = runCatching {
                            container.appUpdateChecker.check(BuildConfig.VERSION_NAME)
                        }.getOrNull()
                        if (info != null && info.version != settings.lastNotifiedAppVersion) {
                            appUpdate = info
                        }
                    }
                }
                AppUpdateDialog(
                    info = appUpdate,
                    onDismiss = {
                        appUpdate?.let { info ->
                            scope.launch {
                                container.updateSettings { it.copy(lastNotifiedAppVersion = info.version) }
                            }
                        }
                        appUpdate = null
                    },
                    onOpen = { url ->
                        appUpdate?.let { info ->
                            scope.launch {
                                container.updateSettings { it.copy(lastNotifiedAppVersion = info.version) }
                            }
                        }
                        appUpdate = null
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                    },
                )
                if (!settings.adultConfirmed || !settings.onboarded) {
                    OnboardingScreen(
                        onComplete = { dim ->
                            scope.launch {
                                container.updateSettings {
                                    it.copy(
                                        adultConfirmed = true,
                                        onboarded = true,
                                        homeDimension = dim,
                                    )
                                }
                            }
                        },
                    )
                } else {
                    ParkRoot(container = container)
                }
            }
        }
    }
}

@Composable
private fun ParkRoot(container: AppContainer) {
    val backStack = rememberNavBackStack<Route>(Route.Shell)
    var accountRevision by remember { mutableIntStateOf(0) }

    fun pushUnique(route: Route) {
        if (backStack.lastOrNull() != route) {
            backStack.add(route)
        }
    }

    fun pop() {
        if (backStack.size > 1) {
            backStack.removeLastOrNull()
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
    ) {
        NavDisplay(
            backStack = backStack,
            effects = NavDisplayEffects(
                cornerClipRadius = rememberNavSystemCornerRadius(),
            ),
            transition = NavTransitions.MiuixDefault,
            onBack = { pop() },
            modifier = Modifier.fillMaxSize(),
        ) {
            entry<Route.Shell>(swipeDismiss = NavSwipeDirection.None) {
                ParkAppShell(
                    container = container,
                    accountRevision = accountRevision,
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                    onOpenDetail = { sourceKey, workId ->
                        pushUnique(Route.Detail(sourceKey, workId))
                    },
                    onOpenSearch = { sourceKey, keyword, filters ->
                        pushUnique(Route.Search(sourceKey, keyword, filters))
                    },
                    onOpenRankings = { pushUnique(Route.Rankings) },
                    onOpenSites = { pushUnique(Route.Sites) },
                    onOpenHistory = { pushUnique(Route.History) },
                    onOpenSource = { key -> pushUnique(Route.SourceBrowse(key)) },
                    onOpenSettingsDetail = { sec -> pushUnique(Route.SettingsDetail(sec)) },
                    onOpenBlocklist = { pushUnique(Route.Blocklist) },
                    onOpenSubscriptions = { pushUnique(Route.Subscriptions) },
                    onOpenStorage = { pushUnique(Route.Storage) },
                    onOpenBackup = { pushUnique(Route.Backup) },
                    onOpenTavern = { pushUnique(Route.Tavern) },
                    onOpenReverseSearch = { pushUnique(Route.ReverseSearch()) },
                )
            }

            entry<Route.Detail>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                DetailScreen(
                    sourceKey = route.sourceKey,
                    workId = route.workId,
                    container = container,
                    accountRevision = accountRevision,
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                    onBack = { pop() },
                    onOpenReader = { sk, wid, chId, t ->
                        pushUnique(Route.Reader(sk, wid, chId, t))
                    },
                    onOpenSource = { sk -> pushUnique(Route.SourceBrowse(sk)) },
                    onOpenSearch = { sk, kw, filters ->
                        pushUnique(Route.Search(sk, kw, filters))
                    },
                    onOpenDetail = { sk, wid -> pushUnique(Route.Detail(sk, wid)) },
                    onOpenVideo = { sk, wid, t -> pushUnique(Route.Video(sk, wid, t)) },
                    onOpenNovel = { sk, wid, ch, t -> pushUnique(Route.Novel(sk, wid, ch, t)) },
                    onOpenVoice = { sk, wid, t -> pushUnique(Route.Voice(sk, wid, t)) },
                    onOpenAuthorWorks = { sk, author, keyword, filters ->
                        pushUnique(Route.AuthorWorks(sk, author, keyword, filters))
                    },
                )
            }

            entry<Route.Voice>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                VoiceScreen(
                    sourceKey = route.sourceKey,
                    workId = route.workId,
                    title = route.title,
                    container = container,
                    onBack = { pop() },
                )
            }

            entry<Route.Video>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                VideoPlayerScreen(
                    sourceKey = route.sourceKey,
                    workId = route.workId,
                    title = route.title,
                    container = container,
                    onBack = { pop() },
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                )
            }

            entry<Route.Novel>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                NovelReaderScreen(
                    sourceKey = route.sourceKey,
                    workId = route.workId,
                    chapterId = route.chapterId,
                    title = route.title,
                    container = container,
                    onBack = { pop() },
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                )
            }
            entry<Route.Reader>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                ReaderScreen(
                    sourceKey = route.sourceKey,
                    workId = route.workId,
                    chapterId = route.chapterId,
                    title = route.title,
                    container = container,
                    onBack = { pop() },
                )
            }

            entry<Route.SourceBrowse>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                SourceBrowseScreen(
                    sourceKey = route.sourceKey,
                    container = container,
                    accountRevision = accountRevision,
                    onBack = { pop() },
                    onOpenSearch = { sk -> pushUnique(Route.Search(sk, "", null)) },
                    onOpenDetail = { sk, wid -> pushUnique(Route.Detail(sk, wid)) },
                    onOpenSourceSettings = { sk -> pushUnique(Route.SourceSettings(sk)) },
                    onOpenWebLogin = { sk, url, isLogin -> pushUnique(Route.WebVerify(sk, url, isLogin)) },
                )
            }

            entry<Route.Search>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                SearchScreen(
                    initialSourceKey = route.sourceKey,
                    initialKeyword = route.initialKeyword,
                    filtersJson = route.filtersJson,
                    container = container,
                    accountRevision = accountRevision,
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                    onBack = { pop() },
                    onOpenDetail = { sk, wid -> pushUnique(Route.Detail(sk, wid)) },
                )
            }

            entry<Route.Rankings>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                RankingsScreen(
                    container = container,
                    onBack = { pop() },
                    onOpenDetail = { sk, wid -> pushUnique(Route.Detail(sk, wid)) },
                )
            }

            entry<Route.Sites>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                SitesScreen(
                    container = container,
                    onBack = { pop() },
                    onOpenSource = { sk -> pushUnique(Route.SourceBrowse(sk)) },
                    onOpenSourceSettings = { sk -> pushUnique(Route.SourceSettings(sk)) },
                    onOpenDomainOrder = { pushUnique(Route.DomainOrder) },
                )
            }

            entry<Route.History>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                HistoryScreen(
                    container = container,
                    onBack = { pop() },
                    onOpenDetail = { sk, wid -> pushUnique(Route.Detail(sk, wid)) },
                )
            }

            entry<Route.SettingsDetail>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                SettingsDetailScreen(
                    section = route.section,
                    container = container,
                    onBack = { pop() },
                    onOpenCategoryManage = { pushUnique(Route.CategoryManage) },
                    onOpenDomainOrder = { pushUnique(Route.DomainOrder) },
                    onOpenLogs = { pushUnique(Route.Logs) },
                    onOpenDictionary = { pushUnique(Route.Dictionary) },
                )
            }

            entry<Route.Dictionary>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                DictionaryScreen(container = container, onBack = { pop() })
            }

            entry<Route.ReverseSearch>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                ReverseSearchScreen(container = container, onBack = { pop() })
            }

            entry<Route.AuthorWorks>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                AuthorWorksScreen(
                    sourceKey = route.sourceKey,
                    author = route.author,
                    keyword = route.keyword,
                    filtersJson = route.filtersJson,
                    container = container,
                    onBack = { pop() },
                    onOpenDetail = { sk, wid -> pushUnique(Route.Detail(sk, wid)) },
                    onOpenPlaylist = { ids, start, title ->
                        pushUnique(Route.Playlist(route.sourceKey, ids, start, title))
                    },
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                )
            }

            entry<Route.Playlist>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                PlaylistPlayerScreen(
                    sourceKey = route.sourceKey,
                    ids = route.ids,
                    startIndex = route.startIndex,
                    title = route.title,
                    container = container,
                    onBack = { pop() },
                    onOpenVerify = { sk, url -> pushUnique(Route.WebVerify(sk, url, false)) },
                )
            }

            entry<Route.Tavern>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                TavernScreen(
                    container = container,
                    onBack = { pop() },
                    onOpenChat = { id, title -> pushUnique(Route.TavernChat(id, title)) },
                )
            }

            entry<Route.TavernChat>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                TavernChatScreen(characterId = route.characterId, container = container, onBack = { pop() })
            }

            entry<Route.CategoryManage>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                CategoryManageScreen(container = container, onBack = { pop() })
            }

            entry<Route.DomainOrder>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                DomainOrderScreen(container = container, onBack = { pop() })
            }

            entry<Route.SourceSettings>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                SourceSettingsScreen(
                    sourceKey = route.sourceKey,
                    container = container,
                    accountRevision = accountRevision,
                    onBack = { pop() },
                    onOpenSource = { sk -> pushUnique(Route.SourceBrowse(sk)) },
                    onOpenWebLogin = { sk, url, isLogin -> pushUnique(Route.WebVerify(sk, url, isLogin)) },
                )
            }

            entry<Route.WebVerify>(swipeDismiss = NavSwipeDirection.LeftToRight) { route ->
                WebVerifyScreen(
                    sourceKey = route.sourceKey,
                    targetUrl = route.url,
                    isLoginMode = route.isLogin,
                    container = container,
                    onDone = { success ->
                        if (success) accountRevision++
                        pop()
                    },
                )
            }

            entry<Route.Blocklist>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                BlocklistScreen(container = container, onBack = { pop() })
            }

            entry<Route.Subscriptions>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                SubscriptionsScreen(container = container, onBack = { pop() })
            }

            entry<Route.Storage>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                StorageScreen(container = container, onBack = { pop() })
            }

            entry<Route.Backup>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                BackupScreen(container = container, onBack = { pop() })
            }

            entry<Route.Logs>(swipeDismiss = NavSwipeDirection.LeftToRight) {
                LogsScreen(container = container, onBack = { pop() })
            }
        }
    }
}

@Composable
private fun ParkAppShell(
    container: AppContainer,
    accountRevision: Int,
    onOpenVerify: (String, String) -> Unit,
    onOpenDetail: (String, String) -> Unit,
    onOpenSearch: (String?, String, String?) -> Unit,
    onOpenRankings: () -> Unit,
    onOpenSites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenSettingsDetail: (String) -> Unit,
    onOpenBlocklist: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenTavern: () -> Unit,
    onOpenReverseSearch: () -> Unit,
) {
    val settings by container.settings.collectAsState()
    val tabs = remember { MainTab.entries.toList() }
    val pagerState = rememberPagerState(pageCount = { tabs.size })
    val scope = rememberCoroutineScope()

    // Shared SelectionCoordinator with intent lock
    var selectedIndex by remember { mutableIntStateOf(0) }
    var isNavigating by remember { mutableIntStateOf(0) }
    var generation by remember { mutableIntStateOf(0) }
    var activeJob by remember { mutableIntStateOf(0) }
    val jobHolder = remember { arrayOfNulls<Job>(1) }

    fun selectTab(target: Int) {
        if (target !in tabs.indices) return
        val token = ++generation
        jobHolder[0]?.cancel()
        selectedIndex = target
        isNavigating = 1
        jobHolder[0] = scope.launch {
            try {
                pagerState.scrollToPage(target)
            } catch (c: CancellationException) {
                throw c
            } finally {
                if (token == generation) {
                    isNavigating = 0
                    selectedIndex = pagerState.currentPage
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage) {
        if (isNavigating == 0) {
            selectedIndex = pagerState.currentPage
        }
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selectedIndex != 0,
        onBackCompleted = { selectTab(0) },
    )

    val iconsRegular = remember {
        listOf(
            MiuixIcons.Symbol.Compass.toImageVector(weight = SymbolWeights.Regular),
            MiuixIcons.Symbol.Bookmark.toImageVector(weight = SymbolWeights.Regular),
            MiuixIcons.Symbol.Download.toImageVector(weight = SymbolWeights.Regular),
            MiuixIcons.Symbol.Profile.toImageVector(weight = SymbolWeights.Regular),
        )
    }

    val navBackdrop = rememberParkBackdrop()
    val glassActive = LocalGlassEnabled.current && navBackdrop != null

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isWide = maxWidth >= 840.dp || (maxWidth >= 600.dp && maxHeight / maxWidth < 1.2f)

        val glassItems = remember(iconsRegular) {
            tabs.mapIndexed { idx, tab ->
                GlassNavigationItem(icon = iconsRegular[idx], label = tab.title)
            }
        }

        Column(modifier = Modifier.fillMaxSize()) {
            if (settings.incognito) {
                IncognitoBanner(
                    onDisable = {
                        scope.launch { container.updateSettings { it.copy(incognito = false) } }
                    },
                )
            }

            if (isWide) {
                Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                    NavigationRail {
                        tabs.forEachIndexed { idx, tab ->
                            NavigationRailItem(
                                selected = selectedIndex == idx,
                                onClick = { selectTab(idx) },
                                icon = iconsRegular[idx],
                                label = tab.title,
                            )
                        }
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        MainPagerContent(
                            accountRevision = accountRevision,
                            onOpenVerify = onOpenVerify,
                            pagerState = pagerState,
                            shellBottomPadding = PaddingValues(0.dp),
                            container = container,
                            onOpenDetail = onOpenDetail,
                            onOpenSearch = onOpenSearch,
                            onOpenRankings = onOpenRankings,
                            onOpenSites = onOpenSites,
                            onOpenHistory = onOpenHistory,
                            onOpenSource = onOpenSource,
                            onOpenSettingsDetail = onOpenSettingsDetail,
                            onOpenBlocklist = onOpenBlocklist,
                            onOpenSubscriptions = onOpenSubscriptions,
                            onOpenStorage = onOpenStorage,
                            onOpenBackup = onOpenBackup,
                            onOpenTavern = onOpenTavern,
                            onOpenReverseSearch = onOpenReverseSearch,
                        )
                    }
                }
            } else {
                Scaffold(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets(0),
                    bottomBar = {
                        if (glassActive && navBackdrop != null) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                GlassNavigationBar(
                                    items = glassItems,
                                    selectedIndex = selectedIndex,
                                    onSelect = { selectTab(it) },
                                    backdrop = navBackdrop,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 24.dp),
                                )
                            }
                        } else {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                FloatingNavigationBar(
                                    color = MiuixTheme.colorScheme.surfaceContainer,
                                ) {
                                    tabs.forEachIndexed { idx, tab ->
                                        FloatingNavigationBarItem(
                                            selected = selectedIndex == idx,
                                            onClick = { selectTab(idx) },
                                            icon = iconsRegular[idx],
                                            label = tab.title,
                                        )
                                    }
                                }
                            }
                        }
                    },
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(if (navBackdrop != null) Modifier.layerBackdrop(navBackdrop) else Modifier)
                            .background(MiuixTheme.colorScheme.surface),
                    ) {
                        MainPagerContent(
                            accountRevision = accountRevision,
                            onOpenVerify = onOpenVerify,
                            pagerState = pagerState,
                            shellBottomPadding = innerPadding,
                            container = container,
                            onOpenDetail = onOpenDetail,
                            onOpenSearch = onOpenSearch,
                            onOpenRankings = onOpenRankings,
                            onOpenSites = onOpenSites,
                            onOpenHistory = onOpenHistory,
                            onOpenSource = onOpenSource,
                            onOpenSettingsDetail = onOpenSettingsDetail,
                            onOpenBlocklist = onOpenBlocklist,
                            onOpenSubscriptions = onOpenSubscriptions,
                            onOpenStorage = onOpenStorage,
                            onOpenBackup = onOpenBackup,
                            onOpenTavern = onOpenTavern,
                            onOpenReverseSearch = onOpenReverseSearch,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MainPagerContent(
    pagerState: androidx.compose.foundation.pager.PagerState,
    shellBottomPadding: PaddingValues,
    container: AppContainer,
    accountRevision: Int,
    onOpenVerify: (String, String) -> Unit,
    onOpenDetail: (String, String) -> Unit,
    onOpenSearch: (String?, String, String?) -> Unit,
    onOpenRankings: () -> Unit,
    onOpenSites: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSource: (String) -> Unit,
    onOpenSettingsDetail: (String) -> Unit,
    onOpenBlocklist: () -> Unit,
    onOpenSubscriptions: () -> Unit,
    onOpenStorage: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenTavern: () -> Unit,
    onOpenReverseSearch: () -> Unit,
) {
    HorizontalPager(
        state = pagerState,
        beyondViewportPageCount = 1,
        overscrollEffect = null,
        modifier = Modifier.fillMaxSize(),
    ) { page ->
        when (MainTab.entries[page]) {
            MainTab.DISCOVER -> HomeScreen(
                accountRevision = accountRevision,
                onOpenVerify = onOpenVerify,
                container = container,
                shellBottomPadding = shellBottomPadding,
                onOpenSearch = { onOpenSearch(null, "", null) },
                onOpenRankings = onOpenRankings,
                onOpenSites = onOpenSites,
                onOpenHistory = onOpenHistory,
                onOpenSource = onOpenSource,
                onOpenDetail = onOpenDetail,
                onOpenReverseSearch = onOpenReverseSearch,
            )
            MainTab.SHELF -> ShelfScreen(
                container = container,
                shellBottomPadding = shellBottomPadding,
                onOpenDetail = onOpenDetail,
                onOpenAuthorSearch = { sk, kw, filters ->
                    onOpenSearch(sk, kw, filters)
                },
            )
            MainTab.DOWNLOADS -> DownloadsScreen(
                container = container,
                shellBottomPadding = shellBottomPadding,
                onOpenDetail = onOpenDetail,
            )
            MainTab.ME -> SettingsScreen(
                container = container,
                shellBottomPadding = shellBottomPadding,
                onOpenSection = onOpenSettingsDetail,
                onOpenSites = onOpenSites,
                onOpenBlocklist = onOpenBlocklist,
                onOpenSubscriptions = onOpenSubscriptions,
                onOpenStorage = onOpenStorage,
                onOpenBackup = onOpenBackup,
                onOpenTavern = onOpenTavern,
            )
        }
    }
}

@Composable
private fun IncognitoBanner(onDisable: () -> Unit) {
    val topInset = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MiuixTheme.colorScheme.onBackground)
            .padding(top = topInset)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                painter = rememberSymbolPainter(MiuixIcons.Symbol.Hide),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MiuixTheme.colorScheme.background,
            )
            Text(
                text = "无痕模式：不记录历史与进度",
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.background,
            )
        }
        Text(
            text = "关闭",
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.primary,
            modifier = Modifier.clickable(onClick = onDisable),
        )
    }
}





