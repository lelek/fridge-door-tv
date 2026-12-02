package net.gebarowski.fridgedoor;

import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.Closeable;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * The TV's web server on the home network, up while a dashboard is on screen and there is
 * something to serve: the photo page, when switched on in the settings, and the configuration
 * page, while its session lasts. A paired phone may only see and add photos; the rest needs the
 * code of the configuration session.
 */
final class PhoneServer {
    private static final int PREFERRED_PORT = 8642;
    private static final int READ_TIMEOUT_MS = 15 * 1000;
    private static final int HEAD_DEADLINE_MS = 15 * 1000;
    private static final int REQUEST_DEADLINE_MS = 3 * 60 * 1000;
    private static final int SESSION_CHECK_MS = 5 * 1000;
    private static final int WORKERS = 4;
    private static final int WAITING_CONNECTIONS = 16;
    private static final int MAX_JSON_BYTES = 64 * 1024;
    private static final String TAG = "FridgeDoor";
    private static final String PHOTOS_PATH = "/api/photos";
    private static final String THUMBNAILS_PATH = "/api/thumbnails/";

    private static final Set<Object> dashboards = new HashSet<>();
    private static final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private static final ThreadPoolExecutor workers =
            new ThreadPoolExecutor(WORKERS, WORKERS, 60, TimeUnit.SECONDS, new ArrayBlockingQueue<>(WAITING_CONNECTIONS));

    static {
        workers.allowCoreThreadTimeOut(true);
    }

    private static PhoneServer running;
    private static ConfigSession configSession;
    private static Runnable onPaired;

    private final Context context;
    private final ServerSocket socket;

    private PhoneServer(Context context) throws IOException {
        this.context = context;
        this.socket = openSocket();
    }

    static synchronized void dashboardShown(Context context, Object dashboard) {
        dashboards.add(dashboard);
        startOrStop(context);
    }

    static synchronized void dashboardHidden(Context context, Object dashboard) {
        dashboards.remove(dashboard);
        PairedPhones.withdrawPairingKey();
        startOrStop(context);
    }

    static synchronized void settingsChanged(Context context) {
        startOrStop(context);
    }

    /** Opens a new configuration session and returns {url, code, qr}. */
    static synchronized JSONObject openConfig(Context context, ConfigSession.Listener listener) throws IOException, JSONException {
        configSession = new ConfigSession(listener);
        startOrStop(context);
        watch(configSession);
        String url = requireUrl() + "config";
        return screen(url, url + "?code=" + configSession.code).put("code", configSession.code);
    }

    /** Shows a new pairing key and returns {url, qr}. The key sits in the fragment, which browsers keep to themselves. */
    static synchronized JSONObject openPairing(Context context, Runnable paired) throws IOException, JSONException {
        startOrStop(context);
        onPaired = paired;
        String url = requireUrl();
        return screen(url, url + "#pair=" + PairedPhones.showPairingKey());
    }

    static synchronized void closeScreens() {
        PairedPhones.withdrawPairingKey();
        configSession = null;
        if (running != null) startOrStop(running.context);
    }

    private static synchronized void startOrStop(Context context) {
        boolean needed = !dashboards.isEmpty() && (configSession != null || photoAddingIsOn(context));
        if (needed && running == null) start(context.getApplicationContext());
        else if (!needed && running != null) stop();
    }

    private static void start(Context context) {
        try {
            new PhonePhotos(context).discardAbandonedUploads();
            running = new PhoneServer(context);
            new Thread(running::serve, "phone-server").start();
        } catch (IOException e) {
            Log.w(TAG, "could not start the phone page", e);
        }
    }

    private static void stop() {
        closeQuietly(running.socket);
        running = null;
    }

    private static boolean photoAddingIsOn(Context context) {
        String settings = context.getSharedPreferences("settings", Context.MODE_PRIVATE).getString("json", "{}");
        try {
            return new JSONObject(settings).optBoolean("photoAdding");
        } catch (JSONException e) {
            return false;
        }
    }

    private static void watch(ConfigSession session) {
        timer.schedule(() -> {
            if (session.isOver()) endSession(session, false);
            else if (isCurrent(session)) watch(session);
        }, SESSION_CHECK_MS, TimeUnit.MILLISECONDS);
    }

    private static synchronized boolean isCurrent(ConfigSession session) {
        return session == configSession;
    }

    private static void endSession(ConfigSession ended, boolean saved) {
        synchronized (PhoneServer.class) {
            if (!isCurrent(ended)) return;
            configSession = null;
            if (running != null) startOrStop(running.context);
        }
        if (saved) ended.listener.onSaved();
        else ended.listener.onClosed();
    }

    private static String requireUrl() throws IOException {
        if (running == null) throw new IOException("the phone page is not running");
        return "http://" + lanAddress() + ":" + running.socket.getLocalPort() + "/";
    }

    private static JSONObject screen(String url, String qrText) throws JSONException {
        return new JSONObject().put("url", url).put("qr", qrRows(qrText));
    }

    private static ServerSocket openSocket() throws IOException {
        try {
            return new ServerSocket(PREFERRED_PORT);
        } catch (IOException portTaken) {
            return new ServerSocket(0);
        }
    }

    private void serve() {
        while (!socket.isClosed()) {
            try {
                Socket client = socket.accept();
                try {
                    workers.execute(() -> answer(client));
                } catch (RejectedExecutionException tooManyConnections) {
                    closeQuietly(client);
                }
            } catch (IOException closed) {
                Log.i(TAG, "phone page: " + closed.getMessage());
            }
        }
    }

    private void answer(Socket client) {
        ScheduledFuture<?> deadline = closeAfter(client, HEAD_DEADLINE_MS);
        try {
            client.setSoTimeout(READ_TIMEOUT_MS);
            if (!isOnHomeNetwork(client.getInetAddress())) return;
            HttpRequest request = HttpRequest.read(client.getInputStream());
            deadline.cancel(false);
            deadline = closeAfter(client, REQUEST_DEADLINE_MS);
            handle(client, request);
        } catch (IllegalArgumentException | JSONException badRequest) {
            respondQuietly(client, 400);
        } catch (IOException disconnected) {
            Log.i(TAG, "phone page request: " + disconnected.getMessage());
        } catch (RuntimeException bug) {
            Log.e(TAG, "phone page request failed", bug);
            respondQuietly(client, 500);
        } finally {
            deadline.cancel(false);
            closeQuietly(client);
        }
    }

    /** Against slow clients: a read timeout alone lets a byte every few seconds hold a worker forever. */
    private static ScheduledFuture<?> closeAfter(Socket client, int milliseconds) {
        return timer.schedule(() -> closeQuietly(client), milliseconds, TimeUnit.MILLISECONDS);
    }

    private static boolean isOnHomeNetwork(InetAddress address) {
        return address instanceof Inet4Address && address.isSiteLocalAddress();
    }

    /** A page on the internet cannot reach the TV under another host name (DNS rebinding). */
    private boolean isAddressedToTv(Socket client, HttpRequest request) {
        return request.header("host").equals(client.getLocalAddress().getHostAddress() + ":" + socket.getLocalPort());
    }

    private void handle(Socket client, HttpRequest request) throws IOException, JSONException {
        if (!isAddressedToTv(client, request)) respondError(client, 403, "wrong host");
        else if (request.path.startsWith("/api/")) handleApi(client, request);
        else if (request.is("GET", "/")) sendAsset(client, "photos.html", "text/html");
        else if (request.is("GET", "/config")) sendAsset(client, "index.html", "text/html");
        else if (request.is("GET", "/phone.css")) sendAsset(client, "phone.css", "text/css");
        else if (request.is("GET", "/photos.js")) sendAsset(client, "photos.js", "text/javascript");
        else respondError(client, 404, "not found");
    }

    private void handleApi(Socket client, HttpRequest request) throws IOException, JSONException {
        if (request.is("POST", "/api/pair")) pair(client, request);
        else if (!request.header("x-code").isEmpty()) handleWithCode(client, request);
        else if (photoAddingIsOn(context) && PairedPhones.knows(context, request.header("x-token"))) handlePhotos(client, request, false);
        else respondError(client, 403, "not connected");
    }

    private void pair(Socket client, HttpRequest request) throws IOException, JSONException {
        String token = photoAddingIsOn(context)
                ? PairedPhones.pair(context, request.header("x-pair"), request.header("x-token")) : null;
        if (token == null) {
            respondError(client, 403, "wrong pairing key");
            return;
        }
        respondJson(client, new JSONObject().put("token", token));
        onPaired.run();
    }

    private void handleWithCode(Socket client, HttpRequest request) throws IOException, JSONException {
        ConfigSession session = currentSession();
        if (session == null) {
            respondError(client, 410, "closed");
        } else if (!session.accepts(request.header("x-code"))) {
            respondError(client, 403, "wrong code");
            if (session.isOver()) endSession(session, false);
        } else if (request.is("GET", "/api/session")) {
            respondJson(client, session.describe());
        } else if (request.is("GET", "/api/config")) {
            respondJson(client, PhoneConfig.publicView(DeviceConfig.load(context)));
        } else if (request.is("POST", "/api/config")) {
            DeviceConfig.saveChanges(context, PhoneConfig.changes(new JSONObject(request.bodyText(MAX_JSON_BYTES))));
            respondJson(client, new JSONObject().put("saved", true));
            endSession(session, true);
        } else {
            handlePhotos(client, request, true);
        }
    }

    private static synchronized ConfigSession currentSession() {
        return configSession;
    }

    private void handlePhotos(Socket client, HttpRequest request, boolean mayDelete) throws IOException, JSONException {
        PhonePhotos photos = new PhonePhotos(context);
        if (request.is("GET", PHOTOS_PATH)) respondJson(client, photos.list());
        else if (request.is("POST", PHOTOS_PATH)) addPhoto(client, photos, request);
        else if (request.method.equals("GET") && request.path.startsWith(THUMBNAILS_PATH)) sendThumbnail(client, photos, request.path.substring(THUMBNAILS_PATH.length()));
        else if (request.method.equals("DELETE") && mayDelete) deletePhotos(client, photos, request);
        else if (request.method.equals("DELETE")) respondError(client, 403, "deleting needs the code from the TV");
        else respondError(client, 404, "not found");
    }

    /** The body is always read, even when refused, or the phone sees a reset connection instead of the answer. */
    private static void addPhoto(Socket client, PhonePhotos photos, HttpRequest request) throws IOException, JSONException {
        String name = request.queryParameter("name");
        if (!PhonePhotos.isValidName(name) || request.bodyLength > PhonePhotos.MAX_UPLOAD_BYTES) throw new IllegalArgumentException("bad photo");
        if (!photos.hasRoom()) {
            request.discardBody();
            respondError(client, 409, "full");
            return;
        }
        File upload = photos.receive(request.bodyStream, request.bodyLength);
        try {
            respondJson(client, new JSONObject().put("added", photos.accept(name, upload)));
        } catch (PhonePhotos.FullException full) {
            respondError(client, 409, "full");
        } catch (PhonePhotos.NotAPhotoException refused) {
            respondError(client, 400, refused.getMessage());
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
        }
    }

    private static void deletePhotos(Socket client, PhonePhotos photos, HttpRequest request) throws IOException, JSONException {
        String name = request.path.startsWith(PHOTOS_PATH + "/") ? request.path.substring(PHOTOS_PATH.length() + 1) : "";
        if (request.path.equals(PHOTOS_PATH)) photos.deleteAll();
        else if (PhonePhotos.isValidName(name)) photos.delete(name);
        else throw new IllegalArgumentException("bad name");
        respondJson(client, new JSONObject().put("deleted", true));
    }

    private static void sendThumbnail(Socket client, PhonePhotos photos, String name) throws IOException, JSONException {
        if (!PhonePhotos.isValidName(name)) throw new IllegalArgumentException("bad name");
        byte[] thumbnail;
        try {
            thumbnail = photos.thumbnail(name);
        } catch (IOException missing) {
            respondError(client, 404, "not found");
            return;
        }
        respond(client, 200, "image/jpeg", thumbnail);
    }

    private void sendAsset(Socket client, String name, String type) throws IOException {
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        try (InputStream in = context.getAssets().open("config/" + name)) {
            for (int n; (n = in.read(buffer)) > 0; ) content.write(buffer, 0, n);
        }
        respond(client, 200, type + "; charset=utf-8", content.toByteArray());
    }

    private static void respondJson(Socket client, JSONObject body) throws IOException {
        respond(client, 200, "application/json", body.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void respondError(Socket client, int status, String error) throws IOException, JSONException {
        respond(client, status, "application/json", new JSONObject().put("error", error).toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void respondQuietly(Socket client, int status) {
        try {
            respondError(client, status, "bad request");
        } catch (IOException | JSONException disconnected) {
            Log.i(TAG, "phone page: " + disconnected.getMessage());
        }
    }

    private static void respond(Socket client, int status, String type, byte[] content) throws IOException {
        String head = "HTTP/1.1 " + status + " " + reason(status) + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + content.length + "\r\n"
                + "Cache-Control: no-store\r\n"
                + "X-Content-Type-Options: nosniff\r\n"
                + "X-Frame-Options: DENY\r\n"
                + "Referrer-Policy: no-referrer\r\n"
                + "Connection: close\r\n\r\n";
        OutputStream out = client.getOutputStream();
        out.write(head.getBytes(StandardCharsets.US_ASCII));
        out.write(content);
        out.flush();
    }

    private static String reason(int status) {
        switch (status) {
            case 200: return "OK";
            case 400: return "Bad Request";
            case 403: return "Forbidden";
            case 404: return "Not Found";
            case 409: return "Conflict";
            case 410: return "Gone";
            default: return "Internal Server Error";
        }
    }

    private static void closeQuietly(Closeable socket) {
        try {
            socket.close();
        } catch (IOException ignored) {
            Log.i(TAG, "phone page connection was already closed");
        }
    }

    private static String lanAddress() throws IOException {
        for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!network.isUp() || network.isLoopback()) continue;
            for (InetAddress address : Collections.list(network.getInetAddresses())) {
                if (isOnHomeNetwork(address)) return address.getHostAddress();
            }
        }
        throw new IOException("no home network address");
    }

    private static JSONArray qrRows(String text) {
        QrCode qr = QrCode.encode(text);
        JSONArray rows = new JSONArray();
        for (int y = 0; y < qr.size; y++) {
            StringBuilder row = new StringBuilder(qr.size);
            for (int x = 0; x < qr.size; x++) row.append(qr.isDark(x, y) ? '1' : '0');
            rows.put(row.toString());
        }
        return rows;
    }
}
