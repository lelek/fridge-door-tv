# Google Photos setup

Fridge Door shows photos from Google Photos through the
[Google Photos Ambient API](https://developers.google.com/photos/ambient).
You pick albums in the Google Photos app on your phone; the TV downloads them and never sees your password.

Until the app passes Google's review, every household uses its **own** Google Cloud OAuth client.
This page walks through creating one. You do every Google step yourself in your browser;
nothing here needs to be shared with anyone.

## 1. Create a Google Cloud project

1. Open <https://console.cloud.google.com/> and sign in with the Google account that owns the photos.
2. Project picker at the top → **New project**. Name it, for example, `fridge-door-tv`. No organisation is needed.
3. Make sure the new project is selected in the picker for all the following steps.

## 2. Enable the Photos Ambient API

1. **APIs & Services → Library**.
2. Search for **Photos Ambient API** and open it.
3. Click **Enable**.

If the API does not appear in the library, Google may restrict it to approved partners for your account.
Check the Ambient API page linked above for the current access rules before going further.

## 3. Configure the OAuth consent screen

In **APIs & Services → OAuth consent screen** (newer consoles call this **Google Auth Platform**):

1. **Branding**: app name `Fridge Door`, your e-mail as user support e-mail and developer contact.
   Leave logo and domains empty.
2. **Audience**: user type **External**, publishing status **Testing**.
   Under **Test users** add your own Google account (and anyone else in the household whose photos the TV should show).
3. **Data access**: **Add or remove scopes**, then add
   `https://www.googleapis.com/auth/photosambient.mediaitems` (paste it under *Manually add scopes* if it is not listed). Save.

In testing mode only the listed test users can sign in, and Google shows an
**"Google hasn't verified this app"** warning during sign-in. That is expected:
choose **Continue**. In testing mode Google may also expire the sign-in after 7 days;
if the TV then reports that access was withdrawn, sign out and sign in again
(or publish the app to production, which keeps the warning but drops the 7-day limit).

## 4. Create the OAuth client

1. **APIs & Services → Credentials** (or **Google Auth Platform → Clients**) → **Create credentials → OAuth client ID**.
2. Application type: **TVs and Limited Input devices**. Name: `Fridge Door TV`.
3. Click **Create** and copy the **Client ID** and **Client secret**.

Keep both private. They are not committed to this repo (`config.json` is in `.gitignore`).
If you later replace the client, devices created with the old one can no longer be read,
so sign out on the TV first.

## 5. Put the client on the TV

The app reads two keys from `config.json` in its files folder on the box,
`/sdcard/Android/data/net.gebarowski.fridgedoor/files/config.json`:

```json
{
  "googleClientId": "1234567890-abc.apps.googleusercontent.com",
  "googleClientSecret": "GOCSPX-..."
}
```

Until the phone configuration page exists, add them over ADB, keeping the keys already in the file.
Run this in Ubuntu with the client in two shell variables:

```bash
DIR=/sdcard/Android/data/net.gebarowski.fridgedoor/files
adb shell cat "$DIR/config.json" 2>/dev/null | jq --arg id "$CLIENT_ID" --arg secret "$CLIENT_SECRET" \
    '(. // {}) + {googleClientId: $id, googleClientSecret: $secret}' > /tmp/config.json
adb push /tmp/config.json "$DIR/config.json" && rm /tmp/config.json
```

`configure.sh` writes a fresh `config.json`, so run the commands above again after using it.

## 6. Sign in on the TV

1. Open the setup screen: the Google Photos entry in the Fridge Door settings menu, or over ADB
   `adb shell am start -n net.gebarowski.fridgedoor/.googlephotos.SetupActivity`.
2. The TV shows an address (`www.google.com/device`) and a code.
   Open the address on your phone, enter the code and sign in with a test-user account.
3. Accept the "unverified app" warning and allow access to Google Photos.
4. Google then opens the album picker for the new device, named **Fridge Door**, in the Google Photos app.
   Pick one or more albums.
5. The TV notices the choice within a few seconds, downloads the photos and shows the number synced.

The TV syncs again every 3 hours while the dashboard runs, and when you press **Sync now**.
It keeps at most 200 photos, each scaled to fit 1920×1080, in the app's private storage,
and deletes photos that are no longer in the chosen albums.

## Changing albums

Open the Google Photos app on your phone, find the device named **Fridge Door**
in the app's settings, and change its albums. The TV picks up the change at the next sync,
or at once with **Sync now** on the setup screen.

## Signing out and revoking access

- **On the TV**: setup screen → **Sign out**. This removes the Fridge Door device from your Google Photos,
  revokes the TV's access and deletes the downloaded photos.
- **From your Google account** (for example if the box is lost): open
  <https://myaccount.google.com/connections>, find **Fridge Door** and remove its access.
  The TV then reports that access was withdrawn; delete the device in the Google Photos app as well.
- To stop everything, delete the Google Cloud project; all clients and tokens in it stop working.
