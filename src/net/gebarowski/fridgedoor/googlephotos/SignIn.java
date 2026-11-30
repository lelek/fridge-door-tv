package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import net.gebarowski.fridgedoor.R;
import org.json.JSONObject;
import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/** Device-flow sign-in on a background thread, then creation of this TV's Ambient device. */
final class SignIn {
    interface Listener {
        void onCode(DeviceCode code);

        void onWaitingForAlbums();

        void onSignedIn();

        void onFailed(SyncProblem problem);
    }

    private static final long ALBUM_WAIT_MS = 30 * 60_000;
    private static final long MIN_POLL_MS = 5000;
    private static final long SLOW_DOWN_STEP_MS = 5000;

    private final Context ctx;
    private final ClientConfig client;
    private final AccountStore store;
    private final Listener listener;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Thread thread;
    private volatile boolean cancelled;

    SignIn(Context ctx, ClientConfig client, Listener listener) {
        this.ctx = ctx.getApplicationContext();
        this.client = client;
        this.store = new AccountStore(ctx);
        this.listener = listener;
    }

    void start() {
        thread = new Thread(this::run, "google-photos-sign-in");
        thread.start();
    }

    void cancel() {
        cancelled = true;
        if (thread != null) thread.interrupt();
    }

    private void run() {
        try {
            OAuthClient oauth = new OAuthClient(client);
            Tokens tokens = signIn(oauth);
            store.saveTokens(tokens);
            AmbientClient api = new AmbientClient(tokens.accessToken);
            AmbientDevice device = api.createDevice(store.requestId(), deviceName());
            store.saveDeviceId(device.id);
            if (!device.mediaSourcesSet) waitForAlbums(api, device);
            deliver(listener::onSignedIn);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException e) {
            Log.w("FridgeDoor", "Google sign-in failed: " + e.getMessage());
            deliver(() -> listener.onFailed(SyncProblem.of(e)));
        }
    }

    /** A code that expires unused is replaced, so the screen can wait for as long as it is open. */
    private Tokens signIn(OAuthClient oauth) throws IOException, InterruptedException {
        while (true) {
            DeviceCode code = oauth.requestDeviceCode(deviceCreationState());
            deliver(() -> listener.onCode(code));
            Tokens tokens = waitForTokens(oauth, code);
            if (tokens != null) return tokens;
        }
    }

    private Tokens waitForTokens(OAuthClient oauth, DeviceCode code) throws IOException, InterruptedException {
        long interval = Math.max(code.pollIntervalMillis, MIN_POLL_MS);
        while (!code.expired()) {
            Thread.sleep(interval);
            try {
                return oauth.pollForTokens(code);
            } catch (GoogleApiException e) {
                if (e.is("slow_down")) interval += SLOW_DOWN_STEP_MS;
                else if (!e.is("authorization_pending")) throw e;
            }
        }
        return null;
    }

    private void waitForAlbums(AmbientClient api, AmbientDevice device) throws IOException, InterruptedException {
        deliver(listener::onWaitingForAlbums);
        long deadline = System.currentTimeMillis() + ALBUM_WAIT_MS;
        long interval = Math.max(device.pollIntervalMillis, MIN_POLL_MS);
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(interval);
            if (api.getDevice(device.id).mediaSourcesSet) return;
        }
    }

    private String deviceCreationState() {
        Map<String, String> state = new HashMap<>();
        state.put("requestId", store.requestId());
        state.put("displayName", deviceName());
        return new JSONObject(state).toString();
    }

    private String deviceName() {
        return ctx.getString(R.string.app_name);
    }

    private void deliver(Runnable callback) {
        main.post(() -> {
            if (!cancelled) callback.run();
        });
    }
}
