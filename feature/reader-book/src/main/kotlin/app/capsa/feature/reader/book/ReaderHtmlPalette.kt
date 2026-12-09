package app.capsa.feature.reader.book

import app.capsa.core.designsystem.fonts.CapsaFontIds
import app.capsa.core.designsystem.fonts.FontCategory
import app.capsa.core.designsystem.fonts.InstalledFont
import app.capsa.core.model.BookReaderTheme
import app.capsa.feature.reader.book.components.applyWarmthToHex
import app.capsa.feature.reader.book.components.buildNightModeImageFilterCss

internal data class ReaderHtmlPalette(
    val backgroundHex: String,
    val overviewBgHex: String,
    val textHex: String,
    val headingHex: String,
    val mutedHex: String,
    val borderHex: String,
    val codeBgHex: String,
    val dictUnderlineHex: String,
    val highlightBgCss: String,
    val highlightBorderCss: String,
)

internal fun resolveReaderCssFontFamily(
    fontFamily: String,
    installedFont: InstalledFont? = null,
): String {
    if (installedFont != null) {
        val safeName = installedFont.displayName.replace("'", "")
        val fallback = when (installedFont.category) {
            FontCategory.SERIF -> "Georgia, 'Noto Serif', serif"
            FontCategory.MONO -> "'Roboto Mono', monospace"
            FontCategory.SANS, FontCategory.CASUAL -> "-apple-system, Roboto, sans-serif"
        }
        return "'$safeName', $fallback"
    }
    return when (CapsaFontIds.normalizeId(fontFamily)) {
        CapsaFontIds.SYSTEM_SERIF, "literata" -> "'Literata', Georgia, 'Noto Serif', 'Times New Roman', serif"
        CapsaFontIds.SYSTEM_SANS, "inter" -> "'Inter', -apple-system, Roboto, sans-serif"
        CapsaFontIds.SYSTEM_MONO, "jetbrains-mono" -> "'JetBrains Mono', 'Roboto Mono', monospace"
        else -> "Georgia, 'Noto Serif', serif"
    }
}

internal fun readerHtmlPalette(
    theme: BookReaderTheme,
    nightModeWarmth: Float = 0f,
): ReaderHtmlPalette {
    val base = when (theme) {
        BookReaderTheme.LIGHT -> ReaderHtmlPalette(
            backgroundHex = "#FAFAFB",
            overviewBgHex = "#E4E4EA",
            textHex = "#18181B",
            headingHex = "#09090B",
            mutedHex = "#6B6B76",
            borderHex = "#D4D4D8",
            codeBgHex = "#EEEEF2",
            dictUnderlineHex = "#71717A",
            highlightBgCss = "rgba(212, 175, 106, 0.26)",
            highlightBorderCss = "rgba(180, 130, 40, 0.55)",
        )
        BookReaderTheme.SEPIA -> ReaderHtmlPalette(
            backgroundHex = "#F4ECD8",
            overviewBgHex = "#DFD3B9",
            textHex = "#3B2F23",
            headingHex = "#241B12",
            mutedHex = "#7A6855",
            borderHex = "#D7C8AC",
            codeBgHex = "#E9DEC4",
            dictUnderlineHex = "#8B6F4E",
            highlightBgCss = "rgba(196, 145, 58, 0.24)",
            highlightBorderCss = "rgba(154, 104, 28, 0.52)",
        )
        BookReaderTheme.DARK -> ReaderHtmlPalette(
            backgroundHex = "#09090B",
            overviewBgHex = "#1B1C22",
            textHex = "#E5E2E1",
            headingHex = "#FAFAFA",
            mutedHex = "#8A8A94",
            borderHex = "#3F3F46",
            codeBgHex = "#1C1C20",
            dictUnderlineHex = "#71717A",
            highlightBgCss = "rgba(250, 204, 21, 0.14)",
            highlightBorderCss = "rgba(250, 204, 21, 0.45)",
        )
        BookReaderTheme.AMOLED -> ReaderHtmlPalette(
            backgroundHex = "#000000",
            overviewBgHex = "#16171B",
            textHex = "#E5E2E1",
            headingHex = "#FFFFFF",
            mutedHex = "#8A8A94",
            borderHex = "#2E2E34",
            codeBgHex = "#141416",
            dictUnderlineHex = "#71717A",
            highlightBgCss = "rgba(250, 204, 21, 0.16)",
            highlightBorderCss = "rgba(250, 204, 21, 0.50)",
        )
    }
    if (nightModeWarmth <= 0.001f) return base
    return base.copy(
        backgroundHex = applyWarmthToHex(base.backgroundHex, nightModeWarmth),
        overviewBgHex = applyWarmthToHex(base.overviewBgHex, nightModeWarmth),
        textHex = applyWarmthToHex(base.textHex, nightModeWarmth),
        headingHex = applyWarmthToHex(base.headingHex, nightModeWarmth),
        mutedHex = applyWarmthToHex(base.mutedHex, nightModeWarmth),
        borderHex = applyWarmthToHex(base.borderHex, nightModeWarmth),
        codeBgHex = applyWarmthToHex(base.codeBgHex, nightModeWarmth),
        dictUnderlineHex = applyWarmthToHex(base.dictUnderlineHex, nightModeWarmth),
    )
}

internal fun buildReaderCss(
    palette: ReaderHtmlPalette,
    cssFontFamily: String,
    safeFontSize: Float,
    safeLineHeight: Float,
    safeMargin: Int,
    nightModeWarmth: Float = 0f,
): String = buildString {
    appendLine(
        buildReaderLayoutCss(
            palette = palette,
            cssFontFamily = cssFontFamily,
            safeFontSize = safeFontSize,
            safeLineHeight = safeLineHeight,
            safeMargin = safeMargin,
            nightImgFilterCss = buildNightModeImageFilterCss(nightModeWarmth),
        ),
    )
    appendLine(buildReaderOverviewCss())
    appendLine(buildReaderTypographyCss())
    append(buildReaderHighlightCss())
}

private fun buildReaderLayoutCss(
    palette: ReaderHtmlPalette,
    cssFontFamily: String,
    safeFontSize: Float,
    safeLineHeight: Float,
    safeMargin: Int,
    nightImgFilterCss: String,
): String = """
    :root {
      --bg: ${palette.backgroundHex};
      --overview-bg: ${palette.overviewBgHex};
      --text: ${palette.textHex};
      --heading: ${palette.headingHex};
      --muted: ${palette.mutedHex};
      --border: ${palette.borderHex};
      --code-bg: ${palette.codeBgHex};
      --dict-underline: ${palette.dictUnderlineHex};
      --highlight-bg: ${palette.highlightBgCss};
      --highlight-border: ${palette.highlightBorderCss};
      --night-img-filter: $nightImgFilterCss;
      --font-family: $cssFontFamily;
      --font-size: ${safeFontSize}px;
      --line-height: $safeLineHeight;
      --margin-x: ${safeMargin}px;
      --page-w: 100vw;
      --page-h: 100vh;
      --page-gap: 40px;
      --pad-top: 56px;
      --pad-bottom: 48px;
    }
    * {
      box-sizing: border-box;
      -webkit-tap-highlight-color: transparent;
    }
    html, body {
      margin: 0;
      padding: 0;
      width: 100%;
      height: 100%;
      overflow: hidden !important;
      overscroll-behavior: none;
      touch-action: none;
      background-color: var(--bg);
      color: var(--text);
      font-family: var(--font-family);
      font-size: var(--font-size);
      line-height: var(--line-height);
      -webkit-text-size-adjust: none !important;
      text-size-adjust: none !important;
      -webkit-font-smoothing: antialiased;
      text-rendering: optimizeLegibility;
      user-select: text;
      -webkit-user-select: text;
      -webkit-touch-callout: none;
    }
    ::selection {
      background: var(--highlight-bg);
    }
    #capsa-viewport {
      position: fixed;
      inset: 0;
      width: var(--page-w);
      height: var(--page-h);
      overflow: hidden;
      background-color: var(--bg);
      transform-origin: center center;
      will-change: transform;
    }
    #capsa-pages {
      position: absolute;
      top: 0;
      left: 0;
      width: var(--page-w);
      height: var(--page-h);
      box-sizing: border-box;
      padding: var(--pad-top) var(--margin-x) var(--pad-bottom) var(--margin-x);
      column-width: calc(var(--page-w) - (var(--margin-x) * 2));
      -webkit-column-width: calc(var(--page-w) - (var(--margin-x) * 2));
      column-gap: calc((var(--margin-x) * 2) + var(--page-gap));
      -webkit-column-gap: calc((var(--margin-x) * 2) + var(--page-gap));
      column-fill: auto;
      -webkit-column-fill: auto;
      -webkit-text-size-adjust: none !important;
      text-size-adjust: none !important;
      will-change: transform, opacity;
      z-index: 1;
      word-wrap: break-word;
      overflow-wrap: break-word;
    }
    #capsa-pages * {
      max-width: 100% !important;
    }
""".trimIndent()

private fun buildReaderOverviewCss(): String = """
    html.hud-overview, body.hud-overview {
      background-color: var(--overview-bg);
    }
    body.hud-overview #capsa-viewport {
      overflow: visible;
      background-color: transparent;
      transform: translate3d(0, -24px, 0) scale(0.66);
    }
    #capsa-cards-track {
      position: absolute;
      inset: 0;
      pointer-events: none;
      opacity: 1;
      z-index: 0;
      will-change: transform;
    }
    .capsa-page-card {
      position: absolute;
      top: 0;
      height: var(--page-h);
      background-color: var(--bg);
      overflow: hidden;
      z-index: 0;
      display: none;
    }
    body.hud-overview .capsa-page-card {
      border-radius: 14px;
      box-shadow: 0 12px 34px rgba(0, 0, 0, 0.42), 0 0 0 1px rgba(128, 128, 140, 0.12);
    }
    .capsa-neighbor-strip {
      position: absolute;
      top: 0;
      height: var(--page-h);
      overflow: hidden;
      display: none;
      pointer-events: none;
      user-select: none;
      -webkit-user-select: none;
      z-index: 1;
    }
    .capsa-peek-columns {
      position: absolute;
      top: 0;
      left: 0;
      width: var(--page-w);
      height: var(--page-h);
      box-sizing: border-box;
      padding: var(--pad-top) var(--margin-x) var(--pad-bottom) var(--margin-x);
      column-width: calc(var(--page-w) - (var(--margin-x) * 2));
      -webkit-column-width: calc(var(--page-w) - (var(--margin-x) * 2));
      column-gap: calc((var(--margin-x) * 2) + var(--page-gap));
      -webkit-column-gap: calc((var(--margin-x) * 2) + var(--page-gap));
      column-fill: auto;
      -webkit-column-fill: auto;
      -webkit-text-size-adjust: none !important;
      text-size-adjust: none !important;
      word-wrap: break-word;
      overflow-wrap: break-word;
    }
    .capsa-peek-columns * {
      max-width: 100% !important;
    }
    .capsa-peek-end {
      display: inline-block;
      width: 1px;
      height: 1px;
      overflow: hidden;
    }
    #capsa-turn-shadow {
      position: fixed;
      inset: 0;
      pointer-events: none;
      opacity: 0;
      z-index: 3;
      transition: opacity 180ms ease;
    }
""".trimIndent()

private fun buildReaderTypographyCss(): String = """
    h1, h2, h3, h4 {
      color: var(--heading);
      line-height: 1.28;
      margin-top: 0.9em;
      margin-bottom: 0.55em;
      font-weight: 600;
      break-after: avoid;
      page-break-after: avoid;
    }
    p {
      margin: 0 0 0.95em 0;
      text-align: justify;
      hyphens: auto;
      -webkit-hyphens: auto;
      orphans: 2;
      widows: 2;
    }
    blockquote {
      margin: 0.9em 0;
      padding: 0.15em 0 0.15em 0.9em;
      border-left: 2px solid var(--border);
      color: var(--muted);
      font-style: italic;
      break-inside: avoid;
    }
    img, svg, figure {
      max-width: 100% !important;
      max-height: calc(var(--page-h) - var(--pad-top) - var(--pad-bottom) - 24px) !important;
      width: auto !important;
      height: auto !important;
      object-fit: contain;
      display: block;
      margin: 0.7em auto;
      border-radius: 6px;
      break-inside: avoid;
      page-break-inside: avoid;
      user-select: none;
      -webkit-user-select: none;
      filter: var(--night-img-filter);
    }
    #capsa-pages.image-chapter > div,
    #capsa-pages.image-chapter > p,
    #capsa-pages.image-chapter > figure,
    #capsa-pages.image-chapter > svg,
    .capsa-peek-columns.image-chapter > div,
    .capsa-peek-columns.image-chapter > p,
    .capsa-peek-columns.image-chapter > figure,
    .capsa-peek-columns.image-chapter > svg {
      height: calc(var(--page-h) - var(--pad-top) - var(--pad-bottom) - 16px);
      width: 100%;
      margin: 0;
      padding: 0;
      display: flex;
      align-items: center;
      justify-content: center;
      break-inside: avoid;
      page-break-inside: avoid;
      user-select: none;
      -webkit-user-select: none;
    }
    #capsa-pages.image-chapter img,
    #capsa-pages.image-chapter svg,
    .capsa-peek-columns.image-chapter img,
    .capsa-peek-columns.image-chapter svg {
      max-width: 100% !important;
      max-height: calc(var(--page-h) - var(--pad-top) - var(--pad-bottom) - 16px) !important;
      width: auto !important;
      height: auto !important;
      object-fit: contain;
      margin: 0 auto;
    }
    hr {
      border: none;
      border-top: 1px solid var(--border);
      margin: 1.2em 0;
    }
    code, pre {
      font-family: monospace;
      font-size: 0.86em;
      background: var(--code-bg);
      padding: 1px 5px;
      border-radius: 4px;
      white-space: pre-wrap;
    }
    a {
      color: var(--heading);
      text-decoration: underline;
      text-decoration-color: var(--border);
      text-underline-offset: 4px;
    }
    a.dict-word {
      color: var(--heading);
      font-weight: 500;
      text-decoration: underline;
      text-decoration-color: var(--dict-underline);
      text-underline-offset: 4px;
    }
""".trimIndent()

private fun buildReaderHighlightCss(): String = """
    .annotation-amber {
      background-color: var(--highlight-bg);
      border-bottom: 1px solid var(--highlight-border);
      border-radius: 2px;
      padding: 1px 0;
    }
    .annotation-sage {
      background-color: rgba(127, 166, 142, 0.24);
      border-bottom: 1px solid rgba(127, 166, 142, 0.6);
      border-radius: 2px;
      padding: 1px 0;
    }
    .annotation-indigo {
      background-color: rgba(129, 140, 248, 0.22);
      border-bottom: 1px solid rgba(129, 140, 248, 0.58);
      border-radius: 2px;
      padding: 1px 0;
    }
    .annotation-crimson {
      background-color: rgba(224, 108, 98, 0.22);
      border-bottom: 1px solid rgba(224, 108, 98, 0.58);
      border-radius: 2px;
      padding: 1px 0;
    }
    .has-note {
      border-bottom-style: dotted;
      border-bottom-width: 2px;
    }
    #capsa-end {
      display: inline-block;
      width: 1px;
      height: 1px;
      overflow: hidden;
    }
""".trimIndent()
