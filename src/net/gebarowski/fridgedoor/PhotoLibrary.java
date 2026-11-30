package net.gebarowski.fridgedoor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Finds the photos to show and turns each into a screen-sized file plus its palette. */
final class PhotoLibrary {
    private static final int MAX_WIDTH = 1920;
    private static final int MAX_HEIGHT = 1080;
    private static final int PALETTE_SOURCE_WIDTH = 96;
    private static final int KEPT_DOWNLOADS = 80;
    private static final int KEPT_SCALED = 300;

    private final Context context;
    private final Map<String, String> prepared = Collections.synchronizedMap(new RecentResults());

    PhotoLibrary(Context context) {
        this.context = context;
    }

    /** Photos synced by the app (photos/ in internal storage) and pushed by hand (photos/ in external storage). */
    JSONArray localPhotoUrls() {
        List<File> found = new ArrayList<>();
        collectImages(new File(context.getFilesDir(), "photos"), found);
        File external = context.getExternalFilesDir(null);
        if (external != null) collectImages(new File(external, "photos"), found);
        JSONArray urls = new JSONArray();
        for (File file : found) urls.put("file://" + file.getAbsolutePath());
        return urls;
    }

    /**
     * A displayable file URL with the photo's palette and analysis, as JSON:
     * {src, tint, tintDeep, accent, faces, focusX, focusY, portrait}, or {skip, reason}
     * for a weak photo from the user's own folders.
     */
    String prepare(String url) throws IOException {
        boolean ownPhoto = url.startsWith("file://");
        File source = ownPhoto ? new File(url.substring("file://".length())) : download(url);
        String key = source.getAbsolutePath() + source.lastModified();
        String cached = prepared.get(key);
        if (cached != null) return cached;
        String result = describe(source, ownPhoto);
        prepared.put(key, result);
        return result;
    }

    private String describe(File source, boolean ownPhoto) throws IOException {
        File display = fitToScreen(source);
        PhotoAnalysis analysis = PhotoAnalysis.of(display);
        try {
            String rejection = ownPhoto && !isPickedOnPhone(source) ? analysis.rejectionReason(source) : null;
            if (rejection != null) return new JSONObject().put("skip", true).put("reason", rejection).toString();
            JSONObject result = analysis.toJson();
            JSONObject palette = paletteOf(display);
            for (String name : new String[] {"tint", "tintDeep", "accent"}) result.put(name, palette.get(name));
            return result.put("src", "file://" + display.getAbsolutePath()).toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private boolean isPickedOnPhone(File photo) {
        File phonePhotos = new File(new File(context.getFilesDir(), "photos"), "phone");
        return phonePhotos.equals(photo.getParentFile());
    }

    private static void collectImages(File dir, List<File> found) {
        File[] entries = dir.listFiles();
        if (entries == null) return;
        Arrays.sort(entries);
        for (File entry : entries) {
            if (entry.isDirectory()) collectImages(entry, found);
            else if (isImage(entry.getName())) found.add(entry);
        }
    }

    private static boolean isImage(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png") || lower.endsWith(".webp");
    }

    private File download(String url) throws IOException {
        File dir = cacheDir("downloads");
        File file = new File(dir, sha1(url) + ".jpg");
        if (!file.exists()) {
            File partial = new File(dir, file.getName() + ".part");
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(15000);
            connection.setReadTimeout(60000);
            connection.setRequestProperty("User-Agent", "FridgeDoorTV/1.0");
            if (connection.getResponseCode() != 200) throw new IOException("HTTP " + connection.getResponseCode());
            try (InputStream in = connection.getInputStream(); FileOutputStream out = new FileOutputStream(partial)) {
                copy(in, out);
            }
            if (!partial.renameTo(file)) throw new IOException("rename failed: " + partial);
            keepNewest(dir, KEPT_DOWNLOADS);
        }
        file.setLastModified(System.currentTimeMillis());
        return file;
    }

    private File fitToScreen(File source) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(source.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0) throw new IOException("not an image: " + source);
        if (coverScale(bounds) >= 1) return source;

        File dir = cacheDir("scaled");
        File scaled = new File(dir, sha1("cover" + source.getAbsolutePath() + source.lastModified()) + ".jpg");
        if (!scaled.exists()) writeScaled(source, bounds, scaled);
        scaled.setLastModified(System.currentTimeMillis());
        keepNewest(dir, KEPT_SCALED);
        return scaled;
    }

    private static float coverScale(BitmapFactory.Options bounds) {
        return Math.max((float) MAX_WIDTH / bounds.outWidth, (float) MAX_HEIGHT / bounds.outHeight);
    }

    private static void writeScaled(File source, BitmapFactory.Options bounds, File target) throws IOException {
        float scale = coverScale(bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSizeFor(bounds.outWidth, Math.round(bounds.outWidth * scale));
        Bitmap decoded = BitmapFactory.decodeFile(source.getAbsolutePath(), options);
        if (decoded == null) throw new IOException("cannot decode: " + source);
        Bitmap resized = Bitmap.createScaledBitmap(decoded,
                Math.round(bounds.outWidth * scale), Math.round(bounds.outHeight * scale), true);
        File partial = new File(target.getPath() + ".part");
        try (FileOutputStream out = new FileOutputStream(partial)) {
            resized.compress(Bitmap.CompressFormat.JPEG, 92, out);
        } finally {
            decoded.recycle();
            resized.recycle();
        }
        if (!partial.renameTo(target)) throw new IOException("rename failed: " + partial);
    }

    private static JSONObject paletteOf(File photo) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(photo.getAbsolutePath(), bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSizeFor(bounds.outWidth, PALETTE_SOURCE_WIDTH);
        Bitmap small = BitmapFactory.decodeFile(photo.getAbsolutePath(), options);
        if (small == null) throw new IOException("cannot decode: " + photo);
        try {
            return new JSONObject(Palette.of(small).toJson());
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        } finally {
            small.recycle();
        }
    }

    private static int sampleSizeFor(int width, int targetWidth) {
        int sampleSize = 1;
        while (width / (sampleSize * 2) >= targetWidth) sampleSize *= 2;
        return sampleSize;
    }

    private File cacheDir(String name) {
        File dir = new File(context.getCacheDir(), name);
        dir.mkdirs();
        return dir;
    }

    private static void keepNewest(File dir, int keep) {
        File[] files = dir.listFiles();
        if (files == null || files.length <= keep) return;
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        for (int i = keep; i < files.length; i++) files[i].delete();
    }

    private static void copy(InputStream in, FileOutputStream out) throws IOException {
        byte[] buffer = new byte[65536];
        for (int n; (n = in.read(buffer)) > 0; ) out.write(buffer, 0, n);
    }

    private static String sha1(String text) {
        try {
            StringBuilder hex = new StringBuilder();
            for (byte b : MessageDigest.getInstance("SHA-1").digest(text.getBytes(StandardCharsets.UTF_8)))
                hex.append(String.format("%02x", b));
            return hex.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class RecentResults extends LinkedHashMap<String, String> {
        RecentResults() {
            super(64, 0.75f, true);
        }

        @Override
        protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > KEPT_SCALED;
        }
    }
}
