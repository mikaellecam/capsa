package app.capsa.feature.reader.book

import app.capsa.core.model.BookReaderPreferences
import java.util.Locale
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
    highlightQuotes: List<String> = emptyList(),
    startAtEnd: Boolean = false,
): String {
    val palette = readerHtmlPalette(preferences.theme)
    val cssFontFamily = resolveReaderCssFontFamily(preferences.fontFamily)
    val safeFontSize = preferences.fontSizeSp.coerceIn(12f, 32f)
    val safeLineHeight = preferences.lineHeight.coerceIn(1.1f, 2.4f)
    val safeMargin = preferences.horizontalMarginDp.coerceIn(10, 64)
    val scriptNonce = UUID.randomUUID().toString().replace("-", "")

    val decoratedBody = applyHighlightQuotes(chapterBodyHtml, highlightQuotes)
    val isImageChapter = isImageOnlyChapter(decoratedBody)
    val hasKicker = decoratedBody.contains("""class="chapter-kicker"""")
    val headerHtml = if (!isImageChapter && !hasKicker && chapterTitle.isNotBlank()) {
        val escapedTitle = EpubXmlParsers.escapeHtml(chapterTitle.uppercase(Locale.ROOT))
        """<div class="chapter-kicker">$escapedTitle</div>"""
    } else {
        ""
    }
    val mainClassAttr = if (isImageChapter) """ class="image-chapter"""" else ""
    val styleBlock = buildReaderCss(
        palette = palette,
        cssFontFamily = cssFontFamily,
        safeFontSize = safeFontSize,
        safeLineHeight = safeLineHeight,
        safeMargin = safeMargin,
    )
    val scriptBlock = buildPaginatorScript(
        scriptNonce = scriptNonce,
        safeMargin = safeMargin,
        startAtEnd = startAtEnd,
    )

    return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="utf-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0, maximum-scale=1.0, user-scalable=no" />
          <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'nonce-$scriptNonce'; img-src https://capsa.local data:;" />
          <style>
            $styleBlock
          </style>
        </head>
        <body>
          <div id="capsa-viewport">
            <main id="capsa-pages"$mainClassAttr>
              $headerHtml
              $decoratedBody
              <span id="capsa-end"></span>
            </main>
          </div>
          $scriptBlock
        </body>
        </html>
    """.trimIndent()
}

/**
 * Generates a lightweight JS call that reflows virtual pages live when font size, spacing,
 * margins, or theme change — zero WebView reload flash and exact reading position preserved.
 */
fun buildLiveStyleUpdateJs(preferences: BookReaderPreferences): String {
    val palette = readerHtmlPalette(preferences.theme)
    val cssFontFamily = resolveReaderCssFontFamily(preferences.fontFamily).replace("'", "\\'")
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
            bgHex: '${palette.backgroundHex}',
            textHex: '${palette.textHex}',
            headingHex: '${palette.headingHex}',
            mutedHex: '${palette.mutedHex}',
            borderHex: '${palette.borderHex}',
            codeBgHex: '${palette.codeBgHex}',
            dictUnderlineHex: '${palette.dictUnderlineHex}',
            highlightBgCss: '${palette.highlightBgCss}',
            highlightBorderCss: '${palette.highlightBorderCss}'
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

private fun applyHighlightQuotes(
    chapterBodyHtml: String,
    highlightQuotes: List<String>,
): String {
    var decoratedBody = chapterBodyHtml
    highlightQuotes
        .asSequence()
        .map { it.trim() }
        .filter { it.length >= 6 }
        .distinct()
        .take(16)
        .forEach { quote ->
            val escaped = EpubXmlParsers.escapeHtml(quote)
            val alreadyHighlighted = decoratedBody.contains("""class="annotation-amber">$escaped""")
            if (decoratedBody.contains(escaped) && !alreadyHighlighted) {
                decoratedBody = decoratedBody.replaceFirst(
                    escaped,
                    """<span class="annotation-amber">$escaped</span>""",
                )
            }
        }
    return decoratedBody
}

private fun buildPaginatorScript(
    scriptNonce: String,
    safeMargin: Int,
    startAtEnd: Boolean,
): String = buildString {
    appendLine("""<script nonce="$scriptNonce">""")
    appendLine("  (function() {")
    appendLine(buildPaginatorCoreJs(safeMargin, startAtEnd))
    appendLine(buildWordLookupJs())
    appendLine(buildPaginatorStyleAndBootJs())
    appendLine("  })();")
    append("</script>")
}

private fun buildPaginatorCoreJs(safeMargin: Int, startAtEnd: Boolean): String = """
    const pagesEl = document.getElementById('capsa-pages');
    const endEl = document.getElementById('capsa-end');
    let currentPage = 0;
    let totalPages = 1;
    let marginPx = $safeMargin;
    const startAtEnd = $startAtEnd;

    function vw() {
      return Math.max(1, Math.floor(window.innerWidth || document.documentElement.clientWidth || 1));
    }

    function syncViewportDims() {
      const w = vw();
      const h = Math.max(1, Math.floor(window.innerHeight || document.documentElement.clientHeight || 1));
      const root = document.documentElement.style;
      root.setProperty('--page-w', w + 'px');
      root.setProperty('--page-h', h + 'px');
      return w;
    }

    function computeTotalPages() {
      const w = syncViewportDims();
      void pagesEl.offsetWidth;
      const pagesRect = pagesEl.getBoundingClientRect();
      const endRect = endEl.getBoundingClientRect();
      const relX = endRect.left - pagesRect.left;
      const bySentinel = Math.floor(Math.max(0, relX - 1) / w) + 1;
      const byScroll = Math.floor(Math.max(0, pagesEl.scrollWidth - (marginPx * 2) - 1) / w) + 1;
      return Math.max(1, bySentinel, byScroll);
    }

    function notify() {
      if (window.CapsaBridge && window.CapsaBridge.onPaginationChanged) {
        window.CapsaBridge.onPaginationChanged(currentPage, totalPages);
      }
    }

    function applyTransform(dragDx, animated) {
      const w = vw();
      pagesEl.style.transition = animated
        ? 'transform 230ms cubic-bezier(0.22, 1, 0.36, 1)'
        : 'none';
      const tx = Math.round((-currentPage * w) + (dragDx || 0));
      pagesEl.style.transform = 'translate3d(' + tx + 'px, 0, 0)';
    }

    function goToPage(index, animated) {
      totalPages = computeTotalPages();
      const clamped = Math.max(0, Math.min(totalPages - 1, index));
      currentPage = clamped;
      applyTransform(0, !!animated);
      notify();
    }

    function nextPage() {
      totalPages = computeTotalPages();
      if (currentPage < totalPages - 1) {
        goToPage(currentPage + 1, true);
      } else if (window.CapsaBridge && window.CapsaBridge.onRequestNextChapter) {
        window.CapsaBridge.onRequestNextChapter();
      }
    }

    function prevPage() {
      totalPages = computeTotalPages();
      if (currentPage > 0) {
        goToPage(currentPage - 1, true);
      } else if (window.CapsaBridge && window.CapsaBridge.onRequestPrevChapter) {
        window.CapsaBridge.onRequestPrevChapter();
      }
    }

    function drag(dx) {
      let effective = dx;
      if ((currentPage === 0 && dx > 0) || (currentPage === totalPages - 1 && dx < 0)) {
        effective = dx * 0.38;
      }
      applyTransform(effective, false);
    }

    function endDrag(dx, velocityX) {
      const w = vw();
      const threshold = Math.min(w * 0.16, 84);
      if (dx < -threshold || velocityX < -520) {
        nextPage();
      } else if (dx > threshold || velocityX > 520) {
        prevPage();
      } else {
        goToPage(currentPage, true);
      }
    }
""".trimIndent()

private fun buildWordLookupJs(): String = """
    function wordAtPoint(xCss, yCss) {
      let range = null;
      if (document.caretRangeFromPoint) {
        range = document.caretRangeFromPoint(xCss, yCss);
      } else if (document.caretPositionFromPoint) {
        const pos = document.caretPositionFromPoint(xCss, yCss);
        if (pos && pos.offsetNode) {
          range = document.createRange();
          range.setStart(pos.offsetNode, pos.offset);
        }
      }
      if (!range || !range.startContainer || range.startContainer.nodeType !== Node.TEXT_NODE) {
        return '';
      }
      const text = range.startContainer.textContent || '';
      let start = range.startOffset;
      let end = range.startOffset;
      const isWordChar = function(ch) { return /[A-Za-z0-9\u00C0-\u024F'\-]/.test(ch); };
      while (start > 0 && isWordChar(text.charAt(start - 1))) start--;
      while (end < text.length && isWordChar(text.charAt(end))) end++;
      const word = text.slice(start, end).replace(/^['\-]+|['\-]+$/g, '');
      if (word.length >= 2 && window.CapsaBridge && window.CapsaBridge.onWordLongPressed) {
        window.CapsaBridge.onWordLongPressed(word);
      }
      return word;
    }
""".trimIndent()

private fun buildPaginatorStyleAndBootJs(): String = """
    function applyStyle(cfg) {
      const ratio = totalPages > 1 ? (currentPage / (totalPages - 1)) : 0;
      const root = document.documentElement.style;
      if (cfg.fontSizePx) root.setProperty('--font-size', cfg.fontSizePx + 'px');
      if (cfg.lineHeight) root.setProperty('--line-height', String(cfg.lineHeight));
      if (cfg.marginPx) {
        marginPx = cfg.marginPx;
        root.setProperty('--margin-x', cfg.marginPx + 'px');
      }
      if (cfg.fontFamily) root.setProperty('--font-family', cfg.fontFamily);
      if (cfg.bgHex) root.setProperty('--bg', cfg.bgHex);
      if (cfg.textHex) root.setProperty('--text', cfg.textHex);
      if (cfg.headingHex) root.setProperty('--heading', cfg.headingHex);
      if (cfg.mutedHex) root.setProperty('--muted', cfg.mutedHex);
      if (cfg.borderHex) root.setProperty('--border', cfg.borderHex);
      if (cfg.codeBgHex) root.setProperty('--code-bg', cfg.codeBgHex);
      if (cfg.dictUnderlineHex) root.setProperty('--dict-underline', cfg.dictUnderlineHex);
      if (cfg.highlightBgCss) root.setProperty('--highlight-bg', cfg.highlightBgCss);
      if (cfg.highlightBorderCss) root.setProperty('--highlight-border', cfg.highlightBorderCss);

      requestAnimationFrame(function() {
        totalPages = computeTotalPages();
        currentPage = Math.max(0, Math.min(totalPages - 1, Math.round(ratio * (totalPages - 1))));
        applyTransform(0, false);
        notify();
      });
    }

    let userNavigated = false;

    function recalcLayout(preserveStartAtEnd) {
      const nextTotal = computeTotalPages();
      if (preserveStartAtEnd && startAtEnd && !userNavigated) {
        totalPages = nextTotal;
        currentPage = totalPages - 1;
      } else {
        const ratio = totalPages > 1 ? (currentPage / (totalPages - 1)) : 0;
        totalPages = nextTotal;
        currentPage = Math.max(0, Math.min(totalPages - 1, Math.round(ratio * (totalPages - 1))));
      }
      applyTransform(0, false);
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

    function initLayout() {
      bindMediaLoadListeners();
      totalPages = computeTotalPages();
      currentPage = startAtEnd ? (totalPages - 1) : 0;
      applyTransform(0, false);
      notify();
      setTimeout(function() { recalcLayout(true); }, 100);
      setTimeout(function() { recalcLayout(true); }, 320);
    }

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
      drag: drag,
      endDrag: function(dx, velocityX) {
        userNavigated = true;
        endDrag(dx, velocityX);
      },
      applyStyle: applyStyle,
      wordAtPoint: wordAtPoint,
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
