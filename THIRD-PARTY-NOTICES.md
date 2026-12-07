# Third-party notices

Shabeki's own source code is licensed under the Apache License 2.0 (see [LICENSE](LICENSE)). It uses the third-party components below, each under its own licence. This list covers the dependencies declared in `gradle/libs.versions.toml` and the bundled fonts.

## Libraries (Apache License 2.0)

- AndroidX: Core, Lifecycle, Activity, Room, DataStore, Palette
- Jetpack Compose (UI, Material 3, Material Icons Extended)
- Media3 (ExoPlayer, Session, Common, OkHttp data source)
- Coil
- OkHttp (Square)
- kotlinx.coroutines (JetBrains)

## Fonts (SIL Open Font License 1.1)

Newsreader, IBM Plex Sans, Space Mono, Noto Serif Bengali and Hind Siliguri. Full texts are in [app/src/main/assets/licenses](app/src/main/assets/licenses).

## Policy for new dependencies and data

- Do not add GPL or AGPL code or libraries to this project. They would require the combined app to be released under the GPL.
- LGPL libraries (for example libusb) need a separate review before they are linked.
- Datasets are licensed separately from code. When one is added (for example an HRTF set such as MIT KEMAR), record its source, licence and required attribution here.
- Do not copy code, assets or data from other apps whose licence is incompatible with Apache-2.0.
