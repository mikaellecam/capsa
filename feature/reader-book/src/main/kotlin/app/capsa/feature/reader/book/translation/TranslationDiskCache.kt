package app.capsa.feature.reader.book.translation

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.Locale

internal data class CachedTranslationEntry(
    val key: String,
    val translatedText: String,
    val detectedSourceLanguage: String?,
    val targetLanguage: String,
)

/**
 * Lightweight local JSON cache for translated reader passages so previously translated words
 * and sentences remain instantly available offline.
 */
internal class TranslationDiskCache(
    private val cacheFile: File,
    private val maxEntries: Int = MAX_CACHE_ENTRIES,
) {
    private val lock = Any()
    private var loaded = false
    private val entries = LinkedHashMap<String, CachedTranslationEntry>(64, 0.75f, true)

    fun get(
        text: String,
        targetLanguage: String,
        sourceLanguage: String = TranslationCatalog.AUTO_DETECT,
    ): TranslationResult? = synchronized(lock) {
        ensureLoaded()
        val key = buildKey(text, sourceLanguage, targetLanguage)
        val hit = entries[key] ?: return null
        TranslationResult(
            translatedText = hit.translatedText,
            detectedSourceLanguage = hit.detectedSourceLanguage,
            targetLanguage = hit.targetLanguage,
            source = TranslationSource.CACHE,
        )
    }

    fun put(
        text: String,
        targetLanguage: String,
        translatedText: String,
        detectedSourceLanguage: String?,
        sourceLanguage: String = TranslationCatalog.AUTO_DETECT,
    ) = synchronized(lock) {
        ensureLoaded()
        val key = buildKey(text, sourceLanguage, targetLanguage)
        entries[key] = CachedTranslationEntry(
            key = key,
            translatedText = translatedText,
            detectedSourceLanguage = detectedSourceLanguage,
            targetLanguage = targetLanguage,
        )
        while (entries.size > maxEntries) {
            val eldestKey = entries.entries.firstOrNull()?.key ?: break
            entries.remove(eldestKey)
        }
        persistToDisk()
    }

    private fun ensureLoaded() {
        if (loaded) return
        loaded = true
        if (!cacheFile.exists()) return
        runCatching {
            val parsed = Json.parseToJsonElement(cacheFile.readText())
            val arr = parsed as? JsonArray ?: return
            arr.forEach { element ->
                val obj = element as? JsonObject ?: return@forEach
                val key = obj["k"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val text = obj["t"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val target = obj["to"]?.jsonPrimitive?.contentOrNull ?: return@forEach
                val detected = obj["from"]?.jsonPrimitive?.contentOrNull
                entries[key] = CachedTranslationEntry(
                    key = key,
                    translatedText = text,
                    detectedSourceLanguage = detected,
                    targetLanguage = target,
                )
            }
        }
    }

    private fun persistToDisk() {
        runCatching {
            cacheFile.parentFile?.mkdirs()
            val payload = buildJsonArray {
                entries.values.forEach { item ->
                    add(
                        buildJsonObject {
                            put("k", JsonPrimitive(item.key))
                            put("t", JsonPrimitive(item.translatedText))
                            put("to", JsonPrimitive(item.targetLanguage))
                            item.detectedSourceLanguage?.let { put("from", JsonPrimitive(it)) }
                        },
                    )
                }
            }
            cacheFile.writeText(payload.toString())
        }
    }

    private fun buildKey(text: String, sourceLanguage: String, targetLanguage: String): String {
        val normalized = text.replace(Regex("\\s+"), " ").trim().lowercase(Locale.ROOT)
        val source = if (sourceLanguage == TranslationCatalog.AUTO_DETECT) "" else "$sourceLanguage>"
        return "$source${targetLanguage.trim().lowercase(Locale.ROOT)}|$normalized"
    }

    companion object {
        private const val MAX_CACHE_ENTRIES = 500
    }
}
