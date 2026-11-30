package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.util.Log;
import java.io.IOException;

/** Revokes the TV's access to Google Photos and forgets the account and its photos. */
final class SignOut {
    private SignOut() {}

    static void run(Context ctx) {
        AccountStore store = new AccountStore(ctx);
        ClientConfig client = ClientConfig.load(ctx);
        if (client != null && !store.refreshToken().isEmpty()) revoke(new OAuthClient(client), store.refreshToken());
        store.clear();
        PhotoImport.deleteAll(ctx);
    }

    private static void revoke(OAuthClient oauth, String refreshToken) {
        try {
            oauth.revoke(refreshToken);
        } catch (IOException e) {
            Log.w("FridgeDoor", "Google sign-out was only local: " + e.getMessage());
        }
    }
}
