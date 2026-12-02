package net.gebarowski.fridgedoor;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.util.Log;
import android.webkit.ConsoleMessage;
import android.webkit.WebChromeClient;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.view.Window;
import android.view.WindowManager;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Builds the dashboard WebView and the JS bridge it uses for config and network. */
final class Dashboard {
    private Dashboard() {}

    /**
     * interactive: the launchable app, where the remote can open the settings menu.
     * settings: start with that menu open.
     */
    static WebView create(Context ctx, Window window, boolean interactive, boolean settings) {
        WebView web = new WebView(ctx);
        web.setBackgroundColor(Color.BLACK);
        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(true);  // photos are cached as files and shown from disk
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onConsoleMessage(ConsoleMessage m) {
                Log.i("FridgeDoor", m.message() + " @" + m.lineNumber());
                return true;
            }
        });
        web.addJavascriptInterface(new Bridge(ctx, web, window, interactive), "Android");
        web.loadUrl("file:///android_asset/index.html" + (settings ? "#settings" : ""));
        return web;
    }

    static final class Bridge {
        private final Context ctx;
        private final WebView web;
        private final boolean interactive;
        private final Window window;
        private final SharedPreferences prefs;
        private final PhotoLibrary photos;
        private final ExecutorService pool = Executors.newFixedThreadPool(3);

        Bridge(Context ctx, WebView web, Window window, boolean interactive) {
            this.ctx = ctx;
            this.web = web;
            this.interactive = interactive;
            this.window = window;
            this.prefs = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE);
            this.photos = new PhotoLibrary(ctx);
        }

        @JavascriptInterface
        public boolean interactive() {
            return interactive;
        }

        /** While on, the TV does not go to sleep; off lets its own sleep timer switch it off at night. */
        @JavascriptInterface
        public void keepAwake(final boolean on) {
            web.post(() -> {
                if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
            });
        }

        /** Opens the phone configuration page; returns {url, code, qr} or {error}. */
        @JavascriptInterface
        public String startConfigPage() {
            try {
                return PhoneServer.openConfig(ctx, new ConfigPageListener(this)).toString();
            } catch (Exception e) {
                return JSONObject.quote(String.valueOf(e)).replaceFirst("^", "{\"error\":") + "}";
            }
        }

        /** Opens the screen that connects a phone for adding photos; returns {url, qr} or {error}. */
        @JavascriptInterface
        public String startPairing() {
            try {
                return PhoneServer.openPairing(ctx, () -> callPage("window.__phonePaired && window.__phonePaired()")).toString();
            } catch (Exception e) {
                return JSONObject.quote(String.valueOf(e)).replaceFirst("^", "{\"error\":") + "}";
            }
        }

        @JavascriptInterface
        public void disconnectPhones() {
            PairedPhones.forgetAll(ctx);
        }

        @JavascriptInterface
        public void stopConfigPage() {
            PhoneServer.closeScreens();
        }

        private void callPage(String js) {
            web.post(() -> web.evaluateJavascript(js, null));
        }

        /** location.reload() called from evaluateJavascript does nothing in this WebView; WebView.reload() works. */
        private void reloadPage() {
            web.post(web::reload);
        }

        private static final class ConfigPageListener implements ConfigSession.Listener {
            private final Bridge bridge;

            ConfigPageListener(Bridge bridge) {
                this.bridge = bridge;
            }

            @Override
            public void onSaved() {
                bridge.callPage("window.__configClosed && window.__configClosed()");
                bridge.reloadPage();
            }

            @Override
            public void onClosed() {
                bridge.callPage("window.__configClosed && window.__configClosed()");
            }
        }

        /** Choices made in the on-screen menu, as a JSON object. */
        @JavascriptInterface
        public void saveSettings(String json) {
            prefs.edit().putString("json", json).apply();
            PhoneServer.settingsChanged(ctx);
        }

        /**
         * Contents of a JSON file in the app's external files dir, or "{}". The page reads
         * config.json, then the menu's settings, then debug.json, which adb can push
         * without touching config.json.
         */
        @JavascriptInterface
        public String config(String name) {
            if (name.equals("settings")) return prefs.getString("json", "{}");
            if (name.equals("config.json")) return DeviceConfig.load(ctx).toString();
            if (!name.matches("[a-z]+\\.json")) return "{}";
            File f = new File(ctx.getExternalFilesDir(null), name);
            try (InputStream in = new FileInputStream(f)) {
                return read(in);
            } catch (Exception e) {
                return "{}";
            }
        }

        /** Fetches url off the UI thread, then calls window.__fetched(id, ok, body). */
        @JavascriptInterface
        public void fetch(final int id, final String url) {
            pool.execute(() -> {
                try {
                    HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    c.setInstanceFollowRedirects(true);
                    c.setRequestProperty("User-Agent", "FridgeDoorTV/1.0");
                    int code = c.getResponseCode();
                    boolean ok = code >= 200 && code < 300;
                    InputStream in = ok ? c.getInputStream() : c.getErrorStream();
                    respond(id, ok, in == null ? ("HTTP " + code) : read(in));
                } catch (Exception e) {
                    respond(id, false, String.valueOf(e));
                }
            });
        }

        /** File URLs of the photos stored on the device, as a JSON array. */
        @JavascriptInterface
        public String localPhotos() {
            return photos.localPhotoUrls().toString();
        }

        /**
         * Makes a photo ready to show, off the UI thread, then calls window.__fetched(id, ok, json)
         * with {src, tint, tintDeep, accent}. Remote photos are downloaded first: the WebView's own
         * image loader stalls on some TVs. Colours are read here because the page cannot read
         * pixels of file:// images.
         */
        @JavascriptInterface
        public void preparePhoto(final int id, final String url) {
            pool.execute(() -> {
                try {
                    respond(id, true, photos.prepare(url));
                } catch (Exception e) {
                    respond(id, false, String.valueOf(e));
                }
            });
        }

        private void respond(int id, boolean ok, String body) {
            final String js = "window.__fetched(" + id + "," + ok + "," + JSONObject.quote(body) + ")";
            web.post(() -> web.evaluateJavascript(js, null));
        }

        private static String read(InputStream in) throws java.io.IOException {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            for (int n; (n = in.read(buf)) > 0; ) out.write(buf, 0, n);
            in.close();
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
