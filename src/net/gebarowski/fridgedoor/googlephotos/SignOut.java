package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.util.Log;
import java.io.IOException;

/** Removes this TV from the user's Google Photos, revokes access and forgets everything local. */
final class SignOut {
    private interface RemoteStep {
        void run() throws IOException;
    }

    private SignOut() {}

    static void run(Context ctx) {
        AccountStore store = new AccountStore(ctx);
        ClientConfig client = ClientConfig.load(ctx);
        if (client != null && !store.refreshToken().isEmpty()) {
            OAuthClient oauth = new OAuthClient(client);
            tryRemotely("delete the Ambient device", () -> deleteDevice(store, oauth));
            tryRemotely("revoke the token", () -> oauth.revoke(store.refreshToken()));
        }
        store.clear();
        PhotoSync.deleteAll(ctx);
    }

    private static void deleteDevice(AccountStore store, OAuthClient oauth) throws IOException {
        if (store.deviceId().isEmpty()) return;
        String accessToken = new AccessTokens(store, oauth).current();
        new AmbientClient(accessToken).deleteDevice(store.deviceId());
    }

    private static void tryRemotely(String what, RemoteStep step) {
        try {
            step.run();
        } catch (IOException e) {
            Log.w("FridgeDoor", "Google sign-out could not " + what + ": " + e.getMessage());
        }
    }
}
