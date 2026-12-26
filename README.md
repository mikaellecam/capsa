# Capsa

A native Android reader for books, manga and webtoons. It keeps your library on your device and is free software.

> **Status:** heading towards v0.1. There is no stable release yet, only staging builds from `main`.

## Features

- **Books (EPUB, PDF):** paginated EPUB reading with themes, custom fonts, highlights, notes, offline dictionaries and translation. PDFs open in a page viewer with zoom.
- **Manga (CBZ):** right-to-left or left-to-right pages, double-page spreads, zoom and margin cropping.
- **Series:** a folder of volumes or chapters becomes one title. A single file holding several volumes is split automatically, or by hand.
- **Webtoons (CBZ):** continuous vertical scrolling with auto-scroll, including very tall strips.
- **Library:** nested collections, drag-and-drop organization, ratings, ranked lists and reading stats.
- **Import checks:** each imported file is checked for disguised formats and unsafe archives. Scripts and trackers in EPUBs are stripped when displayed, and your original file is left as it was.

See the [roadmap](ROADMAP.md) for what's next and the [specification](SPEC.md) for the design.

## Install

Capsa needs Android 8.0 or later.

Staging builds are on the [releases page](https://github.com/mikaellecam/capsa/releases). To get updates automatically, add the repository to [Obtainium](https://github.com/ImranR98/Obtainium):

1. **App source URL:** `https://github.com/mikaellecam/capsa`
2. **Include prereleases:** on
3. **Filter APKs by regular expression:** `capsa-staging-.*\.apk$`

Staging installs as a separate app, **Capsa Staging**, so it can sit alongside a future stable release.

## Privacy

Capsa has no ads, analytics or account, and it ships without scrapers or preconfigured pirate sources. Reading imported files works offline.

It connects to third-party services for the features that need them: searching book and manga catalogs in Discover, browsing Project Gutenberg or a server you add (`http://` is allowed only for a server on your own network), downloading fonts and dictionaries, and translating selected text. Translation looks up single words in your downloaded bilingual dictionaries first. Anything else is sent to public translation services, including Google Translate, and Capsa asks before the first time.

## Build

You need JDK 17 and the Android SDK (API 36).

```bash
./gradlew :app:assembleDebug
```

The APK is written to `app/build/outputs/apk/debug/`. Run `./gradlew detekt` before submitting changes. Release signing and publishing are covered in the [release guide](docs/release-and-ota-setup.md).

## License

Capsa is free software: you can redistribute it and/or modify it under the terms of the GNU General Public License as published by the Free Software Foundation, either version 3 of the License, or (at your option) any later version. See [LICENSE](LICENSE).

SPDX-License-Identifier: `GPL-3.0-or-later`
