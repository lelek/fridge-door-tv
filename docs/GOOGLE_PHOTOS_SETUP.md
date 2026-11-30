# Google Photos setup

Fridge Door shows photos from Google Photos through the
[Google Photos Picker API](https://developers.google.com/photos/picker).
You sign in once with a code, then choose photos on your phone in the Google Photos app.
The TV downloads them and never sees your password.

Why the Picker API: the Ambient API, which would follow whole albums automatically, is open only to
members of the Google Photos Partner Program. A personal Google Cloud project gets
`403 PERMISSION_DENIED` when it tries to register the TV. The Picker API is open to every project.
The trade-off: new photos added to an album do not appear on the TV by themselves;
you choose photos again when you want a change.

Until the app passes Google's review, every household uses its **own** Google Cloud OAuth client.
You do every Google step yourself in your browser; nothing here needs to be shared with anyone.

## 1. Create a Google Cloud project

1. Open <https://console.cloud.google.com/> and sign in with the Google account that owns the photos.
   Skip the **Start free** trial offer: it asks for a payment card, and nothing here needs billing.
2. Project picker at the top → **New project**. Name it, for example, `fridge-door-tv`.
3. Keep the new project selected in the picker for all the following steps.

## 2. Enable the Photos Picker API

1. **APIs & Services → Library**.
2. Search for **Photos Picker API**, open it and click **Enable**.

## 3. Configure Google Auth Platform

Open <https://console.cloud.google.com/auth/overview>. If it says *Google Auth Platform not configured yet*,
click **Get started** and fill in the wizard:

1. **App information**: app name `Fridge Door`, your e-mail as user support e-mail.
2. **Audience**: **External**.
3. **Contact information**: your e-mail.
4. **Finish**: accept the Google API Services User Data Policy, then **Create**.

Then, in the left menu of Google Auth Platform:

- **Audience** (<https://console.cloud.google.com/auth/audience>): publishing status **Testing**.
  Under **Test users** click **Add users** and add every Google account whose photos the TV should show.
  Without this, sign-in on the phone ends with *Error 403: access_denied*.
- **Data access**: **Add or remove scopes**, paste
  `https://www.googleapis.com/auth/photospicker.mediaitems.readonly` under *Manually add scopes*,
  **Add to table**, **Update**, **Save**.

In testing mode Google shows a **"Google hasn't verified this app"** warning during sign-in.
That is expected: choose **Continue**. Google may also end a testing-mode sign-in after 7 days;
the TV keeps the photos it already has, and you sign in again only to choose new ones.

## 4. Create the OAuth client

1. **Clients** (<https://console.cloud.google.com/auth/clients>) → **Create client**.
2. Application type: **TVs and Limited Input devices**. Name: `Fridge Door TV`.
3. Click **Create** and copy the **Client ID** and **Client secret**.

Keep both private. They are never committed to this repo (`config.json` is in `.gitignore`).

## 5. Put the client on the TV

From the phone (recommended): in the Fridge Door settings menu on the TV choose **Set up from phone**,
scan the code with a phone on the home Wi-Fi, and paste the Client ID and Client secret into the
Google Photos fields. The secret is never shown back, only marked as set.

Over ADB (fallback): the app also reads the keys from `config.json` in its files folder on the box,
`/sdcard/Android/data/net.gebarowski.fridgedoor/files/config.json`. Values saved from the phone win over this file.

```json
{
  "googleClientId": "1234567890-abc.apps.googleusercontent.com",
  "googleClientSecret": "GOCSPX-..."
}
```

To add them over ADB from Ubuntu while keeping the keys already in the file. This needs `jq` (`sudo apt install -y jq`). The secret is typed without echo and stays out of the shell history:

```bash
read -rp "Client ID: " CLIENT_ID
read -rsp "Client secret: " CLIENT_SECRET; echo
ADB=~/Android/Sdk/platform-tools/adb
DIR=/sdcard/Android/data/net.gebarowski.fridgedoor/files
$ADB shell cat "$DIR/config.json" 2>/dev/null \
  | jq -n --arg id "$CLIENT_ID" --arg secret "$CLIENT_SECRET" \
      '((try input catch {}) // {}) + {googleClientId: $id, googleClientSecret: $secret}' > /tmp/config.json \
  && $ADB shell mkdir -p "$DIR" \
  && $ADB push /tmp/config.json "$DIR/config.json" \
  && rm /tmp/config.json
unset CLIENT_SECRET
```

`configure.sh` writes a fresh `config.json`, so run the commands above again after using it
(keys saved from the phone are not affected).

## 6. Sign in and choose photos

1. Open the setup screen: the Google Photos entry in the Fridge Door settings menu, or over ADB
   `adb shell am start -n net.gebarowski.fridgedoor/.googlephotos.SetupActivity`.
   If the screen was already open, press **Try again** so it reads the new client.
2. The TV shows an address (`www.google.com/device`) and a code.
   On your phone, open the address, enter the code and sign in with a test-user account.
3. Accept the "unverified app" warning and allow access to Google Photos.
4. The TV then shows a QR code. Scan it with the phone: Google Photos opens its picker.
   Choose up to 200 photos and tap **Done**.
5. The TV downloads the photos, each scaled to fit 1920×1080, and shows how many it has.

Leave the setup screen open until the download finishes. If you leave earlier,
the dashboard finishes the download in the background within about 15 minutes.

## Changing the photos

Setup screen → **Choose photos** → scan the new QR code and choose again.
The new choice replaces the old one; photos chosen both times are not downloaded again.

## Signing out and revoking access

- **On the TV**: setup screen → **Sign out**. This revokes the TV's access and deletes the downloaded photos.
- **From your Google account** (for example if the box is lost): open
  <https://myaccount.google.com/connections>, find **Fridge Door** and remove its access.
  The photos already on the TV stay there until you sign out on the TV.
- To stop everything, delete the Google Cloud project; all clients and tokens in it stop working.
