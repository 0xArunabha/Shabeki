<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/shabeki-hero-dark.svg" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/shabeki-hero-light.svg" />
  <img alt="Shabeki — Music and books for Android with a warm stoneware and vinyl design" src="docs/assets/shabeki-hero-light.svg" width="100%" />
</picture>

<br />

<p>
  <a href="https://github.com/0xArunabha/Shabeki/releases/latest">
    <img src="https://img.shields.io/github/v/release/0xArunabha/Shabeki?style=flat-square&label=release&color=A43C21&labelColor=23201C" alt="Latest Release" />
  </a>
  <a href="https://github.com/0xArunabha/Shabeki/actions/workflows/build.yml">
    <img src="https://github.com/0xArunabha/Shabeki/actions/workflows/build.yml/badge.svg" alt="Build and Unit Tests" />
  </a>
  <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-A43C21?style=flat-square&labelColor=23201C" alt="Android 8.0+" />
  <img src="https://img.shields.io/badge/Kotlin-Jetpack%20Compose-353325?style=flat-square&labelColor=F3EEDF" alt="Kotlin and Jetpack Compose" />
  <img src="https://img.shields.io/badge/Engine-Media3-635F4F?style=flat-square&labelColor=F3EEDF" alt="Media3 Playback" />
</p>

<p>
  <strong>An Android app for unhurried listening and reading, built in warm ceramic paper, matte vinyl, and clean typography.</strong>
</p>

<p>
  <a href="#download">Download</a> ·
  <a href="#listening-room">Listening room</a> ·
  <a href="#reading-room">Reading room</a> ·
  <a href="#design--palette">Design &amp; palette</a> ·
  <a href="#build-from-source">Build</a>
</p>

</div>

<br />

<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/shabeki-showcase-dark.svg" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/shabeki-showcase-light.svg" />
  <img alt="Shabeki decks, focus poster lyrics, EPUB reader, and analog sound chain" src="docs/assets/shabeki-showcase-light.svg" width="100%" />
</picture>

</div>

<br />

## Download

Get signed release APKs directly from **[GitHub Releases](https://github.com/0xArunabha/Shabeki/releases/latest)**.

> Debug APKs from GitHub Actions use an application ID ending in `.ci`, so you can install test builds alongside your regular release install without touching your library or reading progress.

<br />

<div align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/shabeki-divider-dark.svg" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/shabeki-divider-light.svg" />
  <img alt="" src="docs/assets/shabeki-divider-light.svg" width="100%" />
</picture>
</div>

<br />

## Listening room

Three ways to stay with a record from the top **Now playing** switcher, paired with offline-capable sources and warm DSP controls.

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Three Now playing decks</h3>
      <ul>
        <li><strong>Cover</strong> — Framing jacket art with peeking vinyl edge and inline synced lyrics.</li>
        <li><strong>Turntable</strong> — Matte vinyl platter with rotary groove scrubbing, speed presets, and <em>Play in halves</em> listening mode.</li>
        <li><strong>Lyrics</strong> — Full-bleed curved artwork hero, swipe-to-skip cover gestures, double-tap play/pause, optical S-curve progress seam, word-by-word emphasis, and on-device romanization.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Sources &amp; library</h3>
      <ul>
        <li>Play audio stored on your phone by <strong>Songs</strong>, <strong>Albums</strong>, <strong>Artists</strong>, <strong>Folders</strong>, <strong>Playlists</strong>, and <strong>Saved</strong>.</li>
        <li>Stream lossless FLAC editions from the <strong>Internet Archive</strong>, curated lossless internet radio, and <strong>YouTube Music</strong> (unofficial) with offline caching.</li>
        <li>Track your listening with <strong>History</strong>, <strong>Monthly summary</strong>, shareable cards, sleep timer, and full JSON library backup/restore.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Lyrics studio</h3>
      <ul>
        <li>Automatic synced lyrics lookup via <strong>LRCLIB</strong> plus embedded tag parsing.</li>
        <li>Built-in DSP timing alignment (auto-sync), timing offset nudge, and raw lyrics editor.</li>
        <li>On-device transliteration captions with conversational phonetic mapping for <strong>Devanagari &amp; Bengali</strong> (API 26+), plus Android ICU transliteration on API 29+ for <strong>Japanese, Korean, Arabic, Cyrillic</strong>, and other scripts.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Sound &amp; hardware DSP</h3>
      <ul>
        <li>Custom equaliser with presets alongside analog-inspired <strong>Warm tube</strong> saturation and <strong>Vinyl crackle</strong>.</li>
        <li>Headphone crossfeed, mono bass preservation, subtle spatial rotation, independent speed and pitch controls, and ReplayGain normalisation.</li>
        <li><strong>Direct USB</strong> DAC passthrough and 46-bar harmonic waveform scrubber.</li>
      </ul>
    </td>
  </tr>
</table>

<br />

## Reading room

A quiet bookshop and desk inside the same workspace, designed around paper ink contrast and long reading sessions.

| Area | What is included |
|---|---|
| **Book sources** | Import local **EPUB** and **TXT** files, discover free classics from the **Internet Archive**, and browse **Modern Essentials** via **Open Library** (open editions read directly in-app; preview-only editions link to borrow/sample or accept local EPUB, TXT, or audio attachments). |
| **Page &amp; ink reader** | Choose horizontal page-turning or continuous vertical scroll, **Paper**, **Sepia**, or **Night Ink** surfaces, justified text, custom size, line spacing, and margins. |
| **Annotations & flow** | Bookmarks, text highlights, inside-the-book search, reading goals, and daily reading history. |
| **Audiobooks** | Dedicated audiobook deck with chapter progress, sleep timer, playback speed, and read-aloud accompaniment. |

<br />

## Design & palette

Built on Shabeki's ceramic stoneware design system (see [DESIGN.md](DESIGN.md)):

| Token | Daylight Stone | Kiln Charcoal | Role |
|---|---|---|---|
| **Surface** | `#FEF9F0` | `#171513` | Warm matte paper & kiln dark chassis |
| **Container** | `#F3EEDF` | `#23201C` | Record cards, controls & panels |
| **Accent** | `#A43C21` | `#D86747` | Lacquer terracotta seal & primary state |
| **Ink** | `#353325` | `#EAE3D6` | Editorial copy & serif titles |
| **Hairline** | `#B7B29F` | `#3A342C` | Mineral `1dp` dividers & milled card borders |

Bundled typefaces: **Newsreader** (editorial titles & books), **IBM Plex Sans** (UI & body), **Space Mono** (catalog metadata & timecodes), **Noto Serif Bengali**, and **Hind Siliguri**.

<br />

<div align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/shabeki-divider-dark.svg" />
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/shabeki-divider-light.svg" />
  <img alt="" src="docs/assets/shabeki-divider-light.svg" width="100%" />
</picture>
</div>

<br />

## Build from source

<details>
<summary><strong>Requirements &amp; build commands</strong> (Android 8.0+ / SDK 26+, JDK 17+, compile SDK 37)</summary>

<br />

```bash
./gradlew :app:assembleDebug
```

On Windows PowerShell or Command Prompt:

```powershell
.\gradlew.bat :app:assembleDebug
```

- Output APK: `app/build/outputs/apk/debug/`
- Unit tests: `.\gradlew.bat :app:testDebugUnitTest`
- Every push runs unit tests and debug APK assembly via [GitHub Actions](.github/workflows/build.yml).

</details>

<details>
<summary><strong>Release signing &amp; phone backups</strong></summary>

<br />

#### Release builds

Create `keystore.properties` in the project root (ignored by git):

```properties
storeFile=signing/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Keep a safe copy of your keystore. Android updates only install over an existing build when signed with the same key.

#### Phone backups

Android's cloud backup preserves your library metadata, reading positions, and preferences. Downloaded music and book files (including imported EPUBs) are excluded due to Android's 25 MB cloud limit, though direct cable/phone-to-phone transfers carry those files across.

</details>

<br />

## Licences

The application source code is licensed under the **Apache License 2.0**; see [LICENSE](LICENSE) and [NOTICE](NOTICE). Third-party libraries and assets are listed in [THIRD-PARTY-NOTICES.md](THIRD-PARTY-NOTICES.md).

The bundled fonts (**Newsreader**, **IBM Plex Sans**, **Space Mono**, **Noto Serif Bengali**, and **Hind Siliguri**) are licensed under the **SIL Open Font License 1.1**; full texts are included in [app/src/main/assets/licenses](app/src/main/assets/licenses).
