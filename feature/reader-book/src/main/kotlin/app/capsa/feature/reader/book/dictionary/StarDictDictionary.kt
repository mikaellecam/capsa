package app.capsa.feature.reader.book.dictionary

import java.io.BufferedInputStream
import java.io.Closeable
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.Locale
import java.util.zip.GZIPInputStream

internal data class StarDictMetadata(
    val bookName: String,
    val wordCount: Int,
    val idxOffsetBits: Int,
    val sameTypeSequence: String,
)

internal data class StarDictHit(
    val dictionaryId: String,
    val dictionaryName: String,
    val headword: String,
    val definition: String,
    /** Just the translations, such as "noun: maison, chambre"; null when the entry is not bilingual. */
    val translations: String? = null,
)

/**
 * Pure-Kotlin StarDict (`.ifo` + `.idx`/`.idx.gz` + `.dict`/`.dict.dz`) offline dictionary engine.
 *
 * Uses sorted in-memory index lookup with morphological stem fallback so looking up inflected
 * English forms (e.g. "whispered", "helldivers", "carving") finds the base headword instantaneously.
 */
internal class StarDictDictionary private constructor(
    val id: String,
    val metadata: StarDictMetadata,
    private val words: Array<String>,
    private val lowerWords: Array<String>,
    private val offsets: LongArray,
    private val lengths: IntArray,
    private val dictReader: DictZipReader,
) : Closeable {

    val entryCount: Int
        get() = words.size

    fun lookup(rawQuery: String): List<StarDictHit> {
        val cleaned = cleanQueryWord(rawQuery)
        if (cleaned.isEmpty() || words.isEmpty()) return emptyList()

        val candidates = buildLookupCandidates(cleaned)
        for (candidate in candidates) {
            val indices = findAllMatchingIndices(candidate)
            if (indices.isNotEmpty()) {
                return indices.take(MAX_HITS_PER_DICT).mapNotNull { idx ->
                    readPayloadAt(idx)?.let { payload ->
                        val def = cleanDefinitionMarkup(payload).ifEmpty { return@let null }
                        StarDictHit(
                            dictionaryId = id,
                            dictionaryName = metadata.bookName,
                            headword = words[idx],
                            definition = def,
                            translations = extractTranslations(payload),
                        )
                    }
                }
            }
        }
        return emptyList()
    }

    fun suggestPrefix(rawQuery: String, limit: Int = 8): List<String> {
        val cleaned = cleanQueryWord(rawQuery)
        if (cleaned.length < 2 || words.isEmpty()) return emptyList()
        val start = lowerBound(cleaned)
        val suggestions = ArrayList<String>(limit)
        var i = start
        while (i < lowerWords.size && suggestions.size < limit) {
            if (!lowerWords[i].startsWith(cleaned)) break
            val candidate = words[i]
            if (suggestions.lastOrNull()?.equals(candidate, ignoreCase = true) != true) {
                suggestions.add(candidate)
            }
            i++
        }
        return suggestions
    }

    override fun close() {
        dictReader.close()
    }

    private fun findAllMatchingIndices(lowerNeedle: String): List<Int> {
        val pos = lowerBound(lowerNeedle)
        if (pos >= lowerWords.size || lowerWords[pos] != lowerNeedle) return emptyList()
        val matches = mutableListOf<Int>()
        var i = pos
        while (i < lowerWords.size && lowerWords[i] == lowerNeedle) {
            matches.add(i)
            i++
        }
        return matches
    }

    private fun lowerBound(lowerNeedle: String): Int {
        var lo = 0
        var hi = lowerWords.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (lowerWords[mid] < lowerNeedle) {
                lo = mid + 1
            } else {
                hi = mid
            }
        }
        return lo
    }

    private fun readPayloadAt(index: Int): String? {
        val rawBytes = dictReader.readRange(offsets[index], lengths[index])
        if (rawBytes.isEmpty()) return null
        return decodeStarDictPayload(rawBytes, metadata.sameTypeSequence)
    }

    companion object {
        private const val MAX_HITS_PER_DICT = 3
        private const val MAX_IDX_BYTES = 48 * 1024 * 1024

        private val HTML_BR_REGEX =
            Regex("""<br\s*/?>|</p>|</?div\b[^>]*>|</li>|<ol\b[^>]*>""", RegexOption.IGNORE_CASE)
        private val HTML_TAG_REGEX = Regex("""<[^>]+>""")

        /** WikDict puts each translation alone in a plain `<div>`, unlike definitions and grammar labels. */
        private val TRANSLATION_REGEX = Regex("""<div>([^<]+)</div>""")
        private val GRAMMAR_REGEX = Regex("""class="grammar"[^>]*>([^<]+)<""")
        private const val MAX_TRANSLATIONS = 6
        private val MULTI_BLANK_LINE_REGEX = Regex("""\n{3,}""")

        fun open(packId: String, directory: File): StarDictDictionary? {
            val ifoFile = directory.listFiles()?.firstOrNull {
                it.isFile && it.name.endsWith(".ifo", ignoreCase = true)
            } ?: return null
            val idxFile = directory.listFiles()?.firstOrNull {
                it.isFile && (
                    it.name.endsWith(".idx", ignoreCase = true) ||
                        it.name.endsWith(".idx.gz", ignoreCase = true)
                    )
            } ?: return null
            val dictFile = directory.listFiles()?.firstOrNull {
                it.isFile && (
                    it.name.endsWith(".dict.dz", ignoreCase = true) ||
                        it.name.endsWith(".dict", ignoreCase = true)
                    )
            } ?: return null

            return runCatching {
                val meta = parseIfo(ifoFile)
                val parsed = parseIndex(idxFile, meta.idxOffsetBits)
                val reader = DictZipReader.open(dictFile)
                StarDictDictionary(
                    id = packId,
                    metadata = meta,
                    words = parsed.words,
                    lowerWords = parsed.lowerWords,
                    offsets = parsed.offsets,
                    lengths = parsed.lengths,
                    dictReader = reader,
                )
            }.getOrNull()
        }

        fun parseIfo(ifoFile: File): StarDictMetadata {
            val props = mutableMapOf<String, String>()
            ifoFile.readLines(StandardCharsets.UTF_8).forEach { line ->
                val eq = line.indexOf('=')
                if (eq > 0) {
                    val key = line.substring(0, eq).trim().lowercase(Locale.ROOT)
                    val value = line.substring(eq + 1).trim()
                    props[key] = value
                }
            }
            val fallbackName = ifoFile.nameWithoutExtension
            return StarDictMetadata(
                bookName = props["bookname"]?.takeIf { it.isNotBlank() } ?: fallbackName,
                wordCount = props["wordcount"]?.toIntOrNull() ?: 0,
                idxOffsetBits = if (props["idxoffsetbits"] == "64") 64 else 32,
                sameTypeSequence = props["sametypesequence"].orEmpty(),
            )
        }

        internal fun cleanQueryWord(raw: String): String = raw
            .trim()
            .trim { !it.isLetterOrDigit() && it != '-' && it != '\'' }
            .lowercase(Locale.ROOT)

        internal fun buildLookupCandidates(lowerWord: String): List<String> = buildList {
            add(lowerWord)
            addNounAndAdverbStems(lowerWord)
            addVerbStems(lowerWord)
        }.distinct()

        private fun MutableList<String>.addNounAndAdverbStems(word: String) {
            if (word.endsWith("'s") && word.length > 3) add(word.dropLast(2))
            if (word.endsWith("ies") && word.length > 4) add(word.dropLast(3) + "y")
            if (word.endsWith("es") && word.length > 3) add(word.dropLast(2))
            if (word.endsWith("s") && word.length > 3) add(word.dropLast(1))
            if (word.endsWith("ly") && word.length > 4) add(word.dropLast(2))
        }

        private fun MutableList<String>.addVerbStems(word: String) {
            if (word.endsWith("ied") && word.length > 4) add(word.dropLast(3) + "y")
            if (word.endsWith("ed") && word.length > 4) addBaseWithDoubling(word.dropLast(2))
            if (word.endsWith("ing") && word.length > 5) addBaseWithDoubling(word.dropLast(3))
        }

        private fun MutableList<String>.addBaseWithDoubling(base: String) {
            add(base)
            add(base + "e")
            if (base.length >= 2 && base.last() == base[base.length - 2]) {
                add(base.dropLast(1))
            }
        }

        private data class ParsedIndex(
            val words: Array<String>,
            val lowerWords: Array<String>,
            val offsets: LongArray,
            val lengths: IntArray,
        )

        private data class RawEntry(
            val word: String,
            val lower: String,
            val offset: Long,
            val length: Int,
        )

        private fun parseIndex(idxFile: File, offsetBits: Int): ParsedIndex {
            val rawBytes = readIdxBytes(idxFile)
            val offsetSize = if (offsetBits == 64) 8 else 4
            val buffer = ByteBuffer.wrap(rawBytes).order(ByteOrder.BIG_ENDIAN)
            val entries = ArrayList<RawEntry>(4096)

            var pos = 0
            while (pos < rawBytes.size) {
                var nul = pos
                while (nul < rawBytes.size && rawBytes[nul] != 0.toByte()) nul++
                if (nul + 1 + offsetSize + 4 > rawBytes.size) break

                val word = String(rawBytes, pos, nul - pos, StandardCharsets.UTF_8)
                val metaStart = nul + 1
                val offset = if (offsetBits == 64) {
                    buffer.getLong(metaStart)
                } else {
                    buffer.getInt(metaStart).toLong() and 0xFFFFFFFFL
                }
                val length = buffer.getInt(metaStart + offsetSize)
                if (word.isNotBlank() && length > 0) {
                    entries.add(
                        RawEntry(
                            word = word,
                            lower = word.lowercase(Locale.ROOT),
                            offset = offset,
                            length = length,
                        ),
                    )
                }
                pos = metaStart + offsetSize + 4
            }

            entries.sortBy { it.lower }
            return ParsedIndex(
                words = Array(entries.size) { entries[it].word },
                lowerWords = Array(entries.size) { entries[it].lower },
                offsets = LongArray(entries.size) { entries[it].offset },
                lengths = IntArray(entries.size) { entries[it].length },
            )
        }

        private fun readIdxBytes(idxFile: File): ByteArray {
            val isGz = idxFile.name.endsWith(".gz", ignoreCase = true)
            val stream = if (isGz) {
                GZIPInputStream(BufferedInputStream(FileInputStream(idxFile)))
            } else {
                BufferedInputStream(FileInputStream(idxFile))
            }
            return stream.use { input ->
                val bytes = input.readBytes()
                check(bytes.size <= MAX_IDX_BYTES) { "StarDict index exceeds 48 MB safety limit" }
                bytes
            }
        }

        private fun decodeStarDictPayload(bytes: ByteArray, sameTypeSequence: String): String {
            if (sameTypeSequence.isNotEmpty()) {
                return String(bytes, StandardCharsets.UTF_8)
            }
            // Typed sequence: 1-byte type tag followed by NUL-terminated text payload.
            if (bytes.size <= 1) return ""
            val typeChar = bytes[0].toInt().toChar()
            return if (typeChar in setOf('m', 'l', 'g', 't', 'x', 'y', 'h')) {
                val end = bytes.indexOfFirstFrom(1) { it == 0.toByte() }.takeIf { it > 1 } ?: bytes.size
                String(bytes, 1, end - 1, StandardCharsets.UTF_8)
            } else {
                String(bytes, StandardCharsets.UTF_8)
            }
        }

        private fun ByteArray.indexOfFirstFrom(start: Int, predicate: (Byte) -> Boolean): Int {
            for (i in start until size) {
                if (predicate(this[i])) return i
            }
            return -1
        }

        /** Translations shared by the most senses come first: "house" is "maison" before "chambre". */
        internal fun extractTranslations(payload: String): String? {
            val words = TRANSLATION_REGEX.findAll(payload)
                .map { cleanDefinitionMarkup(it.groupValues[1]) }
                .filter { it.isNotEmpty() }
                .groupingBy { it }.eachCount().entries
                .sortedByDescending { it.value }
                .take(MAX_TRANSLATIONS)
                .joinToString { it.key }
            if (words.isEmpty()) return null
            val grammar = GRAMMAR_REGEX.find(payload)?.groupValues?.get(1)?.trim()
            return if (grammar.isNullOrEmpty()) words else "$grammar: $words"
        }

        private fun cleanDefinitionMarkup(raw: String): String = raw
            .replace(HTML_BR_REGEX, "\n")
            .replace(HTML_TAG_REGEX, "")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("\r\n", "\n")
            .replace(MULTI_BLANK_LINE_REGEX, "\n\n")
            .trim()
    }
}
