package net.gebarowski.fridgedoor;

import android.os.SystemClock;
import org.json.JSONException;
import org.json.JSONObject;
import java.security.SecureRandom;
import java.util.Locale;

/**
 * The short time during which a phone may change the configuration. It needs the one-time code
 * shown on the TV and ends after a save, repeated wrong codes, IDLE_MS without requests (the open
 * page asks every half minute while it is on screen) or MAX_OPEN_MS after it started.
 */
final class ConfigSession {
    interface Listener {
        void onSaved();

        void onClosed();
    }

    private static final long IDLE_MS = 15 * 60 * 1000;
    private static final long MAX_OPEN_MS = 60 * 60 * 1000;
    private static final int MAX_WRONG_CODES = 5;

    final String code = String.format(Locale.ROOT, "%06d", new SecureRandom().nextInt(1_000_000));
    final Listener listener;
    private final long closesAt = SystemClock.elapsedRealtime() + MAX_OPEN_MS;
    private long idleAt = SystemClock.elapsedRealtime() + IDLE_MS;
    private int wrongCodes;

    ConfigSession(Listener listener) {
        this.listener = listener;
    }

    synchronized boolean accepts(String offeredCode) {
        if (isOver()) return false;
        if (!code.equals(offeredCode)) {
            wrongCodes++;
            return false;
        }
        idleAt = SystemClock.elapsedRealtime() + IDLE_MS;
        return true;
    }

    synchronized boolean isOver() {
        long now = SystemClock.elapsedRealtime();
        return wrongCodes >= MAX_WRONG_CODES || now >= closesAt || now >= idleAt;
    }

    /** {idleMs, openForMs} */
    JSONObject describe() throws JSONException {
        return new JSONObject().put("idleMs", IDLE_MS).put("openForMs", closesAt - SystemClock.elapsedRealtime());
    }
}
