# Privacy

Nova has no account, no advertising and no analytics. Its author receives nothing from your phone.

## What stays on the phone

- Notes, reminders, routines and settings. They are left out of Android backups, and uninstalling Nova deletes them.
- Listening for "Nova" and "Hey Nova" and the built-in English recognition. The sound is processed in memory and not saved.
- Contacts and calendar entries, which are read only to carry out what you ask.
- In the full version, screen contents and notifications, which are read only during a command that needs them.

## What can leave the phone

| When | What is sent | To |
|---|---|---|
| You talk while online, or in Bangla | Your voice | The phone's own speech service, often Google's |
| You ask for the weather | The city you name, or your approximate location | Open-Meteo |
| You ask for a fact | The subject of the question | Wikipedia |
| You added a Claude API key and ask an open question | The question, the last few exchanges, the date and time | Anthropic, under your own account |
| You search the web, open a map or play something | The words you asked for | The app that opens |

**Settings → Offline only** stops Nova from using online recognition and lookups.

Calls, texts and other messages go through your phone's own apps or network. Nova asks before sending a text.

## Your Claude API key

It is encrypted with a key held by Android's keystore and sent only to Anthropic.

## Permissions

Nova asks for each permission when a command first needs it. You can refuse any of them and the rest of the app keeps working. **Settings → Nova may use** shows them all.
