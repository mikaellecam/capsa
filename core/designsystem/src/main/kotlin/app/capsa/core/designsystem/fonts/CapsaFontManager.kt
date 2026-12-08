package app.capsa.core.designsystem.fonts

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class CapsaFontManager private constructor(
    private val appContext: Context,
) {
    private val fontsRootDir: File = File(appContext.filesDir, "capsa_fonts").apply { mkdirs() }
    private val indexFile: File = File(fontsRootDir, "installed_fonts.json")
    private val catalogCacheFile: File = File(fontsRootDir, "fontsource_catalog.json")

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        prettyPrint = true
    }

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    private val composeFontCache = ConcurrentHashMap<String, FontFamily>()
    private val previewCache = CapsaFontPreviewCache(appContext, httpClient)

    private val _installedFonts = MutableStateFlow(loadInstalledIndex())
    val installedFonts: StateFlow<List<InstalledFont>> = _installedFonts.asStateFlow()

    val previewFonts: StateFlow<Map<String, FontFamily>> = previewCache.previewFamilies

    private val _catalogEntries = MutableStateFlow(loadInitialCatalog())
    val catalogEntries: StateFlow<List<FontCatalogEntry>> = _catalogEntries.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingIds: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    private val _isCatalogLoading = MutableStateFlow(false)
    val isCatalogLoading: StateFlow<Boolean> = _isCatalogLoading.asStateFlow()

    private var remoteCatalogLoaded = false

    fun findInstalledFont(fontId: String): InstalledFont? {
        val normalized = CapsaFontIds.normalizeId(fontId)
        return _installedFonts.value.firstOrNull { it.id == normalized }
    }

    fun resolveDisplayName(fontId: String): String {
        val normalized = CapsaFontIds.normalizeId(fontId)
        return when (normalized) {
            CapsaFontIds.SYSTEM_SANS -> "System Sans"
            CapsaFontIds.SYSTEM_SERIF -> "System Serif"
            CapsaFontIds.SYSTEM_MONO -> "System Mono"
            else -> findInstalledFont(normalized)?.displayName
                ?: _catalogEntries.value.firstOrNull { it.id == normalized }?.displayName
                ?: fontId
        }
    }

    fun resolveComposeFontFamily(fontId: String): FontFamily {
        val normalized = CapsaFontIds.normalizeId(fontId)
        return when (normalized) {
            CapsaFontIds.SYSTEM_SANS -> FontFamily.SansSerif
            CapsaFontIds.SYSTEM_SERIF -> FontFamily.Serif
            CapsaFontIds.SYSTEM_MONO -> FontFamily.Monospace
            else -> {
                composeFontCache[normalized]?.let { return it }
                val installed = findInstalledFont(normalized) ?: return FontFamily.SansSerif
                if (!installed.supportsAppUi) return FontFamily.SansSerif
                buildComposeFontFamily(installed)?.also { loaded ->
                    composeFontCache[normalized] = loaded
                } ?: FontFamily.SansSerif
            }
        }
    }

    fun resolveFontFile(fontId: String, fileName: String): File? {
        val safeId = CapsaFontIds.normalizeId(fontId)
        val cleanFile = File(fileName).name
        if (safeId.isBlank() || cleanFile.isBlank()) return null
        val target = File(File(fontsRootDir, safeId), cleanFile)
        val canonicalRoot = runCatching { fontsRootDir.canonicalPath }.getOrNull() ?: return null
        val canonicalTarget = runCatching { target.canonicalPath }.getOrNull() ?: return null
        if (!canonicalTarget.startsWith(canonicalRoot + File.separator)) return null
        return target.takeIf { it.isFile }
    }

    fun buildReaderFontFaceCss(fontId: String): String {
        val installed = findInstalledFont(fontId) ?: return ""
        val cssName = escapeCssName(installed.displayName)
        return buildString {
            appendFontFaceRule(cssName, installed.id, installed.regularFileName, 400, false)
            installed.boldFileName?.let {
                appendFontFaceRule(cssName, installed.id, it, 700, false)
            }
            installed.italicFileName?.let {
                appendFontFaceRule(cssName, installed.id, it, 400, true)
            }
            installed.boldItalicFileName?.let {
                appendFontFaceRule(cssName, installed.id, it, 700, true)
            }
        }
    }

    suspend fun requestFontPreview(entry: FontCatalogEntry) {
        if (findInstalledFont(entry.id) != null) return
        previewCache.requestPreview(entry)
    }

    suspend fun ensureFullCatalogLoaded() {
        if (remoteCatalogLoaded || _isCatalogLoading.value) return
        _isCatalogLoading.value = true
        try {
            val entries = withContext(Dispatchers.IO) {
                val request = Request.Builder()
                    .url(FONTSOURCE_CATALOG_URL)
                    .header("User-Agent", CAPS_USER_AGENT)
                    .build()
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@withContext null
                    val body = response.body?.string().orEmpty()
                    if (body.isBlank()) return@withContext null
                    runCatching { catalogCacheFile.writeText(body) }
                    FontCssParser.parseFontsourceCatalog(body)
                }
            }
            if (!entries.isNullOrEmpty()) {
                _catalogEntries.value = entries
                remoteCatalogLoaded = true
            }
        } catch (_: Exception) {
            // Keep curated + cached offline catalog when device is offline.
        } finally {
            _isCatalogLoading.value = false
        }
    }

    suspend fun downloadFont(entry: FontCatalogEntry): Result<InstalledFont> {
        val fontId = CapsaFontIds.normalizeId(entry.id)
        findInstalledFont(fontId)?.let { return Result.success(it) }

        _downloadingIds.update { it + fontId }
        return try {
            val installed = withContext(Dispatchers.IO) {
                val faces = fetchFontFaces(entry.displayName)
                check(faces.isNotEmpty()) { "Could not locate downloadable font files for ${entry.displayName}." }

                val fontDir = File(fontsRootDir, fontId).apply { mkdirs() }
                val regularFace = faces.firstOrNull { !it.isItalic && it.weight in 300..500 }
                    ?: faces.firstOrNull { !it.isItalic }
                    ?: faces.first()
                val boldFace = faces.firstOrNull { !it.isItalic && it.weight >= 600 && it.url != regularFace.url }
                val italicFace = faces.firstOrNull { it.isItalic && it.weight in 300..500 }
                val boldItalicFace = faces.firstOrNull { it.isItalic && it.weight >= 600 }

                val regularSaved = downloadAndValidateFile(regularFace.url, fontDir, "regular")
                    ?: error("Downloaded file for ${entry.displayName} failed font validation.")
                val boldSaved = boldFace?.let { downloadAndValidateFile(it.url, fontDir, "bold") }
                val italicSaved = italicFace?.let { downloadAndValidateFile(it.url, fontDir, "italic") }
                val boldItalicSaved = boldItalicFace?.let {
                    downloadAndValidateFile(it.url, fontDir, "bold_italic")
                }

                val totalBytes = listOfNotNull(regularSaved, boldSaved, italicSaved, boldItalicSaved)
                    .sumOf { it.length() }
                val supportsUi = !regularSaved.name.endsWith(".woff2", ignoreCase = true)

                InstalledFont(
                    id = fontId,
                    displayName = entry.displayName,
                    category = entry.category,
                    isCustomImport = false,
                    regularFileName = regularSaved.name,
                    boldFileName = boldSaved?.name,
                    italicFileName = italicSaved?.name,
                    boldItalicFileName = boldItalicSaved?.name,
                    supportsAppUi = supportsUi,
                    sizeBytes = totalBytes,
                )
            }
            upsertInstalledFont(installed)
            Result.success(installed)
        } catch (err: Exception) {
            File(fontsRootDir, fontId).deleteRecursively()
            Result.failure(err)
        } finally {
            _downloadingIds.update { it - fontId }
        }
    }

    suspend fun importLocalFont(uri: Uri): Result<InstalledFont> = withContext(Dispatchers.IO) {
        runCatching {
            val rawName = queryDisplayFileName(uri) ?: "Custom Font"
            val cleanBaseName = rawName
                .substringBeforeLast('.')
                .replace(Regex("[_-]+"), " ")
                .trim()
                .ifBlank { "Custom Font" }
            val bytes = appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Could not read selected font file.")
            val ext = FontCssParser.detectValidatedFontExtension(bytes)
                ?: error("Unsupported or invalid font file. Choose a .ttf, .otf, or .woff2 file.")

            val id = "custom-${CapsaFontIds.normalizeId(cleanBaseName)}"
            val fontDir = File(fontsRootDir, id).apply { mkdirs() }
            val targetFile = File(fontDir, "regular.$ext")
            targetFile.writeBytes(bytes)

            val installed = InstalledFont(
                id = id,
                displayName = cleanBaseName,
                category = FontCategory.SANS,
                isCustomImport = true,
                regularFileName = targetFile.name,
                supportsAppUi = ext != "woff2",
                sizeBytes = bytes.size.toLong(),
            )
            upsertInstalledFont(installed)
            installed
        }
    }

    suspend fun deleteFont(fontId: String) {
        val normalized = CapsaFontIds.normalizeId(fontId)
        withContext(Dispatchers.IO) {
            File(fontsRootDir, normalized).deleteRecursively()
        }
        composeFontCache.remove(normalized)
        _installedFonts.update { current ->
            val next = current.filterNot { it.id == normalized }
            persistInstalledIndex(next)
            next
        }
    }

    private fun fetchFontFaces(familyName: String): List<ParsedFontFace> {
        val encoded = URLEncoder.encode(familyName, StandardCharsets.UTF_8.name())
        val queryCandidates = listOf(
            "https://fonts.googleapis.com/css2?family=$encoded:ital,wght@0,400;0,700;1,400;1,700&display=swap",
            "https://fonts.googleapis.com/css2?family=$encoded:ital,wght@0,400;0,700;1,400&display=swap",
            "https://fonts.googleapis.com/css2?family=$encoded:wght@400;700&display=swap",
            "https://fonts.googleapis.com/css2?family=$encoded&display=swap",
        )
        for (url in queryCandidates) {
            val request = Request.Builder()
                .url(url)
                // Generic UA ensures Google Fonts serves TrueType (.ttf) usable by BOTH Compose & WebView.
                .header("User-Agent", TTF_COMPAT_USER_AGENT)
                .build()
            val faces = runCatching {
                httpClient.newCall(request).execute().use { response ->
                    if (!response.isSuccessful) return@use emptyList()
                    FontCssParser.parseGoogleFontsCss(response.body?.string().orEmpty())
                }
            }.getOrDefault(emptyList())
            if (faces.isNotEmpty()) return faces
        }
        return emptyList()
    }

    private fun downloadAndValidateFile(url: String, dir: File, baseName: String): File? {
        val request = Request.Builder()
            .url(url)
            .header("User-Agent", TTF_COMPAT_USER_AGENT)
            .build()
        return runCatching {
            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bytes = response.body?.bytes() ?: return@use null
                val ext = FontCssParser.detectValidatedFontExtension(bytes) ?: return@use null
                val outFile = File(dir, "$baseName.$ext")
                outFile.writeBytes(bytes)
                outFile
            }
        }.getOrNull()
    }

    private fun buildComposeFontFamily(installed: InstalledFont): FontFamily? {
        val fonts = mutableListOf<Font>()
        val regularFile = resolveFontFile(installed.id, installed.regularFileName) ?: return null
        fonts.add(Font(file = regularFile, weight = FontWeight.Normal, style = FontStyle.Normal))
        installed.boldFileName?.let { name ->
            resolveFontFile(installed.id, name)?.let {
                fonts.add(Font(file = it, weight = FontWeight.SemiBold, style = FontStyle.Normal))
                fonts.add(Font(file = it, weight = FontWeight.Bold, style = FontStyle.Normal))
            }
        }
        installed.italicFileName?.let { name ->
            resolveFontFile(installed.id, name)?.let {
                fonts.add(Font(file = it, weight = FontWeight.Normal, style = FontStyle.Italic))
            }
        }
        installed.boldItalicFileName?.let { name ->
            resolveFontFile(installed.id, name)?.let {
                fonts.add(Font(file = it, weight = FontWeight.Bold, style = FontStyle.Italic))
            }
        }
        return runCatching { FontFamily(fonts) }.getOrNull()
    }

    private fun StringBuilder.appendFontFaceRule(
        cssName: String,
        fontId: String,
        fileName: String,
        weight: Int,
        italic: Boolean,
    ) {
        val format = when (fileName.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "otf" -> "opentype"
            "woff2" -> "woff2"
            else -> "truetype"
        }
        val style = if (italic) "italic" else "normal"
        appendLine(
            """
            @font-face {
              font-family: '$cssName';
              src: url('https://capsa.local/capsa-font/$fontId/$fileName') format('$format');
              font-weight: $weight;
              font-style: $style;
              font-display: swap;
            }
            """.trimIndent(),
        )
    }

    private fun upsertInstalledFont(installed: InstalledFont) {
        composeFontCache.remove(installed.id)
        _installedFonts.update { current ->
            val next = current.filterNot { it.id == installed.id } + installed
            persistInstalledIndex(next)
            next
        }
    }

    private fun loadInstalledIndex(): List<InstalledFont> {
        if (!indexFile.isFile) return emptyList()
        return runCatching {
            val raw = indexFile.readText()
            json.decodeFromString(ListSerializer(InstalledFont.serializer()), raw)
                .filter { resolveFontFile(it.id, it.regularFileName) != null }
        }.getOrDefault(emptyList())
    }

    private fun persistInstalledIndex(fonts: List<InstalledFont>) {
        runCatching {
            indexFile.writeText(json.encodeToString(ListSerializer(InstalledFont.serializer()), fonts))
        }
    }

    private fun loadInitialCatalog(): List<FontCatalogEntry> {
        if (catalogCacheFile.isFile) {
            val cached = runCatching {
                FontCssParser.parseFontsourceCatalog(catalogCacheFile.readText())
            }.getOrNull()
            if (!cached.isNullOrEmpty()) return cached
        }
        return CuratedCapsaFonts
    }

    private fun queryDisplayFileName(uri: Uri): String? {
        runCatching {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) return cursor.getString(0)
                }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }

    private fun escapeCssName(name: String): String = name.replace("'", "")

    companion object {
        private const val FONTSOURCE_CATALOG_URL = "https://api.fontsource.org/v1/fonts"
        private const val CAPS_USER_AGENT = "Capsa/1.0"
        private const val TTF_COMPAT_USER_AGENT = "Mozilla/5.0"

        @Volatile
        private var instance: CapsaFontManager? = null

        fun getInstance(context: Context): CapsaFontManager =
            instance ?: synchronized(this) {
                instance ?: CapsaFontManager(context.applicationContext).also { instance = it }
            }
    }
}
