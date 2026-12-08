package app.capsa.feature.reader.book

import app.capsa.core.model.BookChapterEntry
import app.capsa.core.model.BookReaderEngine
import app.capsa.core.model.BookSearchHit
import app.capsa.core.model.Chapter
import app.capsa.core.model.Work
import java.util.Locale
import kotlin.math.max
import kotlin.math.min

/**
 * Built-in literary sample [BookReaderEngine] used when a seeded or untracked work does not yet
 * have a local `.epub` file linked, enabling immediate testing of every Book Reader control,
 * theme, typography setting, TOC, in-book search, highlight, bookmark, and offline dictionary.
 */
class SampleBookReaderEngine(
    work: Work?,
    existingChapters: List<Chapter>,
) : BookReaderEngine {

    private data class SampleChapterContent(
        val entry: BookChapterEntry,
        val kicker: String,
        val htmlBody: String,
        val plainText: String,
    )

    override val bookTitle: String = work?.title ?: "Red Rising"

    private val sampleChapters: List<SampleChapterContent> =
        buildSampleChapters(work, existingChapters)

    override val chapters: List<BookChapterEntry> = sampleChapters.map { it.entry }

    override suspend fun loadChapterHtml(chapterIndex: Int): String {
        if (sampleChapters.isEmpty()) return "<p>No chapters available.</p>"
        val chapter = sampleChapters[chapterIndex.coerceIn(0, sampleChapters.lastIndex)]
        return buildString {
            val escapedKicker = EpubXmlParsers.escapeHtml(chapter.kicker)
            append("""<div class="chapter-kicker">$escapedKicker</div>""")
            append(chapter.htmlBody)
        }
    }

    override suspend fun search(query: String): List<BookSearchHit> {
        val trimmed = query.trim()
        if (trimmed.length < 2) return emptyList()
        val needle = trimmed.lowercase(Locale.ROOT)
        val hits = mutableListOf<BookSearchHit>()
        for (chapter in sampleChapters) {
            val lower = chapter.plainText.lowercase(Locale.ROOT)
            val idx = lower.indexOf(needle)
            if (idx >= 0) {
                val start = max(0, idx - 42)
                val end = min(chapter.plainText.length, idx + trimmed.length + 68)
                val prefix = if (start > 0) "…" else ""
                val suffix = if (end < chapter.plainText.length) "…" else ""
                hits += BookSearchHit(
                    chapterIndex = chapter.entry.index,
                    chapterTitle = chapter.entry.title,
                    snippet = prefix + chapter.plainText.substring(start, end).trim() + suffix,
                )
            }
        }
        return hits
    }

    override fun close() = Unit

    private fun buildSampleChapters(
        work: Work?,
        existingChapters: List<Chapter>,
    ): List<SampleChapterContent> {
        val titleLower = work?.title.orEmpty().lowercase(Locale.ROOT)
        if (titleLower.contains("red rising") || work == null) {
            return buildRedRisingSampleChapters(existingChapters)
        }
        if (titleLower.contains("dune")) {
            return buildDuneSampleChapters(existingChapters)
        }
        return buildGenericSampleChapters(work, existingChapters)
    }

    private fun buildRedRisingSampleChapters(
        existingChapters: List<Chapter>,
    ): List<SampleChapterContent> {
        val titles = if (existingChapters.isNotEmpty()) {
            existingChapters.map { it.title }
        } else {
            RED_RISING_TITLES
        }
        val chapterBodies = redRisingChapterBodies()
        return titles.mapIndexed { idx, title ->
            val (kicker, body) = chapterBodies[idx % chapterBodies.size]
            SampleChapterContent(
                entry = BookChapterEntry(
                    index = idx,
                    title = title,
                    href = "sample://red-rising/chapter-${idx + 1}.xhtml",
                ),
                kicker = kicker,
                htmlBody = body,
                plainText = EpubXmlParsers.stripHtmlToPlainText(body),
            )
        }
    }

    private fun buildDuneSampleChapters(
        existingChapters: List<Chapter>,
    ): List<SampleChapterContent> {
        val titles = if (existingChapters.isNotEmpty()) {
            existingChapters.map { it.title }
        } else {
            DUNE_TITLES
        }
        val bodies = duneChapterBodies()
        return titles.mapIndexed { idx, title ->
            val (kicker, body) = bodies[idx % bodies.size]
            SampleChapterContent(
                entry = BookChapterEntry(
                    index = idx,
                    title = title,
                    href = "sample://dune/chapter-${idx + 1}.xhtml",
                ),
                kicker = kicker,
                htmlBody = body,
                plainText = EpubXmlParsers.stripHtmlToPlainText(body),
            )
        }
    }

    private fun buildGenericSampleChapters(
        work: Work,
        existingChapters: List<Chapter>,
    ): List<SampleChapterContent> {
        val titles = if (existingChapters.isNotEmpty()) {
            existingChapters.map { it.title }
        } else {
            listOf("Ch. 1 · Opening", "Ch. 2 · Turning Point", "Ch. 3 · Horizon")
        }
        val authorLine = work.authors.joinToString(", ").ifBlank { "Capsa Library Edition" }
        val synopsis = work.description?.takeIf { it.isNotBlank() }
            ?: (
                "This title is ready for local EPUB or PDF import. While reading in preview " +
                    "mode, you can test typography, reading themes, bookmarks, highlights, " +
                    "and the offline dictionary."
                )

        return titles.mapIndexed { idx, title ->
            val escapedSynopsis = EpubXmlParsers.escapeHtml(synopsis)
            val escapedAuthor = EpubXmlParsers.escapeHtml(authorLine)
            val body = """
                <p>$escapedSynopsis</p>
                <p>By $escapedAuthor. Capsa isolates every book canvas inside a zero-network, zero-JavaScript reader sandbox so your reading sanctuary remains calm, fast, and private.</p>
                <p>Tap any underlined term like <a class="dict-word" href="capsa-dict://verisimilitude">verisimilitude</a> or <a class="dict-word" href="capsa-dict://equanimity">equanimity</a> to open the instant offline dictionary, or link a local <code>.epub</code> / <code>.pdf</code> file from your library to read your personal edition.</p>
            """.trimIndent()
            SampleChapterContent(
                entry = BookChapterEntry(
                    index = idx,
                    title = title,
                    href = "sample://book/chapter-${idx + 1}.xhtml",
                ),
                kicker = title.uppercase(Locale.ROOT),
                htmlBody = body,
                plainText = EpubXmlParsers.stripHtmlToPlainText(body),
            )
        }
    }

    private fun redRisingChapterBodies(): List<Pair<String, String>> = listOf(
        "PART I · HELLDIVER" to """
            <p><span class="annotation-amber">I would have lived in peace. But my enemies brought me war.</span> We were Reds, born beneath the rust-choked crust of Mars to mine the helium-3 that fueled the Society’s expansion across the solar system.</p>
            <p>In the deep tunnels of Lykos, we believed our sacrifice was noble—that we were the pioneers <a class="dict-word" href="capsa-dict://terraforming">terraforming</a> a dead world for future generations. We did not know that above the bedrock, the Golds already ruled an <a class="dict-word" href="capsa-dict://imperium">imperium</a> of marble cities, orbital shipyards, and gilded fleets.</p>
            <p>Down in the heat of the drillhead, my father taught me that a man’s worth is measured by the weight of his hands and the quietness of his pride. Yet even in the dark, Eo sang of a sky we were never meant to see.</p>
            <p>Every shift began with the metallic roar of the clawDrill biting into volcanic basalt. A <a class="dict-word" href="capsa-dict://helldiver">helldiver</a> had to read the tremor in the shaft before the gas pockets snapped—one heartbeat of hesitation meant fire in the dark.</p>
            <p>Still, when the lamps flickered at shift’s end and red dust settled on our lashes, we dreamed of the Laurel and the promise that our children would walk beneath rain instead of iron beams.</p>
        """.trimIndent(),
        "PART I · THE LAUREL" to """
            <p>Lanterns swayed across the commons of Lykos like constellations borrowed from a surface none of us had ever touched. Gamma clan stood near the dais, already assured of their <a class="dict-word" href="capsa-dict://hegemony">hegemony</a> over the quarterly quotas.</p>
            <p>We had bled for those numbers. Our drill teams pushed three hundred meters deeper than the safety ledgers permitted, trading blistered palms and scorched lungs for a single crate of fresh grain and fuel rations.</p>
            <p>When the ArchGovernor’s holo-feed flickered above the platform, his golden voice carried the cold <a class="dict-word" href="capsa-dict://equanimity">equanimity</a> of someone lecturing insects about duty. He spoke of sacrifice while standing in a garden watered by melted polar ice.</p>
            <p>Beside me, Eo did not applaud. Her fingers tightened around mine, steady and unyielding, as though she already heard the crack forming in the bedrock of the world.</p>
        """.trimIndent(),
        "PART I · EO" to """
            <p>She led me past the rusted ventilation grates into the forbidden botanical bubble where violet haemanthus blossoms grew beneath glass scarred by centuries of dust storms.</p>
            <p>No one from the mines was allowed to look through the observation dome. The penalty was swift and <a class="dict-word" href="capsa-dict://draconian">draconian</a>, enforced by Gray legionnaires who carried shock-batons with quiet efficiency.</p>
            <p>“Live for more,” she whispered, pressing a single crimson petal into my palm. In the hush of that glass chamber, her defiance felt less like rebellion and more like a <a class="dict-word" href="capsa-dict://covenant">covenant</a> waiting for a witness.</p>
            <p>When the alarms finally howled across the corridor, she did not run. She lifted her chin and began the forbidden song of the valley.</p>
        """.trimIndent(),
        "PART I · THE HANGING" to """
            <p>The square was silent save for the hum of the floodlights and the slow creak of braided steel. Even the wind seemed to hold its breath beneath the vaulted cavern ceiling.</p>
            <p>An <a class="dict-word" href="capsa-dict://iconoclast">iconoclast</a> is never forgiven by an empire built on obedience. They wanted fear to settle over Lykos like ash, heavy enough to smother every whisper before it became a flame.</p>
            <p>Yet grief has its own alchemy. Standing under those cold lights, I realized the chains around our wrists were not forged of iron alone—they were forged of lies passed down as gospel.</p>
            <p>Before dawn, I walked to the forbidden ridge alone, carrying nothing but a shovel and a vow that would outlive the mines.</p>
        """.trimIndent(),
        "PART II · SONS OF ARES" to """
            <p>When I woke, the air tasted strange—sharp, cool, and scrubbed of sulfur. Above the steel rafters hung no cavern rock, only a holographic projection of a blue-green crescent spinning in black velvet.</p>
            <p>Dancer stood at the window with his hands clasped behind his back. “Mars was green seven hundred years ago,” he said softly. “Your people were never pioneers. You were the engine hidden beneath the floorboards of a <a class="dict-word" href="capsa-dict://sovereign">sovereign</a> lie.”</p>
            <p>Across the screen stretched Agea—towers of alabaster, rivers threading terraced valleys, and ships drifting effortlessly through an open sky. The truth struck harder than any collapse in the shafts.</p>
            <p>If the Society could not be toppled from below, then someone had to climb into their <a class="dict-word" href="capsa-dict://citadel">citadel</a> and break it from within.</p>
        """.trimIndent(),
        "PART II · CARVING" to """
            <p>Mickey’s studio smelled of ozone, cedar, and sterile glass. He spoke of bone density, neural reflexes, and marble symmetry with the restless delight of a sculptor facing an impossible block of stone.</p>
            <p>A <a class="dict-word" href="capsa-dict://carving">carving</a> was never meant to remake a Red into a Gold. Every sinew, every heartbeat, every syllable of HighLingo had to be stripped down and re-forged until even the scanners at the Academy saw only Peerless blood.</p>
            <p>Through weeks of fever and iron discipline, I memorized the histories of ancient Rome, the cadence of <a class="dict-word" href="capsa-dict://patrician">patrician</a> rhetoric, and the ruthless arithmetic of war.</p>
            <p>When I finally stood before the mirror, the eyes staring back were molten gold—yet the rage behind them remained unmistakably Red.</p>
        """.trimIndent(),
        "PART III · THE PASSAGE" to """
            <p>The stone chamber held no banners, no audience, and no mercy. Only two recruits, a single bronze ring, and a heavy iron door that sealed with a sound like a tomb closing.</p>
            <p>The <a class="dict-word" href="capsa-dict://proctor">proctor</a> had explained the rule with chilling simplicity: the Institute did not reward gentle hands. It winnowed its heirs through terror until only wolves walked out into the highland valley.</p>
            <p>In that narrow room I understood the true cruelty of the Golds. Even their own children were fed into the furnace to prove their right to command.</p>
            <p>When the latch finally clicked open into blinding sunlight, the boy from Lykos stayed behind in the dark.</p>
        """.trimIndent(),
        "PART III · HOUSE MARS" to """
            <p>Storm clouds brooded over the volcanic crags surrounding Castle Mars. Twelve towers watched the valley floor where rival houses already traded scouts, rumors, and ambushes along the river crossings.</p>
            <p>Our banner was red and black, yet our camp was splintered by <a class="dict-word" href="capsa-dict://hubris">hubris</a>. Every scion expected to rule; few remembered how to keep a watchfire lit in freezing rain.</p>
            <p>Cassius laughed easily beside the hearth, his sword balanced across his knees, while Sevro perched like a hawk on the parapet counting tracks in the wet shale below.</p>
            <p>Victory would not belong to the loudest duelists—it would belong to whoever turned rivals into a <a class="dict-word" href="capsa-dict://vanguard">vanguard</a>.</p>
        """.trimIndent(),
        "PART III · THE INSTITUTE" to """
            <p>Autumn swept across the highland basin in sheets of sleet. Supply lines stretched thin, alliances fractured overnight, and the wooden standards of House Minerva and House Diana shifted across the valley like pieces on a living board.</p>
            <p>Beneath the shadow of Olympus, I studied the <a class="dict-word" href="capsa-dict://labyrinthine">labyrinthine</a> passes through the foothills. Where the other commanders saw a tournament of pride, I saw a mirror of the Society itself—brittle wherever it refused to bend.</p>
            <p>We marched before moonrise with muffled hooves and darkened cloaks, carrying neither trumpets nor boastful standards. By dawn, the river ford was ours without a single wasted arrow.</p>
            <p>For the first time since entering the valley, the howling of the wolves sounded like a chorus.</p>
        """.trimIndent(),
        "PART IV · THE REAPER" to """
            <p>Snow drifted across the battlements as the final march toward Olympus began. Behind me rode captives freed from chains, outcasts from shattered houses, and friends who had chosen loyalty over birthright.</p>
            <p>The proctors watched from their floating citadel in stunned disbelief—a game designed to breed tyrants had instead forged a brotherhood bound by <a class="dict-word" href="capsa-dict://fealty">fealty</a> freely given.</p>
            <p>Holding the curved slingBlade against the freezing wind, I remembered the tunnels of Lykos and the crimson petal pressed into my hand so long ago.</p>
            <p>This was only the first fortress. Beyond the clouds waited the fleets of Mars, the palaces of Luna, and the long dawn of a broken <a class="dict-word" href="capsa-dict://imperium">imperium</a>.</p>
        """.trimIndent(),
    )

    private fun duneChapterBodies(): List<Pair<String, String>> = listOf(
        "BOOK I · DUNE" to """
            <p>Rain lashed the high slate eaves of Castle Caladan during the final week before departure. In the warm stone corridor, maps of a waterless globe lay spread beneath amber lamps.</p>
            <p>Arrakis was a crucible of amber sand and fierce wind, yet every great house in the <a class="dict-word" href="capsa-dict://imperium">imperium</a> depended upon its spice <a class="dict-word" href="capsa-dict://melange">melange</a> to fold space between the stars.</p>
            <p><span class="annotation-amber">I must not fear. Fear is the mind-killer.</span> The <a class="dict-word" href="capsa-dict://litany">litany</a> echoed softly in Paul’s memory as the guild heighliner waited in high orbit above the sea.</p>
            <p>To rule a desert world demanded more than banners and decrees; it required the <a class="dict-word" href="capsa-dict://equanimity">equanimity</a> to listen to the wind before the storm broke.</p>
        """.trimIndent(),
        "BOOK I · ARRAKEEN" to """
            <p>At dawn the shield wall glowed rose-gold above Arrakeen. Palm trees stood along the avenue like precious jewels, each drop of moisture accounted for with monastic discipline.</p>
            <p>Out beyond the limestone ridges stretched the deep erg—a <a class="dict-word" href="capsa-dict://labyrinthine">labyrinthine</a> ocean of shifting dunes where only the Fremen moved without waking the colossi beneath the sand.</p>
            <p>Water discipline was not mere custom here; it was the sacred <a class="dict-word" href="capsa-dict://covenant">covenant</a> that separated survival from dust.</p>
        """.trimIndent(),
    )

    companion object {
        private val RED_RISING_TITLES = listOf(
            "Ch. 1 · Helldiver",
            "Ch. 2 · The Laurel",
            "Ch. 3 · Eo",
            "Ch. 4 · The Hanging",
            "Ch. 5 · Sons of Ares",
            "Ch. 6 · Carving",
            "Ch. 7 · The Passage",
            "Ch. 8 · House Mars",
            "Ch. 9 · The Institute",
            "Ch. 10 · The Reaper",
        )

        private val DUNE_TITLES = listOf(
            "Ch. 1 · Caladan",
            "Ch. 2 · The Gom Jabbar",
            "Ch. 3 · Baron Harkonnen",
            "Ch. 4 · Journey to Arrakis",
            "Ch. 5 · House Atreides in Arrakeen",
            "Ch. 6 · The Crysknife",
            "Ch. 7 · The Spice Harvester",
            "Ch. 8 · Stillsuits",
        )
    }
}
