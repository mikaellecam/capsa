package app.capsa.feature.reader.book

/**
 * Finds the reading position in the chapter's text, so it means the same place at any font size and on any screen.
 *
 * The position is the number of visible characters before the page, spaces left out. A picture counts as one
 * character. It only moves when the reader turns a page: if it followed every new layout, each change of font would
 * push it back to the start of the page it lands on.
 */
internal fun buildReadingPositionJs(initialPosition: Double?): String =
    buildChapterContentJs(initialPosition) + "\n" + buildAnchorJs()

private fun buildChapterContentJs(initialPosition: Double?): String = """
    const initialPosition = ${initialPosition?.coerceIn(0.0, 1.0) ?: -1};
    let anchor = -1;
    let contentCache = null;
    new MutationObserver(function() { contentCache = null; })
      .observe(pagesEl, { childList: true, characterData: true, subtree: true });

    function chapterContent() {
      if (contentCache) return contentCache;
      const parts = [];
      let total = 0;
      const walker = document.createTreeWalker(pagesEl, NodeFilter.SHOW_ELEMENT | NodeFilter.SHOW_TEXT, function(node) {
        if (node.parentElement.closest('svg')) return NodeFilter.FILTER_REJECT;
        if (node.nodeType === Node.TEXT_NODE) return NodeFilter.FILTER_ACCEPT;
        if (node.matches('script, style')) return NodeFilter.FILTER_REJECT;
        return node.matches('img, svg') ? NodeFilter.FILTER_ACCEPT : NodeFilter.FILTER_SKIP;
      });
      while (walker.nextNode()) {
        const node = walker.currentNode;
        const isText = node.nodeType === Node.TEXT_NODE;
        const size = isText ? node.data.replace(/\s+/g, '').length : 1;
        if (size > 0) parts.push({ node: node, isText: isText, start: total, size: size });
        total += size;
      }
      contentCache = { parts: parts, total: total };
      return contentCache;
    }

    function charIndexes(part) {
      if (!part.indexes) {
        part.indexes = [];
        for (let i = 0; i < part.node.length; i++) {
          if (!/\s/.test(part.node.data[i])) part.indexes.push(i);
        }
      }
      return part.indexes;
    }

    /** Page holding the given character of a part, or -1 if it is not displayed. */
    function pageOfChar(part, charNumber, box) {
      let rects;
      if (part.isText) {
        const index = charIndexes(part)[charNumber];
        const range = document.createRange();
        range.setStart(part.node, index);
        range.setEnd(part.node, index + 1);
        rects = range.getClientRects();
      } else {
        rects = part.node.getClientRects();
      }
      if (!rects.length) return -1;
      const w = vw();
      const scale = Math.max(0.1, box.width / w);
      return Math.floor(Math.max(0, (rects[0].left - box.left) / scale) / (w + PAGE_GAP));
    }

    /** Measures with the page flat: halfway through a 3D page turn, places on screen say nothing about pages. */
    function withFlatPages(measure) {
      const shown = getComputedStyle(pagesEl).transform;
      if (shown.indexOf('matrix3d') !== 0) return measure(pagesEl.getBoundingClientRect());
      pagesEl.style.transition = 'none';
      pagesEl.style.transform = 'none';
      const result = measure(pagesEl.getBoundingClientRect());
      pagesEl.style.transform = shown;
      void pagesEl.offsetWidth;
      return result;
    }

""".trimIndent()

private fun buildAnchorJs(): String = """
    /** First number in [0, count) that passes, or count. Numbers without a page are skipped. */
    function firstOnPage(count, page, pageOf) {
      let low = 0;
      let high = count;
      while (low < high) {
        const middle = (low + high) >> 1;
        let probe = middle;
        let found = -1;
        while (probe < high && (found = pageOf(probe)) < 0) probe++;
        if (probe === high || found >= page) high = middle; else low = probe + 1;
      }
      return low;
    }

    function firstCharOfPage(page) {
      const content = chapterContent();
      return withFlatPages(function(box) {
        const parts = content.parts;
        const index = firstOnPage(parts.length, page, function(i) { return pageOfChar(parts[i], parts[i].size - 1, box); });
        if (index === parts.length) return content.total;
        const part = parts[index];
        return part.start + firstOnPage(part.size, page, function(i) { return pageOfChar(part, i, box); });
      });
    }

    function anchoredPage() {
      const parts = chapterContent().parts;
      if (anchor < 0 || !parts.length) return Math.max(0, Math.min(totalPages - 1, currentPage));
      return withFlatPages(function(box) {
        let index = parts.findIndex(function(part) { return anchor < part.start + part.size; });
        if (index < 0) return totalPages - 1;
        let charNumber = Math.max(0, anchor - parts[index].start);
        for (; index < parts.length; index++, charNumber = 0) {
          for (; charNumber < parts[index].size; charNumber++) {
            const page = pageOfChar(parts[index], charNumber, box);
            if (page >= 0) return Math.min(totalPages - 1, page);
          }
        }
        return totalPages - 1;
      });
    }

    function openInitialPage() {
      if (initialPosition >= 0) {
        anchor = Math.round(initialPosition * chapterContent().total);
        currentPage = anchoredPage();
      } else {
        currentPage = resolveInitialPage(totalPages);
        anchor = firstCharOfPage(currentPage);
      }
    }

    function positionInChapter() {
      const total = chapterContent().total;
      return total > 0 && anchor > 0 ? Math.min(1, anchor / total) : 0;
    }
""".trimIndent()
