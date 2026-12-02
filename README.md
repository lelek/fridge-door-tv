# Fridge Door TV

A family dashboard for the kitchen TV, running on Android TV / Google TV: your photos,
a large clock, the weather forecast, a family calendar and news, on one calm screen.
It works as an app started from the remote and as the TV's screensaver.

> **Status: work in progress.** Remaining steps are listed in [docs/PLAN.md](docs/PLAN.md);
> requirements in [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md).

## Features

- Layouts: full-screen photo, photo as a half-screen tile, or no photo; automatic mode picks
  the tile for faces and portraits and mirrors the layout every hour.
- Colours that adapt to the photo on screen.
- Photos sent from your phone on a page at a fixed home-network address (the phone's picker also offers Google Photos on Android).
- Weather now and for three days, with sunrise, sunset and moon phase ([Open-Meteo](https://open-meteo.com), no key).
- A Google calendar through its secret iCal address.
- News from RSS feeds.
- Night mode with your own hours, and brightness that follows the sun.
- Polish and English interface.
- Configuration from your phone on the home network.

Planned: updates from inside the app, downloaded from GitHub Releases.

## Build

Needs a JDK and the Android SDK (`platforms;android-34`, `build-tools;34.0.0`) at
`$ANDROID_HOME` or `~/Android/Sdk`. No Gradle.

```sh
./build.sh          # produces fridge-door-tv.apk
```

### Signing

An update installs over the previous version only when both are signed with the same key.
`build.sh` signs with `SIGNING_KEYSTORE` / `SIGNING_PASSWORD` from the environment, or from
`~/.config/fridge-door-tv/signing.env` if it exists:

```sh
SIGNING_KEYSTORE=/home/you/.config/fridge-door-tv/release.keystore
SIGNING_PASSWORD=...
```

Keep the keystore out of the repository and keep a backup: losing it means users must
uninstall the app before they can install a new version. Without a key, `build.sh` creates
a throwaway `debug.keystore`. CI only checks that the project builds and never sees the key.

## Install (current, ADB-based)

```sh
adb pair <tv-ip>:<pairing-port>      # Developer options > Wireless debugging > Pair with code
adb connect <tv-ip>:<port>
./install.sh                         # build, install, set as screensaver
```

Then open Fridge Door from the apps row, press OK for settings and choose
"Set up from phone": scan the QR code and enter the city, the iCal address and RSS feeds.
For photos choose "Connect a phone", scan the QR code and bookmark the page. Reserve the TV's IP address in
the router, or the bookmark stops working when the address changes.

To go back to the TV's own screensaver:

```sh
adb shell settings delete secure screensaver_components
```

## Credits

Forked from [zhengnanli/tv-ambient-app](https://github.com/zhengnanli/tv-ambient-app)
by Zhengnan Li, which provides the WebView dashboard, the ICS calendar parser, the
screensaver service and the Gradle-free build.

## License

MIT, as the upstream project. See [LICENSE](LICENSE).
