package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.content.SharedPreferences;

/** Tokens, the open picking session and the last import result, in private preferences. */
final class AccountStore {
    private static final String PREFS_NAME = "google_photos_picker";
    private static final String REFRESH_TOKEN = "refreshToken";
    private static final String ACCESS_TOKEN = "accessToken";
    private static final String ACCESS_EXPIRES_AT = "accessExpiresAt";
    private static final String PENDING_SESSION_ID = "pendingSessionId";
    private static final String LAST_IMPORT_AT = "lastImportAt";
    private static final String PHOTO_COUNT = "photoCount";
    private static final String PROBLEM = "problem";

    private final SharedPreferences prefs;

    AccountStore(Context ctx) {
        prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    boolean isSignedIn() {
        return !refreshToken().isEmpty();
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

    void savePendingSession(String sessionId) {
        prefs.edit().putString(PENDING_SESSION_ID, sessionId).commit();
    }

    String pendingSessionId() {
        return prefs.getString(PENDING_SESSION_ID, "");
    }

    void clearPendingSession() {
        prefs.edit().remove(PENDING_SESSION_ID).commit();
    }

    void recordImport(int photoCount) {
        prefs.edit()
                .putLong(LAST_IMPORT_AT, System.currentTimeMillis())
                .putInt(PHOTO_COUNT, photoCount)
                .putString(PROBLEM, SyncProblem.NONE.name)
                .apply();
    }

    void recordProblem(SyncProblem problem) {
        prefs.edit().putString(PROBLEM, problem.name).apply();
    }

    long lastImportAt() {
        return prefs.getLong(LAST_IMPORT_AT, 0);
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
