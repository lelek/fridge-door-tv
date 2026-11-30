package net.gebarowski.fridgedoor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * Photos sent from a phone on the configuration page. The phone scales each photo to the
 * screen size before sending; the TV keeps it under getFilesDir()/photos/phone/, where the
 * dashboard finds it, and a small thumbnail outside photos/ for the page's photo grid.
 */
final class PhonePhotos {
    static final int MAX_PHOTOS = 300;
    static final int MAX_UPLOAD_BYTES = 4 * 1024 * 1024;

    private static final int THUMBNAIL_WIDTH = 240;
    private static final Pattern NAME = Pattern.compile("[0-9a-f]{8,40}\\.jpg");

    static final class FullException extends IOException {
        FullException() {
            super("photo limit reached");
        }
    }

    private final Context context;
    private final File photos;
    private final File thumbnails;

    PhonePhotos(Context context) {
        this.context = context;
        this.photos = new File(new File(context.getFilesDir(), "photos"), "phone");
        this.thumbnails = new File(context.getFilesDir(), "phone-photo-thumbnails");
    }

    static boolean isValidName(String name) {
        return NAME.matcher(name).matches();
    }

    /** {photos: [names, newest first], max} */
    JSONObject list() throws JSONException {
        JSONArray names = new JSONArray();
        for (File file : newestFirst()) names.put(file.getName());
        return new JSONObject().put("photos", names).put("max", MAX_PHOTOS);
    }

    /** Returns false for a photo that is already on the TV. */
    boolean add(String name, byte[] jpeg) throws IOException {
        File target = new File(photos, name);
        if (target.exists()) return false;
        if (count() >= MAX_PHOTOS) throw new FullException();
        Bitmap thumbnail = decodeThumbnail(jpeg);
        try {
            writeAtomically(new File(thumbnails, name), compress(thumbnail));
        } finally {
            thumbnail.recycle();
        }
        writeAtomically(target, jpeg);
        return true;
    }

    byte[] thumbnail(String name) throws IOException {
        return Files.readAllBytes(new File(thumbnails, name).toPath());
    }

    void delete(String name) {
        new File(photos, name).delete();
        new File(thumbnails, name).delete();
    }

    void deleteAll() {
        for (File file : newestFirst()) delete(file.getName());
    }

    private File[] newestFirst() {
        File[] files = photos.listFiles((dir, name) -> isValidName(name));
        if (files == null) return new File[0];
        Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
        return files;
    }

    private int count() {
        return newestFirst().length;
    }

    private static Bitmap decodeThumbnail(byte[] jpeg) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, bounds);
        if (bounds.outWidth <= 0 || !"image/jpeg".equals(bounds.outMimeType)) throw new IOException("not a JPEG photo");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 1;
        while (bounds.outWidth / (options.inSampleSize * 2) >= THUMBNAIL_WIDTH) options.inSampleSize *= 2;
        Bitmap decoded = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length, options);
        if (decoded == null) throw new IOException("cannot decode the photo");
        return decoded;
    }

    private static byte[] compress(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out);
        return out.toByteArray();
    }

    /** Writes in the cache dir first, so the dashboard never sees a half-written photo. */
    private void writeAtomically(File target, byte[] content) throws IOException {
        target.getParentFile().mkdirs();
        File partial = new File(context.getCacheDir(), "phone-photo.part");
        try (FileOutputStream out = new FileOutputStream(partial)) {
            out.write(content);
        }
        if (!partial.renameTo(target)) {
            partial.delete();
            throw new IOException("could not store the photo");
        }
    }
}
