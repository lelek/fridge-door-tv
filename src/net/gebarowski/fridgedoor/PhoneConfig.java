package net.gebarowski.fridgedoor;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** What the phone configuration page may read and change. Secrets are never sent back. */
final class PhoneConfig {
    private PhoneConfig() {}

    static JSONObject publicView(JSONObject config) throws JSONException {
        JSONArray calendars = config.optJSONArray("icsUrls");
        return new JSONObject()
                .put("city", config.optString("city"))
                .put("lat", config.opt("lat"))
                .put("lon", config.opt("lon"))
                .put("calendarCount", calendars == null ? 0 : calendars.length())
                .put("rssUrls", config.optJSONArray("rssUrls") == null ? new JSONArray() : config.getJSONArray("rssUrls"))
                .put("googleClientId", config.optString("googleClientId"))
                .put("googleClientSecretSet", !config.optString("googleClientSecret").isEmpty());
    }

    static JSONObject changes(JSONObject request) throws JSONException {
        JSONObject changes = new JSONObject();
        if (request.has("lat") && request.has("lon")) {
            changes.put("lat", coordinate(request.getDouble("lat"), 90));
            changes.put("lon", coordinate(request.getDouble("lon"), 180));
            changes.put("city", request.optString("city").trim());
        }
        if (request.has("rssUrls")) changes.put("rssUrls", webUrls(request.getJSONArray("rssUrls")));
        if (request.optBoolean("clearCalendars")) changes.put("icsUrls", new JSONArray());
        JSONArray calendars = webUrls(request.optJSONArray("icsUrls"));
        if (calendars.length() > 0) changes.put("icsUrls", calendars);
        if (request.has("googleClientId")) changes.put("googleClientId", request.getString("googleClientId").trim());
        String secret = request.optString("googleClientSecret").trim();
        if (!secret.isEmpty()) changes.put("googleClientSecret", secret);
        return changes;
    }

    private static double coordinate(double value, double limit) throws JSONException {
        if (Double.isNaN(value) || Math.abs(value) > limit) throw new JSONException("coordinate out of range: " + value);
        return value;
    }

    private static JSONArray webUrls(JSONArray candidates) throws JSONException {
        JSONArray urls = new JSONArray();
        if (candidates == null) return urls;
        for (int i = 0; i < candidates.length(); i++) {
            String url = candidates.getString(i).trim();
            if (url.matches("(?i)(https?|webcal)://\\S+")) urls.put(url);
        }
        return urls;
    }
}
