package app.capsa.feature.reader.book

import app.capsa.core.designsystem.fonts.InstalledFont
import app.capsa.core.model.BookReaderPreferences
import app.capsa.feature.reader.book.components.buildNightModeImageFilterCss
import app.capsa.feature.reader.book.components.currentMinutesOfDay
import java.util.UUID

/**
 * Wraps chapter HTML inside a strict nonce-isolated, zero-scroll paginated HTML5 document.
 *
 * Uses CSS multi-column layout (`100vw × 100vh`) so the entire chapter splits cleanly into
 * discrete screen-sized virtual pages — growing font size or spacing creates more virtual pages
 * instead of vertical scrolling, matching Google Play Books.
 */
fun buildStyledReaderHtml(
    chapterTitle: String,
    chapterBodyHtml: String,
    preferences: BookReaderPreferences,
    highlights: List<ChapterHighlightDecoration> = emptyList(),
    startAtEnd: Boolean = false,
    initialPageFraction: Float = 0f,
    initialPageOffset: Int = 0,
    installedFont: InstalledFont? = null,
    customFontFaceCss: String = "",
    prevChapter: NeighborChapterPreview? = null,
    nextChapter: NeighborChapterPreview? = null,
    initialHudOverview: Boolean = false,
    nightModeWarmth: Float = if (preferences.nightMode.isActiveAt(currentMinutesOfDay())) {
        preferences.nightMode.warmth
    } else {
        0f
    },
): String {
    val palette = readerHtmlPalette(preferences.theme, nightModeWarmth)
    val cssFontFamily = resolveReaderCssFontFamily(preferences.fontFamily, installedFont)
    val safeFontSize = preferences.fontSizeSp.coerceIn(12f, 32f)
    val safeLineHeight = preferences.lineHeight.coerceIn(1.1f, 2.4f)
    val safeMargin = preferences.horizontalMarginDp.coerceIn(10, 64)
    val scriptNonce = UUID.randomUUID().toString().replace("-", "")

    val decoratedBody = applyChapterHighlights(chapterBodyHtml, highlights)
    val isImageChapter = isImageOnlyChapter(decoratedBody)
    val mainClassAttr = if (isImageChapter) """ class="image-chapter"""" else ""
    val prevPeekHtml = prevChapter?.let {
        buildNeighborStripHtml(
            stripId = "capsa-prev-chapter-strip",
            columnsId = "capsa-prev-chapter-peek",
            endSentinelId = "capsa-prev-peek-end",
            preview = it,
        )
    }.orEmpty()
    val nextPeekHtml = nextChapter?.let {
        buildNeighborStripHtml(
            stripId = "capsa-next-chapter-strip",
            columnsId = "capsa-next-chapter-peek",
            endSentinelId = "capsa-next-peek-end",
            preview = it,
        )
    }.orEmpty()
    val styleBlock = buildReaderCss(
        palette = palette,
        cssFontFamily = cssFontFamily,
        safeFontSize = safeFontSize,
        safeLineHeight = safeLineHeight,
        safeMargin = safeMargin,
        nightModeWarmth = nightModeWarmth,
    )
    val scriptBlock = buildPaginatorScript(
        scriptNonce = scriptNonce,
        safeMargin = safeMargin,
        startAtEnd = startAtEnd,
        initialPageFraction = initialPageFraction.coerceIn(0f, 1f),
        initialPageOffset = initialPageOffset.coerceAtLeast(0),
        pageTurnAnimationName = preferences.pageTurnAnimation.name,
        initialHudOverview = initialHudOverview,
    )
    val overviewClassAttr = if (initialHudOverview) """ class="hud-overview"""" else ""

    return """
        <!DOCTYPE html>
        <html lang="en"$overviewClassAttr>
        <head>
          <meta charset="utf-8" />
          <title>${EpubXmlParsers.escapeHtml(chapterTitle)}</title>
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'nonce-$scriptNonce'; img-src https://capsa.local data:; font-src https://capsa.local;" />
          <style id="capsa-custom-font">
            $customFontFaceCss
          </style>
          <style>
            $styleBlock
          </style>
        </head>
        <body$overviewClassAttr>
          <div id="capsa-viewport">
            <div id="capsa-cards-track">
              <div id="capsa-card-prev-2" class="capsa-page-card"></div>
              <div id="capsa-card-prev" class="capsa-page-card"></div>
              <div id="capsa-card-curr" class="capsa-page-card"></div>
              <div id="capsa-card-next" class="capsa-page-card"></div>
              <div id="capsa-card-next-2" class="capsa-page-card"></div>
              $prevPeekHtml
              $nextPeekHtml
            </div>
            <main id="capsa-pages"$mainClassAttr>
              $decoratedBody
              <span id="capsa-end"></span>
            </main>
            <div id="capsa-turn-shadow"></div>
          </div>
          $scriptBlock
        </body>
        </html>
    """.trimIndent()
}

private fun buildNeighborStripHtml(
    stripId: String,
    columnsId: String,
    endSentinelId: String,
    preview: NeighborChapterPreview,
): String {
    val decorated = applyChapterHighlights(preview.bodyHtml, preview.highlights)
    val isImage = isImageOnlyChapter(decorated)
    val imageClass = if (isImage) " image-chapter" else ""
    return """
        <div id="$stripId" class="capsa-neighbor-strip">
          <div id="$columnsId" class="capsa-peek-columns$imageClass">
            $decorated
            <span id="$endSentinelId" class="capsa-peek-end"></span>
          </div>
        </div>
    """.trimIndent()
}

/**
 * Generates a lightweight JS call that reflows virtual pages live when font size, spacing,
 * margins, or theme change — zero WebView reload flash and exact reading position preserved.
 */
fun buildLiveStyleUpdateJs(
    preferences: BookReaderPreferences,
    installedFont: InstalledFont? = null,
    customFontFaceCss: String = "",
    nightModeWarmth: Float = 0f,
): String {
    val palette = readerHtmlPalette(preferences.theme, nightModeWarmth)
    val nightImgFilterCss = buildNightModeImageFilterCss(nightModeWarmth)
    val cssFontFamily = resolveReaderCssFontFamily(preferences.fontFamily, installedFont)
        .replace("'", "\\'")
    val escapedFontFace = customFontFaceCss
        .replace("\\", "\\\\")
        .replace("'", "\\'")
        .replace("\r", "")
        .replace("\n", "\\n")
    val safeFontSize = preferences.fontSizeSp.coerceIn(12f, 32f)
    val safeLineHeight = preferences.lineHeight.coerceIn(1.1f, 2.4f)
    val safeMargin = preferences.horizontalMarginDp.coerceIn(10, 64)
    return """
        if (window.__capsa && window.__capsa.applyStyle) {
          window.__capsa.applyStyle({
            fontSizePx: $safeFontSize,
            lineHeight: $safeLineHeight,
            marginPx: $safeMargin,
            fontFamily: '$cssFontFamily',
            fontFaceCss: '$escapedFontFace',
            bgHex: '${palette.backgroundHex}',
            overviewBgHex: '${palette.overviewBgHex}',
            textHex: '${palette.textHex}',
            headingHex: '${palette.headingHex}',
            mutedHex: '${palette.mutedHex}',
            borderHex: '${palette.borderHex}',
            codeBgHex: '${palette.codeBgHex}',
            dictUnderlineHex: '${palette.dictUnderlineHex}',
            highlightBgCss: '${palette.highlightBgCss}',
            highlightBorderCss: '${palette.highlightBorderCss}',
            nightImgFilter: '$nightImgFilterCss',
            pageTurnAnim: '${preferences.pageTurnAnimation.name}'
          });
        }
    """.trimIndent()
}

private const val IMAGE_CHAPTER_TEXT_LIMIT = 40

private fun isImageOnlyChapter(bodyHtml: String): Boolean {
    val imageCount = EpubArchiveLoader.countImageElements(bodyHtml)
    if (imageCount <= 0) return false
    return EpubXmlParsers.stripHtmlToPlainText(bodyHtml).length < IMAGE_CHAPTER_TEXT_LIMIT
}

private fun applyChapterHighlights(
    chapterBodyHtml: String,
    highlights: List<ChapterHighlightDecoration>,
): String {
    var decoratedBody = chapterBodyHtml
    highlights
        .asSequence()
        .filter { it.quoteText.isNotBlank() }
        .distinctBy { it.quoteText }
        .take(32)
        .forEach { item ->
            val escaped = EpubXmlParsers.escapeHtml(item.quoteText)
            val safeId = EpubXmlParsers.escapeHtml(item.annotationId)
            val classAttr = if (item.hasNote) "${item.cssClass} has-note" else item.cssClass
            val wrapped = """<span class="$classAttr" data-annotation-id="$safeId">$escaped</span>"""
            if (!decoratedBody.contains("""data-annotation-id="$safeId"""")) {
                decoratedBody = replaceFirstInHtmlText(decoratedBody, escaped, wrapped)
            }
        }
    return decoratedBody
}

private fun replaceFirstInHtmlText(
    html: String,
    needle: String,
    replacement: String,
): String {
    if (needle.isEmpty()) return html
    var inTag = false
    var i = 0
    while (i <= html.length - needle.length) {
        val ch = html[i]
        if (ch == '<') {
            inTag = true
        } else if (ch == '>') {
            inTag = false
        } else if (!inTag && html.regionMatches(i, needle, 0, needle.length)) {
            return html.substring(0, i) + replacement + html.substring(i + needle.length)
        }
        i++
    }
    return html
}

private fun buildPaginatorScript(
    scriptNonce: String,
    safeMargin: Int,
    startAtEnd: Boolean,
    initialPageFraction: Float,
    initialPageOffset: Int,
    pageTurnAnimationName: String,
    initialHudOverview: Boolean,
): String = buildString {
    appendLine("""<script nonce="$scriptNonce">""")
    appendLine("  (function() {")
    appendLine(
        buildPaginatorCoreJs(
            safeMargin = safeMargin,
            startAtEnd = startAtEnd,
            initialPageFraction = initialPageFraction,
            initialPageOffset = initialPageOffset,
            pageTurnAnimationName = pageTurnAnimationName,
            initialHudOverview = initialHudOverview,
        ),
    )
    appendLine(buildCardsAndTransformJs())
    appendLine(buildChapterNavJs())
    appendLine(buildPageTurnJs())
    appendLine(buildDragJs())
    appendLine(buildViewportModeJs())
    appendLine(buildSelectionJs())
    appendLine(buildHighlightMutationJs())
    appendLine(buildInlineNoteJs())
    appendLine(buildPaginatorStyleJs())
    appendLine(buildPaginatorLifecycleJs())
    appendLine(buildPaginatorBootJs())
    appendLine("  })();")
    append("</script>")
}

private fun buildPaginatorCoreJs(
    safeMargin: Int,
    startAtEnd: Boolean,
    initialPageFraction: Float,
    initialPageOffset: Int,
    pageTurnAnimationName: String,
    initialHudOverview: Boolean,
): String = """
    const viewportEl = document.getElementById('capsa-viewport');
    const pagesEl = document.getElementById('capsa-pages');
    const cardsTrackEl = document.getElementById('capsa-cards-track');
    const cardPrev2El = document.getElementById('capsa-card-prev-2');
    const cardPrevEl = document.getElementById('capsa-card-prev');
    const cardCurrEl = document.getElementById('capsa-card-curr');
    const cardNextEl = document.getElementById('capsa-card-next');
    const cardNext2El = document.getElementById('capsa-card-next-2');
    const prevStripEl = document.getElementById('capsa-prev-chapter-strip');
    const nextStripEl = document.getElementById('capsa-next-chapter-strip');
    const prevPeekEl = document.getElementById('capsa-prev-chapter-peek');
    const nextPeekEl = document.getElementById('capsa-next-chapter-peek');
    const prevPeekEndEl = document.getElementById('capsa-prev-peek-end');
    const nextPeekEndEl = document.getElementById('capsa-next-peek-end');
    const hasPrevChapter = !!prevStripEl;
    const hasNextChapter = !!nextStripEl;
    const turnShadowEl = document.getElementById('capsa-turn-shadow');
    const endEl = document.getElementById('capsa-end');
    let currentPage = 0;
    let totalPages = 1;
    let marginPx = $safeMargin;
    const PAGE_GAP = 40;
    const startAtEnd = $startAtEnd;
    const initialPageFraction = $initialPageFraction;
    const initialPageOffset = $initialPageOffset;
    let pageTurnAnim = '$pageTurnAnimationName';
    let hudOverviewActive = $initialHudOverview;
    let chapterNavDir = 0;
    let chapterNavOffset = 0;
    let chapterNavTimer = null;
    let chapterNavDispatched = false;
    let cachedPrevPeekTotal = 0;
    let cachedNextPeekTotal = 0;
    let fadeTimer = null;
    let shadowTimer = null;

    function vw() {
      return Math.max(1, Math.floor(window.innerWidth || document.documentElement.clientWidth || 1));
    }

    function activeVisualPage() {
      if (chapterNavDir === 1) return totalPages + chapterNavOffset;
      if (chapterNavDir === -1) return -1 + chapterNavOffset;
      return currentPage;
    }

    function syncViewportDims() {
      const w = vw();
      const h = Math.max(1, Math.floor(window.innerHeight || document.documentElement.clientHeight || 1));
      const root = document.documentElement.style;
      root.setProperty('--page-w', w + 'px');
      root.setProperty('--page-h', h + 'px');
      return w;
    }

    function measureColumnCount(containerEl, sentinelEl, w) {
      const stride = w + PAGE_GAP;
      void containerEl.offsetWidth;
      const boxRect = containerEl.getBoundingClientRect();
      const endRect = sentinelEl.getBoundingClientRect();
      const scale = Math.max(0.1, boxRect.width / w);
      const relX = (endRect.left - boxRect.left) / scale;
      const bySentinel = Math.floor(Math.max(0, relX - 1) / stride) + 1;
      const byScroll = Math.floor(Math.max(0, containerEl.scrollWidth - (marginPx * 2) - 1) / stride) + 1;
      return Math.max(1, bySentinel, byScroll);
    }

    function computeTotalPages() {
      const w = syncViewportDims();
      return measureColumnCount(pagesEl, endEl, w);
    }

    function notify() {
      if (window.CapsaBridge && window.CapsaBridge.onPaginationChanged) {
        window.CapsaBridge.onPaginationChanged(currentPage, totalPages);
      }
    }
""".trimIndent()

private fun buildCardsAndTransformJs(): String = """
    function syncNeighborPeeks(w) {
      const stride = w + PAGE_GAP;
      const vPage = activeVisualPage();
      if (prevStripEl && prevPeekEl && prevPeekEndEl) {
        const showPrev = chapterNavDir === -1 || vPage <= 1;
        if (showPrev) {
          prevStripEl.style.display = 'block';
          if (cachedPrevPeekTotal <= 0) {
            cachedPrevPeekTotal = measureColumnCount(prevPeekEl, prevPeekEndEl, w);
          }
          prevStripEl.style.left = (-cachedPrevPeekTotal * stride) + 'px';
          prevStripEl.style.width = Math.max(w, cachedPrevPeekTotal * stride - PAGE_GAP) + 'px';
        } else {
          prevStripEl.style.display = 'none';
        }
      }
      if (nextStripEl && nextPeekEl && nextPeekEndEl) {
        const showNext = chapterNavDir === 1 || vPage >= totalPages - 2;
        if (showNext) {
          nextStripEl.style.display = 'block';
          if (cachedNextPeekTotal <= 0) {
            cachedNextPeekTotal = measureColumnCount(nextPeekEl, nextPeekEndEl, w);
          }
          nextStripEl.style.left = (totalPages * stride) + 'px';
          nextStripEl.style.width = Math.max(w, cachedNextPeekTotal * stride - PAGE_GAP) + 'px';
        } else {
          nextStripEl.style.display = 'none';
        }
      }
    }

    function syncOverviewCards(w) {
      if (!cardsTrackEl) return;
      syncNeighborPeeks(w);
      const stride = w + PAGE_GAP;
      const vPage = activeVisualPage();
      const minPage = hasPrevChapter ? -Math.max(1, cachedPrevPeekTotal) : 0;
      const maxPage = (totalPages - 1) + (hasNextChapter ? Math.max(1, cachedNextPeekTotal) : 0);
      const place = function(el, pageIdx) {
        if (!el) return;
        if (pageIdx < minPage || pageIdx > maxPage) {
          el.style.display = 'none';
          return;
        }
        el.style.display = 'block';
        el.style.left = (pageIdx * stride) + 'px';
        el.style.width = w + 'px';
      };
      place(cardPrev2El, vPage - 2);
      place(cardPrevEl, vPage - 1);
      place(cardCurrEl, vPage);
      place(cardNextEl, vPage + 1);
      place(cardNext2El, vPage + 2);
    }

    function setTurnShadow(strength, fromRight) {
      if (!turnShadowEl) return;
      if (shadowTimer) {
        clearTimeout(shadowTimer);
        shadowTimer = null;
      }
      if (!strength || strength <= 0.01) {
        turnShadowEl.style.opacity = '0';
        return;
      }
      const dir = fromRight ? 'to left' : 'to right';
      turnShadowEl.style.background =
        'linear-gradient(' + dir + ', rgba(0,0,0,0.34), rgba(0,0,0,0.08) 28%, rgba(0,0,0,0) 64%)';
      turnShadowEl.style.opacity = String(Math.min(1, strength));
    }

    function applyTransform(dragDx, animated, curlDeg, skipCardSync) {
      const w = vw();
      const stride = w + PAGE_GAP;
      if (!skipCardSync) {
        syncOverviewCards(w);
      }
      const useAnim = !!animated && pageTurnAnim !== 'NONE';
      const duration = pageTurnAnim === 'CURL_3D' ? '280ms' : '230ms';
      const ease = 'transform ' + duration + ' cubic-bezier(0.22, 1, 0.36, 1)';
      pagesEl.style.transition = useAnim ? ease : 'none';
      if (cardsTrackEl) cardsTrackEl.style.transition = useAnim ? ease : 'none';
      const vPage = activeVisualPage();
      const tx = Math.round((-vPage * stride) + (dragDx || 0));
      const baseTransform = 'translate3d(' + tx + 'px, 0, 0)';
      if (pageTurnAnim === 'CURL_3D' && !hudOverviewActive && curlDeg) {
        pagesEl.style.transform = 'perspective(1400px) ' + baseTransform + ' rotateY(' + curlDeg.toFixed(2) + 'deg)';
      } else {
        pagesEl.style.transform = baseTransform;
      }
      if (cardsTrackEl) cardsTrackEl.style.transform = baseTransform;
    }
""".trimIndent()

private fun buildChapterNavJs(): String = """
    function cancelPendingChapterNav() {
      if (chapterNavTimer) {
        clearTimeout(chapterNavTimer);
        chapterNavTimer = null;
      }
      chapterNavDir = 0;
      chapterNavOffset = 0;
    }

    function scheduleChapterCommit() {
      if (chapterNavTimer) {
        clearTimeout(chapterNavTimer);
        chapterNavTimer = null;
      }
      const settleMs = pageTurnAnim === 'CURL_3D' ? 285 : 235;
      chapterNavTimer = setTimeout(function() {
        chapterNavTimer = null;
        if (chapterNavDispatched || chapterNavDir === 0) return;
        chapterNavDispatched = true;
        if (chapterNavDir === 1 && window.CapsaBridge && window.CapsaBridge.onRequestNextChapter) {
          window.CapsaBridge.onRequestNextChapter(Math.max(0, chapterNavOffset));
        } else if (chapterNavDir === -1 && window.CapsaBridge && window.CapsaBridge.onRequestPrevChapter) {
          window.CapsaBridge.onRequestPrevChapter(Math.max(0, -chapterNavOffset));
        }
      }, settleMs);
    }

    function queueTurnOnIncoming(delta) {
      if (delta && window.CapsaBridge && window.CapsaBridge.onQueuePageTurn) {
        window.CapsaBridge.onQueuePageTurn(delta);
      }
    }

    function dispatchSkipChapters(chapterDelta, pageOffset, extraQueueDelta) {
      if (chapterNavTimer) {
        clearTimeout(chapterNavTimer);
        chapterNavTimer = null;
      }
      chapterNavDispatched = true;
      if (window.CapsaBridge && window.CapsaBridge.onSkipChapters) {
        window.CapsaBridge.onSkipChapters(chapterDelta, Math.max(0, pageOffset || 0));
      } else if (chapterDelta > 0 && window.CapsaBridge && window.CapsaBridge.onRequestNextChapter) {
        window.CapsaBridge.onRequestNextChapter(Math.max(0, pageOffset || 0));
      } else if (chapterDelta < 0 && window.CapsaBridge && window.CapsaBridge.onRequestPrevChapter) {
        window.CapsaBridge.onRequestPrevChapter(Math.max(0, pageOffset || 0));
      }
      if (extraQueueDelta) {
        queueTurnOnIncoming(extraQueueDelta);
      }
    }

    function stepForwardIntoNextChapter() {
      if (chapterNavDispatched) {
        queueTurnOnIncoming(1);
        return;
      }
      if (chapterNavDir === -1) {
        if (chapterNavOffset < 0) {
          chapterNavOffset += 1;
          applyTransform(0, true, 0);
          scheduleChapterCommit();
        } else {
          cancelPendingChapterNav();
          applyTransform(0, true, 0);
        }
        return;
      }
      if (chapterNavDir === 1) {
        const maxOffset = Math.max(0, cachedNextPeekTotal - 1);
        if (chapterNavOffset < maxOffset) {
          chapterNavOffset += 1;
          applyTransform(0, true, 0);
          scheduleChapterCommit();
        } else {
          dispatchSkipChapters(2, 0, 0);
        }
        return;
      }
      if (!hasNextChapter) {
        applyTransform(0, true, 0);
        if (window.CapsaBridge && window.CapsaBridge.onRequestNextChapter) {
          window.CapsaBridge.onRequestNextChapter(0);
        }
        return;
      }
      const shouldGlide = pageTurnAnim !== 'NONE' &&
        (hudOverviewActive || pageTurnAnim !== 'FADE');
      if (shouldGlide) {
        chapterNavDir = 1;
        chapterNavOffset = 0;
        applyTransform(0, true, 0);
        scheduleChapterCommit();
      } else if (window.CapsaBridge && window.CapsaBridge.onRequestNextChapter) {
        chapterNavDispatched = true;
        window.CapsaBridge.onRequestNextChapter(0);
      }
    }
""".trimIndent()

private fun buildPageTurnJs(): String = """
    function stepBackwardIntoPrevChapter() {
      if (chapterNavDispatched) {
        queueTurnOnIncoming(-1);
        return;
      }
      if (chapterNavDir === 1) {
        if (chapterNavOffset > 0) {
          chapterNavOffset -= 1;
          applyTransform(0, true, 0);
          scheduleChapterCommit();
        } else {
          cancelPendingChapterNav();
          applyTransform(0, true, 0);
        }
        return;
      }
      if (chapterNavDir === -1) {
        const minOffset = -Math.max(0, cachedPrevPeekTotal - 1);
        if (chapterNavOffset > minOffset) {
          chapterNavOffset -= 1;
          applyTransform(0, true, 0);
          scheduleChapterCommit();
        } else {
          dispatchSkipChapters(-2, 0, 0);
        }
        return;
      }
      if (!hasPrevChapter) {
        applyTransform(0, true, 0);
        return;
      }
      const shouldGlide = pageTurnAnim !== 'NONE' &&
        (hudOverviewActive || pageTurnAnim !== 'FADE');
      if (shouldGlide) {
        chapterNavDir = -1;
        chapterNavOffset = 0;
        applyTransform(0, true, 0);
        scheduleChapterCommit();
      } else if (window.CapsaBridge && window.CapsaBridge.onRequestPrevChapter) {
        chapterNavDispatched = true;
        window.CapsaBridge.onRequestPrevChapter(0);
      }
    }

    function goToPage(index, animated) {
      cancelPendingChapterNav();
      const prev = currentPage;
      totalPages = computeTotalPages();
      const clamped = Math.max(0, Math.min(totalPages - 1, index));
      const moved = clamped !== prev;
      if (fadeTimer) {
        clearTimeout(fadeTimer);
        fadeTimer = null;
      }
      if (animated && moved && pageTurnAnim === 'FADE' && !hudOverviewActive) {
        pagesEl.style.transition = 'opacity 105ms ease-out';
        pagesEl.style.opacity = '0.08';
        fadeTimer = setTimeout(function() {
          currentPage = clamped;
          applyTransform(0, false, 0);
          notify();
          pagesEl.style.transition = 'opacity 165ms ease-in';
          pagesEl.style.opacity = '1';
        }, 105);
        return;
      }
      if (animated && moved && pageTurnAnim === 'CURL_3D' && !hudOverviewActive) {
        const forward = clamped > prev;
        setTurnShadow(0.75, forward);
        currentPage = clamped;
        applyTransform(0, true, 0);
        shadowTimer = setTimeout(function() { setTurnShadow(0, forward); }, 220);
        notify();
        return;
      }
      pagesEl.style.opacity = '1';
      currentPage = clamped;
      applyTransform(0, !!animated, 0);
      setTurnShadow(0, true);
      notify();
    }
""".trimIndent()

private fun buildDragJs(): String = """
    function nextPage() {
      if (chapterNavDir !== 0 || chapterNavDispatched) {
        stepForwardIntoNextChapter();
        return;
      }
      totalPages = computeTotalPages();
      if (currentPage < totalPages - 1) {
        goToPage(currentPage + 1, true);
      } else {
        stepForwardIntoNextChapter();
      }
    }

    function prevPage() {
      if (chapterNavDir !== 0 || chapterNavDispatched) {
        stepBackwardIntoPrevChapter();
        return;
      }
      totalPages = computeTotalPages();
      if (currentPage > 0) {
        goToPage(currentPage - 1, true);
      } else {
        stepBackwardIntoPrevChapter();
      }
    }

    function advanceBy(delta, animated) {
      if (!delta) return;
      userNavigated = true;
      totalPages = computeTotalPages();
      const target = currentPage + delta;
      if (target >= 0 && target < totalPages) {
        goToPage(target, !!animated);
      } else if (target >= totalPages && hasNextChapter) {
        const overflow = target - totalPages;
        currentPage = totalPages - 1;
        syncOverviewCards(vw());
        const nextMax = Math.max(0, cachedNextPeekTotal - 1);
        if (overflow <= nextMax) {
          chapterNavDir = 1;
          chapterNavOffset = overflow;
          applyTransform(0, !!animated, 0);
          scheduleChapterCommit();
        } else {
          dispatchSkipChapters(2, 0, overflow - nextMax - 1);
        }
      } else if (target < 0 && hasPrevChapter) {
        const underflow = -target - 1;
        currentPage = 0;
        syncOverviewCards(vw());
        const prevMax = Math.max(0, cachedPrevPeekTotal - 1);
        if (underflow <= prevMax) {
          chapterNavDir = -1;
          chapterNavOffset = -underflow;
          applyTransform(0, !!animated, 0);
          scheduleChapterCommit();
        } else {
          dispatchSkipChapters(-2, 0, -(underflow - prevMax - 1));
        }
      } else {
        goToPage(Math.max(0, Math.min(totalPages - 1, target)), !!animated);
      }
    }

    function touchStart() {
      if (chapterNavTimer) {
        clearTimeout(chapterNavTimer);
        chapterNavTimer = null;
      }
    }

    function touchEndWithoutDrag() {
      if (chapterNavDir !== 0 && !chapterNavDispatched && !chapterNavTimer) {
        scheduleChapterCommit();
      }
    }

    function drag(dx) {
      if (chapterNavDispatched) return;
      if (chapterNavTimer) {
        clearTimeout(chapterNavTimer);
        chapterNavTimer = null;
      }
      const vPage = activeVisualPage();
      const minPage = hasPrevChapter ? -Math.max(1, cachedPrevPeekTotal) : 0;
      const maxPage = (totalPages - 1) + (hasNextChapter ? Math.max(1, cachedNextPeekTotal) : 0);
      let effective = dx;
      const atBookStart = vPage <= minPage && dx > 0;
      const atBookEnd = vPage >= maxPage && dx < 0;
      if (atBookStart || atBookEnd) {
        effective = dx * 0.38;
      }
      const w = vw();
      if (pageTurnAnim === 'CURL_3D' && !hudOverviewActive && chapterNavDir === 0) {
        const ratio = Math.max(-1, Math.min(1, effective / w));
        applyTransform(effective, false, ratio * 15, true);
        setTurnShadow(Math.abs(ratio) * 0.9, effective < 0);
      } else if (pageTurnAnim === 'FADE' && !hudOverviewActive && chapterNavDir === 0) {
        const ratio = Math.min(1, Math.abs(effective) / w);
        pagesEl.style.transition = 'none';
        pagesEl.style.opacity = String(Math.max(0.35, 1 - ratio * 0.55));
        applyTransform(effective * 0.35, false, 0, true);
      } else {
        applyTransform(effective, false, 0, true);
      }
    }
""".trimIndent()

private fun buildViewportModeJs(): String = """
    function setZoom(scale, panX, panY, animated) {
      if (!viewportEl) return;
      if (hudOverviewActive && (!scale || scale <= 1.005)) return;
      const allowAnim = !!animated && pageTurnAnim !== 'NONE';
      viewportEl.style.transition = allowAnim
        ? 'transform 200ms cubic-bezier(0.22, 1, 0.36, 1)'
        : 'none';
      if (!scale || scale <= 1.005) {
        viewportEl.style.transform = 'none';
      } else {
        const px = Number(panX || 0).toFixed(1);
        const py = Number(panY || 0).toFixed(1);
        const sc = Number(scale).toFixed(3);
        viewportEl.style.transform = 'translate3d(' + px + 'px, ' + py + 'px, 0) scale(' + sc + ')';
      }
    }

    function setHudOverview(active, animated) {
      if (!viewportEl) return;
      const nextActive = !!active;
      if (hudOverviewActive === nextActive &&
          document.body.classList.contains('hud-overview') === nextActive) {
        return;
      }
      hudOverviewActive = nextActive;
      const allowAnim = !!animated && pageTurnAnim !== 'NONE';
      viewportEl.style.transition = allowAnim
        ? 'transform 240ms cubic-bezier(0.22, 1, 0.36, 1)'
        : 'none';
      if (hudOverviewActive) {
        syncOverviewCards(vw());
        document.documentElement.classList.add('hud-overview');
        document.body.classList.add('hud-overview');
        viewportEl.style.transform = 'translate3d(0, -24px, 0) scale(0.66)';
      } else {
        viewportEl.style.transform = 'none';
        if (allowAnim) {
          setTimeout(function() {
            if (!hudOverviewActive) {
              document.documentElement.classList.remove('hud-overview');
              document.body.classList.remove('hud-overview');
            }
          }, 235);
        } else {
          document.documentElement.classList.remove('hud-overview');
          document.body.classList.remove('hud-overview');
        }
      }
    }

    function endDrag(dx, velocityX) {
      const w = vw();
      const threshold = Math.min(w * 0.16, 84);
      pagesEl.style.opacity = '1';
      setTurnShadow(0, dx < 0);
      if (dx < -threshold || velocityX < -520) {
        nextPage();
      } else if (dx > threshold || velocityX > 520) {
        prevPage();
      } else if (chapterNavDir !== 0) {
        applyTransform(0, true, 0);
        scheduleChapterCommit();
      } else {
        goToPage(currentPage, true);
      }
    }
""".trimIndent()

private fun buildSelectionJs(): String = """
    let selectionDebounce = null;
    let lastNotifiedKey = '';
    let lastHighlightSpan = null;

    function extractAnnotationClass(el) {
      if (!el || !el.classList) return '';
      const classes = ['annotation-amber', 'annotation-sage', 'annotation-indigo', 'annotation-crimson'];
      for (let i = 0; i < classes.length; i++) {
        if (el.classList.contains(classes[i])) return classes[i];
      }
      return '';
    }

    function findHighlightSpan(range) {
      if (!range) return null;
      const walkUp = function(node) {
        let cur = node && node.nodeType === 1 ? node : (node ? node.parentElement : null);
        while (cur && cur !== pagesEl) {
          const cls = extractAnnotationClass(cur);
          if (cls) return { span: cur, cssClass: cls };
          cur = cur.parentElement;
        }
        return null;
      };
      const direct = walkUp(range.commonAncestorContainer) ||
        walkUp(range.startContainer) ||
        walkUp(range.endContainer);
      if (direct) return direct;

      const spans = pagesEl.querySelectorAll('span[class*="annotation-"]');
      for (let i = 0; i < spans.length; i++) {
        const sp = spans[i];
        const cls = extractAnnotationClass(sp);
        if (cls && range.intersectsNode(sp)) {
          return { span: sp, cssClass: cls };
        }
      }
      return null;
    }

    function emitSelectionState() {
      if (!window.CapsaBridge || !window.CapsaBridge.onSelectionChanged) return;
      const sel = window.getSelection();
      if (!sel || sel.isCollapsed || sel.rangeCount === 0) {
        if (lastNotifiedKey !== '') {
          lastNotifiedKey = '';
          window.CapsaBridge.onSelectionChanged('', 0, 0, 0.5, '', '', '');
        }
        return;
      }
      const rawText = (sel.toString() || '').replace(/\s+/g, ' ').trim();
      if (!rawText) {
        if (lastNotifiedKey !== '') {
          lastNotifiedKey = '';
          window.CapsaBridge.onSelectionChanged('', 0, 0, 0.5, '', '', '');
        }
        return;
      }
      const range = sel.getRangeAt(0);
      const rect = range.getBoundingClientRect();
      const vwPx = Math.max(1, window.innerWidth || 1);
      const vh = Math.max(1, window.innerHeight || 1);
      const topRatio = Math.max(0, Math.min(1, rect.top / vh));
      const bottomRatio = Math.max(0, Math.min(1, rect.bottom / vh));
      const centerXRatio = Math.max(0, Math.min(1, ((rect.left + rect.right) / 2) / vwPx));
      const existing = findHighlightSpan(range);
      lastHighlightSpan = existing ? existing.span : null;
      const hlClass = existing ? existing.cssClass : '';
      const hlText = existing ? (existing.span.textContent || '').replace(/\s+/g, ' ').trim() : '';
      const hlId = existing ? (existing.span.getAttribute('data-annotation-id') || '') : '';
      lastNotifiedKey = rawText + '|' + hlClass + '|' + hlId;
      window.CapsaBridge.onSelectionChanged(rawText, topRatio, bottomRatio, centerXRatio, hlClass, hlText, hlId);
    }

    function clearSelection() {
      lastHighlightSpan = null;
      const sel = window.getSelection();
      if (sel) sel.removeAllRanges();
      if (lastNotifiedKey !== '') {
        lastNotifiedKey = '';
        if (window.CapsaBridge && window.CapsaBridge.onSelectionChanged) {
          window.CapsaBridge.onSelectionChanged('', 0, 0, 0.5, '', '', '');
        }
      }
    }

    document.addEventListener('selectionchange', function() {
      if (selectionDebounce) clearTimeout(selectionDebounce);
      selectionDebounce = setTimeout(emitSelectionState, 65);
    });
""".trimIndent()

private fun buildHighlightMutationJs(): String = """
    function unwrapSpan(span) {
      if (!span || !span.parentNode) return;
      const parent = span.parentNode;
      while (span.firstChild) {
        parent.insertBefore(span.firstChild, span);
      }
      parent.removeChild(span);
      parent.normalize();
    }

    function highlightSelection(cssClass, annotationId, hasNote) {
      const baseClass = cssClass || 'annotation-amber';
      const fullClass = hasNote ? (baseClass + ' has-note') : baseClass;
      const sel = window.getSelection();
      const range = (sel && !sel.isCollapsed && sel.rangeCount > 0) ? sel.getRangeAt(0) : null;
      const existing = range ? findHighlightSpan(range) : null;
      const targetSpan = (existing && existing.span) ? existing.span : lastHighlightSpan;
      if (targetSpan && targetSpan.isConnected) {
        const keepNote = hasNote || targetSpan.classList.contains('has-note');
        targetSpan.className = keepNote ? (baseClass + ' has-note') : baseClass;
        if (annotationId) targetSpan.setAttribute('data-annotation-id', annotationId);
        clearSelection();
        return;
      }
      if (!range) {
        clearSelection();
        return;
      }
      try {
        const span = document.createElement('span');
        span.className = fullClass;
        if (annotationId) span.setAttribute('data-annotation-id', annotationId);
        range.surroundContents(span);
      } catch (e) {
        try {
          const span = document.createElement('span');
          span.className = fullClass;
          if (annotationId) span.setAttribute('data-annotation-id', annotationId);
          span.appendChild(range.extractContents());
          range.insertNode(span);
        } catch (ignored) {}
      }
      clearSelection();
    }

    function removeHighlightSelection() {
      const sel = window.getSelection();
      const range = (sel && sel.rangeCount > 0) ? sel.getRangeAt(0) : null;
      let removedAny = false;
      if (range) {
        const direct = findHighlightSpan(range);
        if (direct && direct.span) {
          unwrapSpan(direct.span);
          removedAny = true;
        }
        const spans = Array.from(pagesEl.querySelectorAll('span[class*="annotation-"]'));
        for (let i = 0; i < spans.length; i++) {
          const sp = spans[i];
          if (sp.isConnected && extractAnnotationClass(sp) && range.intersectsNode(sp)) {
            unwrapSpan(sp);
            removedAny = true;
          }
        }
      }
      if (!removedAny && lastHighlightSpan && lastHighlightSpan.isConnected) {
        unwrapSpan(lastHighlightSpan);
      }
      clearSelection();
    }
""".trimIndent()

private fun buildInlineNoteJs(): String = """
    function updateAnnotationStyle(annotationId, cssClass, hasNote) {
      if (!annotationId) return;
      const spans = pagesEl.querySelectorAll('span[data-annotation-id]');
      for (let i = 0; i < spans.length; i++) {
        if (spans[i].getAttribute('data-annotation-id') === annotationId) {
          const baseClass = cssClass || 'annotation-amber';
          spans[i].className = hasNote ? (baseClass + ' has-note') : baseClass;
        }
      }
    }

    function removeAnnotationById(annotationId) {
      if (!annotationId) return;
      const spans = Array.from(pagesEl.querySelectorAll('span[data-annotation-id]'));
      for (let i = 0; i < spans.length; i++) {
        if (spans[i].getAttribute('data-annotation-id') === annotationId) {
          unwrapSpan(spans[i]);
        }
      }
    }

    function emitNoteTap(span, anchorRect) {
      const annId = span.getAttribute('data-annotation-id') || '';
      if (!annId || !window.CapsaBridge || !window.CapsaBridge.onTapNote) return false;
      const rect = anchorRect || span.getBoundingClientRect();
      const vwPx = Math.max(1, window.innerWidth || 1);
      const vh = Math.max(1, window.innerHeight || 1);
      const topRatio = Math.max(0, Math.min(1, rect.top / vh));
      const bottomRatio = Math.max(0, Math.min(1, rect.bottom / vh));
      const centerXRatio = Math.max(0, Math.min(1, ((rect.left + rect.right) / 2) / vwPx));
      window.CapsaBridge.onTapNote(annId, topRatio, bottomRatio, centerXRatio);
      return true;
    }

    function findMatchingRect(span, xCss, yCss, pad) {
      const rects = span.getClientRects ? span.getClientRects() : [span.getBoundingClientRect()];
      for (let i = 0; i < rects.length; i++) {
        const r = rects[i];
        if (r.width <= 0 || r.height <= 0) continue;
        if (xCss >= r.left - pad && xCss <= r.right + pad && yCss >= r.top - pad && yCss <= r.bottom + pad) {
          return r;
        }
      }
      return null;
    }

    function inspectNoteAtPoint(xCss, yCss) {
      if (document.elementsFromPoint) {
        const els = document.elementsFromPoint(xCss, yCss);
        for (let i = 0; i < els.length; i++) {
          let cur = els[i];
          while (cur && cur !== pagesEl) {
            if (cur.classList && cur.classList.contains('has-note')) {
              const hitRect = findMatchingRect(cur, xCss, yCss, 6);
              if (emitNoteTap(cur, hitRect)) return true;
            }
            cur = cur.parentElement;
          }
        }
      }
      const noteSpans = pagesEl.querySelectorAll('span.has-note[data-annotation-id]');
      for (let i = 0; i < noteSpans.length; i++) {
        const hitRect = findMatchingRect(noteSpans[i], xCss, yCss, 6);
        if (hitRect && emitNoteTap(noteSpans[i], hitRect)) return true;
      }
      return false;
    }
""".trimIndent()

private fun buildPaginatorStyleJs(): String = """
    function applyStyle(cfg) {
      const ratio = totalPages > 1 ? (currentPage / (totalPages - 1)) : 0;
      const root = document.documentElement.style;
      if (typeof cfg.fontFaceCss === 'string') {
        const fontStyleEl = document.getElementById('capsa-custom-font');
        if (fontStyleEl && fontStyleEl.textContent !== cfg.fontFaceCss) {
          fontStyleEl.textContent = cfg.fontFaceCss;
        }
      }
      if (cfg.fontSizePx) root.setProperty('--font-size', cfg.fontSizePx + 'px');
      if (cfg.lineHeight) root.setProperty('--line-height', String(cfg.lineHeight));
      if (cfg.marginPx) {
        marginPx = cfg.marginPx;
        root.setProperty('--margin-x', cfg.marginPx + 'px');
      }
      if (cfg.fontFamily) root.setProperty('--font-family', cfg.fontFamily);
      if (cfg.bgHex) root.setProperty('--bg', cfg.bgHex);
      if (cfg.overviewBgHex) root.setProperty('--overview-bg', cfg.overviewBgHex);
      if (cfg.textHex) root.setProperty('--text', cfg.textHex);
      if (cfg.headingHex) root.setProperty('--heading', cfg.headingHex);
      if (cfg.mutedHex) root.setProperty('--muted', cfg.mutedHex);
      if (cfg.borderHex) root.setProperty('--border', cfg.borderHex);
      if (cfg.codeBgHex) root.setProperty('--code-bg', cfg.codeBgHex);
      if (cfg.dictUnderlineHex) root.setProperty('--dict-underline', cfg.dictUnderlineHex);
      if (cfg.highlightBgCss) root.setProperty('--highlight-bg', cfg.highlightBgCss);
      if (cfg.highlightBorderCss) root.setProperty('--highlight-border', cfg.highlightBorderCss);
      if (cfg.nightImgFilter) root.setProperty('--night-img-filter', cfg.nightImgFilter);
      if (cfg.pageTurnAnim) pageTurnAnim = cfg.pageTurnAnim;

      const reflow = function() {
        cachedPrevPeekTotal = 0;
        cachedNextPeekTotal = 0;
        totalPages = computeTotalPages();
        currentPage = Math.max(0, Math.min(totalPages - 1, Math.round(ratio * (totalPages - 1))));
        applyTransform(0, false, 0);
        notify();
      };
      requestAnimationFrame(reflow);
      if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(function() { requestAnimationFrame(reflow); });
      }
    }
""".trimIndent()

private fun buildPaginatorLifecycleJs(): String = """
    let userNavigated = false;
    let bootStarted = false;
    let pageReadySent = false;

    function resolveInitialPage(count) {
      if (startAtEnd) return Math.max(0, Math.min(count - 1, count - 1 - initialPageOffset));
      if (initialPageOffset > 0) return Math.max(0, Math.min(count - 1, initialPageOffset));
      if (initialPageFraction > 0.001) {
        return Math.max(0, Math.min(count - 1, Math.round(initialPageFraction * (count - 1))));
      }
      return 0;
    }

    function recalcLayout(preserveStartAtEnd) {
      cachedPrevPeekTotal = 0;
      cachedNextPeekTotal = 0;
      const nextTotal = computeTotalPages();
      if (preserveStartAtEnd && !userNavigated) {
        totalPages = nextTotal;
        currentPage = resolveInitialPage(totalPages);
      } else {
        const ratio = totalPages > 1 ? (currentPage / (totalPages - 1)) : 0;
        totalPages = nextTotal;
        currentPage = Math.max(0, Math.min(totalPages - 1, Math.round(ratio * (totalPages - 1))));
      }
      applyTransform(0, false, 0);
      notify();
    }

    function bindMediaLoadListeners() {
      const imgs = pagesEl.querySelectorAll('img');
      for (let i = 0; i < imgs.length; i++) {
        const img = imgs[i];
        if (!img.complete) {
          img.addEventListener('load', function() { recalcLayout(true); }, { once: true });
          img.addEventListener('error', function() { recalcLayout(true); }, { once: true });
        }
      }
    }

    function finalizeReadyPaint() {
      if (pageReadySent) return;
      pageReadySent = true;
      cachedPrevPeekTotal = 0;
      cachedNextPeekTotal = 0;
      totalPages = computeTotalPages();
      if (!userNavigated) {
        currentPage = resolveInitialPage(totalPages);
      } else {
        currentPage = Math.max(0, Math.min(totalPages - 1, currentPage));
      }
      applyTransform(0, false, 0);
      notify();
      requestAnimationFrame(function() {
        requestAnimationFrame(function() {
          if (window.CapsaBridge && window.CapsaBridge.onPageReady) {
            window.CapsaBridge.onPageReady();
          }
        });
      });
    }

    function initLayout() {
      if (bootStarted) return;
      bootStarted = true;
      bindMediaLoadListeners();
      if (hudOverviewActive && viewportEl) {
        viewportEl.style.transition = 'none';
        viewportEl.style.transform = 'translate3d(0, -24px, 0) scale(0.66)';
      }
      if (document.fonts && document.fonts.ready) {
        const safetyTimer = setTimeout(finalizeReadyPaint, 220);
        document.fonts.ready.then(function() {
          clearTimeout(safetyTimer);
          finalizeReadyPaint();
        });
      } else {
        finalizeReadyPaint();
      }
    }
""".trimIndent()

private fun buildPaginatorBootJs(): String = """
    window.__capsa = {
      goToPage: function(index, animated) {
        userNavigated = true;
        goToPage(index, animated);
      },
      nextPage: function() {
        userNavigated = true;
        nextPage();
      },
      prevPage: function() {
        userNavigated = true;
        prevPage();
      },
      advanceBy: advanceBy,
      touchStart: touchStart,
      touchEndWithoutDrag: touchEndWithoutDrag,
      drag: drag,
      endDrag: function(dx, velocityX) {
        userNavigated = true;
        endDrag(dx, velocityX);
      },
      applyStyle: applyStyle,
      setZoom: setZoom,
      setHudOverview: setHudOverview,
      clearSelection: clearSelection,
      highlightSelection: highlightSelection,
      removeHighlightSelection: removeHighlightSelection,
      updateAnnotationStyle: updateAnnotationStyle,
      removeAnnotationById: removeAnnotationById,
      inspectNoteAtPoint: inspectNoteAtPoint,
      recalc: function() {
        recalcLayout(false);
      }
    };

    window.addEventListener('resize', function() {
      window.__capsa.recalc();
    });

    if (document.readyState === 'complete') {
      initLayout();
    } else {
      window.addEventListener('load', initLayout, { once: true });
      requestAnimationFrame(initLayout);
    }
""".trimIndent()
