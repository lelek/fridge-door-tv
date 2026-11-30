package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONObject;
import java.io.IOException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/** OAuth 2.0 for TVs and limited-input devices. */
final class OAuthClient {
    static final String SCOPE = "https://www.googleapis.com/auth/photospicker.mediaitems.readonly";

    private static final String DEVICE_CODE_URL = "https://oauth2.googleapis.com/device/code";
    private static final String TOKEN_URL = "https://oauth2.googleapis.com/token";
    private static final String REVOKE_URL = "https://oauth2.googleapis.com/revoke";
    private static final String DEVICE_CODE_GRANT = "urn:ietf:params:oauth:grant-type:device_code";
    private static final int DEFAULT_POLL_SECONDS = 5;

    private final ClientConfig client;

    OAuthClient(ClientConfig client) {
        this.client = client;
    }

    /**
     * state carries the requestId of the first picking session, so Google sends the user
     * straight on to the picker after sign-in. Google's photo docs show this call as JSON.
     */
    DeviceCode requestDeviceCode(String state) throws IOException {
        Map<String, String> request = new HashMap<>();
        request.put("client_id", client.clientId);
        request.put("scope", SCOPE);
        request.put("state", state);
        JSONObject answer = expectOk(Http.send("POST", DEVICE_CODE_URL, null, new JSONObject(request)));
        long now = System.currentTimeMillis();
        return new DeviceCode(
                answer.optString("device_code"),
                answer.optString("user_code"),
                answer.optString("verification_url"),
                now + answer.optLong("expires_in") * 1000,
                answer.optLong("interval", DEFAULT_POLL_SECONDS) * 1000);
    }

    /** Throws GoogleApiException with status authorization_pending until the user has signed in. */
    Tokens pollForTokens(DeviceCode code) throws IOException {
        Map<String, String> form = clientFields();
        form.put("device_code", code.deviceCode);
        form.put("grant_type", DEVICE_CODE_GRANT);
        return tokensFrom(expectOk(Http.postForm(TOKEN_URL, form)), "");
    }

    Tokens refresh(String refreshToken) throws IOException {
        Map<String, String> form = clientFields();
        form.put("refresh_token", refreshToken);
        form.put("grant_type", "refresh_token");
        return tokensFrom(expectOk(Http.postForm(TOKEN_URL, form)), refreshToken);
    }

    void revoke(String token) throws IOException {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("token", token);
        expectOk(Http.postForm(REVOKE_URL, form));
    }

    private Map<String, String> clientFields() {
        Map<String, String> form = new LinkedHashMap<>();
        form.put("client_id", client.clientId);
        form.put("client_secret", client.clientSecret);
        return form;
    }

    private static Tokens tokensFrom(JSONObject answer, String knownRefreshToken) {
        return new Tokens(
                answer.optString("access_token"),
                answer.optString("refresh_token", knownRefreshToken),
                System.currentTimeMillis() + answer.optLong("expires_in") * 1000);
    }

    private static JSONObject expectOk(Http.Response response) throws IOException {
        if (!response.ok()) throw GoogleApiException.from(response);
        return response.json();
    }
}
