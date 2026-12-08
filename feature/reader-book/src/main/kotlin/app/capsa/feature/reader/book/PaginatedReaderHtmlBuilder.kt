package app.capsa.feature.reader.book

import app.capsa.core.designsystem.fonts.InstalledFont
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
    highlights: List<ChapterHighlightDecoration> = emptyList(),
    startAtEnd: Boolean = false,
    installedFont: InstalledFont? = null,
    customFontFaceCss: String = "",
): String {
    val palette = readerHtmlPalette(preferences.theme)
    val cssFontFamily = resolveReaderCssFontFamily(preferences.fontFamily, installedFont)
    val safeFontSize = preferences.fontSizeSp.coerceIn(12f, 32f)
    val safeLineHeight = preferences.lineHeight.coerceIn(1.1f, 2.4f)
    val safeMargin = preferences.horizontalMarginDp.coerceIn(10, 64)
    val scriptNonce = UUID.randomUUID().toString().replace("-", "")

    val decoratedBody = applyChapterHighlights(chapterBodyHtml, highlights)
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
          <meta http-equiv="Content-Security-Policy" content="default-src 'none'; style-src 'unsafe-inline'; script-src 'nonce-$scriptNonce'; img-src https://capsa.local data:; font-src https://capsa.local;" />
          <style id="capsa-custom-font">
            $customFontFaceCss
          </style>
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
fun buildLiveStyleUpdateJs(
    preferences: BookReaderPreferences,
    installedFont: InstalledFont? = null,
    customFontFaceCss: String = "",
): String {
    val palette = readerHtmlPalette(preferences.theme)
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
): String = buildString {
    appendLine("""<script nonce="$scriptNonce">""")
    appendLine("  (function() {")
    appendLine(buildPaginatorCoreJs(safeMargin, startAtEnd))
    appendLine(buildSelectionJs())
    appendLine(buildHighlightMutationJs())
    appendLine(buildInlineNoteJs())
    appendLine(buildPaginatorStyleJs())
    appendLine(buildPaginatorBootJs())
    appendLine("  })();")
    append("</script>")
}

private fun buildPaginatorCoreJs(safeMargin: Int, startAtEnd: Boolean): String = """
    const viewportEl = document.getElementById('capsa-viewport');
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

    function setZoom(scale, panX, panY, animated) {
      if (!viewportEl) return;
      viewportEl.style.transition = animated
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
      if (cfg.textHex) root.setProperty('--text', cfg.textHex);
      if (cfg.headingHex) root.setProperty('--heading', cfg.headingHex);
      if (cfg.mutedHex) root.setProperty('--muted', cfg.mutedHex);
      if (cfg.borderHex) root.setProperty('--border', cfg.borderHex);
      if (cfg.codeBgHex) root.setProperty('--code-bg', cfg.codeBgHex);
      if (cfg.dictUnderlineHex) root.setProperty('--dict-underline', cfg.dictUnderlineHex);
      if (cfg.highlightBgCss) root.setProperty('--highlight-bg', cfg.highlightBgCss);
      if (cfg.highlightBorderCss) root.setProperty('--highlight-border', cfg.highlightBorderCss);

      const reflow = function() {
        totalPages = computeTotalPages();
        currentPage = Math.max(0, Math.min(totalPages - 1, Math.round(ratio * (totalPages - 1))));
        applyTransform(0, false);
        notify();
      };
      requestAnimationFrame(reflow);
      if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(function() { requestAnimationFrame(reflow); });
      }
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
      if (document.fonts && document.fonts.ready) {
        document.fonts.ready.then(function() { recalcLayout(true); });
      }
      setTimeout(function() { recalcLayout(true); }, 100);
      setTimeout(function() { recalcLayout(true); }, 320);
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
      drag: drag,
      endDrag: function(dx, velocityX) {
        userNavigated = true;
        endDrag(dx, velocityX);
      },
      applyStyle: applyStyle,
      setZoom: setZoom,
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
