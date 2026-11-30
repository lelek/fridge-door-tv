package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONObject;

final class PickingSession {
    private static final long DEFAULT_POLL_INTERVAL_MS = 5000;
    private static final long DEFAULT_TIMEOUT_MS = 30 * 60_000;

    final String id;
    final String pickerUri;
    final boolean mediaItemsSet;
    final long pollIntervalMillis;
    final long timeoutMillis;

    private PickingSession(String id, String pickerUri, boolean mediaItemsSet, long pollIntervalMillis, long timeoutMillis) {
        this.id = id;
        this.pickerUri = pickerUri;
        this.mediaItemsSet = mediaItemsSet;
        this.pollIntervalMillis = pollIntervalMillis;
        this.timeoutMillis = timeoutMillis;
    }

    static PickingSession from(JSONObject json) {
        JSONObject polling = json.optJSONObject("pollingConfig");
        if (polling == null) polling = new JSONObject();
        return new PickingSession(
                json.optString("id"),
                json.optString("pickerUri"),
                json.optBoolean("mediaItemsSet"),
                durationMillis(polling.optString("pollInterval"), DEFAULT_POLL_INTERVAL_MS),
                durationMillis(polling.optString("timeoutIn"), DEFAULT_TIMEOUT_MS));
    }

    /** Protobuf duration as JSON, such as "3.5s". */
    private static long durationMillis(String duration, long fallback) {
        if (!duration.endsWith("s")) return fallback;
        try {
            return Math.round(Double.parseDouble(duration.substring(0, duration.length() - 1)) * 1000);
        } catch (NumberFormatException e) {
            return fallback;
        }
    }
}
