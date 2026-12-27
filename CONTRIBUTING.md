# Contributing

Bug reports and ideas are welcome as [issues](https://github.com/Monokayser/nova-voice-assistant/issues). For a bug, include your phone, Android version, Nova version and the exact words you said.

Nova is not open source: see [LICENSE](LICENSE). Please open an issue and get the author's agreement before writing code for a pull request.

## Working on the code

- Follow [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md), and add a test for every fix or new command.
- Every phrase needs both English and Bangla.
- Keep the screen control and notification services in `app/src/full`. In the main manifest they would make Google Play Protect block installation from a file.
- Run the checks in the README before you send a change.
