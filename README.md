# Fridge Door TV

A family dashboard for the kitchen TV, running on Android TV / Google TV: your photos,
a large clock, the weather forecast, a family calendar and news, on one calm screen.
It works as an app started from the remote and as the TV's screensaver.

> **Status: work in progress.** The app currently behaves like the upstream project it is
> forked from (see [Credits](#credits)). The planned changes are listed in
> [docs/PLAN.md](docs/PLAN.md) and [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md).
> Design mockups: [design/mockups](design/mockups).

## Planned features

- Several layouts: full-screen photo, photo as a half-screen tile, or no photo.
- Colours that adapt to the photo on screen.
- Photos sent from your phone (local or Google Photos) on the configuration page, with a local folder as fallback.
- Weather now and for three days ([Open-Meteo](https://open-meteo.com), no key).
- A Google calendar through its secret iCal address.
- News from RSS feeds.
- Night mode with your own hours, and day and night brightness.
- Polish and English interface.
- Configuration from your phone on the home network, no ADB needed.
- Updates from inside the app, downloaded from GitHub Releases.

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
adb connect <tv-ip>:5555
./install.sh                         # build, install, set as screensaver
./configure.sh 52.23 21.01 'https://calendar.google.com/calendar/ical/.../basic.ics'
adb shell am start -n com.android.systemui/.Somnambulator   # start it now
```

On Google TV with Android 11 or newer, connect with wireless debugging and a pairing code
instead of port 5555.

To go back to Google's Ambient Mode:

```sh
adb shell settings put secure screensaver_components com.google.android.apps.tv.dreamx/.service.Backdrop
```

## Credits

Forked from [zhengnanli/tv-ambient-app](https://github.com/zhengnanli/tv-ambient-app)
by Zhengnan Li, which provides the WebView dashboard, the ICS calendar parser, the
screensaver service and the Gradle-free build.

## License

MIT, as the upstream project. See [LICENSE](LICENSE).
