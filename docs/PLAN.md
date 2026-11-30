# Plan – fridge-door-tv

Each step gets its own branch and small commits. The maintainer pushes after review.
Requirements: [REQUIREMENTS.md](REQUIREMENTS.md).

| # | Step | Branch | Who / where |
|---|---|---|---|
| 0 | Fork on GitHub as `fridge-door-tv`, add `origin`, add the repo to RULES.md | – | Maintainer |
| 1 | Release key, build upstream in Ubuntu, install the APK without ADB (USB stick or a LAN server + file manager), check model, screensaver, smoothness and remote. **Stop if the screensaver does not work on this model** | `chore/fork-setup` | Maintainer on the box, Claude writes the steps |
| 2 | Own application ID and name, English README with fork credit | `chore/rebrand` | Claude |
| 3 | In-app updates: button, GitHub Releases, system installer, release script | `feat/self-update` | Claude, test on the box |
| 4 | Configuration page on the home network: on-demand Java server, QR with one-time code, phone form, city lookup | `feat/config-page` | Claude, test on the box |
| 5 | Polish/English: string dictionary, Polish dates, 24-hour default | `feat/i18n` | Claude |
| 6 | Night mode with manual hours, day/night brightness sliders | `feat/night-brightness` | Claude |
| 7 | NWS alerts flag (off by default) | `feat/alerts-flag` | Claude |
| 8 | 3-day forecast | `feat/3-day-forecast` | Claude |
| 9 | Layouts: full photo, split, no photo; colours from the photo | `feat/layouts` | Claude |
| 10 | RSS news | `feat/news` | Claude |
| 11 | Google Photos Picker API: Google Cloud project, code sign-in, QR picker, cache, fallback folder | `feat/google-photos` | Maintainer: Google Cloud; Claude: code |
| 12 | Performance: memory limit, daily reload, multi-day test | `perf/long-running` | test on the box |
| 13 | Secret scan, final README, first release on GitHub Releases | `chore/release-1` | Claude, maintainer pushes |

## Decision for step 4 – entering data without ADB

Decided: **a configuration page on the home network**. The app briefly serves a simple form,
the TV shows the address and a one-time code, the phone opens the address, you enter the code and the data.
The page shuts down after saving.

Rejected: on-screen keyboard (typing an iCal address with a remote is unworkable),
file from a USB stick (newer Android versions block access to the app's folder).

## Open questions

- Whether a screensaver set over ADB survives a reboot and Google TV updates on Android 14.
- Answered in step 11: the Ambient API is partner-only, so the app uses the Picker API instead.
- Whether sleeping the box at night turns the Sony off through HDMI-CEC.
