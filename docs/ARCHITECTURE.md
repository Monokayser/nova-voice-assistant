# Architecture

Nova by S. M. Monowar Kayser is written in Kotlin with Jetpack Compose.

```mermaid
flowchart LR
    Mic[Microphone] --> Speech[speech: built-in or phone recogniser]
    Typed[Typed text] --> Core
    Speech -- several guesses --> Core[core: English and Bangla parsers]
    Core -- Command --> Assistant[Assistant: conversation, questions, lock rules]
    Assistant --> Actions[actions: Executor]
    Assistant -- not understood --> Online[online: Wikipedia, or Claude with a key]
    Online -- plain sentences --> Core
    Actions --> Phone[Phone, apps, weather]
    Actions -- Reply --> UI[ui: display, words, voice]
```

## Modules

| Folder | Holds |
|---|---|
| `core/` | Sentence parsing, times, name matching and wake word rules. Plain Kotlin with no Android in it, so its tests are fast. |
| `app/.../actions/` | Carries out commands: calls, texts, alarms, reminders, calendar, media |
| `app/.../speech/` | Listening and talking |
| `app/.../service/` | Ways in: default assistant, "Hey Nova", Quick Settings tile, widget |
| `app/.../online/` | Weather, facts and Claude |
| `app/.../data/` | Settings, notes, reminders, routines and the encrypted key |
| `app/.../ui/` | Screens. `Glass.kt` holds the backdrop and the glass; `Points.kt` and `Display.kt` draw the light; `Strip.kt` is Nova over other apps. |
| `tools/` | Scripts that prepare the font and draw the icons |

## Rules worth knowing

- **Commands suggested by Claude get no special trust.** They return as plain sentences through the same parser, confirmations and lock screen rules as spoken ones.
- **Private commands wait for the unlock.** `Command.needsUnlock` decides.
- **Two editions share one package, key and data.** `full` adds screen control and notification reading in `app/src/full`. `standard` leaves them out, because Google Play Protect blocks them in apps installed from a file.

## Add a command

1. Add it to `Command.kt`, and decide whether it needs an unlock.
2. Teach `English.kt` and `Bangla.kt` to recognise it.
3. Carry it out in `Executor.kt`.
4. Add phrases to the tests in `core` and an action test in `app`.

After changing the icons, run `python tools/make_icons.py app/src/main/res`. `tools/make_font.py` explains how to rebuild the font.

## Release

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and update `CHANGELOG.md`.
2. Put the private key and `keystore.properties` (`file`, `alias`, `password`) in `signing/`, which git ignores. Without them the release build is unsigned.
3. Run the tests, then `./gradlew :app:assembleStandardRelease :app:assembleFullRelease`.
