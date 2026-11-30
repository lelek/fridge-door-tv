package net.gebarowski.fridgedoor;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.PointF;
import android.media.ExifInterface;
import android.media.FaceDetector;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.File;
import java.io.IOException;
import java.util.Locale;

/** What the dashboard needs to know about a photo: faces, where to centre it, and whether to show it at all. */
final class PhotoAnalysis {
    private static final int ANALYSIS_WIDTH = 640;
    private static final int MAX_FACES = 8;
    private static final float MIN_FACE_CONFIDENCE = 0.3f;
    private static final int MIN_SHORT_SIDE = 720;
    private static final float MAX_DARK_LUMINANCE = 0.08f;
    private static final float SCREENSHOT_ASPECT = 1.9f;

    private final int faces;
    private final float focusX;
    private final float focusY;
    private final boolean portrait;
    private final float luminance;

    private PhotoAnalysis(int faces, float focusX, float focusY, boolean portrait, float luminance) {
        this.faces = faces;
        this.focusX = focusX;
        this.focusY = focusY;
        this.portrait = portrait;
        this.luminance = luminance;
    }

    static PhotoAnalysis of(File photo) throws IOException {
        Bitmap bitmap = decodeForAnalysis(photo);
        try {
            FaceDetector.Face[] found = new FaceDetector.Face[MAX_FACES];
            int count = new FaceDetector(bitmap.getWidth(), bitmap.getHeight(), MAX_FACES).findFaces(bitmap, found);
            PointF focus = facesCentre(found, count, bitmap);
            return new PhotoAnalysis(count, focus.x, focus.y, bitmap.getHeight() > bitmap.getWidth(), meanLuminance(bitmap));
        } finally {
            bitmap.recycle();
        }
    }

    /** Why a photo from the user's own folders should be skipped, or null to show it. */
    String rejectionReason(File original) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(original.getAbsolutePath(), bounds);
        if (Math.min(bounds.outWidth, bounds.outHeight) < MIN_SHORT_SIDE) return "too small";
        if (luminance < MAX_DARK_LUMINANCE) return "too dark";
        if (looksLikeScreenshot(original, bounds)) return "screenshot";
        return null;
    }

    JSONObject toJson() {
        try {
            return new JSONObject()
                    .put("faces", faces)
                    .put("focusX", focusX)
                    .put("focusY", focusY)
                    .put("portrait", portrait);
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Bitmap decodeForAnalysis(File photo) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(photo.getAbsolutePath(), bounds);
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        options.inSampleSize = 1;
        while (bounds.outWidth / (options.inSampleSize * 2) >= ANALYSIS_WIDTH) options.inSampleSize *= 2;
        Bitmap decoded = BitmapFactory.decodeFile(photo.getAbsolutePath(), options);
        if (decoded == null) throw new IOException("cannot decode: " + photo);
        return evenWidth(decoded);
    }

    // FaceDetector only accepts RGB_565 bitmaps with an even width.
    private static Bitmap evenWidth(Bitmap bitmap) {
        if (bitmap.getWidth() % 2 == 0 && bitmap.getConfig() == Bitmap.Config.RGB_565) return bitmap;
        Bitmap even = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth() & ~1, bitmap.getHeight())
                .copy(Bitmap.Config.RGB_565, false);
        bitmap.recycle();
        return even;
    }

    private static PointF facesCentre(FaceDetector.Face[] faces, int count, Bitmap bitmap) {
        float left = Float.MAX_VALUE, top = Float.MAX_VALUE, right = -1, bottom = -1;
        PointF middle = new PointF();
        for (int i = 0; i < count; i++) {
            if (faces[i].confidence() < MIN_FACE_CONFIDENCE) continue;
            faces[i].getMidPoint(middle);
            float reach = faces[i].eyesDistance() * 1.5f;
            left = Math.min(left, middle.x - reach);
            right = Math.max(right, middle.x + reach);
            top = Math.min(top, middle.y - reach);
            bottom = Math.max(bottom, middle.y + reach);
        }
        if (right < 0) return new PointF(0.5f, 0.5f);
        return new PointF(((left + right) / 2) / bitmap.getWidth(), ((top + bottom) / 2) / bitmap.getHeight());
    }

    private static float meanLuminance(Bitmap bitmap) {
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int[] row = new int[width];
        double sum = 0;
        int step = Math.max(1, height / 60);
        int rows = 0;
        for (int y = 0; y < height; y += step, rows++) {
            bitmap.getPixels(row, 0, width, 0, y, width, 1);
            for (int pixel : row) {
                sum += (0.2126 * ((pixel >> 16) & 0xff) + 0.7152 * ((pixel >> 8) & 0xff) + 0.0722 * (pixel & 0xff)) / 255;
            }
        }
        return (float) (sum / ((double) rows * width));
    }

    private static boolean looksLikeScreenshot(File original, BitmapFactory.Options bounds) {
        float aspect = (float) Math.max(bounds.outWidth, bounds.outHeight) / Math.min(bounds.outWidth, bounds.outHeight);
        boolean png = original.getName().toLowerCase(Locale.ROOT).endsWith(".png");
        return !hasCameraMake(original) && (png || aspect >= SCREENSHOT_ASPECT);
    }

    private static boolean hasCameraMake(File photo) {
        try {
            String make = new ExifInterface(photo.getAbsolutePath()).getAttribute(ExifInterface.TAG_MAKE);
            return make != null && !make.trim().isEmpty();
        } catch (IOException e) {
            return false;
        }
    }
}
