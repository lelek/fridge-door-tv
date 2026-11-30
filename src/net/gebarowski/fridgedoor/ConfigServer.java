package net.gebarowski.fridgedoor;

import android.content.Context;
import android.util.Log;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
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
 * A short-lived web page on the home network where a phone enters the configuration.
 * It runs only when started from the TV, needs the one-time code shown there, and stops
 * after a save, after five minutes without requests, or after repeated wrong codes.
 */
final class ConfigServer {
    interface Listener {
        void onSaved();

        void onClosed();
    }

    private static final int PREFERRED_PORT = 8642;
    private static final int IDLE_MS = 5 * 60 * 1000;
    private static final int MAX_WRONG_CODES = 5;
    private static final int MAX_HEADER_BYTES = 16 * 1024;
    private static final int MAX_BODY_BYTES = 64 * 1024;
    private static final String TAG = "FridgeDoor";

    private static ConfigServer running;

    private final Context context;
    private final Listener listener;
    private final ServerSocket socket;
    private final String code;
    private int wrongCodes;

    private ConfigServer(Context context, Listener listener) throws IOException {
        this.context = context.getApplicationContext();
        this.listener = listener;
        this.socket = openSocket();
        this.socket.setSoTimeout(IDLE_MS);
        this.code = String.format(Locale.ROOT, "%06d", new SecureRandom().nextInt(1_000_000));
    }

    /** Starts the page, replacing one already running, and returns {url, code, qr}. */
    static synchronized JSONObject start(Context context, Listener listener) throws IOException, JSONException {
        stop();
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
        } else if (request.path.equals("/api/config")) {
            handleApi(client, request);
        } else {
            respond(client, 404, "text/plain", "not found");
        }
    }

    private void handleApi(Socket client, Request request) throws IOException {
        if (!code.equals(request.header("x-code"))) {
            respond(client, 403, "application/json", "{\"error\":\"wrong code\"}");
            if (++wrongCodes >= MAX_WRONG_CODES) finish(false);
            return;
        }
        try {
            if (request.method.equals("GET")) {
                respond(client, 200, "application/json", PhoneConfig.publicView(DeviceConfig.load(context)).toString());
            } else if (request.method.equals("POST")) {
                DeviceConfig.saveChanges(context, PhoneConfig.changes(new JSONObject(request.body)));
                respond(client, 200, "application/json", "{\"saved\":true}");
                finish(true);
            } else {
                respond(client, 405, "text/plain", "method not allowed");
            }
        } catch (JSONException invalid) {
            respond(client, 400, "application/json", JSONObject.quote(invalid.getMessage()));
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
        byte[] content = body.getBytes(StandardCharsets.UTF_8);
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
        final String headers;
        final String body;

        private Request(String method, String path, String headers, String body) {
            this.method = method;
            this.path = path;
            this.headers = headers;
            this.body = body;
        }

        static Request read(InputStream in) throws IOException {
            String head = readHead(in);
            String[] requestLine = head.substring(0, head.indexOf("\r\n")).split(" ");
            if (requestLine.length < 2) throw new IllegalArgumentException("no request line");
            String path = requestLine[1].replaceFirst("\\?.*$", "");
            Request withoutBody = new Request(requestLine[0], path, head.toLowerCase(Locale.ROOT), "");
            int length = Integer.parseInt(withoutBody.header("content-length").isEmpty() ? "0" : withoutBody.header("content-length"));
            if (length < 0 || length > MAX_BODY_BYTES) throw new IllegalArgumentException("body too large");
            byte[] body = new byte[length];
            for (int read = 0; read < length; ) {
                int n = in.read(body, read, length - read);
                if (n < 0) throw new IOException("body cut short");
                read += n;
            }
            return new Request(requestLine[0], path, withoutBody.headers, new String(body, StandardCharsets.UTF_8));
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
