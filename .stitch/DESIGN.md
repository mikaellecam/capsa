---
name: Capsa Monochrome
colors:
  surface: '#09090b'
  surface-dim: '#050506'
  surface-bright: '#1c1c20'
  surface-container-lowest: '#0c0c0e'
  surface-container-low: '#141416'
  surface-container: '#1c1c20'
  surface-container-high: '#242429'
  surface-container-highest: '#2e2e34'
  on-surface: '#fafafa'
  on-surface-variant: '#8a8a94'
  inverse-surface: '#fafafa'
  inverse-on-surface: '#09090b'
  outline: '#3f3f46'
  outline-variant: '#232328'
  surface-tint: '#ffffff'
  primary: '#ffffff'
  on-primary: '#09090b'
  primary-container: '#27272a'
  on-primary-container: '#fafafa'
  inverse-primary: '#09090b'
  secondary: '#d4d4d8'
  on-secondary: '#141416'
  secondary-container: '#1e1e22'
  on-secondary-container: '#e4e4e7'
  tertiary: '#a1a1aa'
  on-tertiary: '#09090b'
  tertiary-container: '#1c1c20'
  on-tertiary-container: '#d4d4d8'
  error: '#f87171'
  on-error: '#2b0909'
  error-container: '#3b1214'
  on-error-container: '#fca5a5'
  background: '#09090b'
  on-background: '#fafafa'
  surface-variant: '#1c1c20'
typography:
  display-lg:
    fontFamily: Inter
    fontSize: 32px
    fontWeight: '600'
    lineHeight: 38px
    letterSpacing: -0.03em
  headline-md:
    fontFamily: Inter
    fontSize: 20px
    fontWeight: '600'
    lineHeight: 26px
    letterSpacing: -0.02em
  title-sm:
    fontFamily: Inter
    fontSize: 14px
    fontWeight: '600'
    lineHeight: 20px
    letterSpacing: -0.01em
  body-base:
    fontFamily: Inter
    fontSize: 15px
    fontWeight: '400'
    lineHeight: 22px
    letterSpacing: '0'
  reader-serif:
    fontFamily: Literata
    fontSize: 17px
    fontWeight: '400'
    lineHeight: 28px
    letterSpacing: '0'
  label-caps:
    fontFamily: Inter
    fontSize: 11px
    fontWeight: '600'
    lineHeight: 14px
    letterSpacing: 0.08em
  meta-mono:
    fontFamily: JetBrains Mono
    fontSize: 11px
    fontWeight: '500'
    lineHeight: 16px
    letterSpacing: '0'
rounded:
  sm: 6px
  DEFAULT: 12px
  md: 12px
  lg: 16px
  xl: 20px
  full: 9999px
spacing:
  unit: 4px
  xs: 4px
  sm: 8px
  md: 16px
  lg: 24px
  xl: 32px
  gutter: 12px
  margin-mobile: 16px
---

# Design System: Capsa Monochrome
**Project ID:** 746196114653708795

## 1. Visual Theme & Atmosphere

Capsa is a native, local-first mobile reading sanctuary unifying Books (EPUB/PDF), Manga, and Webtoons. Its aesthetic is **ultra-minimal monochrome**: a quiet, zero-bloat obsidian canvas where book jackets, manga inkwork, and full-color webtoon art provide the only chromatic accents.

Surfaces rely on razor-thin hairline dividers, crisp tonal steps from near-AMOLED black to dark graphite, and subtle frosted overlays rather than drop shadows or decorative gradients. Every pixel respects the reader's attention—instant clarity, tactile restraint, and generous breathing room.

## 2. Color Palette & Roles

### Primary Foundation
- **Obsidian Void (`#09090B`)** — Root app background and primary canvas.
- **Deep Ink (`#050506`)** — Distraction-free canvas behind manga pages and webtoon strips.
- **Graphite Surface (`#141416`)** — Elevated cards, Continue Reading hero banner, bottom sheets, and navigation bars.
- **Charcoal Pill (`#1C1C20`)** — Inactive filter chips, compact buttons, and secondary surfaces.
- **Ash Elevated (`#242429`)** — Modals, popovers, and floating frosted capsules.

### Accent & Interactive (Linear / Zen-Style Theme Engine)
- **Pure Paper White (`#FFFFFF`)** — Default Pure Monochrome accent for primary CTAs, selected filter pills, active navigation indicators, progress fills, and top-tier reading heatmap cells.
- **User-Chosen 1–2 Color Subtle Accents (Optional):** On first launch or in Profile → Appearance, users can keep Pure Monochrome or pick 1–2 restrained accent/tint colors (or sync Android Material You). The global chrome remains monochrome; only progress bars, active indicators, subtle surface warmth/coolness, and the 5-step Reading Activity heatmap adapt to the chosen accent.
- **Silver Mist (`#D4D4D8`)** — Secondary interactive icons and active controls.
- **Hairline Steel (`#3F3F46`) & Subtle Rule (`#232328`)** — Crisp 1px structural borders separating cards, bars, and sheets.

### Typography & Text Hierarchy
- **Alabaster Ink (`#FAFAFA`)** — Primary headings, work titles, and active labels.
- **Muted Graphite (`#8A8A94`)** — Authors, chapter numbers, percentages, and inactive tabs.

### Functional States (Security Gate & Annotations Only)
- **Signal Emerald (`#4ADE80`)** — Pre-Import Security Gate `VERIFIED` clean status.
- **Caution Amber (`#FACC15`)** — Security Gate `SANITIZED` status (trackers/scripts stripped) and warm book highlights.
- **Alert Crimson (`#F87171`)** — Security Gate `REJECTED` / blocked threat alerts.

## 3. Typography Rules

- **Inter** powers all navigation, library metadata, and controls with tight negative tracking (`-0.02em` to `-0.03em`) on headings and crisp tabular numerals for chapter counts, percentages, and ratings.
- **Literata** serves the EPUB Book Reader with generous 1.65x line height for sustained long-form reading comfort.
- **JetBrains Mono** labels file formats (`EPUB`, `CBZ`, `PDF`) and Pre-Import Security Gate verification diagnostics.

## 4. Component Stylings

- **Buttons & Filter Chips:** Pill-shaped (`9999px`) for filter rows and primary actions; solid Pure Paper White fill with Obsidian Void text when active, Charcoal Pill fill with 1px Subtle Rule border when inactive.
- **Book & Media Cards:** Softly rounded (`12px`) cover frames with 2:3 aspect ratio, subtle hairline border, minimal corner format badge, and clean 2-line title + progress/rating footer. Cover artwork must always render **bright, vibrant, and true to original published colors** with zero dark dimming overlays so covers bring life to the monochrome chrome.
- **Navigation & Reader HUD:** Floating **liquid glass bottom pill capsule** (`backdrop-blur-2xl`, translucent glass surface, subtle refractive top specular rim highlight, soft floating shadow) with 4 tabs: **Library**, **Discover**, **Rankings**, and **Profile** (which houses reading stats & Settings). Reader HUD bars remain compact and auto-hide cleanly during reading; minimum `48dp` Android touch targets.
- **Security Gate Banners:** High-contrast rounded (`16px`) status cards on Graphite Surface with semantic status icon badge, bold one-line verdict, and concise expandable technical summary.

## 5. Layout Principles

- **Mobile-First Android (Material 3):** 4px spacing rhythm, `16px` outer screen margins, `12px` grid gutters, 2- or 3-column responsive cover grids.
- **Content Over Chrome:** Maximize vertical space for cover art and reading canvases; keep toolbars compact and collapsible.
