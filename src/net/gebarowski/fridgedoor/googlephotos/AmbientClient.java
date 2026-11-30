package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Google Photos Ambient API, v1. */
final class AmbientClient {
    static final int MAX_PAGE_SIZE = 100;

    private static final String BASE_URL = "https://photosambient.googleapis.com/v1";

    private final String accessToken;

    AmbientClient(String accessToken) {
        this.accessToken = accessToken;
    }

    AmbientDevice createDevice(String requestId, String displayName) throws IOException {
        String url = BASE_URL + "/devices?requestId=" + Http.urlEncode(requestId);
        JSONObject body = new JSONObject(Collections.singletonMap("displayName", displayName));
        return AmbientDevice.from(call("POST", url, body));
    }

    AmbientDevice getDevice(String deviceId) throws IOException {
        return AmbientDevice.from(call("GET", deviceUrl(deviceId), null));
    }

    void deleteDevice(String deviceId) throws IOException {
        call("DELETE", deviceUrl(deviceId), null);
    }

    MediaPage listMediaItems(String deviceId, String pageToken) throws IOException {
        String url = BASE_URL + "/mediaItems?deviceId=" + Http.urlEncode(deviceId) + "&pageSize=" + MAX_PAGE_SIZE;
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

    private static String deviceUrl(String deviceId) {
        return BASE_URL + "/devices/" + Http.urlEncode(deviceId);
    }

    private JSONObject call(String method, String url, JSONObject body) throws IOException {
        Http.Response response = Http.send(method, url, accessToken, body);
        if (!response.ok()) throw GoogleApiException.from(response);
        return response.json();
    }
}
