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
7. No weather alerts: the upstream US-only NWS alerts are removed.
8. Elements shift slightly from time to time (kept from upstream).

## Brightness and night

9. Brightness slider (in-app dimming) for day and for night.
10. Night mode with hours set by hand: "Night from" and "Night until", in 15-minute steps with the arrow keys, plus an on/off switch.
11. The app cannot control the TV backlight. Document instead: lower backlight and power saving on the TV, and optionally letting the box sleep at night so HDMI-CEC turns the TV off (to verify).

## Modes

12. Manual – started with the remote from the apps row.
13. Automatic – screensaver after inactivity.
14. In the screensaver: OK opens settings, left and right show the previous and the next photo, any other key ends it. Left and right do the same in the app.

## Photos

15. Main source: **photos sent from a phone** on a photo page at a fixed address on the home network. The phone's
    system picker offers local photos and, on Android, Google Photos; the phone scales each photo before sending,
    and more photos can be picked while others are being sent.
    - Switched on in the TV menu; then up without expiring while Fridge Door is on screen.
    - A phone is connected once, by scanning a QR code with a key that works once and only while it is on screen.
      The phone then keeps a random 128-bit token, the TV only its SHA-256; a menu row disconnects all phones.
    - A connected phone may only see and add photos. Deleting them needs the code of the configuration page.
    - Only private IPv4 addresses, only requests addressed to the TV's own address, a deadline for every request.
    - Plain HTTP on the LAN is accepted: someone who captures a token can see and add photos, nothing else.
    No Google account, token or cloud project is involved.
    Rejected: the Google Photos Ambient API (open only to Google Photos Partner Program members:
    a personal project gets `403 PERMISSION_DENIED`) and the Picker API (its scope is refused for
    the TV sign-in flow: `invalid_scope`, and a web sign-in would need a redirect page on the internet).
16. Second source: a folder on the box filled over ADB. With no photos at all the screen uses the no-photo layout;
    no photos are fetched from the internet (the upstream Bing photo of the day and Unsplash are removed).
17. Photos stored on the TV scaled so the shorter side still covers 1920×1080 (longer side at most 3840), up to 3000 of them while at least 2 GB of storage stays free.
    Photos are shown in a random order, newly drawn at every start and after every full pass, without remembering what was shown before.
18. No Amazon Photos (no API, Amazon blocks automated access) and no browser emulation.

## Configuration

19. Settings with the remote in the app menu (layout, brightness, night, language, photo interval).
20. Long values (city or coordinates, iCal address, RSS feeds) and photos entered from a phone
    through a configuration page on the home network:
    - started on demand from the TV menu, shown as a QR code with a one-time code;
    - shuts down after saving, after 15 minutes without requests (the page asks every half minute while it is on screen) or an hour after it opened;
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
34. Others install and update the app from GitHub Releases.
