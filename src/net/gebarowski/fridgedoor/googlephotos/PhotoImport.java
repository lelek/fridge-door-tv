package net.gebarowski.fridgedoor.googlephotos;

import android.content.Context;
import android.util.Log;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Copies the photos of a finished picking session into getFilesDir()/photos/google/,
 * replacing the previous pick, then deletes the session. Picked photos stay readable
 * only while their session lives, so the local copies are the lasting photo library.
 */
final class PhotoImport {
    static final int MAX_PHOTOS = 200;

    private static final String TAG = "FridgeDoor";
    private static final int MAX_PAGES = 5;
    private static final String FIT_FULL_HD = "=w1920-h1080";
    private static final String EXTENSION = ".jpg";

    private final Context ctx;
    private final AccountStore store;

    PhotoImport(Context ctx) {
        this.ctx = ctx;
        this.store = new AccountStore(ctx);
    }

    static File folder(Context ctx) {
        return new File(new File(ctx.getFilesDir(), "photos"), "google");
    }

    static void deleteAll(Context ctx) {
        File[] files = folder(ctx).listFiles();
        if (files == null) return;
        for (File file : files) file.delete();
    }

    /** Does nothing unless a picking session is open and the user has finished choosing. */
    void run() {
        String sessionId = store.pendingSessionId();
        if (!store.isSignedIn() || sessionId.isEmpty()) return;
        ClientConfig client = ClientConfig.load(ctx);
        if (client == null) {
            store.recordProblem(SyncProblem.NO_CLIENT);
            return;
        }
        try {
            String accessToken = new AccessTokens(store, new OAuthClient(client)).current();
            importSession(new PickerClient(accessToken), sessionId, accessToken);
        } catch (GoogleApiException e) {
            if (sessionGone(e)) forgetSession(SyncProblem.PICKING_EXPIRED);
            else recordFailure(e);
        } catch (IOException e) {
            recordFailure(e);
        }
    }

    private void importSession(PickerClient api, String sessionId, String accessToken) throws IOException {
        if (!api.getSession(sessionId).mediaItemsSet) return;
        List<MediaItem> photos = listPhotos(api, sessionId);
        if (photos.isEmpty()) {
            finishSession(api, sessionId);
            forgetSession(SyncProblem.NO_PHOTOS);
            return;
        }
        Set<String> downloaded = downloadMissing(photos, accessToken);
        if (downloaded.size() < photos.size()) {
            store.recordProblem(SyncProblem.NETWORK);
            return;
        }
        deleteAllExcept(downloaded);
        finishSession(api, sessionId);
        store.clearPendingSession();
        store.recordImport(downloaded.size());
    }

    private List<MediaItem> listPhotos(PickerClient api, String sessionId) throws IOException {
        List<MediaItem> photos = new ArrayList<>();
        String pageToken = "";
        for (int page = 0; page < MAX_PAGES && photos.size() < MAX_PHOTOS; page++) {
            MediaPage result = api.listMediaItems(sessionId, pageToken);
            for (MediaItem item : result.items) {
                if (item.isPhoto() && photos.size() < MAX_PHOTOS) photos.add(item);
            }
            pageToken = result.nextPageToken;
            if (pageToken.isEmpty()) break;
        }
        return photos;
    }

    private Set<String> downloadMissing(List<MediaItem> photos, String accessToken) {
        File folder = folder(ctx);
        folder.mkdirs();
        Set<String> present = new HashSet<>();
        for (MediaItem photo : photos) {
            File file = new File(folder, fileName(photo));
            if (file.exists() || download(photo, accessToken, file)) present.add(file.getName());
        }
        return present;
    }

    /** Downloads into the cache dir first, so the dashboard never shows a half-written file. */
    private boolean download(MediaItem photo, String accessToken, File target) {
        File partial = new File(ctx.getCacheDir(), "google-photo.part");
        try {
            Http.download(photo.baseUrl + FIT_FULL_HD, accessToken, partial);
            if (partial.renameTo(target)) return true;
            Log.w(TAG, "Could not move a downloaded photo into " + target.getParent());
        } catch (IOException e) {
            Log.w(TAG, "Photo download failed: " + e.getMessage());
        }
        partial.delete();
        return false;
    }

    private void deleteAllExcept(Set<String> kept) {
        File[] files = folder(ctx).listFiles();
        if (files == null) return;
        for (File file : files) {
            if (!kept.contains(file.getName())) file.delete();
        }
    }

    private static void finishSession(PickerClient api, String sessionId) {
        try {
            api.deleteSession(sessionId);
        } catch (IOException e) {
            Log.w(TAG, "Could not delete the picking session: " + e.getMessage());
        }
    }

    private void forgetSession(SyncProblem problem) {
        store.clearPendingSession();
        store.recordProblem(problem);
    }

    private static boolean sessionGone(GoogleApiException e) {
        return e.is("NOT_FOUND") || e.is("PERMISSION_DENIED");
    }

    private void recordFailure(IOException e) {
        Log.w(TAG, "Google Photos import failed: " + e.getMessage());
        store.recordProblem(SyncProblem.of(e));
    }

    private static String fileName(MediaItem photo) {
        return sha1(photo.id) + EXTENSION;
    }

    private static String sha1(String text) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.UTF_8)))
                hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new AssertionError(e);
        }
    }
}
