package net.gebarowski.fridgedoor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.util.Size;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.DataInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Photos sent from a phone on the configuration page. The phone scales a photo to the screen
 * before sending when its browser can decode it; otherwise (HEIC, for one) it sends the
 * original and the TV scales it. Photos live under getFilesDir()/photos/phone/, where the
 * dashboard finds them, with small thumbnails outside photos/ for the page's photo grid.
 */
final class PhonePhotos {
    static final int MAX_PHOTOS = 3000;
    private static final long MIN_FREE_BYTES = 2L * 1024 * 1024 * 1024;
    private static final long TYPICAL_PHOTO_BYTES = 1536 * 1024;
    static final int MAX_UPLOAD_BYTES = 16 * 1024 * 1024;

    private static final int SCREEN_WIDTH = 1920;
    private static final int SCREEN_HEIGHT = 1080;
    private static final int MAX_SIDE = 3840;
    private static final long MAX_SOURCE_PIXELS = 250_000_000L;
    private static final long MAX_KEPT_BYTES = 4 * 1024 * 1024;
    private static final int THUMBNAIL_SIZE = 320;
    private static final int JPEG_QUALITY = 92;
    private static final Set<String> HEIC_BRANDS = new HashSet<>(Arrays.asList(
            "heic", "heix", "heim", "heis", "hevc", "hevx", "hevm", "hevs", "mif1", "msf1"));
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

    /** {photos: [names, newest first], room} */
    JSONObject list() throws JSONException {
        JSONArray names = new JSONArray();
        for (File file : newestFirst()) names.put(file.getName());
        return new JSONObject().put("photos", names).put("room", room(names.length()));
    }

    /** Streams an upload of the given length into a cache file, never holding it in memory. */
    File receive(InputStream in, int length) throws IOException {
        File upload = cacheFile("phone-photo-upload.part");
        byte[] buffer = new byte[65536];
        try (OutputStream out = new FileOutputStream(upload)) {
            for (int left = length; left > 0; ) {
                int n = in.read(buffer, 0, Math.min(buffer.length, left));
                if (n < 0) throw new IOException("upload cut short");
                out.write(buffer, 0, n);
                left -= n;
            }
        }
        return upload;
    }

    /** Returns false for a photo that is already on the TV. Consumes the upload file. */
    boolean add(String name, File upload) throws IOException {
        try {
            File target = new File(photos, name);
            if (target.exists()) return false;
            if (room(count()) <= 0) throw new FullException();
            requireJpegOrHeic(upload);
            File display = coversScreenAsJpeg(upload) ? upload : scaled(upload, "phone-photo-display.part", PhonePhotos::coverScreen);
            File thumbnail = scaled(display, "phone-photo-thumbnail.part", PhonePhotos::fitThumbnail);
            moveInto(thumbnail, new File(thumbnails, name));
            moveInto(display, target);
            return true;
        } finally {
            upload.delete();
        }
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

    /** About how many more photos fit, leaving MIN_FREE_BYTES for the system and its updates. */
    private long room(int count) {
        long freeForPhotos = context.getFilesDir().getUsableSpace() - MIN_FREE_BYTES;
        return Math.max(0, Math.min(MAX_PHOTOS - count, freeForPhotos / TYPICAL_PHOTO_BYTES));
    }

    private int count() {
        return newestFirst().length;
    }

    private interface Scale {
        float of(int width, int height);
    }

    /**
     * The dashboard crops photos to fill the screen, so the shorter side must still cover it.
     * The longer side is capped so that a photo of an odd shape cannot exhaust memory.
     */
    private static float coverScreen(int width, int height) {
        float cover = Math.max((float) SCREEN_WIDTH / width, (float) SCREEN_HEIGHT / height);
        return Math.min(1f, Math.min(cover, (float) MAX_SIDE / Math.max(width, height)));
    }

    private static float fitThumbnail(int width, int height) {
        return Math.min(1f, (float) THUMBNAIL_SIZE / Math.max(width, height));
    }

    private static boolean coversScreenAsJpeg(File file) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        return "image/jpeg".equals(bounds.outMimeType) && bounds.outWidth > 0
                && coverScreen(bounds.outWidth, bounds.outHeight) == 1f && file.length() <= MAX_KEPT_BYTES;
    }

    /** Image decoders are a common target of exploits, so only the formats phones take photos in reach them. */
    private static void requireJpegOrHeic(File file) throws IOException {
        byte[] head = new byte[12];
        try (DataInputStream in = new DataInputStream(new FileInputStream(file))) {
            in.readFully(head);
        } catch (IOException tooShort) {
            throw new IOException("not a photo", tooShort);
        }
        if (!isJpeg(head) && !isHeic(head)) throw new IOException("only JPEG and HEIC photos are accepted");
    }

    private static boolean isJpeg(byte[] head) {
        return (head[0] & 0xff) == 0xff && (head[1] & 0xff) == 0xd8 && (head[2] & 0xff) == 0xff;
    }

    private static boolean isHeic(byte[] head) {
        String box = new String(head, 4, 4, StandardCharsets.US_ASCII);
        String brand = new String(head, 8, 4, StandardCharsets.US_ASCII);
        return box.equals("ftyp") && HEIC_BRANDS.contains(brand);
    }

    /** ImageDecoder reads HEIC as well as JPEG and turns the picture upright from its EXIF orientation. */
    private File scaled(File source, String cacheName, Scale scaleFor) throws IOException {
        Bitmap bitmap;
        try {
            bitmap = ImageDecoder.decodeBitmap(ImageDecoder.createSource(source), (decoder, info, unused) -> {
                Size size = info.getSize();
                if ((long) size.getWidth() * size.getHeight() > MAX_SOURCE_PIXELS) throw new IllegalArgumentException("too many pixels");
                float scale = scaleFor.of(size.getWidth(), size.getHeight());
                decoder.setTargetSize(Math.max(1, Math.round(size.getWidth() * scale)), Math.max(1, Math.round(size.getHeight() * scale)));
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
            });
        } catch (IOException | IllegalArgumentException notAPhoto) {
            throw new IOException("not a photo", notAPhoto);
        }
        File target = cacheFile(cacheName);
        try (OutputStream out = new FileOutputStream(target)) {
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out);
        } finally {
            bitmap.recycle();
        }
        return target;
    }

    private File cacheFile(String name) {
        return new File(context.getCacheDir(), name);
    }

    /** Files are finished in the cache dir first, so the dashboard never sees a half-written photo. */
    private static void moveInto(File finished, File target) throws IOException {
        target.getParentFile().mkdirs();
        if (!finished.renameTo(target)) {
            finished.delete();
            throw new IOException("could not store the photo");
        }
    }
}
