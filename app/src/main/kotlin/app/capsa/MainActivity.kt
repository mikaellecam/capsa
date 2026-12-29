package app.capsa

import android.content.Intent
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaLiquidGlassBottomBar
import app.capsa.core.designsystem.CapsaTab
import app.capsa.core.designsystem.CapsaTheme
import app.capsa.core.designsystem.CoverSharedTransitionHost
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.LocalVolumeKeyInterceptor
import app.capsa.core.designsystem.ProvideCoverSharedContent
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.designsystem.VolumeKeyInterceptorRegistry
import app.capsa.core.designsystem.glassBackdropSource
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.MediaType
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.Work
import app.capsa.feature.discover.DiscoverScreen
import app.capsa.feature.discover.FollowSeriesScreen
import app.capsa.feature.discover.NextReadsScreen
import app.capsa.feature.discover.SmartBrowserScreen
import app.capsa.feature.discover.SourcesPluginsScreen
import app.capsa.feature.discover.opds.OpdsScreen
import app.capsa.feature.discover.server.CapsaServerScreen
import app.capsa.feature.discover.server.ServerDownloads
import app.capsa.feature.discover.server.ServerInvitation
import app.capsa.feature.discover.server.ServerSync
import app.capsa.feature.library.LibraryScreen
import app.capsa.feature.library.WorkDetailsScreen
import app.capsa.feature.library.components.KeepOnDevice
import app.capsa.feature.rankings.ActivityStatsScreen
import app.capsa.feature.rankings.DataTrackersBackupScreen
import app.capsa.feature.rankings.OnboardingThemeScreen
import app.capsa.feature.rankings.ProfileSettingsScreen
import app.capsa.feature.rankings.RankingsScreen
import app.capsa.feature.rankings.SecurityGateScreen
import app.capsa.feature.reader.book.BookReaderPreloader
import app.capsa.feature.reader.book.BookReaderScreen
import app.capsa.feature.reader.book.EbookReadingSettingsScreen
import app.capsa.feature.reader.book.OfflineDictionariesSettingsScreen
import app.capsa.feature.reader.book.ReaderStatusBarSettingsScreen
import app.capsa.feature.reader.image.MangaReaderScreen
import app.capsa.feature.reader.image.WebtoonReaderScreen
import app.capsa.source.local.LocalFileImporter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.koin.android.ext.android.inject

class MainActivity : ComponentActivity() {
    private val repository: CapsaRepository by inject()
    private val localFileImporter: LocalFileImporter by inject()
    private val serverSync: ServerSync by inject()
    private val serverDownloads: ServerDownloads by inject()
    private val incomingImports: IncomingImportViewModel by viewModels {
        viewModelFactory {
            initializer { IncomingImportViewModel(applicationContext, localFileImporter, repository) }
        }
    }
    private val volumeKeyInterceptor = VolumeKeyInterceptorRegistry()
    private var volumeKeyHandledDown = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // A recreated activity, or one reopened from Recents, still carries the intent it already handled.
        val isFromHistory = intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0
        if (savedInstanceState == null && !isFromHistory) handleIncomingIntent(intent)

        setContent {
            val loadedThemePrefs by repository.preferencesStore.themePreferences
                .collectAsStateWithLifecycle(initialValue = null)
            val themePrefs = loadedThemePrefs ?: return@setContent

            val isLight = themePrefs.baseMode == BaseThemeMode.LIGHT
            LaunchedEffect(isLight) {
                enableEdgeToEdge(
                    statusBarStyle = if (isLight) {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    },
                    navigationBarStyle = if (isLight) {
                        SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    },
                )
            }

            val incomingImportReport by incomingImports.report.collectAsStateWithLifecycle()
            val invitation by incomingImports.invitation.collectAsStateWithLifecycle()

            CapsaTheme(preferences = themePrefs) {
                CompositionLocalProvider(LocalVolumeKeyInterceptor provides volumeKeyInterceptor) {
                    if (!themePrefs.hasCompletedOnboarding) {
                        OnboardingThemeScreen(
                            repository = repository,
                            isOnboarding = true,
                            onDone = { },
                        )
                    } else {
                        CapsaAppRoot(
                            repository = repository,
                            serverSync = serverSync,
                            keepOnDevice = remember { serverDownloads.toActions() },
                            incomingImportReport = incomingImportReport,
                            onDismissImportReport = incomingImports::dismissReport,
                            invitation = invitation,
                            onInvitationShown = incomingImports::onInvitationShown,
                        )
                    }
                }
            }
        }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val code = event.keyCode
        if (code == KeyEvent.KEYCODE_VOLUME_UP || code == KeyEvent.KEYCODE_VOLUME_DOWN) {
            val isUp = code == KeyEvent.KEYCODE_VOLUME_UP
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (event.repeatCount == 0 && volumeKeyInterceptor.dispatch(isUp)) {
                    volumeKeyHandledDown = true
                    return true
                } else if (volumeKeyHandledDown) {
                    return true
                }
            } else if (event.action == KeyEvent.ACTION_UP && volumeKeyHandledDown) {
                volumeKeyHandledDown = false
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStart() {
        super.onStart()
        serverSync.start()
    }

    override fun onStop() {
        super.onStop()
        serverSync.startSoon()
    }

    override fun onDestroy() {
        BookReaderPreloader.clear()
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let(incomingImports::open)
        }
    }
}

@Composable
private fun OpenServerForInvitation(invitation: ServerInvitation?, navController: NavHostController) {
    LaunchedEffect(invitation) {
        if (invitation != null) navController.navigate(CapsaRoutes.CAPSA_SERVER) { launchSingleTop = true }
    }
}

@Composable
private fun CapsaAppRoot(
    repository: CapsaRepository,
    serverSync: ServerSync,
    keepOnDevice: KeepOnDevice,
    incomingImportReport: SecurityReport?,
    onDismissImportReport: () -> Unit,
    invitation: ServerInvitation?,
    onInvitationShown: () -> Unit,
) {
    val navController = rememberNavController()
    val scope = rememberCoroutineScope()
    val colors = LocalCapsaColors.current
    val appContext = LocalContext.current.applicationContext
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topLevelRoutes = remember { CapsaTab.entries.map { it.route }.toSet() }
    val glassBackdrop = rememberGraphicsLayer()
    val showBottomPill = currentRoute in topLevelRoutes
    val selectedTab = CapsaTab.entries.firstOrNull { it.route == currentRoute } ?: CapsaTab.LIBRARY

    LaunchedEffect(currentRoute) {
        if (currentRoute == CapsaTab.LIBRARY.route) {
            delay(180)
            BookReaderPreloader.prewarmContinueBook(appContext, repository)
        }
    }

    OpenServerForInvitation(invitation, navController)

    fun openReader(workId: String, mediaType: MediaType, chapterIndex: Int = -1) {
        val route = when (mediaType) {
            MediaType.BOOK, MediaType.AUDIOBOOK -> CapsaRoutes.readerBook(workId, chapterIndex)
            MediaType.MANGA -> CapsaRoutes.readerManga(workId, chapterIndex)
            MediaType.WEBTOON -> CapsaRoutes.readerWebtoon(workId, chapterIndex)
        }
        navController.navigate(route)
    }

    fun openReaderForWork(work: Work, chapterIndex: Int = -1) {
        scope.launch {
            if (repository.continuesOnWebsite(work.id)) {
                navController.navigate(CapsaRoutes.webSeries(work, resume = true))
            } else {
                serverSync.bringUpToDate(work.id)
                openReader(work.id, work.mediaType, chapterIndex)
            }
        }
    }

    /** Only chapters of a website that are not in the library yet can be followed. */
    fun followAction(workId: String): (() -> Unit)? =
        if (CapsaRepository.isWebChapter(workId)) {
            { navController.navigate(CapsaRoutes.followSeries(workId)) }
        } else {
            null
        }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        CoverSharedTransitionHost(
            modifier = Modifier
                .fillMaxSize()
                .then(if (showBottomPill) Modifier.glassBackdropSource(glassBackdrop) else Modifier)
                .background(colors.background),
        ) {
            NavHost(
                navController = navController,
                startDestination = CapsaTab.LIBRARY.route,
                enterTransition = { fadeIn(animationSpec = tween(durationMillis = 160)) },
                exitTransition = { ExitTransition.None },
                popEnterTransition = { fadeIn(animationSpec = tween(durationMillis = 160)) },
                popExitTransition = { ExitTransition.None },
                modifier = Modifier.fillMaxSize(),
            ) {
                composable(CapsaTab.LIBRARY.route) {
                    ProvideCoverSharedContent {
                        LibraryScreen(
                            repository = repository,
                            onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                            onOpenReader = { work -> openReaderForWork(work) },
                            onOpenNextReads = { navController.navigate(CapsaRoutes.NEXT_READS) },
                            onOpenSecurityGate = { navController.navigate(CapsaRoutes.SECURITY_GATE) },
                        )
                    }
                }

                composable(CapsaTab.DISCOVER.route) {
                    DiscoverScreen(
                        repository = repository,
                        onOpenSmartBrowser = { query, mediaType ->
                            navController.navigate(CapsaRoutes.smartBrowser(query, mediaType))
                        },
                        onOpenSearchSites = { navController.navigate(CapsaRoutes.SEARCH_SITES) },
                        onOpenServers = { navController.navigate(CapsaRoutes.SERVERS) },
                        onOpenCapsaServer = { navController.navigate(CapsaRoutes.CAPSA_SERVER) },
                        onOpenNextReads = { navController.navigate(CapsaRoutes.NEXT_READS) },
                        onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                    )
                }

                composable(CapsaTab.RANKINGS.route) {
                    RankingsScreen(
                        repository = repository,
                        onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                        onOpenNextReads = { navController.navigate(CapsaRoutes.NEXT_READS) },
                    )
                }

                composable(CapsaTab.PROFILE.route) {
                    ProfileSettingsScreen(
                        repository = repository,
                        onOpenStats = { navController.navigate(CapsaRoutes.ACTIVITY_STATS) },
                        onOpenThemeStudio = { navController.navigate(CapsaRoutes.THEME_STUDIO) },
                        onOpenEbookReadingSettings = {
                            navController.navigate(CapsaRoutes.EBOOK_READING_SETTINGS)
                        },
                        onOpenSecurityGate = { navController.navigate(CapsaRoutes.SECURITY_GATE) },
                        onOpenSources = { navController.navigate(CapsaRoutes.SOURCES_PLUGINS) },
                        onOpenDataBackup = { navController.navigate(CapsaRoutes.DATA_BACKUP) },
                    )
                }

                composable(
                    route = CapsaRoutes.WORK_DETAILS,
                    arguments = listOf(navArgument("workId") { type = NavType.StringType }),
                ) { entry ->
                    val workId = entry.arguments?.getString("workId").orEmpty()
                    ProvideCoverSharedContent {
                        WorkDetailsScreen(
                            workId = workId,
                            repository = repository,
                            onBack = { navController.popBackStack() },
                            onOpenReader = { work, chapterIdx -> openReaderForWork(work, chapterIdx) },
                            onOpenWebsite = { work ->
                                navController.navigate(CapsaRoutes.webSeries(work, resume = false))
                            },
                            keepOnDevice = keepOnDevice,
                        )
                    }
                }

                composable(
                    route = CapsaRoutes.READER_BOOK,
                    arguments = listOf(
                        navArgument("workId") { type = NavType.StringType },
                        navArgument("chapter") {
                            type = NavType.IntType
                            defaultValue = -1
                        },
                    ),
                ) { entry ->
                    BookReaderScreen(
                        workId = entry.arguments?.getString("workId").orEmpty(),
                        initialChapterIndex = entry.arguments?.getInt("chapter") ?: -1,
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenEbookReadingSettings = {
                            navController.navigate(CapsaRoutes.EBOOK_READING_SETTINGS)
                        },
                        onOpenDictionaries = { navController.navigate(CapsaRoutes.OFFLINE_DICTIONARIES) },
                    )
                }

                composable(
                    route = CapsaRoutes.READER_MANGA,
                    arguments = listOf(
                        navArgument("workId") { type = NavType.StringType },
                        navArgument("chapter") {
                            type = NavType.IntType
                            defaultValue = -1
                        },
                    ),
                ) { entry ->
                    val workId = entry.arguments?.getString("workId").orEmpty()
                    DisposableEffect(Unit) { onDispose { serverSync.startSoon() } }
                    MangaReaderScreen(
                        workId = workId,
                        initialChapterIndex = entry.arguments?.getInt("chapter") ?: -1,
                        repository = repository.forWork(workId),
                        onBack = { navController.popBackStack() },
                        onFollow = followAction(workId),
                    )
                }

                composable(
                    route = CapsaRoutes.READER_WEBTOON,
                    arguments = listOf(
                        navArgument("workId") { type = NavType.StringType },
                        navArgument("chapter") {
                            type = NavType.IntType
                            defaultValue = -1
                        },
                    ),
                ) { entry ->
                    val workId = entry.arguments?.getString("workId").orEmpty()
                    DisposableEffect(Unit) { onDispose { serverSync.startSoon() } }
                    WebtoonReaderScreen(
                        workId = workId,
                        initialChapterIndex = entry.arguments?.getInt("chapter") ?: -1,
                        repository = repository.forWork(workId),
                        onBack = { navController.popBackStack() },
                        onFollow = followAction(workId),
                    )
                }

                composable(CapsaRoutes.NEXT_READS) {
                    NextReadsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                        onReadWork = { work -> openReaderForWork(work) },
                        onFindInBrowser = { query, mediaType ->
                            navController.navigate(CapsaRoutes.smartBrowser(query, mediaType))
                        },
                    )
                }

                composable(
                    route = CapsaRoutes.SMART_BROWSER,
                    arguments = listOf(
                        navArgument("query") {
                            type = NavType.StringType
                            defaultValue = ""
                        },
                        navArgument("type") {
                            type = NavType.StringType
                            defaultValue = MediaType.BOOK.name
                        },
                        navArgument("series") {
                            type = NavType.StringType
                            nullable = true
                        },
                        navArgument("resume") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
                    // Hidden at once: a WebView that is being closed loses its page piece by piece.
                    popExitTransition = { fadeOut(animationSpec = snap()) },
                ) { entry ->
                    SmartBrowserScreen(
                        initialQuery = entry.arguments?.getString("query").orEmpty(),
                        mediaType = MediaType.valueOf(entry.arguments?.getString("type") ?: MediaType.BOOK.name),
                        series = entry.arguments?.getString("series"),
                        resume = entry.arguments?.getBoolean("resume") == true,
                        onReadChapter = { workId, isStrip ->
                            openReader(workId, if (isStrip) MediaType.WEBTOON else MediaType.MANGA)
                        },
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                    )
                }

                composable(
                    route = CapsaRoutes.FOLLOW_SERIES,
                    arguments = listOf(navArgument("workId") { type = NavType.StringType }),
                ) { entry ->
                    FollowSeriesScreen(
                        onlineWorkId = entry.arguments?.getString("workId").orEmpty(),
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onFollowed = { work ->
                            // Back to the same page, now in the library: the reader underneath is replaced.
                            navController.popBackStack()
                            navController.popBackStack()
                            openReader(work.id, work.mediaType)
                        },
                    )
                }

                composable(CapsaRoutes.SERVERS) {
                    OpdsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(CapsaRoutes.CAPSA_SERVER) {
                    CapsaServerScreen(
                        repository = repository,
                        sync = serverSync,
                        onBack = { navController.popBackStack() },
                        onRead = ::openReader,
                        invitation = invitation,
                        onInvitationShown = onInvitationShown,
                    )
                }

                composable(CapsaRoutes.SEARCH_SITES) {
                    SourcesPluginsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenServers = { navController.navigate(CapsaRoutes.SERVERS) },
                        onOpenCapsaServer = { navController.navigate(CapsaRoutes.CAPSA_SERVER) },
                        startOnSearchSites = true,
                    )
                }

                composable(CapsaRoutes.SOURCES_PLUGINS) {
                    SourcesPluginsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenServers = { navController.navigate(CapsaRoutes.SERVERS) },
                        onOpenCapsaServer = { navController.navigate(CapsaRoutes.CAPSA_SERVER) },
                    )
                }

                composable(CapsaRoutes.ACTIVITY_STATS) {
                    ActivityStatsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(CapsaRoutes.THEME_STUDIO) {
                    OnboardingThemeScreen(
                        repository = repository,
                        isOnboarding = false,
                        onDone = { navController.popBackStack() },
                    )
                }

                composable(
                    route = CapsaRoutes.EBOOK_READING_SETTINGS,
                    enterTransition = {
                        slideInHorizontally(animationSpec = tween(durationMillis = 240)) { it }
                    },
                    exitTransition = {
                        slideOutHorizontally(animationSpec = tween(durationMillis = 220)) { -it / 4 } +
                            fadeOut(animationSpec = tween(durationMillis = 180))
                    },
                    popEnterTransition = {
                        slideInHorizontally(animationSpec = tween(durationMillis = 240)) { -it / 4 } +
                            fadeIn(animationSpec = tween(durationMillis = 180))
                    },
                    popExitTransition = {
                        slideOutHorizontally(animationSpec = tween(durationMillis = 240)) { it }
                    },
                ) {
                    EbookReadingSettingsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                        onOpenOfflineDictionaries = {
                            navController.navigate(CapsaRoutes.OFFLINE_DICTIONARIES)
                        },
                        onOpenStatusBarSettings = {
                            navController.navigate(CapsaRoutes.READER_STATUS_BAR_SETTINGS)
                        },
                    )
                }

                composable(
                    route = CapsaRoutes.READER_STATUS_BAR_SETTINGS,
                    enterTransition = {
                        slideInHorizontally(animationSpec = tween(durationMillis = 240)) { it }
                    },
                    popExitTransition = {
                        slideOutHorizontally(animationSpec = tween(durationMillis = 240)) { it }
                    },
                ) {
                    ReaderStatusBarSettingsScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = CapsaRoutes.OFFLINE_DICTIONARIES,
                    enterTransition = {
                        slideInHorizontally(animationSpec = tween(durationMillis = 240)) { it }
                    },
                    popExitTransition = {
                        slideOutHorizontally(animationSpec = tween(durationMillis = 240)) { it }
                    },
                ) {
                    OfflineDictionariesSettingsScreen(
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(CapsaRoutes.SECURITY_GATE) {
                    SecurityGateScreen(
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(CapsaRoutes.DATA_BACKUP) {
                    DataTrackersBackupScreen(
                        repository = repository,
                        onBack = { navController.popBackStack() },
                    )
                }
            }
        }

        // Floating Liquid Glass Bottom Pill across all 4 primary tabs
        if (showBottomPill) {
            CapsaLiquidGlassBottomBar(
                selectedTab = selectedTab,
                backdrop = glassBackdrop,
                onSelectTab = { tab ->
                    navController.navigate(tab.route) {
                        popUpTo(navController.graph.findStartDestination().id) {
                            saveState = true
                        }
                        launchSingleTop = true
                        restoreState = true
                    }
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 14.dp, start = 16.dp, end = 16.dp),
            )
        }

        // Global Security Gate feedback toast for external "Open with Capsa" file intents
        if (incomingImportReport != null) {
            SecurityGateBannerCard(
                report = incomingImportReport,
                onDismiss = onDismissImportReport,
                autoDismiss = true,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 16.dp, end = 16.dp),
            )
        }
    }
}

private fun ServerDownloads.toActions() =
    KeepOnDevice(downloads = files, onKeep = ::keep, onStop = ::stop, onRemove = ::remove)
