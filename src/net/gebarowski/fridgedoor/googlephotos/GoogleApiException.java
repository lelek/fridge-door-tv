package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;

/** An error answer from a Google endpoint, with its status such as NOT_FOUND or slow_down. */
final class GoogleApiException extends IOException {
    final int httpCode;
    final String status;

    private GoogleApiException(int httpCode, String status, String message) {
        super("HTTP " + httpCode + " " + status + ": " + message);
        this.httpCode = httpCode;
        this.status = status;
    }

    boolean is(String expectedStatus) {
        return expectedStatus.equals(status);
    }

    static GoogleApiException from(Http.Response response) {
        try {
            JSONObject body = new JSONObject(response.body);
            Object error = body.opt("error");
            if (error instanceof JSONObject) return fromApiError(response.code, (JSONObject) error);
            if (error instanceof String) return fromOAuthError(response.code, (String) error, body);
        } catch (JSONException ignored) {
        }
        return new GoogleApiException(response.code, "", response.body);
    }

    private static GoogleApiException fromApiError(int httpCode, JSONObject error) {
        return new GoogleApiException(httpCode, error.optString("status"), error.optString("message"));
    }

    private static GoogleApiException fromOAuthError(int httpCode, String error, JSONObject body) {
        return new GoogleApiException(httpCode, error, body.optString("error_description", error));
    }
}
