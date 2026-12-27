# Third-party notices

Nova was created by S. M. Monowar Kayser. It uses the work below, which stays under its own licences. The Apache License 2.0 is included in the app and in this repository at [`app/src/main/assets/licenses/Apache-2.0.txt`](app/src/main/assets/licenses/Apache-2.0.txt).

## In the app

| Component | Licence |
|---|---|
| [Google Sans](https://github.com/googlefonts/googlesans), © 2025 The Google Sans Project Authors, cut down to Latin and Bangla | [SIL Open Font License 1.1](app/src/main/assets/licenses/GoogleSans-OFL.txt) |
| [Vosk](https://github.com/alphacep/vosk-api) speech recognition, by Alpha Cephei | Apache 2.0 |
| [vosk-model-small-en-us-0.15](https://alphacephei.com/vosk/models), © 2020 Alpha Cephei Inc | Apache 2.0 |
| [Java Native Access](https://github.com/java-native-access/jna) | Apache 2.0 (also offered under LGPL 2.1 or later) |
| [Anthropic Java SDK](https://github.com/anthropics/anthropic-sdk-java) | Apache 2.0 |
| [Kotlin](https://kotlinlang.org) and kotlinx libraries, by JetBrains | Apache 2.0 |
| [AndroidX and Jetpack Compose](https://developer.android.com/jetpack/androidx), by the Android Open Source Project | Apache 2.0 |

These bring in further libraries, among them OkHttp, Okio, Jackson, Guava and OpenTelemetry. Run `./gradlew :app:dependencies --configuration standardReleaseRuntimeClasspath` for the exact list and versions.

Nova's icons and sounds were made for Nova.

## Online services

| Service | Used for | Terms |
|---|---|---|
| [Open-Meteo](https://open-meteo.com) | Weather, city search | Data under CC BY 4.0. **The free service Nova uses is for non-commercial use only.** A commercial product needs an [Open-Meteo plan](https://open-meteo.com/en/pricing) or another source. |
| [Wikipedia](https://www.wikipedia.org) | Short facts | Text under CC BY-SA 4.0 |
| [Claude](https://www.anthropic.com), by Anthropic | Open questions, only with the user's own API key | Anthropic's terms and the user's own account |

Product names belong to their owners. Nova is not affiliated with or endorsed by any of them.
