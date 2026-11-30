package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.UUID;

/** Tokens, the Ambient device ID and the last sync result, in private preferences. */
final class AccountStore {
    private static final String REFRESH_TOKEN = "refreshToken";
    private static final String ACCESS_TOKEN = "accessToken";
    private static final String ACCESS_EXPIRES_AT = "accessExpiresAt";
    private static final String REQUEST_ID = "requestId";
    private static final String DEVICE_ID = "deviceId";
    private static final String LAST_SYNC_AT = "lastSyncAt";
    private static final String PHOTO_COUNT = "photoCount";
    private static final String PROBLEM = "problem";

    private final SharedPreferences prefs;

    AccountStore(Context ctx) {
        prefs = ctx.getSharedPreferences("google_photos", Context.MODE_PRIVATE);
    }

    boolean isSignedIn() {
        return !refreshToken().isEmpty() && !deviceId().isEmpty();
    }

    void saveTokens(Tokens tokens) {
        prefs.edit()
                .putString(REFRESH_TOKEN, tokens.refreshToken)
                .putString(ACCESS_TOKEN, tokens.accessToken)
                .putLong(ACCESS_EXPIRES_AT, tokens.expiresAtMillis)
                .commit();
    }

    String refreshToken() {
        return prefs.getString(REFRESH_TOKEN, "");
    }

    String accessToken() {
        return prefs.getString(ACCESS_TOKEN, "");
    }

    long accessExpiresAt() {
        return prefs.getLong(ACCESS_EXPIRES_AT, 0);
    }

    /** The same ID must reach both the sign-in state and devices.create. */
    String requestId() {
        String id = prefs.getString(REQUEST_ID, "");
        if (id.isEmpty()) {
            id = UUID.randomUUID().toString();
            prefs.edit().putString(REQUEST_ID, id).commit();
        }
        return id;
    }

    void saveDeviceId(String deviceId) {
        prefs.edit().putString(DEVICE_ID, deviceId).commit();
    }

    String deviceId() {
        return prefs.getString(DEVICE_ID, "");
    }

    void recordSync(int photoCount) {
        prefs.edit()
                .putLong(LAST_SYNC_AT, System.currentTimeMillis())
                .putInt(PHOTO_COUNT, photoCount)
                .putString(PROBLEM, SyncProblem.NONE.name)
                .apply();
    }

    void recordProblem(SyncProblem problem) {
        prefs.edit().putString(PROBLEM, problem.name).apply();
    }

    long lastSyncAt() {
        return prefs.getLong(LAST_SYNC_AT, 0);
    }

    int photoCount() {
        return prefs.getInt(PHOTO_COUNT, 0);
    }

    SyncProblem problem() {
        return SyncProblem.named(prefs.getString(PROBLEM, SyncProblem.NONE.name));
    }

    void clear() {
        prefs.edit().clear().commit();
    }
}
