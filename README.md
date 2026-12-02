# Shabeki

An Android app for music and books, with a warm paper-and-vinyl look.

## What it does

**Music**
- Plays files on the phone, FLAC from the Internet Archive, lossless internet radio and YouTube Music (unofficial)
- Synced lyrics from LRCLIB
- Playlists, equaliser, sleep timer, and backup to a JSON file

**Books**
- EPUB and plain-text books, imported from the phone or found on the Internet Archive
- Modern Essentials via Open Library: open editions read in-app, while preview-only titles link out to sample or borrow, or accept local EPUB, TXT, or audio files attached to the card
- Audiobooks
- Reader with pages that turn (or scrolling), justified text, bookmarks, search inside the book, and settings for paper, typeface, size, spacing and margins

## Build

Needs Android 8.0 or newer to run, and JDK 17 or newer plus the Android SDK (compile SDK 37) to build.

```
./gradlew :app:assembleDebug
```

On Windows use `gradlew.bat :app:assembleDebug`. The APK is written to `app/build/outputs/apk/debug/`.

GitHub also builds and tests every push (see the Actions tab). The APK attached to a run installs
as a separate app (ID ending in `.ci`), so it does not touch the library in your usual install.

## Release builds

Create `keystore.properties` in the project root (it is ignored by git):

```
storeFile=signing/release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Keep a safe copy of the key: updates only install over the app when signed with the same one.

## Phone backups

Android's cloud backup keeps the library, reading positions and settings. Downloaded music and
book files, including imported books, are left out because of its 25 MB limit. A direct
phone-to-phone transfer does carry the books.

## Licences

No licence has been chosen for the code yet. The bundled fonts (Newsreader, IBM Plex Sans, Space Mono, Noto Serif Bengali, and Hind Siliguri) are under the SIL Open Font License 1.1; see [app/src/main/assets/licenses](app/src/main/assets/licenses).
