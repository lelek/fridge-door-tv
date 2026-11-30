package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import java.io.IOException;

/** Opens a picking session and waits while the user chooses photos in Google Photos on a phone. */
final class Picking extends UiTask {
    interface Listener {
        void onPickerReady(String pickerUri);

        void onPicked();

        void onFailed(SyncProblem problem);
    }

    private static final long MIN_POLL_MS = 3000;

    private final ClientConfig client;
    private final AccountStore store;
    private final String requestId;
    private final Listener listener;

    Picking(Context ctx, ClientConfig client, String requestId, Listener listener) {
        this.client = client;
        this.store = new AccountStore(ctx);
        this.requestId = requestId;
        this.listener = listener;
    }

    @Override
    void work() throws IOException, InterruptedException {
        String accessToken = new AccessTokens(store, new OAuthClient(client)).current();
        PickerClient api = new PickerClient(accessToken);
        PickingSession session = api.createSession(requestId, PhotoImport.MAX_PHOTOS);
        store.savePendingSession(session.id);
        deliver(() -> listener.onPickerReady(session.pickerUri));
        if (waitUntilPicked(api, session)) deliver(listener::onPicked);
        else deliver(() -> listener.onFailed(SyncProblem.PICKING_EXPIRED));
    }

    @Override
    void onFailed(SyncProblem problem) {
        listener.onFailed(problem);
    }

    private boolean waitUntilPicked(PickerClient api, PickingSession session) throws IOException, InterruptedException {
        long deadline = System.currentTimeMillis() + session.timeoutMillis;
        long interval = Math.max(session.pollIntervalMillis, MIN_POLL_MS);
        while (System.currentTimeMillis() < deadline) {
            Thread.sleep(interval);
            if (api.getSession(session.id).mediaItemsSet) return true;
        }
        return false;
    }
}
