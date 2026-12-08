package app.capsa.core.designsystem.fonts

import android.content.Context
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.ConcurrentHashMap

internal class CapsaFontPreviewCache(
    appContext: Context,
    private val httpClient: OkHttpClient,
) {
    private val cacheDir: File = File(appContext.cacheDir, "capsa_font_previews").apply { mkdirs() }
    private val downloadSemaphore = Semaphore(MAX_CONCURRENT_PREVIEWS)
    private val inFlightIds = ConcurrentHashMap.newKeySet<String>()
    private val failedIds = ConcurrentHashMap.newKeySet<String>()

    private val _previewFamilies = MutableStateFlow<Map<String, FontFamily>>(emptyMap())
    val previewFamilies: StateFlow<Map<String, FontFamily>> = _previewFamilies.asStateFlow()

    suspend fun requestPreview(entry: FontCatalogEntry) {
        val fontId = CapsaFontIds.normalizeId(entry.id)
        if (fontId.isBlank() || fontId in _previewFamilies.value || fontId in failedIds) return
        if (!inFlightIds.add(fontId)) return

        try {
            val loaded = withContext(Dispatchers.IO) {
                loadFromDiskCache(fontId) ?: downloadSemaphore.withPermit {
                    loadFromDiskCache(fontId) ?: fetchAndCacheSubset(fontId, entry.displayName)
                }
            }
            if (loaded != null) {
                _previewFamilies.update { it + (fontId to loaded) }
            } else {
                failedIds.add(fontId)
            }
        } finally {
            inFlightIds.remove(fontId)
        }
    }

    private fun loadFromDiskCache(fontId: String): FontFamily? {
        val cached = listOf("ttf", "otf")
            .map { ext -> File(cacheDir, "$fontId.$ext") }
            .firstOrNull { it.isFile && it.length() > 0L }
            ?: return null
        return runCatching {
            FontFamily(Font(file = cached, weight = FontWeight.Normal, style = FontStyle.Normal))
        }.getOrNull()
    }

    private fun fetchAndCacheSubset(fontId: String, displayName: String): FontFamily? {
        val encodedFamily = URLEncoder.encode(displayName, StandardCharsets.UTF_8.name())
        val subsetText = buildPreviewSubsetText(displayName)
        val encodedText = URLEncoder.encode(subsetText, StandardCharsets.UTF_8.name())
        val cssUrl = "https://fonts.googleapis.com/css2?family=$encodedFamily&text=$encodedText&display=swap"

        val cssRequest = Request.Builder()
            .url(cssUrl)
            .header("User-Agent", TTF_COMPAT_USER_AGENT)
            .build()

        val faceUrl = runCatching {
            httpClient.newCall(cssRequest).execute().use { response ->
                if (!response.isSuccessful) return@use null
                FontCssParser.parseGoogleFontsCss(response.body?.string().orEmpty())
                    .firstOrNull()
                    ?.url
            }
        }.getOrNull() ?: return null

        val fontRequest = Request.Builder()
            .url(faceUrl)
            .header("User-Agent", TTF_COMPAT_USER_AGENT)
            .build()

        val savedFile = runCatching {
            httpClient.newCall(fontRequest).execute().use { response ->
                if (!response.isSuccessful) return@use null
                val bytes = response.body?.bytes() ?: return@use null
                val ext = FontCssParser.detectValidatedFontExtension(bytes) ?: return@use null
                if (ext == "woff2") return@use null
                trimCacheIfNeeded()
                val outFile = File(cacheDir, "$fontId.$ext")
                outFile.writeBytes(bytes)
                outFile
            }
        }.getOrNull() ?: return null

        return runCatching {
            FontFamily(Font(file = savedFile, weight = FontWeight.Normal, style = FontStyle.Normal))
        }.getOrNull()
    }

    private fun trimCacheIfNeeded() {
        val files = cacheDir.listFiles()?.toList().orEmpty()
        if (files.size <= MAX_CACHED_PREVIEW_FILES) return
        files
            .sortedBy { it.lastModified() }
            .take(files.size - MAX_CACHED_PREVIEW_FILES)
            .forEach { it.delete() }
    }

    private companion object {
        private const val MAX_CONCURRENT_PREVIEWS = 4
        private const val MAX_CACHED_PREVIEW_FILES = 120
        private const val TTF_COMPAT_USER_AGENT = "Mozilla/5.0"
        private const val BASE_PREVIEW_CHARS =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789 .,·—'\"-:!?"

        fun buildPreviewSubsetText(displayName: String): String =
            (displayName + BASE_PREVIEW_CHARS).toSet().joinToString("")
    }
}
