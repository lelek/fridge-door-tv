package net.gebarowski.fridgedoor;

import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Collections;
import java.util.Locale;

/**
 * A short-lived web page on the home network where a phone enters the configuration and
 * sends photos. It runs only when started from the TV, needs the one-time code shown there,
 * and stops after a save, after repeated wrong codes, after IDLE_MS without requests (the open
 * page asks every half minute while it is on screen) or MAX_OPEN_MS after it started.
 */
final class ConfigServer {
    interface Listener {
        void onSaved();

        void onClosed();
    }

    private static final int PREFERRED_PORT = 8642;
    private static final int IDLE_MS = 15 * 60 * 1000;
    private static final long MAX_OPEN_MS = 60 * 60 * 1000;
    private static final int MAX_WRONG_CODES = 5;
    private static final int MAX_HEADER_BYTES = 16 * 1024;
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final String TAG = "FridgeDoor";
    private static final String PHOTOS_PATH = "/api/photos";
    private static final String THUMBNAILS_PATH = "/api/thumbnails/";
    private static final String SESSION_PATH = "/api/session";

    private static ConfigServer running;

    private final Context context;
    private final Listener listener;
    private final ServerSocket socket;
    private final String code;
    private final long closesAt = System.currentTimeMillis() + MAX_OPEN_MS;
    private int wrongCodes;

    private ConfigServer(Context context, Listener listener) throws IOException {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.socket = openSocket();
        this.code = String.format(Locale.ROOT, "%06d", new SecureRandom().nextInt(1_000_000));
    }

    /** Starts the page, replacing one already running, and returns {url, code, qr}. */
    static synchronized JSONObject start(Context context, Listener listener) throws IOException, JSONException {
        stop();
        new PhonePhotos(context).discardAbandonedUploads();
        ConfigServer server = new ConfigServer(context, listener);
        running = server;
        new Thread(server::serve, "config-server").start();
        String url = "http://" + lanAddress() + ":" + server.socket.getLocalPort() + "/";
        return new JSONObject()
                .put("url", url)
                .put("code", server.code)
                .put("qr", qrRows(url + "?code=" + server.code));
    }

    static synchronized void stop() {
        if (running == null) return;
        running.close();
        running = null;
    }

    private static ServerSocket openSocket() throws IOException {
        try {
            return new ServerSocket(PREFERRED_PORT);
        } catch (IOException portTaken) {
            return new ServerSocket(0);
        }
    }

    private void serve() {
        try {
            while (!socket.isClosed()) {
                long openFor = openForMs();
                if (openFor <= 0) throw new SocketTimeoutException("open too long");
                socket.setSoTimeout((int) Math.min(IDLE_MS, openFor));
                try (Socket client = socket.accept()) {
                    client.setSoTimeout(15000);
                    handle(client);
                }
            }
        } catch (SocketTimeoutException idle) {
            finish(false);
        } catch (IOException closed) {
            Log.i(TAG, "configuration page closed: " + closed.getMessage());
        }
    }

    private void handle(Socket client) throws IOException {
        Request request;
        try {
            request = Request.read(client.getInputStream());
        } catch (IOException | IllegalArgumentException badRequest) {
            respond(client, 400, "text/plain", "bad request");
            return;
        }
        if (request.method.equals("GET") && (request.path.equals("/") || request.path.equals("/index.html"))) {
            respond(client, 200, "text/html; charset=utf-8", asset("config/index.html"));
        } else if (request.path.startsWith("/api/")) {
            if (hasCode(client, request)) handleApi(client, request);
        } else {
            respond(client, 404, "text/plain", "not found");
        }
    }

    private boolean hasCode(Socket client, Request request) throws IOException {
        if (code.equals(request.header("x-code"))) return true;
        respond(client, 403, "application/json", "{\"error\":\"wrong code\"}");
        if (++wrongCodes >= MAX_WRONG_CODES) finish(false);
        return false;
    }

    private void handleApi(Socket client, Request request) throws IOException {
        try {
            if (request.path.equals(SESSION_PATH)) sendSession(client);
            else if (request.path.equals("/api/config")) handleConfig(client, request);
            else if (request.path.equals(PHOTOS_PATH) || request.path.startsWith(PHOTOS_PATH + "/")) handlePhotos(client, request);
            else if (request.path.startsWith(THUMBNAILS_PATH)) sendThumbnail(client, request.path.substring(THUMBNAILS_PATH.length()));
            else respond(client, 404, "text/plain", "not found");
        } catch (JSONException invalid) {
            respond(client, 400, "application/json", JSONObject.quote(invalid.getMessage()));
        } catch (RuntimeException bug) {
            Log.e(TAG, "configuration page request failed", bug);
            respond(client, 500, "text/plain", "internal error");
        }
    }

    private long openForMs() {
        return closesAt - System.currentTimeMillis();
    }

    /** {idleMs, openForMs}: the page shows when it closes, and asking keeps it open. */
    private void sendSession(Socket client) throws IOException, JSONException {
        JSONObject session = new JSONObject().put("idleMs", IDLE_MS).put("openForMs", openForMs());
        respond(client, 200, "application/json", session.toString());
    }

    private void handleConfig(Socket client, Request request) throws IOException, JSONException {
        if (request.method.equals("GET")) {
            respond(client, 200, "application/json", PhoneConfig.publicView(DeviceConfig.load(context)).toString());
        } else if (request.method.equals("POST")) {
            DeviceConfig.saveChanges(context, PhoneConfig.changes(new JSONObject(request.bodyText())));
            respond(client, 200, "application/json", "{\"saved\":true}");
            finish(true);
        } else {
            respond(client, 405, "text/plain", "method not allowed");
        }
    }

    /** GET lists, POST ?name= adds one photo, DELETE /api/photos/{name} removes one, DELETE /api/photos removes all. */
    private void handlePhotos(Socket client, Request request) throws IOException, JSONException {
        PhonePhotos photos = new PhonePhotos(context);
        String name = request.path.startsWith(PHOTOS_PATH + "/") ? request.path.substring(PHOTOS_PATH.length() + 1) : "";
        if (request.method.equals("GET") && name.isEmpty()) {
            respond(client, 200, "application/json", photos.list().toString());
        } else if (request.method.equals("POST") && name.isEmpty()) {
            addPhoto(client, photos, request);
        } else if (request.method.equals("DELETE") && name.isEmpty()) {
            photos.deleteAll();
            respond(client, 200, "application/json", "{\"deleted\":true}");
        } else if (request.method.equals("DELETE") && PhonePhotos.isValidName(name)) {
            photos.delete(name);
            respond(client, 200, "application/json", "{\"deleted\":true}");
        } else {
            respond(client, 400, "text/plain", "bad photo request");
        }
    }

    /** The body is always read, even when refused, or the phone sees a reset connection instead of the answer. */
    private static void addPhoto(Socket client, PhonePhotos photos, Request request) throws IOException {
        if (!photos.hasRoom()) {
            discard(request.bodyStream, request.bodyLength);
            respond(client, 409, "application/json", "{\"error\":\"full\"}");
            return;
        }
        File upload = photos.receive(request.bodyStream, request.bodyLength);
        String name = request.queryParameter("name");
        if (!PhonePhotos.isValidName(name)) {
            upload.delete();
            respond(client, 400, "application/json", "{\"error\":\"bad name\"}");
            return;
        }
        try {
            boolean added = photos.accept(name, upload);
            respond(client, 200, "application/json", "{\"added\":" + added + "}");
        } catch (PhonePhotos.FullException full) {
            respond(client, 409, "application/json", "{\"error\":\"full\"}");
        } catch (IOException notAPhoto) {
            respond(client, 400, "application/json", JSONObject.quote(notAPhoto.getMessage()));
        } catch (InterruptedException stopping) {
            Thread.currentThread().interrupt();
            respond(client, 500, "text/plain", "stopping");
        }
    }

    private static void discard(InputStream in, int length) throws IOException {
        byte[] buffer = new byte[65536];
        for (int left = length; left > 0; ) {
            int n = in.read(buffer, 0, Math.min(buffer.length, left));
            if (n < 0) return;
            left -= n;
        }
    }

    private void sendThumbnail(Socket client, String name) throws IOException {
        if (!PhonePhotos.isValidName(name)) {
            respond(client, 400, "text/plain", "bad name");
            return;
        }
        try {
            respond(client, 200, "image/jpeg", new PhonePhotos(context).thumbnail(name));
        } catch (IOException missing) {
            respond(client, 404, "text/plain", "not found");
        }
    }

    private void finish(boolean saved) {
        synchronized (ConfigServer.class) {
            if (running == this) running = null;
        }
        close();
        if (saved) listener.onSaved();
        else listener.onClosed();
    }

    private void close() {
        try {
            socket.close();
        } catch (IOException ignored) {
            Log.i(TAG, "configuration page was already closed");
        }
    }

    private String asset(String name) throws IOException {
        try (InputStream in = context.getAssets().open(name)) {
            return new String(readAll(in, Integer.MAX_VALUE), StandardCharsets.UTF_8);
        }
    }

    private static void respond(Socket client, int status, String type, String body) throws IOException {
        respond(client, status, type, body.getBytes(StandardCharsets.UTF_8));
    }

    private static void respond(Socket client, int status, String type, byte[] content) throws IOException {
        String head = "HTTP/1.1 " + status + " " + reason(status) + "\r\n"
                + "Content-Type: " + type + "\r\n"
                + "Content-Length: " + content.length + "\r\n"
                + "Cache-Control: no-store\r\n"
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
            case 500: return "Internal Server Error";
            default: return "Method Not Allowed";
        }
    }

    private static String lanAddress() throws IOException {
        for (NetworkInterface network : Collections.list(NetworkInterface.getNetworkInterfaces())) {
            if (!network.isUp() || network.isLoopback()) continue;
            for (InetAddress address : Collections.list(network.getInetAddresses())) {
                if (address instanceof Inet4Address && address.isSiteLocalAddress()) return address.getHostAddress();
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

    private static byte[] readAll(InputStream in, int limit) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        for (int n; (n = in.read(buffer)) > 0; ) {
            out.write(buffer, 0, n);
            if (out.size() > limit) throw new IOException("too large");
        }
        return out.toByteArray();
    }

    private static final class Request {
        final String method;
        final String path;
        final String query;
        final String headers;
        final InputStream bodyStream;
        final int bodyLength;
        private byte[] body = new byte[0];

        private Request(String method, String target, String headers, InputStream bodyStream) {
            int queryStart = target.indexOf('?');
            this.method = method;
            this.path = queryStart < 0 ? target : target.substring(0, queryStart);
            this.query = queryStart < 0 ? "" : target.substring(queryStart + 1);
            this.headers = headers;
            this.bodyStream = bodyStream;
            String declaredLength = header("content-length");
            this.bodyLength = Integer.parseInt(declaredLength.isEmpty() ? "0" : declaredLength);
        }

        /** A photo upload stays in the stream, to be written straight to a file; other bodies are read here. */
        static Request read(InputStream in) throws IOException {
            String head = readHead(in);
            String[] requestLine = head.substring(0, head.indexOf("\r\n")).split(" ");
            if (requestLine.length < 2) throw new IllegalArgumentException("no request line");
            Request request = new Request(requestLine[0], requestLine[1], head.toLowerCase(Locale.ROOT), in);
            int limit = request.isPhotoUpload() ? PhonePhotos.MAX_UPLOAD_BYTES : MAX_BODY_BYTES;
            if (request.bodyLength < 0 || request.bodyLength > limit) throw new IllegalArgumentException("body too large");
            if (!request.isPhotoUpload()) request.body = readBody(in, request.bodyLength);
            return request;
        }

        private boolean isPhotoUpload() {
            return method.equals("POST") && path.equals(PHOTOS_PATH);
        }

        private static byte[] readBody(InputStream in, int length) throws IOException {
            byte[] body = new byte[length];
            for (int read = 0; read < length; ) {
                int n = in.read(body, read, length - read);
                if (n < 0) throw new IOException("body cut short");
                read += n;
            }
            return body;
        }

        String bodyText() {
            return new String(body, StandardCharsets.UTF_8);
        }

        String queryParameter(String name) {
            for (String pair : query.split("&")) {
                if (pair.startsWith(name + "=")) return pair.substring(name.length() + 1);
            }
            return "";
        }

        private static String readHead(InputStream in) throws IOException {
            ByteArrayOutputStream head = new ByteArrayOutputStream();
            int matched = 0;
            byte[] end = {'\r', '\n', '\r', '\n'};
            while (matched < end.length) {
                int b = in.read();
                if (b < 0) throw new IOException("connection closed");
                head.write(b);
                matched = b == end[matched] ? matched + 1 : (b == '\r' ? 1 : 0);
                if (head.size() > MAX_HEADER_BYTES) throw new IllegalArgumentException("headers too large");
            }
            return head.toString(StandardCharsets.US_ASCII.name());
        }

        String header(String name) {
            for (String line : headers.split("\r\n")) {
                if (line.startsWith(name + ":")) return line.substring(name.length() + 1).trim();
            }
            return "";
        }
    }
}
