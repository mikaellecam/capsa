package app.capsa.feature.reader.book.dictionary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import java.util.zip.Deflater

class StarDictDictionaryTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun `keeps only the translations of a bilingual entry, most common first`() {
        val house = """<div>/<font color="gray">haʊs</font>/<br><div><font class="grammar">noun</font></div><ol>""" +
            "<li>place for debates<ol><li><div>chambre</div></li><li><div>maison</div></li></ol></li>" +
            "<li>human abode<ol><li><div>maison</div></li></ol></li></ol></div>"
        assertEquals("noun: maison, chambre", StarDictDictionary.extractTranslations(house))
        assertNull(StarDictDictionary.extractTranslations("<b>n.</b> A building to live in."))
    }

    @Test
    fun plainStarDictExactStemmedAndPrefixLookup() {
        val dir = tempFolder.newFolder("stardict_plain")
        val entries = listOf(
            "carve" to "<b>v.</b> To cut or sculpt with precision.",
            "equanimity" to "Mental calmness under strain.",
            "whisper" to "To speak softly under one's breath.",
        )
        writeStarDictFiles(dir, "Test WordNet", entries, compressDictZip = false)

        val dict = StarDictDictionary.open("test_plain", dir)
        assertNotNull(dict)
        dict!!.use {
            assertEquals("Test WordNet", it.metadata.bookName)
            assertEquals(3, it.entryCount)

            val exact = it.lookup("Equanimity")
            assertEquals(1, exact.size)
            assertEquals("equanimity", exact.first().headword)
            assertEquals("Mental calmness under strain.", exact.first().definition)

            // Stem fallback: "carving" -> "carve", "whispered" -> "whisper"
            val stemmedCarve = it.lookup("carving")
            assertEquals(1, stemmedCarve.size)
            assertEquals("carve", stemmedCarve.first().headword)
            assertEquals("v. To cut or sculpt with precision.", stemmedCarve.first().definition)

            val stemmedWhisper = it.lookup("whispered")
            assertEquals(1, stemmedWhisper.size)
            assertEquals("whisper", stemmedWhisper.first().headword)

            val suggestions = it.suggestPrefix("eq")
            assertEquals(listOf("equanimity"), suggestions)
        }
    }

    @Test
    fun dictZipRandomAccessMultiChunkLookup() {
        val dir = tempFolder.newFolder("stardict_dz")
        val entries = listOf(
            "alpha" to "A".repeat(80),
            "beta" to "B".repeat(90),
            "zeta" to "The final letter and target entry in chunk three.",
        )
        writeStarDictFiles(dir, "Compressed DictZip", entries, compressDictZip = true)

        val dict = StarDictDictionary.open("test_dz", dir)
        assertNotNull(dict)
        dict!!.use {
            val hit = it.lookup("zeta")
            assertEquals(1, hit.size)
            assertEquals("The final letter and target entry in chunk three.", hit.first().definition)

            val firstHit = it.lookup("alpha")
            assertEquals(1, firstHit.size)
            assertTrue(firstHit.first().definition.startsWith("AAAA"))
        }
    }

    private fun writeStarDictFiles(
        dir: File,
        bookName: String,
        entries: List<Pair<String, String>>,
        compressDictZip: Boolean,
    ) {
        val dictPayload = ByteArrayOutputStream()
        val idxPayload = ByteArrayOutputStream()
        val sorted = entries.sortedBy { it.first.lowercase() }

        for ((word, def) in sorted) {
            val offset = dictPayload.size()
            val defBytes = def.toByteArray(StandardCharsets.UTF_8)
            dictPayload.write(defBytes)

            idxPayload.write(word.toByteArray(StandardCharsets.UTF_8))
            idxPayload.write(0)
            val meta = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
                .putInt(offset)
                .putInt(defBytes.size)
                .array()
            idxPayload.write(meta)
        }

        val idxBytes = idxPayload.toByteArray()
        val dictBytes = dictPayload.toByteArray()
        File(dir, "sample.idx").writeBytes(idxBytes)

        if (compressDictZip) {
            File(dir, "sample.dict.dz").writeBytes(encodeDictZip(dictBytes, chunkLength = 64))
        } else {
            File(dir, "sample.dict").writeBytes(dictBytes)
        }

        val ifo = """
            StarDict's dict ifo file
            version=2.4.2
            wordcount=${sorted.size}
            idxfilesize=${idxBytes.size}
            bookname=$bookName
            sametypesequence=h
        """.trimIndent()
        File(dir, "sample.ifo").writeText(ifo, StandardCharsets.UTF_8)
    }

    private fun encodeDictZip(raw: ByteArray, chunkLength: Int): ByteArray {
        val compressedChunks = mutableListOf<ByteArray>()
        var pos = 0
        while (pos < raw.size) {
            val end = minOf(raw.size, pos + chunkLength)
            val slice = raw.copyOfRange(pos, end)
            compressedChunks += deflateRawChunk(slice)
            pos = end
        }

        val subLen = 6 + (compressedChunks.size * 2)
        val xlen = 4 + subLen
        val out = ByteArrayOutputStream()
        // GZIP fixed header with FEXTRA = 0x04
        out.write(byteArrayOf(0x1F, 0x8B.toByte(), 0x08, 0x04, 0, 0, 0, 0, 0, 0x03))
        writeUInt16LE(out, xlen)
        // RA subfield
        out.write('R'.code)
        out.write('A'.code)
        writeUInt16LE(out, subLen)
        writeUInt16LE(out, 1) // version
        writeUInt16LE(out, chunkLength)
        writeUInt16LE(out, compressedChunks.size)
        compressedChunks.forEach { writeUInt16LE(out, it.size) }
        compressedChunks.forEach { out.write(it) }
        return out.toByteArray()
    }

    private fun deflateRawChunk(chunk: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        return try {
            deflater.setInput(chunk)
            deflater.finish()
            val out = ByteArrayOutputStream()
            val buf = ByteArray(256)
            while (!deflater.finished()) {
                val n = deflater.deflate(buf)
                if (n <= 0) break
                out.write(buf, 0, n)
            }
            out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private fun writeUInt16LE(out: ByteArrayOutputStream, value: Int) {
        out.write(value and 0xFF)
        out.write((value ushr 8) and 0xFF)
    }
}
