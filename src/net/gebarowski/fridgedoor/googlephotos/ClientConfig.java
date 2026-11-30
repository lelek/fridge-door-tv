package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import org.json.JSONObject;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/** The maintainer's own Google Cloud OAuth client, read from config.json on the device. */
final class ClientConfig {
    final String clientId;
    final String clientSecret;

    private ClientConfig(String clientId, String clientSecret) {
        this.clientId = clientId;
        this.clientSecret = clientSecret;
    }

    /** Returns null when config.json has no googleClientId or googleClientSecret. */
    static ClientConfig load(Context ctx) {
        try {
            File file = new File(ctx.getExternalFilesDir(null), "config.json");
            JSONObject config = new JSONObject(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            String id = config.optString("googleClientId").trim();
            String secret = config.optString("googleClientSecret").trim();
            return id.isEmpty() || secret.isEmpty() ? null : new ClientConfig(id, secret);
        } catch (Exception e) {
            return null;
        }
    }
}
