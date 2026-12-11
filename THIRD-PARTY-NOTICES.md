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

## Data

- **MIT KEMAR head-related transfer function measurements**, the "compact" set. Bill Gardner and Keith Martin, MIT Media Laboratory, 1994 ("HRTF Measurements of a KEMAR Dummy-Head Microphone"). Source: <https://sound.media.mit.edu/resources/KEMAR/> (`compact.zip`, 231,461 bytes). Terms, from the data set's README: "This data is Copyright 1994 by the MIT Media Laboratory. It is provided free with no restrictions on use, provided the authors are cited when the data is used in any research or commercial application." The measurements are not bundled. `tools/hrtf/make_hrtf_tables.py` derives a few hundred short filter taps from them (equalised against the diffuse field, smoothed, minimum phase plus the measured interaural delay), and those taps are baked into `app/src/main/java/com/shabeki/player/audio/dsp/HrtfTables.kt` for the headphone render of 3D Surround. The credit also appears in the app under Settings, About Shabeki, Sound data, and the text is in [app/src/main/assets/licenses/MIT-KEMAR-HRTF.txt](app/src/main/assets/licenses/MIT-KEMAR-HRTF.txt).

## Policy for new dependencies and data

- Do not add GPL or AGPL code or libraries to this project. They would require the combined app to be released under the GPL.
- LGPL libraries (for example libusb) need a separate review before they are linked.
- Datasets are licensed separately from code. When one is added (for example an HRTF set such as MIT KEMAR), record its source, licence and required attribution here.
- Do not copy code, assets or data from other apps whose licence is incompatible with Apache-2.0.
