package net.gebarowski.fridgedoor.googlephotos;

import org.json.JSONObject;

final class AmbientDevice {
    private static final long DEFAULT_POLL_INTERVAL_MS = 5000;

    final String id;
    final boolean mediaSourcesSet;
    final long pollIntervalMillis;

    private AmbientDevice(String id, boolean mediaSourcesSet, long pollIntervalMillis) {
        this.id = id;
        this.mediaSourcesSet = mediaSourcesSet;
        this.pollIntervalMillis = pollIntervalMillis;
    }

    static AmbientDevice from(JSONObject json) {
        JSONObject polling = json.optJSONObject("pollingConfig");
        String interval = polling == null ? "" : polling.optString("pollInterval");
        return new AmbientDevice(json.optString("id"), json.optBoolean("mediaSourcesSet"), durationMillis(interval));
    }

    /** Protobuf duration as JSON, such as "3.5s". */
    private static long durationMillis(String duration) {
        if (!duration.endsWith("s")) return DEFAULT_POLL_INTERVAL_MS;
        try {
            return Math.round(Double.parseDouble(duration.substring(0, duration.length() - 1)) * 1000);
        } catch (NumberFormatException e) {
            return DEFAULT_POLL_INTERVAL_MS;
        }
    }
}
