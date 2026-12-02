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
| 7 | Dropped: NWS alerts cover only the US (see REQUIREMENTS 7) | – | – |
| 8 | 3-day forecast | `feat/3-day-forecast` | Claude |
| 9 | Layouts: full photo, split, no photo; colours from the photo | `feat/layouts` | Claude |
| 10 | RSS news | `feat/news` | Claude |
| 11 | Photos from the phone: upload on the configuration page, thumbnails, delete, fallback folder (Google Photos APIs rejected, see REQUIREMENTS 15) | `feat/google-photos` | Claude, test on the box |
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
- Answered in step 11: the Google Photos Ambient API is partner-only and the Picker API refuses the TV sign-in flow, so photos come from the phone.
- Whether sleeping the box at night turns the Sony off through HDMI-CEC.

## Ideas to schedule

- Automatic layout: split when the photo shows faces (`android.media.FaceDetector`) or is portrait, full photo otherwise; crop the tile around faces.
- Mirror the layout every hour (photo and cards swap sides) to spread wear across the screen.
- Brightness that follows sunrise and sunset between a minimum and a maximum; an hourly profile editable on the configuration page.
- Small sunrise, sunset and moon phase line (moon phase computed locally).
- "Postcard from the world": one live webcam image from somewhere in the world; source to choose.
- Let the TV switch off at night through HDMI-CEC instead of only dimming.
- Skip weak photos (too small, almost black, screenshots); prepare the next photo in advance.
- News as a ticker at the bottom of the screen, scrolling or with changing text, instead of the headline card, which leaves more room for the calendar; mockup in [design/news-ticker](../design/news-ticker/index.html).
- Reload the page once a night; show tomorrow first in the evening.
