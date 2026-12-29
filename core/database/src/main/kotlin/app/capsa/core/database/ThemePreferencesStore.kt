package app.capsa.core.database

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import app.capsa.core.model.AccentPreset
import app.capsa.core.model.BaseThemeMode
import app.capsa.core.model.BookPageTurnAnimation
import app.capsa.core.model.BookProgressBarMode
import app.capsa.core.model.BookReaderPreferences
import app.capsa.core.model.BookReaderTheme
import app.capsa.core.model.CapsaServer
import app.capsa.core.model.ImageReaderPreferences
import app.capsa.core.model.MangaDirection
import app.capsa.core.model.MangaLayoutMode
import app.capsa.core.model.OpdsServer
import app.capsa.core.model.ReaderStatusBarConfig
import app.capsa.core.model.ReaderStatusBarItem
import app.capsa.core.model.SearchSite
import app.capsa.core.model.SearchSites
import app.capsa.core.model.ThemePreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.IOException

private val Context.capsaPreferencesDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "capsa_preferences",
)

class ThemePreferencesStore(
    private val dataStore: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.applicationContext.capsaPreferencesDataStore)

    private val safePreferences: Flow<Preferences> = dataStore.data.catch { exception ->
        if (exception is IOException) {
            emit(emptyPreferences())
        } else {
            throw exception
        }
    }

    val themePreferences: Flow<ThemePreferences> = safePreferences.map { prefs ->
        readThemePreferences(prefs)
    }

    val bookReaderPreferences: Flow<BookReaderPreferences> = safePreferences.map { prefs ->
        readBookReaderPreferences(prefs)
    }

    val imageReaderPreferences: Flow<ImageReaderPreferences> = safePreferences.map { prefs ->
        readImageReaderPreferences(prefs)
    }

    /** Whether Discover was last used for comics rather than books. */
    val discoverShowsComics: Flow<Boolean> = safePreferences.map { it[KEY_DISCOVER_COMICS] ?: false }

    suspend fun setDiscoverShowsComics(comics: Boolean) {
        dataStore.edit { it[KEY_DISCOVER_COMICS] = comics }
    }

    /** Books and comics each have their own sites. */
    fun searchSites(comics: Boolean): Flow<SearchSites> = safePreferences.map { readSearchSites(it, comics) }

    suspend fun updateSearchSites(comics: Boolean, transform: (SearchSites) -> SearchSites) {
        dataStore.edit { mutable ->
            val updated = transform(readSearchSites(mutable, comics))
            mutable[if (comics) KEY_CUSTOM_COMIC_SITES else KEY_CUSTOM_SEARCH_SITES] =
                Json.encodeToString(updated.custom)
            mutable[if (comics) KEY_DEFAULT_COMIC_SITE else KEY_DEFAULT_SEARCH_SITE] = updated.default.urlTemplate
        }
    }

    private fun readSearchSites(prefs: Preferences, comics: Boolean): SearchSites = SearchSites(
        custom = prefs[if (comics) KEY_CUSTOM_COMIC_SITES else KEY_CUSTOM_SEARCH_SITES]
            ?.let { runCatching { Json.decodeFromString<List<SearchSite>>(it) }.getOrNull() }
            .orEmpty(),
        defaultTemplate = prefs[if (comics) KEY_DEFAULT_COMIC_SITE else KEY_DEFAULT_SEARCH_SITE],
        builtIn = if (comics) SearchSite.COMIC_BUILT_IN else SearchSite.BUILT_IN,
    )

    /** Hosts the reader did not want to use for comics, so that they are asked only once. */
    val declinedComicSites: Flow<Set<String>> = safePreferences.map { it[KEY_DECLINED_COMIC_SITES].orEmpty() }

    suspend fun declineComicSite(host: String) {
        dataStore.edit { it[KEY_DECLINED_COMIC_SITES] = it[KEY_DECLINED_COMIC_SITES].orEmpty() + host }
    }

    val opdsServers: Flow<List<OpdsServer>> = safePreferences.map(::readOpdsServers).flowOn(Dispatchers.IO)

    suspend fun updateOpdsServers(transform: (List<OpdsServer>) -> List<OpdsServer>) {
        dataStore.edit { mutable ->
            val updated = transform(readOpdsServers(mutable))
            mutable[KEY_OPDS_SERVERS] = KeystoreCipher.encrypt(Json.encodeToString(updated))
        }
    }

    private fun readOpdsServers(prefs: Preferences): List<OpdsServer> {
        val encrypted = prefs[KEY_OPDS_SERVERS] ?: return emptyList()
        return runCatching { Json.decodeFromString<List<OpdsServer>>(KeystoreCipher.decrypt(encrypted)) }
            .onFailure { Log.w("CapsaPreferences", "Saved servers can't be decrypted and must be added again", it) }
            .getOrDefault(emptyList())
    }

    val capsaServer: Flow<CapsaServer?> = safePreferences.map { prefs ->
        prefs[KEY_CAPSA_SERVER]?.let { encrypted ->
            runCatching { Json.decodeFromString<CapsaServer>(KeystoreCipher.decrypt(encrypted)) }
                .onFailure { Log.w("CapsaPreferences", "The saved server can't be decrypted", it) }
                .getOrNull()
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    suspend fun setCapsaServer(server: CapsaServer?) {
        val encrypted = server?.let { withContext(Dispatchers.IO) { KeystoreCipher.encrypt(Json.encodeToString(it)) } }
        dataStore.edit { if (encrypted == null) it -= KEY_CAPSA_SERVER else it[KEY_CAPSA_SERVER] = encrypted }
    }

    suspend fun updateTheme(preferences: ThemePreferences) {
        dataStore.edit { mutable ->
            writeThemePreferences(mutable, preferences)
        }
    }

    suspend fun updateTheme(transform: (ThemePreferences) -> ThemePreferences) {
        dataStore.edit { mutable ->
            val updated = transform(readThemePreferences(mutable))
            writeThemePreferences(mutable, updated)
        }
    }

    suspend fun updateBookReader(preferences: BookReaderPreferences) {
        dataStore.edit { mutable ->
            writeBookReaderPreferences(mutable, preferences)
        }
    }

    suspend fun updateBookReader(transform: (BookReaderPreferences) -> BookReaderPreferences) {
        dataStore.edit { mutable ->
            val updated = transform(readBookReaderPreferences(mutable))
            writeBookReaderPreferences(mutable, updated)
        }
    }

    suspend fun updateImageReader(preferences: ImageReaderPreferences) {
        dataStore.edit { mutable ->
            writeImageReaderPreferences(mutable, preferences)
        }
    }

    suspend fun updateImageReader(transform: (ImageReaderPreferences) -> ImageReaderPreferences) {
        dataStore.edit { mutable ->
            val updated = transform(readImageReaderPreferences(mutable))
            writeImageReaderPreferences(mutable, updated)
        }
    }

    private fun readThemePreferences(prefs: Preferences): ThemePreferences {
        val defaults = ThemePreferences()
        return ThemePreferences(
            baseMode = prefs[KEY_BASE_MODE]
                ?.let { runCatching { BaseThemeMode.valueOf(it) }.getOrNull() }
                ?: defaults.baseMode,
            accentPreset = prefs[KEY_ACCENT_PRESET]
                ?.let { runCatching { AccentPreset.valueOf(it) }.getOrNull() }
                ?: defaults.accentPreset,
            customAccentArgb = prefs[KEY_CUSTOM_ACCENT_ARGB] ?: defaults.customAccentArgb,
            surfaceTintStrength = (prefs[KEY_SURFACE_TINT_STRENGTH] ?: defaults.surfaceTintStrength)
                .coerceIn(0f, 0.15f),
            useMaterialYou = prefs[KEY_USE_MATERIAL_YOU] ?: defaults.useMaterialYou,
            appFontId = prefs[KEY_APP_FONT_ID] ?: defaults.appFontId,
            hasCompletedOnboarding = prefs[KEY_HAS_COMPLETED_ONBOARDING]
                ?: defaults.hasCompletedOnboarding,
        )
    }

    private fun writeThemePreferences(prefs: MutablePreferences, value: ThemePreferences) {
        prefs[KEY_BASE_MODE] = value.baseMode.name
        prefs[KEY_ACCENT_PRESET] = value.accentPreset.name
        prefs[KEY_CUSTOM_ACCENT_ARGB] = value.customAccentArgb
        prefs[KEY_SURFACE_TINT_STRENGTH] = value.surfaceTintStrength.coerceIn(0f, 0.15f)
        prefs[KEY_USE_MATERIAL_YOU] = value.useMaterialYou
        prefs[KEY_APP_FONT_ID] = value.appFontId
        prefs[KEY_HAS_COMPLETED_ONBOARDING] = value.hasCompletedOnboarding
    }

    private fun readBookReaderPreferences(prefs: Preferences): BookReaderPreferences {
        val defaults = BookReaderPreferences()
        return BookReaderPreferences(
            fontFamily = prefs[KEY_BOOK_FONT_FAMILY] ?: defaults.fontFamily,
            fontSizeSp = (prefs[KEY_BOOK_FONT_SIZE_SP] ?: defaults.fontSizeSp).coerceIn(12f, 32f),
            lineHeight = (prefs[KEY_BOOK_LINE_HEIGHT] ?: defaults.lineHeight).coerceIn(1.1f, 2.4f),
            horizontalMarginDp = (prefs[KEY_BOOK_MARGIN_DP] ?: defaults.horizontalMarginDp)
                .coerceIn(8, 64),
            theme = prefs[KEY_BOOK_THEME]
                ?.let { runCatching { BookReaderTheme.valueOf(it) }.getOrNull() }
                ?: defaults.theme,
            translationTargetLanguage = prefs[KEY_BOOK_TRANSLATION_LANG]
                ?: defaults.translationTargetLanguage,
            onlineTranslationAccepted = prefs[KEY_BOOK_ONLINE_TRANSLATION]
                ?: defaults.onlineTranslationAccepted,
            volumeKeysTurnPages = prefs[KEY_BOOK_VOLUME_KEYS] ?: defaults.volumeKeysTurnPages,
            pageTurnAnimation = prefs[KEY_BOOK_PAGE_TURN_ANIM]
                ?.let { runCatching { BookPageTurnAnimation.valueOf(it) }.getOrNull() }
                ?: defaults.pageTurnAnimation,
            progressBarMode = prefs[KEY_BOOK_PROGRESS_BAR_MODE]
                ?.let { runCatching { BookProgressBarMode.valueOf(it) }.getOrNull() }
                ?: defaults.progressBarMode,
            statusBar = readStatusBarConfig(prefs, defaults.statusBar),
        )
    }

    private fun readStatusBarConfig(
        prefs: Preferences,
        defaults: ReaderStatusBarConfig,
    ): ReaderStatusBarConfig = ReaderStatusBarConfig(
        enabled = prefs[KEY_BOOK_STATUS_BAR_ENABLED] ?: defaults.enabled,
        leftItems = parseStatusBarItems(prefs[KEY_BOOK_STATUS_BAR_LEFT], defaults.leftItems),
        centerItems = parseStatusBarItems(prefs[KEY_BOOK_STATUS_BAR_CENTER], defaults.centerItems),
        rightItems = parseStatusBarItems(prefs[KEY_BOOK_STATUS_BAR_RIGHT], defaults.rightItems),
    )

    private fun parseStatusBarItems(
        raw: String?,
        fallback: List<ReaderStatusBarItem>,
    ): List<ReaderStatusBarItem> {
        if (raw == null) return fallback
        if (raw.isBlank()) return emptyList()
        return raw.split(',')
            .mapNotNull { token ->
                runCatching { ReaderStatusBarItem.valueOf(token.trim()) }.getOrNull()
            }
            .distinct()
    }

    private fun writeBookReaderPreferences(
        prefs: MutablePreferences,
        value: BookReaderPreferences,
    ) {
        prefs[KEY_BOOK_FONT_FAMILY] = value.fontFamily
        prefs[KEY_BOOK_FONT_SIZE_SP] = value.fontSizeSp.coerceIn(12f, 32f)
        prefs[KEY_BOOK_LINE_HEIGHT] = value.lineHeight.coerceIn(1.1f, 2.4f)
        prefs[KEY_BOOK_MARGIN_DP] = value.horizontalMarginDp.coerceIn(8, 64)
        prefs[KEY_BOOK_THEME] = value.theme.name
        prefs[KEY_BOOK_TRANSLATION_LANG] = value.translationTargetLanguage
        prefs[KEY_BOOK_ONLINE_TRANSLATION] = value.onlineTranslationAccepted
        prefs[KEY_BOOK_VOLUME_KEYS] = value.volumeKeysTurnPages
        prefs[KEY_BOOK_PAGE_TURN_ANIM] = value.pageTurnAnimation.name
        prefs[KEY_BOOK_PROGRESS_BAR_MODE] = value.progressBarMode.name
        prefs[KEY_BOOK_STATUS_BAR_ENABLED] = value.statusBar.enabled
        prefs[KEY_BOOK_STATUS_BAR_LEFT] = value.statusBar.leftItems.joinToString(",") { it.name }
        prefs[KEY_BOOK_STATUS_BAR_CENTER] = value.statusBar.centerItems.joinToString(",") { it.name }
        prefs[KEY_BOOK_STATUS_BAR_RIGHT] = value.statusBar.rightItems.joinToString(",") { it.name }
    }

    private fun readImageReaderPreferences(prefs: Preferences): ImageReaderPreferences {
        val defaults = ImageReaderPreferences()
        return ImageReaderPreferences(
            direction = prefs[KEY_IMAGE_DIRECTION]
                ?.let { runCatching { MangaDirection.valueOf(it) }.getOrNull() }
                ?: defaults.direction,
            layoutMode = prefs[KEY_IMAGE_LAYOUT_MODE]
                ?.let { runCatching { MangaLayoutMode.valueOf(it) }.getOrNull() }
                ?: defaults.layoutMode,
            autoCropMargins = prefs[KEY_IMAGE_AUTO_CROP] ?: defaults.autoCropMargins,
            webtoonSidePaddingDp = (prefs[KEY_WEBTOON_SIDE_PADDING] ?: defaults.webtoonSidePaddingDp)
                .coerceIn(0, 96),
            webtoonAutoScrollSpeed = (prefs[KEY_WEBTOON_AUTO_SCROLL] ?: defaults.webtoonAutoScrollSpeed)
                .coerceIn(0f, 10f),
        )
    }

    private fun writeImageReaderPreferences(
        prefs: MutablePreferences,
        value: ImageReaderPreferences,
    ) {
        prefs[KEY_IMAGE_DIRECTION] = value.direction.name
        prefs[KEY_IMAGE_LAYOUT_MODE] = value.layoutMode.name
        prefs[KEY_IMAGE_AUTO_CROP] = value.autoCropMargins
        prefs[KEY_WEBTOON_SIDE_PADDING] = value.webtoonSidePaddingDp.coerceIn(0, 96)
        prefs[KEY_WEBTOON_AUTO_SCROLL] = value.webtoonAutoScrollSpeed.coerceIn(0f, 10f)
    }

    private companion object {
        val KEY_BASE_MODE = stringPreferencesKey("theme_base_mode")
        val KEY_ACCENT_PRESET = stringPreferencesKey("theme_accent_preset")
        val KEY_CUSTOM_ACCENT_ARGB = longPreferencesKey("theme_custom_accent_argb")
        val KEY_SURFACE_TINT_STRENGTH = floatPreferencesKey("theme_surface_tint_strength")
        val KEY_USE_MATERIAL_YOU = booleanPreferencesKey("theme_use_material_you")
        val KEY_APP_FONT_ID = stringPreferencesKey("theme_app_font_id")
        val KEY_HAS_COMPLETED_ONBOARDING = booleanPreferencesKey("theme_has_completed_onboarding")
        val KEY_CUSTOM_SEARCH_SITES = stringPreferencesKey("custom_search_sites")
        val KEY_CAPSA_SERVER = stringPreferencesKey("capsa_server_encrypted")
        val KEY_OPDS_SERVERS = stringPreferencesKey("opds_servers_encrypted")
        val KEY_DEFAULT_SEARCH_SITE = stringPreferencesKey("default_search_site")
        val KEY_CUSTOM_COMIC_SITES = stringPreferencesKey("custom_comic_sites")
        val KEY_DEFAULT_COMIC_SITE = stringPreferencesKey("default_comic_site")
        val KEY_DECLINED_COMIC_SITES = stringSetPreferencesKey("declined_comic_sites")
        val KEY_DISCOVER_COMICS = booleanPreferencesKey("discover_shows_comics")

        val KEY_BOOK_FONT_FAMILY = stringPreferencesKey("book_font_family")
        val KEY_BOOK_FONT_SIZE_SP = floatPreferencesKey("book_font_size_sp")
        val KEY_BOOK_LINE_HEIGHT = floatPreferencesKey("book_line_height")
        val KEY_BOOK_MARGIN_DP = intPreferencesKey("book_horizontal_margin_dp")
        val KEY_BOOK_THEME = stringPreferencesKey("book_theme")
        val KEY_BOOK_TRANSLATION_LANG = stringPreferencesKey("book_translation_target_lang")
        val KEY_BOOK_ONLINE_TRANSLATION = booleanPreferencesKey("book_online_translation_accepted")
        val KEY_BOOK_VOLUME_KEYS = booleanPreferencesKey("book_volume_keys_turn_pages")
        val KEY_BOOK_PAGE_TURN_ANIM = stringPreferencesKey("book_page_turn_animation")
        val KEY_BOOK_PROGRESS_BAR_MODE = stringPreferencesKey("book_progress_bar_mode")
        val KEY_BOOK_STATUS_BAR_ENABLED = booleanPreferencesKey("book_status_bar_enabled")
        val KEY_BOOK_STATUS_BAR_LEFT = stringPreferencesKey("book_status_bar_left")
        val KEY_BOOK_STATUS_BAR_CENTER = stringPreferencesKey("book_status_bar_center")
        val KEY_BOOK_STATUS_BAR_RIGHT = stringPreferencesKey("book_status_bar_right")

        val KEY_IMAGE_DIRECTION = stringPreferencesKey("image_direction")
        val KEY_IMAGE_LAYOUT_MODE = stringPreferencesKey("image_layout_mode")
        val KEY_IMAGE_AUTO_CROP = booleanPreferencesKey("image_auto_crop_margins")
        val KEY_WEBTOON_SIDE_PADDING = intPreferencesKey("webtoon_side_padding_dp")
        val KEY_WEBTOON_AUTO_SCROLL = floatPreferencesKey("webtoon_auto_scroll_speed")
    }
}
