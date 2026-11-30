package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import org.json.JSONObject;
import java.io.IOException;
import java.util.Collections;
import java.util.UUID;

/** Device-flow sign-in: shows a code until the user has signed in on another device. */
final class SignIn extends UiTask {
    interface Listener {
        void onCode(DeviceCode code);

        /** requestId was sent in the sign-in state; using it for the first picking session skips a step. */
        void onSignedIn(String requestId);

        void onFailed(SyncProblem problem);
    }

    private static final long MIN_POLL_MS = 5000;
    private static final long SLOW_DOWN_STEP_MS = 5000;

    private final ClientConfig client;
    private final AccountStore store;
    private final Listener listener;
    private final String requestId = UUID.randomUUID().toString();

    SignIn(Context ctx, ClientConfig client, Listener listener) {
        this.client = client;
        this.store = new AccountStore(ctx);
        this.listener = listener;
    }

    @Override
    void work() throws IOException, InterruptedException {
        OAuthClient oauth = new OAuthClient(client);
        store.saveTokens(waitForSignIn(oauth));
        deliver(() -> listener.onSignedIn(requestId));
    }

    @Override
    void onFailed(SyncProblem problem) {
        listener.onFailed(problem);
    }

    /** A code that expires unused is replaced, so the screen can wait for as long as it is open. */
    private Tokens waitForSignIn(OAuthClient oauth) throws IOException, InterruptedException {
        String state = new JSONObject(Collections.singletonMap("requestId", requestId)).toString();
        while (true) {
            DeviceCode code = oauth.requestDeviceCode(state);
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
}
