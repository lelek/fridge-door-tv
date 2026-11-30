package net.gebarowski.fridgedoor;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Iterator;

/**
 * The household's configuration: location, calendars, feeds, Google client. Values entered on
 * the phone configuration page override a config.json pushed with adb.
 */
public final class DeviceConfig {
    private static final String PREFERENCES = "device_config";
    private static final String KEY = "json";

    private DeviceConfig() {}

    public static JSONObject load(Context context) {
        JSONObject merged = readPushedFile(context);
        merge(merged, readSaved(context));
        return merged;
    }

    static void saveChanges(Context context, JSONObject changes) {
        JSONObject saved = readSaved(context);
        merge(saved, changes);
        preferences(context).edit().putString(KEY, saved.toString()).apply();
    }

    private static JSONObject readPushedFile(Context context) {
        File file = new File(context.getExternalFilesDir(null), "config.json");
        try {
            return new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (Exception e) {
            return new JSONObject();
        }
    }

    private static JSONObject readSaved(Context context) {
        try {
            return new JSONObject(preferences(context).getString(KEY, "{}"));
        } catch (JSONException e) {
            return new JSONObject();
        }
    }

    private static void merge(JSONObject target, JSONObject changes) {
        try {
            for (Iterator<String> keys = changes.keys(); keys.hasNext(); ) {
                String key = keys.next();
                target.put(key, changes.get(key));
            }
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
