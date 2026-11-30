package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;

final class Http {
    private static final int CONNECT_TIMEOUT_MS = 15000;
    private static final int READ_TIMEOUT_MS = 60000;
    private static final String USER_AGENT = "FridgeDoorTV/1.0";

    private Http() {}

    static final class Response {
        final int code;
        final String body;

        Response(int code, String body) {
            this.code = code;
            this.body = body;
        }

        boolean ok() {
            return code >= 200 && code < 300;
        }

        JSONObject json() throws IOException {
            if (body.isEmpty()) return new JSONObject();
            try {
                return new JSONObject(body);
            } catch (JSONException e) {
                throw new IOException("Not JSON (HTTP " + code + ")", e);
            }
        }
    }

    static Response postForm(String url, Map<String, String> fields) throws IOException {
        HttpURLConnection c = open("POST", url, null);
        c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
        write(c, formEncode(fields));
        return readResponse(c);
    }

    static Response send(String method, String url, String bearerToken, JSONObject body) throws IOException {
        HttpURLConnection c = open(method, url, bearerToken);
        if (body != null) {
            c.setRequestProperty("Content-Type", "application/json");
            write(c, body.toString());
        }
        return readResponse(c);
    }

    static void download(String url, String bearerToken, File target) throws IOException {
        HttpURLConnection c = open("GET", url, bearerToken);
        if (c.getResponseCode() != 200) throw new IOException("HTTP " + c.getResponseCode() + " for a photo");
        try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(target)) {
            copy(in, out);
        }
    }

    static String urlEncode(String value) {
        try {
            return URLEncoder.encode(value, StandardCharsets.UTF_8.name());
        } catch (java.io.UnsupportedEncodingException e) {
            throw new AssertionError(e);
        }
    }

    private static HttpURLConnection open(String method, String url, String bearerToken) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setRequestMethod(method);
        c.setConnectTimeout(CONNECT_TIMEOUT_MS);
        c.setReadTimeout(READ_TIMEOUT_MS);
        c.setRequestProperty("User-Agent", USER_AGENT);
        if (bearerToken != null) c.setRequestProperty("Authorization", "Bearer " + bearerToken);
        return c;
    }

    private static void write(HttpURLConnection c, String body) throws IOException {
        c.setDoOutput(true);
        try (OutputStream out = c.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
    }

    private static Response readResponse(HttpURLConnection c) throws IOException {
        int code = c.getResponseCode();
        InputStream in = code < 400 ? c.getInputStream() : c.getErrorStream();
        return new Response(code, in == null ? "" : readText(in));
    }

    private static String formEncode(Map<String, String> fields) {
        StringBuilder form = new StringBuilder();
        for (Map.Entry<String, String> field : fields.entrySet()) {
            if (form.length() > 0) form.append('&');
            form.append(urlEncode(field.getKey())).append('=').append(urlEncode(field.getValue()));
        }
        return form.toString();
    }

    private static String readText(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (InputStream source = in) {
            copy(source, out);
        }
        return out.toString(StandardCharsets.UTF_8.name());
    }

    private static void copy(InputStream in, OutputStream out) throws IOException {
        byte[] buffer = new byte[65536];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
    }
}
