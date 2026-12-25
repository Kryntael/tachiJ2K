# ![app icon](./.github/readme-images/app-icon.png) TachiJ2K

![Status](https://img.shields.io/badge/status-alpha%20%2F%20beta%20pre--release-orange?style=flat-square) ![Version](https://img.shields.io/badge/version-1.8.2--beta.1-blue?style=flat-square)

**TachiJ2K** is a **personal-use** free and open source manga reader for Android 8.0 (API 26) and above. It is a personal fork of the original [TachiyomiJ2K](https://github.com/Jays2Kings/tachiyomiJ2K) (originally based on Tachiyomi, now continued as [Mihon](https://mihon.app)), customized with Komikku-inspired and other quality-of-life features that I like to use.

> **Alpha / Pre-release Notice:** This build is currently in active alpha/beta development and published as a **pre-release**. Always keep regular backups before updating.
>
> **Important Note:** This repository is maintained strictly for personal use. There is no official support channel, Discord server, or guarantee of compatibility with upstream forks. For general docs, extension info, or upstream projects, please visit [Mihon](https://mihon.app) or the original [TachiyomiJ2K](https://github.com/Jays2Kings/tachiyomiJ2K) repository.

![screenshots of app](./.github/readme-images/screens.gif)

## Features

Core TachiyomiJ2K / Mihon features:
* Online reading from a variety of sources (with `extensions-lib` 1.3–1.6 support)
* Local reading of downloaded content
* Configurable reader with multiple viewers, reading directions, and display options
* Tracker support: [MyAnimeList](https://myanimelist.net/), [AniList](https://anilist.co/), [Kitsu](https://kitsu.io/explore/anime), [Shikimori](https://shikimori.one), [MangaUpdates](https://www.mangaupdates.com/), [Bangumi](https://bgm.tv/), [Hikka](https://hikka.io/), [MangaBaka](https://mangabaka.dev/), Komga, Kavita, and Suwayomi
* Categories to organize your library (including dynamic categories)
* Manga details screens themed by manga covers
* Dual-page merging while reading on tablets/large screens
* Grouped updates in Recents and update notifications with manga covers
* Expanded one-handed toolbar and floating searchbar
* Staggered library grid and drag-and-drop sorting
* Stats page and Material You themes
* Local backups and automatic scheduled library updates
* Auto-install app updates and extension updates (Android 12+)
* Batch auto-source migration

Additional Komikku-inspired & personal improvements in this fork:
* **Google Play Books-style page-curl animation:** Realistic 3D curved paper curl with dynamic grab-point tilt, mirrored translucent back-of-page sheen, cylinder crest highlight, and dual ambient cast shadows for L2R, R2L, and vertical paged reading modes (*Reader Settings → Page turn animation*).
* **Revamped Glassmorphism UI with global toggle:** Modern frosted translucent surfaces, floating glass bottom navigation pill, glass side rail, frosted search card, rounded glass bottom sheets, overflow menu, dialogs, and reader overlay bars — toggleable app-wide under *Settings → Appearance → Glassmorphism UI*.
* **Classic icon restored + App icon switcher:** Original TachiyomiJ2K icon restored as default, with built-in switching between **Classic**, **Aurora Cyan**, **Sakura Crimson**, and **Obsidian Dark** under *Settings → Appearance → App icon*.
* **Resumable page downloads:** Interrupted image downloads keep their partial `.tmp` file and resume via HTTP `Range` headers instead of restarting from scratch (with automatic fallback if a server doesn't support partial content).
* **Configurable download cache refresh interval:** Choose how often the app re-scans downloaded storage (instead of a fixed 1-hour interval), under *Settings → Downloads*.
* **Enable / disable extension repos:** Toggle individual extension repositories on or off without deleting them, with clear visual state.
* **Auto 2-way tracker progress sync option:** Optional setting under *Settings → Tracking* to pull and sync reading progress from all logged trackers (not only enhanced trackers) during library updates and tracker refreshes.
* **Android native "App info" shortcut:** Quick access to the system App info page directly from *About*.
* **Signed releases:** All GitHub Releases are signed with a consistent personal keystore so future updates install cleanly in place.

## Building

1. Clone this repository and open it in Android Studio, or build via Gradle with JDK 21:
   ```bash
   ./gradlew assembleStandardRelease
   ```
2. Automated CI builds are configured in `.github/workflows/build_push.yml`.

## Important Information & Credits

* **Upstream projects:**
  * Original TachiyomiJ2K: https://github.com/Jays2Kings/tachiyomiJ2K
  * Mihon (continuation of Tachiyomi): https://mihon.app / https://github.com/mihonapp
* **Extensions & sources:** This app does not bundle any content or sources. Please refer to [Mihon's documentation](https://mihon.app/docs/faq/browse/extensions) for extension information.
* **Backups:** Always keep regular backups (*Settings → Backup and restore*) before updating between forks or custom builds.

## License

    Copyright 2015 Javier Tomás

    Licensed under the Apache License, Version 2.0 (the "License");
    you may not use this file except in compliance with the License.
    You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

    Unless required by applicable law or agreed to in writing, software
    distributed under the License is distributed on an "AS IS" BASIS,
    WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
    See the License for the specific language governing permissions and
    limitations under the License.

## Disclaimer

The developer of this application does not have any affiliation with the content providers available.
