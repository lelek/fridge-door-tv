package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONObject;

final class MediaItem {
    final String id;
    final String type;
    final String baseUrl;

    private MediaItem(String id, String type, String baseUrl) {
        this.id = id;
        this.type = type;
        this.baseUrl = baseUrl;
    }

    static MediaItem from(JSONObject json) {
        JSONObject file = json.optJSONObject("mediaFile");
        String baseUrl = file == null ? "" : file.optString("baseUrl");
        return new MediaItem(json.optString("id"), json.optString("type"), baseUrl);
    }

    boolean isPhoto() {
        return "PHOTO".equals(type) && !id.isEmpty() && !baseUrl.isEmpty();
    }
}
