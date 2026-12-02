package net.gebarowski.fridgedoor;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/** The head of a request; the body stays in the stream until the request is known to be allowed. */
final class HttpRequest {
    private static final int MAX_HEADER_BYTES = 16 * 1024;

    final String method;
    final String path;
    final InputStream bodyStream;
    final int bodyLength;
    private final String query;
    private final String headers;

    private HttpRequest(String method, String target, String headers, InputStream bodyStream) {
        int queryStart = target.indexOf('?');
        this.method = method;
        this.path = queryStart < 0 ? target : target.substring(0, queryStart);
        this.query = queryStart < 0 ? "" : target.substring(queryStart + 1);
        this.headers = headers;
        this.bodyStream = bodyStream;
        String declaredLength = header("content-length");
        this.bodyLength = Integer.parseInt(declaredLength.isEmpty() ? "0" : declaredLength);
        if (bodyLength < 0) throw new IllegalArgumentException("negative body length");
    }

    static HttpRequest read(InputStream in) throws IOException {
        String head = readHead(in);
        String[] requestLine = head.substring(0, head.indexOf("\r\n")).split(" ");
        if (requestLine.length < 2) throw new IllegalArgumentException("no request line");
        return new HttpRequest(requestLine[0], requestLine[1], head.toLowerCase(Locale.ROOT), in);
    }

    boolean is(String expectedMethod, String expectedPath) {
        return method.equals(expectedMethod) && path.equals(expectedPath);
    }

    String bodyText(int limit) throws IOException {
        if (bodyLength > limit) throw new IllegalArgumentException("body too large");
        byte[] body = new byte[bodyLength];
        for (int read = 0; read < bodyLength; ) {
            int n = bodyStream.read(body, read, bodyLength - read);
            if (n < 0) throw new IOException("body cut short");
            read += n;
        }
        return new String(body, StandardCharsets.UTF_8);
    }

    void discardBody() throws IOException {
        byte[] buffer = new byte[65536];
        for (int left = bodyLength; left > 0; ) {
            int n = bodyStream.read(buffer, 0, Math.min(buffer.length, left));
            if (n < 0) return;
            left -= n;
        }
    }

    String queryParameter(String name) {
        for (String pair : query.split("&")) {
            if (pair.startsWith(name + "=")) return pair.substring(name.length() + 1);
        }
        return "";
    }

    /** Names and values come back in lower case, so secrets sent in headers are hexadecimal. */
    String header(String name) {
        for (String line : headers.split("\r\n")) {
            if (line.startsWith(name + ":")) return line.substring(name.length() + 1).trim();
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
}
