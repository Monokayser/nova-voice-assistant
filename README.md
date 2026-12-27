<div align="center">

<img src="docs/images/icon.svg" alt="" width="96">

# Nova

**A voice assistant for Android that understands English and Bangla, and keeps working offline.**

[![CI](https://github.com/Monokayser/nova-voice-assistant/actions/workflows/ci.yml/badge.svg)](https://github.com/Monokayser/nova-voice-assistant/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/Monokayser/nova-voice-assistant?label=release&color=000000)](https://github.com/Monokayser/nova-voice-assistant/releases/latest)
![Android 8+](https://img.shields.io/badge/Android-8%2B-000000)
![English and Bangla](https://img.shields.io/badge/languages-English%20%7C%20%E0%A6%AC%E0%A6%BE%E0%A6%82%E0%A6%B2%E0%A6%BE-000000)

Created by **S. M. Monowar Kayser**

[**Download**](https://monokayser.github.io/nova-voice-assistant/) · [Install](docs/INSTALL.md) · [Privacy](PRIVACY.md) · [Architecture](docs/ARCHITECTURE.md) · [Changelog](CHANGELOG.md)

<img src="docs/images/overview.png" alt="Nova's screens: home, listening, an answer, settings, and the strip of light over another app" width="900">

</div>

## What it does

| Ask for | For example |
|---|---|
| Calls and messages | "Call Mum" · "Text Rahim I'm on my way" · "Send a WhatsApp message to Sara" |
| Time | "Set an alarm for 6:30 every weekday" · "Remind me to pay rent tomorrow at 9" |
| The phone | "Turn on the torch" · "Volume 40" · "Silent mode" · "Open the camera" |
| Media and places | "Open YouTube and play lofi" · "Play lofi on Spotify" · "Pause Spotify" · "Next song" · "Take me to the airport" |
| Answers | "Will it rain tomorrow?" · "Who was Begum Rokeya?" · "What's on my calendar?" |
| Notes and routines | "Take a note" · "Good night", which can run several commands at once |

The same commands work in Bangla: "সকাল ৭টায় অ্যালার্ম দাও".

## Why Nova

- **Works offline.** English recognition is built in, so alarms, calls, notes and phone controls need no connection. [What works offline](docs/INSTALL.md#what-works-without-internet)
- **Private by design.** No account, adverts or analytics. Its name is recognised on the phone.
- **Hands-free.** Say "Nova, what time is it" from across the room, even with the screen off. You choose whether to switch this on.
- **Stays out of the way.** Over other apps, Nova is a strip of smoked glass with light in it, along the bottom edge.
- **Careful.** It asks before it sends a text, and private commands wait until the phone is unlocked.
- **Usable by everyone.** Every control has a spoken label and a full-size touch area, and layouts adapt to large text, dark mode and phones held sideways.
- **Smarter if you want.** Add your own Claude API key for open questions. It is optional.

## Install

One file works on Android 8 and every later version.

1. On your phone, open the [download page](https://monokayser.github.io/nova-voice-assistant/) and tap **Download Nova**.
2. Open the file and tap **Install**. If Android asks first, switch on **Allow from this source**.
3. Open Nova, allow the microphone and tap the round button.

The **full** edition adds screen control and reading notifications aloud, and is installed from a computer. The [installation guide](docs/INSTALL.md) covers both, and what to do if a phone refuses.

## Build

You need JDK 21 and the Android SDK (platform 37.1). Set `sdk.dir` in `local.properties` or `ANDROID_HOME`, then:

```bash
./gradlew :core:test :app:testFullDebugUnitTest                       # tests and screenshots
./gradlew :app:testStandardDebugUnitTest --tests '*StandardTest'      # what the standard edition leaves out
./gradlew :app:assembleStandardDebug                                  # an app to try
```

Three recorded-speech tests are skipped unless you first make the clips on Windows with `core/src/test/make-audio.ps1 -Out core/src/test/audio`.

```
core/     understands sentences (plain Kotlin)
app/      the Android app
tools/    prepares the font and draws the icons
docs/     download page, installation and architecture
```

## Limits

- Android doesn't let apps switch Wi-Fi, Bluetooth or mobile data. Nova opens the right switch for you.
- Offline Bangla speech depends on the phone. Typed Bangla works everywhere.
- Nova has been tested with automated tests on simulated Android, not yet across a range of real phones. [Reports](https://github.com/Monokayser/nova-voice-assistant/issues) are welcome.

## Author and licence

Nova was designed and created by **S. M. Monowar Kayser** ([@Monokayser](https://github.com/Monokayser)).

© 2026 S. M. Monowar Kayser. All rights reserved. The source is published for viewing and evaluation, and official releases are free for personal use. Commercial use needs the author's permission: see [LICENSE](LICENSE). Third-party components keep [their own licences](THIRD_PARTY_NOTICES.md), and the free weather service allows non-commercial use only.
