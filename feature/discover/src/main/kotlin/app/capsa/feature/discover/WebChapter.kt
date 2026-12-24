package app.capsa.feature.discover

import android.content.Context
import app.capsa.core.database.CapsaRepository
import app.capsa.core.model.Chapter
import app.capsa.core.model.FileFormat
import app.capsa.core.model.MediaType
import app.capsa.core.model.ReadingStatus
import app.capsa.core.model.SecurityStatus
import app.capsa.core.model.SourceType
import app.capsa.core.model.Work
import app.capsa.core.model.WorkSource
import app.capsa.core.security.BrowserSecurityGuard
import app.capsa.core.security.PreImportSecurityGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

private const val MIN_PAGES = 3
private const val MAX_PAGES = 300
private const val MAX_PAGE_BYTES = 20L * 1024L * 1024L
private const val PARALLEL_DOWNLOADS = 4
private const val IMAGE_HEADER_BYTES = 32

/** The comic pages found on a web page. */
@Serializable
internal data class WebChapter(
    val url: String,
    val title: String,
    val images: List<String>,
)

/**
 * Lists the large images of the open page, in reading order and for any site. Pages that load while scrolling are
 * recognised by looking like the large ones already loaded. Covers and ads each link somewhere else, so they are out.
 */
internal val FIND_PAGES_SCRIPT = """
(function () {
  var LAZY = ['data-src', 'data-original', 'data-lazy-src', 'data-url', 'data-lazy'];
  function absolute(value) {
    try { return new URL(value.trim(), document.baseURI).href.replace(/^http:/, 'https:'); } catch (e) { return ''; }
  }
  function lazyAddress(img) {
    for (var i = 0; i < LAZY.length; i++) {
      var value = img.getAttribute(LAZY[i]);
      if (value && value.indexOf('data:') !== 0) return absolute(value);
    }
    return '';
  }
  var groups = {}, seen = {};
  var found = Array.prototype.map.call(document.images, function (img) {
    var lazy = lazyAddress(img);
    var link = img.closest('a[href]');
    var item = {
      url: lazy || absolute(img.currentSrc || img.src || ''),
      large: img.naturalWidth >= 400 && img.naturalHeight >= 400,
      waiting: !!lazy || !img.complete || img.naturalWidth === 0,
      group: img.className.split(' ')[0] + '|' + (img.parentElement ? img.parentElement.tagName : ''),
      link: link ? link.href : ''
    };
    if (item.large) groups[item.group] = true;
    return item;
  }).filter(function (item) {
    if (item.url.indexOf('https://') !== 0 || seen[item.url]) return false;
    if (!item.large && !(item.waiting && groups[item.group])) return false;
    seen[item.url] = true;
    return true;
  });
  var links = {};
  found.forEach(function (item) { if (item.link) links[item.link] = true; });
  if (Object.keys(links).length > 1) found = found.filter(function (item) { return !item.link; });
  return {
    url: location.href,
    title: document.title,
    images: found.map(function (item) { return item.url; })
  };
})()
""".trimIndent()

/** Null when the page has too few images to be a chapter. The answer comes from the page, so nothing in it is trusted. */
internal fun parseFoundPages(json: String?): WebChapter? {
    val found = json?.let { runCatching { Json.decodeFromString<WebChapter>(it) }.getOrNull() } ?: return null
    val images = found.images.filter(::isPublicHttpsUrl).take(MAX_PAGES)
    return found.copy(title = found.title.trim().take(200), images = images).takeIf { images.size >= MIN_PAGES }
}

private fun isPublicHttpsUrl(url: String): Boolean {
    val uri = runCatching { URI(url) }.getOrNull() ?: return false
    val host = uri.host ?: return false
    return uri.scheme == "https" && !BrowserSecurityGuard.isPrivateOrLoopbackHost(host)
}

/** Fetches a chapter into one temporary comic file and lists it in the online library, where the readers find it. */
internal class WebChapterLoader(
    private val context: Context,
    private val httpClient: OkHttpClient,
    private val online: CapsaRepository,
) {
    /** Returns the id to open. Images that fail are left out, unless that loses more than half of the chapter. */
    suspend fun load(chapter: WebChapter, userAgent: String?, isStrip: Boolean, onPageLoaded: (Int) -> Unit): String =
        withContext(Dispatchers.IO) {
            val folder = File(context.cacheDir, "web_chapters")
            // Only the chapter being read is kept.
            folder.deleteRecursively()
            val pagesDir = File(folder, "pages").apply { mkdirs() }
            val pages = downloadPages(chapter, userAgent, pagesDir, onPageLoaded)
            if (pages.size * 2 <= chapter.images.size) {
                throw IOException("Only ${pages.size} of ${chapter.images.size} pages could be loaded from this site.")
            }

            val workId = CapsaRepository.ONLINE_WORK_PREFIX + UUID.nameUUIDFromBytes(chapter.url.encodeToByteArray())
            val comic = File(folder, "$workId.cbz")
            writeComic(pages, comic)
            pagesDir.deleteRecursively()
            val report = PreImportSecurityGate().verify(comic, comic.name)
            if (report.status == SecurityStatus.REJECTED) {
                comic.delete()
                throw IOException(report.summary)
            }
            saveToOnlineLibrary(chapter, workId, comic, isStrip, missing = chapter.images.size - pages.size)
            workId
        }

    private suspend fun downloadPages(
        chapter: WebChapter,
        userAgent: String?,
        dir: File,
        onPageLoaded: (Int) -> Unit,
    ): List<File> = coroutineScope {
        val slots = Semaphore(PARALLEL_DOWNLOADS)
        val loaded = AtomicInteger()
        chapter.images.mapIndexed { index, url ->
            async {
                slots.withPermit {
                    ensureActive()
                    val file = File(dir, "%04d.jpg".format(Locale.ROOT, index + 1))
                    file.takeIf { fetchImage(url, chapter.url, userAgent, it) }
                        ?.also { onPageLoaded(loaded.incrementAndGet()) }
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun fetchImage(url: String, pageUrl: String, userAgent: String?, target: File): Boolean = try {
        val request = Request.Builder().url(url).header("Referer", pageUrl)
        userAgent?.let { request.header("User-Agent", it) }
        httpClient.newCall(request.build()).execute().use { response ->
            val body = response.body
            if (response.isSuccessful && body != null) {
                body.byteStream().use { streamWithSizeLimit(it, target, MAX_PAGE_BYTES) }
            }
        }
        target.isFile && isImage(target)
    } catch (_: IOException) {
        false
    } catch (_: IllegalStateException) {
        // Larger than a page is allowed to be.
        false
    }

    private fun isImage(file: File): Boolean {
        val header = ByteArray(IMAGE_HEADER_BYTES)
        val length = file.inputStream().use { it.read(header) }
        return length > 0 && PreImportSecurityGate.isSupportedImageMagic(header)
    }

    private fun writeComic(pages: List<File>, target: File) {
        ZipOutputStream(target.outputStream().buffered()).use { zip ->
            // Images are already compressed.
            zip.setLevel(0)
            pages.forEach { page ->
                zip.putNextEntry(ZipEntry(page.name))
                page.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    private suspend fun saveToOnlineLibrary(
        chapter: WebChapter,
        workId: String,
        comic: File,
        isStrip: Boolean,
        missing: Int,
    ) {
        val site = runCatching { URI(chapter.url).host }.getOrNull().orEmpty().removePrefix("www.")
        val source = WorkSource(
            id = workId,
            workId = workId,
            sourceType = SourceType.LOCAL_FILE,
            displayName = site,
            uriOrRemoteId = chapter.url,
            format = FileFormat.CBZ,
            localCachePath = comic.absolutePath,
        )
        online.upsertSource(source)
        if (online.getChaptersForWork(workId).isEmpty()) {
            val note = if (missing > 0) " · $missing pages missing" else ""
            online.upsertChapters(
                listOf(Chapter(id = workId, workId = workId, sourceId = workId, number = 1f, title = site + note)),
            )
        }
        online.upsertWork(
            Work(
                id = workId,
                mediaType = if (isStrip) MediaType.WEBTOON else MediaType.MANGA,
                title = chapter.title.ifBlank { site },
                status = ReadingStatus.READING,
            ),
        )
    }
}
