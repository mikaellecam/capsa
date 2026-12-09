package app.capsa

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.capsa.core.database.CapsaRepository
import app.capsa.core.designsystem.CapsaLiquidGlassBottomBar
import app.capsa.core.designsystem.CapsaNightModeScreenOverlay
import app.capsa.core.designsystem.CapsaTab
import app.capsa.core.designsystem.CapsaTheme
import app.capsa.core.designsystem.LocalCapsaColors
import app.capsa.core.designsystem.LocalNightModeController
import app.capsa.core.designsystem.LocalVolumeKeyInterceptor
import app.capsa.core.designsystem.SecurityGateBannerCard
import app.capsa.core.designsystem.VolumeKeyInterceptorRegistry
import app.capsa.core.designsystem.rememberNightModeOverlayController
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.MediaType
import app.capsa.core.model.SecurityReport
import app.capsa.core.model.ThemePreferences
import app.capsa.core.model.Work
import app.capsa.feature.discover.DiscoverScreen
import app.capsa.feature.discover.NextReadsScreen
import app.capsa.feature.discover.SmartBrowserScreen
import app.capsa.feature.discover.SourcesPluginsScreen
import app.capsa.feature.library.LibraryScreen
import app.capsa.feature.library.WorkDetailsScreen
import app.capsa.feature.rankings.ActivityStatsScreen
import app.capsa.feature.rankings.DataTrackersBackupScreen
import app.capsa.feature.rankings.OnboardingThemeScreen
import app.capsa.feature.rankings.ProfileSettingsScreen
import app.capsa.feature.rankings.RankingsScreen
import app.capsa.feature.rankings.SecurityGateScreen
import app.capsa.feature.reader.book.BookReaderPreloader
import app.capsa.feature.reader.book.BookReaderScreen
import app.capsa.feature.reader.book.EBOOK_SETTINGS_FOCUS_NIGHT_MODE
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
    private val volumeKeyInterceptor = VolumeKeyInterceptorRegistry()
    private var volumeKeyHandledDown = false

    private val incomingFileUriState = mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        handleIncomingIntent(intent)

        setContent {
            val themePrefs by repository.preferencesStore.themePreferences
                .collectAsStateWithLifecycle(initialValue = ThemePreferences())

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

            // Handle "Open with Capsa" file intents through the Pre-Import Security Gate
            var intentImportReport by remember { mutableStateOf<SecurityReport?>(null) }
            val incomingUri = incomingFileUriState.value
            LaunchedEffect(incomingUri) {
                if (incomingUri != null) {
                    intentImportReport = localFileImporter.importUri(
                        context = this@MainActivity,
                        uri = incomingUri,
                        repository = repository,
                    )
                    incomingFileUriState.value = null
                }
            }

            val bookReaderPrefs by repository.bookReaderPreferences
                .collectAsStateWithLifecycle(initialValue = BookReaderPreferences())
            val appScope = rememberCoroutineScope()
            val nightModeController = rememberNightModeOverlayController(
                config = bookReaderPrefs.nightMode,
                onUpdateConfig = { transform ->
                    appScope.launch {
                        repository.preferencesStore.updateBookReader { current ->
                            current.copy(nightMode = transform(current.nightMode))
                        }
                    }
                },
            )

            CapsaTheme(preferences = themePrefs) {
                CompositionLocalProvider(
                    LocalVolumeKeyInterceptor provides volumeKeyInterceptor,
                    LocalNightModeController provides nightModeController,
                ) {
                    if (!themePrefs.hasCompletedOnboarding) {
                        OnboardingThemeScreen(
                            repository = repository,
                            isOnboarding = true,
                            onDone = { },
                        )
                    } else {
                        CapsaAppRoot(
                            repository = repository,
                            incomingImportReport = intentImportReport,
                            onDismissImportReport = { intentImportReport = null },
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
            intent.data?.let { uri ->
                incomingFileUriState.value = uri
            }
        }
    }
}

private object CapsaRoutes {
    const val WORK_DETAILS = "work/{workId}"
    const val READER_BOOK = "reader/book/{workId}?chapter={chapter}"
    const val READER_MANGA = "reader/manga/{workId}?chapter={chapter}"
    const val READER_WEBTOON = "reader/webtoon/{workId}?chapter={chapter}"
    const val NEXT_READS = "next_reads"
    const val SMART_BROWSER = "smart_browser?url={url}"
    const val SOURCES_PLUGINS = "sources_plugins"
    const val ACTIVITY_STATS = "activity_stats"
    const val THEME_STUDIO = "theme_studio"
    const val EBOOK_READING_SETTINGS = "ebook_reading_settings?focus={focus}"
    const val READER_STATUS_BAR_SETTINGS = "reader_status_bar_settings"
    const val OFFLINE_DICTIONARIES = "offline_dictionaries"
    const val SECURITY_GATE = "security_gate"
    const val DATA_BACKUP = "data_backup"

    fun workDetails(workId: String) = "work/$workId"
    fun readerBook(workId: String, chapter: Int = -1) = "reader/book/$workId?chapter=$chapter"
    fun readerManga(workId: String, chapter: Int = -1) = "reader/manga/$workId?chapter=$chapter"
    fun readerWebtoon(workId: String, chapter: Int = -1) = "reader/webtoon/$workId?chapter=$chapter"
    fun ebookReadingSettings(focus: String = ""): String =
        if (focus.isBlank()) "ebook_reading_settings" else "ebook_reading_settings?focus=$focus"
    fun smartBrowser(url: String? = null): String {
        val encoded = if (url.isNullOrBlank()) "" else Uri.encode(url)
        return "smart_browser?url=$encoded"
    }
}

@Composable
private fun CapsaAppRoot(
    repository: CapsaRepository,
    incomingImportReport: SecurityReport?,
    onDismissImportReport: () -> Unit,
) {
    val navController = rememberNavController()
    val colors = LocalCapsaColors.current
    val appContext = LocalContext.current.applicationContext
    val nightModeWarmth = LocalNightModeController.current?.animatedWarmth ?: 0f
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    val topLevelRoutes = remember { CapsaTab.entries.map { it.route }.toSet() }
    val showBottomPill = currentRoute in topLevelRoutes
    val selectedTab = CapsaTab.entries.firstOrNull { it.route == currentRoute } ?: CapsaTab.LIBRARY

    LaunchedEffect(currentRoute) {
        if (currentRoute == CapsaTab.LIBRARY.route) {
            delay(180)
            BookReaderPreloader.prewarmContinueBook(appContext, repository)
        }
    }

    fun openReaderForWork(work: Work, chapterIndex: Int = -1) {
        val route = when (work.mediaType) {
            MediaType.BOOK, MediaType.AUDIOBOOK -> CapsaRoutes.readerBook(work.id, chapterIndex)
            MediaType.MANGA -> CapsaRoutes.readerManga(work.id, chapterIndex)
            MediaType.WEBTOON -> CapsaRoutes.readerWebtoon(work.id, chapterIndex)
        }
        navController.navigate(route)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background),
    ) {
        NavHost(
            navController = navController,
            startDestination = CapsaTab.LIBRARY.route,
            enterTransition = { fadeIn(animationSpec = tween(durationMillis = 180)) },
            exitTransition = { fadeOut(animationSpec = tween(durationMillis = 150)) },
            popEnterTransition = { fadeIn(animationSpec = tween(durationMillis = 180)) },
            popExitTransition = { fadeOut(animationSpec = tween(durationMillis = 150)) },
            modifier = Modifier.fillMaxSize(),
        ) {
            composable(CapsaTab.LIBRARY.route) {
                LibraryScreen(
                    repository = repository,
                    onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                    onOpenReader = { work -> openReaderForWork(work) },
                    onOpenNextReads = { navController.navigate(CapsaRoutes.NEXT_READS) },
                    onOpenSecurityGate = { navController.navigate(CapsaRoutes.SECURITY_GATE) },
                )
            }

            composable(CapsaTab.DISCOVER.route) {
                DiscoverScreen(
                    repository = repository,
                    onOpenSmartBrowser = { url -> navController.navigate(CapsaRoutes.smartBrowser(url)) },
                    onOpenSources = { navController.navigate(CapsaRoutes.SOURCES_PLUGINS) },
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
                        navController.navigate(CapsaRoutes.ebookReadingSettings())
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
                WorkDetailsScreen(
                    workId = workId,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onOpenReader = { work, chapterIdx -> openReaderForWork(work, chapterIdx) },
                )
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
                        navController.navigate(CapsaRoutes.ebookReadingSettings())
                    },
                    onOpenNightModeSettings = {
                        navController.navigate(
                            CapsaRoutes.ebookReadingSettings(EBOOK_SETTINGS_FOCUS_NIGHT_MODE),
                        )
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
                MangaReaderScreen(
                    workId = entry.arguments?.getString("workId").orEmpty(),
                    initialChapterIndex = entry.arguments?.getInt("chapter") ?: -1,
                    repository = repository,
                    onBack = { navController.popBackStack() },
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
                WebtoonReaderScreen(
                    workId = entry.arguments?.getString("workId").orEmpty(),
                    initialChapterIndex = entry.arguments?.getInt("chapter") ?: -1,
                    repository = repository,
                    onBack = { navController.popBackStack() },
                )
            }

            composable(CapsaRoutes.NEXT_READS) {
                NextReadsScreen(
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                    onFindInBrowser = { query ->
                        val searchUrl = "https://standardebooks.org/ebooks?query=${Uri.encode(query)}"
                        navController.navigate(CapsaRoutes.smartBrowser(searchUrl))
                    },
                )
            }

            composable(
                route = CapsaRoutes.SMART_BROWSER,
                arguments = listOf(
                    navArgument("url") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
            ) { entry ->
                val rawUrl = entry.arguments?.getString("url").orEmpty()
                SmartBrowserScreen(
                    initialUrl = rawUrl.takeIf { it.isNotBlank() },
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onOpenWork = { workId -> navController.navigate(CapsaRoutes.workDetails(workId)) },
                )
            }

            composable(CapsaRoutes.SOURCES_PLUGINS) {
                SourcesPluginsScreen(
                    repository = repository,
                    onBack = { navController.popBackStack() },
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
                arguments = listOf(
                    navArgument("focus") {
                        type = NavType.StringType
                        defaultValue = ""
                    },
                ),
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
            ) { entry ->
                val focus = entry.arguments?.getString("focus")?.takeIf { it.isNotBlank() }
                EbookReadingSettingsScreen(
                    repository = repository,
                    onBack = { navController.popBackStack() },
                    onOpenOfflineDictionaries = {
                        navController.navigate(CapsaRoutes.OFFLINE_DICTIONARIES)
                    },
                    onOpenStatusBarSettings = {
                        navController.navigate(CapsaRoutes.READER_STATUS_BAR_SETTINGS)
                    },
                    focusSection = focus,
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

        // Floating Liquid Glass Bottom Pill across all 4 primary tabs
        if (showBottomPill) {
            CapsaLiquidGlassBottomBar(
                selectedTab = selectedTab,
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
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 48.dp, start = 16.dp, end = 16.dp),
            )
        }

        // In-app warm blue-light eye-protection overlay (touch-passthrough across entire window)
        CapsaNightModeScreenOverlay(warmth = nightModeWarmth)
    }
}
