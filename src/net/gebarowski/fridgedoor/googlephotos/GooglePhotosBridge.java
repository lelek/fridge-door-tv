package net.gebarowski.fridgedoor.googlephotos;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.webkit.JavascriptInterface;
import org.json.JSONObject;
import java.util.HashMap;
import java.util.Map;

/** The dashboard page's window.GooglePhotos. Creating it starts the background import check. */
public final class GooglePhotosBridge {
    private final Context ctx;

    public GooglePhotosBridge(Context ctx) {
        this.ctx = ctx;
        SyncWorker.startPeriodicImport(ctx);
    }

    @JavascriptInterface
    public boolean isSignedIn() {
        return new AccountStore(ctx).isSignedIn();
    }

    @JavascriptInterface
    public void openSetup() {
        Intent intent = new Intent(ctx, SetupActivity.class);
        if (!(ctx instanceof Activity)) intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        ctx.startActivity(intent);
    }

    /** Imports a pick finished on the phone, if any; new photos come only from picking again. */
    @JavascriptInterface
    public void syncNow() {
        SyncWorker.importNow(ctx, () -> {});
    }

    /** {signedIn, photoCount, lastSyncAt (epoch ms, 0 = never), problem (e.g. "NONE", "PICKING_EXPIRED")} */
    @JavascriptInterface
    public String status() {
        AccountStore store = new AccountStore(ctx);
        Map<String, Object> status = new HashMap<>();
        status.put("signedIn", store.isSignedIn());
        status.put("photoCount", store.photoCount());
        status.put("lastSyncAt", store.lastImportAt());
        status.put("problem", store.problem().name);
        return new JSONObject(status).toString();
    }
}
