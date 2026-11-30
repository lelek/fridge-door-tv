package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Google Photos Picker API, v1. */
final class PickerClient {
    static final int MAX_PAGE_SIZE = 100;

    private static final String BASE_URL = "https://photospicker.googleapis.com/v1";

    private final String accessToken;

    PickerClient(String accessToken) {
        this.accessToken = accessToken;
    }

    /** requestId matches the sign-in state, so Google opens the picker right after sign-in. */
    PickingSession createSession(String requestId, int maxItemCount) throws IOException {
        String url = BASE_URL + "/sessions?requestId=" + Http.urlEncode(requestId);
        JSONObject pickingConfig = new JSONObject(
                Collections.singletonMap("maxItemCount", String.valueOf(maxItemCount)));
        JSONObject body = new JSONObject(Collections.singletonMap("pickingConfig", pickingConfig));
        return PickingSession.from(call("POST", url, body));
    }

    PickingSession getSession(String sessionId) throws IOException {
        return PickingSession.from(call("GET", sessionUrl(sessionId), null));
    }

    void deleteSession(String sessionId) throws IOException {
        call("DELETE", sessionUrl(sessionId), null);
    }

    MediaPage listMediaItems(String sessionId, String pageToken) throws IOException {
        String url = BASE_URL + "/mediaItems?sessionId=" + Http.urlEncode(sessionId) + "&pageSize=" + MAX_PAGE_SIZE;
        if (!pageToken.isEmpty()) url += "&pageToken=" + Http.urlEncode(pageToken);
        JSONObject answer = call("GET", url, null);
        return new MediaPage(mediaItems(answer.optJSONArray("mediaItems")), answer.optString("nextPageToken"));
    }

    private static List<MediaItem> mediaItems(JSONArray array) {
        List<MediaItem> items = new ArrayList<>();
        if (array == null) return items;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) items.add(MediaItem.from(item));
        }
        return items;
    }

    private static String sessionUrl(String sessionId) {
        return BASE_URL + "/sessions/" + Http.urlEncode(sessionId);
    }

    private JSONObject call(String method, String url, JSONObject body) throws IOException {
        Http.Response response = Http.send(method, url, accessToken, body);
        if (!response.ok()) throw GoogleApiException.from(response);
        return response.json();
    }
}
