package net.gebarowski.fridgedoor;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.util.Log;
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
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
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
    private static final String TAG = "FridgeDoor";
    private static final String UPLOAD_SUFFIX = ".upload";
    private static final String QUEUED_SUFFIX = ".queued";
    private static boolean abandonedUploadsDiscarded;

    /**
     * Photos are scaled one at a time on a background thread, so the phone can send the next one
     * meanwhile. At most MAX_QUEUED wait for it; a further upload waits for a free place, which
     * bounds the disk and memory a fast or hostile sender can take.
     */
    private static final int MAX_QUEUED = 2;
    private static final Semaphore queuePlaces = new Semaphore(MAX_QUEUED);
    private static final Set<String> queued = Collections.synchronizedSet(new HashSet<>());
    private static final ExecutorService preparer = Executors.newSingleThreadExecutor();

    static final class FullException extends IOException {
        FullException() {
            super("photo limit reached");
        }
    }

    static final class NotAPhotoException extends IOException {
        NotAPhotoException(String message) {
            super(message);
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

    /** {photos: [names, newest first], preparing, room} */
    JSONObject list() throws JSONException {
        JSONArray names = new JSONArray();
        for (File file : newestFirst()) names.put(file.getName());
        return new JSONObject().put("photos", names).put("preparing", queued.size()).put("room", room(names.length()));
    }

    /** Streams an upload of the given length into a cache file, never holding it in memory. */
    File receive(InputStream in, int length) throws IOException {
        File upload = File.createTempFile("phone-photo-", UPLOAD_SUFFIX, context.getCacheDir());
        boolean complete = false;
        try (OutputStream out = new FileOutputStream(upload)) {
            copy(in, out, length);
            complete = true;
        } finally {
            if (!complete) upload.delete();
        }
        return upload;
    }

    private static void copy(InputStream in, OutputStream out, int length) throws IOException {
        byte[] buffer = new byte[65536];
        for (int left = length; left > 0; ) {
            int n = in.read(buffer, 0, Math.min(buffer.length, left));
            if (n < 0) throw new IOException("upload cut short");
            out.write(buffer, 0, n);
            left -= n;
        }
    }

    boolean hasRoom() {
        return room(count()) > 0;
    }

    /**
     * Checks the upload and queues it for scaling. Returns false for a photo that is already on the
     * TV or queued. Takes over the upload file.
     */
    boolean accept(String name, File upload) throws IOException, InterruptedException {
        try {
            if (new File(photos, name).exists() || queued.contains(name)) return false;
            if (!hasRoom()) throw new FullException();
            requireJpegOrHeic(upload);
            queuePlaces.acquire();
            if (!queued.add(name)) {
                queuePlaces.release();
                return false;
            }
            File waiting = cacheFile(name + QUEUED_SUFFIX);
            if (!upload.renameTo(waiting)) {
                release(name);
                throw new IOException("could not queue the photo");
            }
            preparer.execute(() -> prepare(name, waiting));
            return true;
        } finally {
            upload.delete();
        }
    }

    /** Leftovers of an app that stopped while photos were received or queued; only the first call in a process can find any. */
    void discardAbandonedUploads() {
        if (abandonedUploadsDiscarded) return;
        abandonedUploadsDiscarded = true;
        File[] leftovers = context.getCacheDir().listFiles((dir, file) -> file.endsWith(UPLOAD_SUFFIX) || file.endsWith(QUEUED_SUFFIX));
        if (leftovers != null) for (File leftover : leftovers) leftover.delete();
    }

    private void prepare(String name, File waiting) {
        try {
            store(name, waiting);
        } catch (IOException | RuntimeException notStored) {
            Log.w(TAG, "could not prepare a photo from the phone", notStored);
        } finally {
            waiting.delete();
            release(name);
        }
    }

    private static void release(String name) {
        queued.remove(name);
        queuePlaces.release();
    }

    private void store(String name, File source) throws IOException {
        File display = coversScreenAsJpeg(source) ? source : scaled(source, "phone-photo-display.part", PhonePhotos::coverScreen);
        File thumbnail = scaled(display, "phone-photo-thumbnail.part", PhonePhotos::fitThumbnail);
        moveInto(thumbnail, new File(thumbnails, name));
        moveInto(display, new File(photos, name));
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
        count += queued.size();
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
            throw new NotAPhotoException("not a photo");
        }
        if (!isJpeg(head) && !isHeic(head)) throw new NotAPhotoException("only JPEG and HEIC photos are accepted");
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
