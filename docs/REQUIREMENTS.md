# Requirements – fridge-door-tv

Fork of [zhengnanli/tv-ambient-app](https://github.com/zhengnanli/tv-ambient-app) (MIT).
One good-looking kitchen TV screen: photos, clock, weather, calendar, news.

## Hardware

- TV: Sony KDL-40WE660 (LCD, Full HD – permanent burn-in is practically not a risk).
- Xiaomi box, model `MiTV-AFMU0`, Google TV on Android 14 (build UKG3.250826.001).
  - Google TV hides the screensaver picker: setting the screensaver needs one ADB command (wireless debugging with a pairing code).
  - Google TV's energy setting that turns the display off when inactive must be set to never or long enough.
  - Android 14 keeps receiving Android System WebView updates, so current HTML/CSS features are available.
- Budget TV-box hardware (about 2 GB RAM): watch memory use, photo size and GPU-heavy effects such as blur.

## Screen

1. Several layouts to choose from in settings:
   - **Full photo** – photo fills the screen, panels on top;
   - **Split** – photo as a large tile on half the screen, information on the other half, background is a gradient from the photo's colours;
   - **No photo** – gradient or pattern with information only.
2. Panel colours adapt to the current photo.
3. Large clock and date, 24-hour format.
4. Current weather and a forecast for today, tomorrow and the day after: icon, min/max, chance of rain (Open-Meteo).
5. One Google calendar through its secret iCal address.
6. News from RSS feeds, with a configurable list of feed URLs.
7. US weather alerts (NWS) off by default.
8. Elements shift slightly from time to time (kept from upstream).

## Brightness and night

9. Brightness slider (in-app dimming) for day and for night.
10. Night mode with hours set by hand: "Night from" and "Night until", in 15-minute steps with the arrow keys, plus an on/off switch.
11. The app cannot control the TV backlight. Document instead: lower backlight and power saving on the TV, and optionally letting the box sleep at night so HDMI-CEC turns the TV off (to verify).

## Modes

12. Manual – started with the remote from the apps row.
13. Automatic – screensaver after inactivity.
14. In the screensaver: OK opens settings, any other key ends it.

## Photos

15. Main source: **Google Photos Picker API** – sign-in with a code on the TV, photos chosen on the phone
    through a QR code that opens the Google Photos picker, no password on the box.
    The Ambient API (albums followed automatically) was the first choice, but it is open only to
    Google Photos Partner Program members: a personal project gets `403 PERMISSION_DENIED`.
16. Fallback source: a folder on the box, so the screen is never empty.
17. Photos downloaded to a cache (Google URLs expire after 60 minutes), scaled to at most 1920×1080, with a limit on the number of files.
18. No Amazon Photos (no API, Amazon blocks automated access) and no browser emulation.

## Configuration

19. Settings with the remote in the app menu (layout, brightness, night, language, photo interval).
20. Long values (city or coordinates, iCal address, RSS feeds, Google Cloud client ID) entered from a phone
    through a configuration page on the home network:
    - started on demand from the TV menu, shown as a QR code with a one-time code;
    - shuts down after saving or after 5 minutes idle;
    - city name resolved to coordinates (Open-Meteo geocoding);
    - secrets are never shown back, only marked as set;
    - plain HTTP on the LAN is accepted for the short window it runs.
21. Interface language to choose: Polish (default) and English.

## Install and updates

22. Install from an APK downloaded onto the box, without ADB.
    Exception: on Google TV, setting the screensaver needs one ADB command at first install.
23. Updates from inside the app: "Check for update" → APK from GitHub Releases → system installer.
24. APK signed with one release key, kept outside the repo and outside CI, with a backup copy.
25. Own application ID, so it does not clash with upstream.

## Performance

26. Runs smoothly and stably for days on the Mi Box: memory limit for photos, possibly a daily page reload.

## Security

27. Public repo – never commit: the iCal address, `config.json`, `debug.json`, signing keys, OAuth client IDs and tokens, API keys, home coordinates.
28. Secret scan before the first push.
29. We build the APK ourselves from reviewed code, never from upstream CI.
30. ADB off permanently (except the case in 22).
31. No ads, no subscriptions, no root.

## Sharing

32. Keep the MIT licence and credit for the upstream author.
33. Everything in English: docs, README, code, names, commit messages. README covers install, configuration and restoring Google Ambient Mode.
34. Others install and update the app from GitHub Releases. For Google Photos they use their own Google Cloud client ID until the app passes Google's review.
