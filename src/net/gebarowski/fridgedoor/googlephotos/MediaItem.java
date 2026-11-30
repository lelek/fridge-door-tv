package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONObject;

final class MediaItem {
    final String id;
    final String baseUrl;
    final String mimeType;

    private MediaItem(String id, String baseUrl, String mimeType) {
        this.id = id;
        this.baseUrl = baseUrl;
        this.mimeType = mimeType;
    }

    static MediaItem from(JSONObject json) {
        JSONObject file = json.optJSONObject("mediaFile");
        if (file == null) file = new JSONObject();
        return new MediaItem(json.optString("id"), file.optString("baseUrl"), file.optString("mimeType"));
    }

    boolean isPhoto() {
        return !id.isEmpty() && !baseUrl.isEmpty() && mimeType.startsWith("image/");
    }
}
