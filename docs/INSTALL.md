# Installing Nova on your phone

One file works on Android 8 and every later version. Get it from the [download page](https://monokayser.github.io/nova-voice-assistant/) or the [latest release](https://github.com/Monokayser/nova-voice-assistant/releases/latest). There are two versions of the same app:

| File | For | Leaves out |
|---|---|---|
| **Nova.apk** | Installing on the phone itself. Start with this one. | Screen control ("scroll down", "tap Send") and reading notifications aloud |
| **Nova-full.apk** | Installing from a computer with a USB cable | Nothing |

Both keep the same notes and settings, so you can change from one to the other later.

## 1. Put it on the phone

**On the phone**

1. On the phone, open the [download page](https://monokayser.github.io/nova-voice-assistant/) and tap **Download Nova**.
2. Open the finished download. If you copy the file from a computer instead, use a USB cable or Google Drive, because chat apps can block or cut short app files.
3. If Android says it can't install apps from this source, tap **Settings**, switch on **Allow from this source**, then go back and tap **Install**.
4. Google Play Protect may say that it doesn't know the app, because it isn't from the Play Store. Choose **More details**, then **Install anyway**.

**From a computer, with everything included**

On Windows, put `Nova-full.apk`, `Nova.apk` and `install-over-usb.cmd` in one folder, double-click **install-over-usb.cmd** and follow the steps it shows. It needs Google's [platform-tools](https://developer.android.com/tools/releases/platform-tools). On a Mac or Linux, run `adb install -r Nova-full.apk`.

### If it won't install

The app files are fine: Android's own package reader accepts them on Android 8, 11, 14 and 16. A refusal comes from a safety feature on the phone, a full phone or an incomplete copy. Find your case:

| The phone says or does | Cause | What to do |
|---|---|---|
| Samsung: a pop-up says it can't install the app, whatever the file | **Auto Blocker.** It is on from the start on Galaxy phones that came with One UI 6.1.1 or later, and refuses every app from outside the Galaxy Store and Play Store. | Settings → Security and privacy → **Auto Blocker** → switch off. Install Nova, then switch it back on. While it is off, the phone won't stop other apps from outside the stores either. ([Samsung's page](https://www.samsung.com/in/support/mobile-devices/protect-your-galaxy-device-with-the-new-auto-blocker-feature/)) |
| "App blocked to protect your device" and "can request access to sensitive data" | **Play Protect** stops apps from a file that ask for screen control or notifications. Nova 1.0, 1.1 and the full version do. | Use `Nova.apk`, or install the full version from the PC. ([Google's page](https://developers.google.com/android/play-protect/warning-dev-guidance)) |
| "Play Protect hasn't seen this app before" | It doesn't know Nova yet. | Tap **Scan app** and wait for the result. |
| It isn't allowed to install unknown apps | The app you opened the file with has no permission to install. | Tap **Settings** in that message and switch on **Allow from this source**. |
| "App not installed" | Too little space, an incomplete copy, or an old Nova in the way. | Free about 300 MB and copy the file again. If that doesn't help, uninstall the old Nova, which deletes its notes and reminders. |
| "There was a problem parsing the package", or the file won't open | An incomplete copy, or Android older than 8. | Compare the size with the one on the release page (about 61 to 64 MB). Copy it again by USB cable or Google Drive, not a chat app. |
| The developer isn't verified | **Google's rule on unregistered apps.** It started in Brazil, Indonesia, Singapore and Thailand on 30 September 2026 and reaches other countries from January 2027. | Install from the PC, or use the "advanced flow" in the phone's Developer options. |

**Not sure which it is?** Double-click **install-over-usb.cmd** on the PC. It tries both versions, says why the phone refused, and saves the exact reason in `install-result.txt`.

## 2. First start

1. Open Nova and tap **Allow microphone**. Allow notifications too, so reminders can appear.
2. On the next page, tap **Choose Nova**, open **Digital assistant app** (some phones say *Assist app* or *Default digital assistant*) and pick **Nova**. Then go back. This is what lets the light appear over other apps.
3. Pick **A** for English or **অ** for Bangla at the top.
4. Tap the round button and talk. It turns red while it hears you. Try "set a timer for one minute".

If you already have an older Nova, install this over it. Your notes and settings stay, and step 2 is the first line in Nova's Settings.

Nova asks for contacts, calls or location the first time a command needs them.

## The first screen

- **The display** draws what Nova is talking about: the weather, a time, your voice.
- **The row of icons** says a command for you. Tap one, or slide a finger along the row to see what each one says, and lift to choose. Slide well away from the row to choose nothing.
- **Earlier answers** are a swipe to the right on the words. The small points under them show where you are.
- **The four points** at the bottom right show more things to say, and the **keyboard** lets you type instead.

## The light over other apps

A strip of smoked glass along the bottom edge tells you what Nova is doing:

| The light | Means |
|---|---|
| Rises from the middle with your voice | Listening |
| Travels from side to side | Working on it |
| Ripples | Answering |

Words appear above it only when there is something to read or choose. **Tap** the light to talk again or to stop it, and **swipe down** to put it away. After an answer it goes by itself.

When Nova is your default assistant and you open it with the power button, the corner swipe or its name, the app above the strip keeps working and you can scroll and tap it as usual. In every other case (a Quick Settings, home screen or headset button, a locked phone, or Nova not being the default assistant), touching anywhere else closes the strip.

Nova also makes soft sounds for taps, listening, done and problems. They follow the phone's silent mode, and **Settings → Sounds** turns them off.

## 3. Reach it from anywhere

Set up whichever you like. They all work together.

| To start Nova by… | Do this |
|---|---|
| Holding the power button, or swiping up from a corner | Nova → Settings → **Open from any app** → Digital assistant app → Nova |
| Saying "Nova" or "Hey Nova" | Nova → Settings → switch on **Answer to "Nova"** |
| A button in Quick Settings | Pull down twice, tap the pencil, drag **Nova** in |
| A button on the home screen | Long-press the home screen → Widgets → Nova |
| A headset's voice button | Works once Nova is chosen when Android asks |

**Songs**

| Say | What happens |
|---|---|
| "Play Shape of You on Spotify" | Spotify is asked to play it. If it only shows results, the full version presses the best one |
| "Open YouTube, search for Shape of You and play it" | Full version with **Screen control** on: the best match plays. Standard version: the results open and you tap one, because YouTube lets other apps search but not play |
| "Pause", "Resume", "Next song", "Stop" | Controls whatever is playing |
| "Pause Spotify", "Resume Spotify" | Controls that app |

Spotify decides what its free accounts may play on request.

**Hands-free tips**

- In English, say it in one go: "Nova, turn on the torch". In Bangla, call "Nova", wait for the sound, then speak.
- In an echoing room such as a bathroom, or with a television on, "Hey Nova" is heard more reliably than "Nova" alone.
- Calls, messages and other private commands wait until you unlock the phone.
- Make Nova your assistant too: only then can Android bring listening back by itself after a restart.
- Listening all day uses extra battery. If your phone stops it in the background (common on Xiaomi, Oppo, Vivo and Samsung), tap **Keep it listening** in Nova's Settings.

## 4. Extra powers (optional)

These are under Nova → Settings → **Nova may use**. A full point means allowed, a hollow one means not:

- **Texts**: lets Nova send texts itself, always after asking "Send it?".
- **Do Not Disturb** and **Brightness**.
- **Screen control** (full version only): plays the first match for "play … on YouTube" without a tap, and does "go back", "scroll down", "tap Send", "take a screenshot".
- **Read alerts** (full version only): "read my notifications".

If Android says **Restricted setting**, open the phone's Settings → Apps → Nova, tap the three dots at the top right and choose **Allow restricted settings**, then try again. Android does this to every app from outside the Play Store.

## What works without internet

| | Offline | Online |
|---|---|---|
| English commands | Yes, recognised inside the app | Yes, more accurate |
| Bangla commands | Only if your phone offers an offline Bangla pack (Settings → *Offline Bangla*), or by typing | Yes |
| Calls, texts, alarms, apps, volume, torch, notes, reminders | Yes | Yes |
| Weather, facts, web search | No | Yes |

**Offline only** in Settings makes sure your voice and questions never leave the phone.

## What Android doesn't allow

- Apps can't switch Wi-Fi, Bluetooth, mobile data or airplane mode. Nova opens the right switch and you tap it.
- WhatsApp has no way for other apps to send. Nova fills in the message and you tap send, or it taps send for you in the full version with Screen control on.
- Apps can't close other apps, stop a timer in the Clock app or switch the phone off. For "close YouTube" Nova goes to the home screen, and for "stop the timer" it opens your timers.
- Clock apps only take alarms for the next 24 hours or for repeating days. For a later date Nova offers a reminder instead.
- Private commands such as calls and messages wait until you unlock the phone.

## Updating later

Install the newer APK over the old one and your notes and settings stay. Android accepts an update only if it carries the same signature, so take it from the project's own release page.
