# Third-party notices

| Component | Where | License |
|---|---|---|
| Google Sans Flex (subset to Latin) | `app/src/main/res/font/google_sans_flex.ttf` | SIL Open Font License 1.1 — [`licenses/GoogleSansFlex-OFL.txt`](licenses/GoogleSansFlex-OFL.txt) |
| Material Symbols Rounded (instanced, subset to the icons used) | `app/src/main/res/font/material_symbols_rounded.ttf` | Apache License 2.0 — [`licenses/MaterialSymbols-LICENSE.txt`](licenses/MaterialSymbols-LICENSE.txt) |
| AndroidX / Jetpack Compose, Kotlin | Gradle dependencies | Apache License 2.0 |
| Material Components for Android (colour utilities: palettes from a seed colour) | Gradle dependency | Apache License 2.0 |
| Gradle wrapper | `gradle/`, `gradlew*` | Apache License 2.0 |

Data and APIs (not bundled): Open-Meteo (CC BY 4.0 data), LRCLIB lyrics, Google services.

The Google Home client (`GoogleHome.kt`) is shared with [desk_sidecar](https://github.com/ciabattarichri/desk_sidecar):
an independent Kotlin implementation of the private Google Home app API as documented by Core Devices'
Pebble Google Home plugin (<https://github.com/coredevices/pebble-apps/tree/main/googlehome>).

Home Assistant is reached through its documented REST API. The Alexa client (`Alexa.kt`) is an independent
implementation following the approach of Home Assistant's alexa_media_player
(<https://github.com/alandtse/alexa_media_player>): Amazon sign-in in a WebView, then the Alexa web app's
endpoints. No code from those projects is included.
