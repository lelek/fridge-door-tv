package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import org.json.JSONObject;
import net.gebarowski.fridgedoor.DeviceConfig;

/** The maintainer's own Google Cloud OAuth client, from the device configuration. */
final class ClientConfig {
    final String clientId;
    final String clientSecret;

    private ClientConfig(String clientId, String clientSecret) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Returns null when the configuration has no googleClientId or googleClientSecret. */
    static ClientConfig load(Context ctx) {
        JSONObject config = DeviceConfig.load(ctx);
        String id = config.optString("googleClientId").trim();
        String secret = config.optString("googleClientSecret").trim();
        return id.isEmpty() || secret.isEmpty() ? null : new ClientConfig(id, secret);
    }
}
