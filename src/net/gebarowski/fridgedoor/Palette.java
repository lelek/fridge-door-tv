package net.gebarowski.fridgedoor;

import android.graphics.Bitmap;
import org.json.JSONException;
import org.json.JSONObject;

/** Dashboard colours taken from a photo: a dark tint for panels and a light accent. */
final class Palette {
    private static final int SAMPLE_WIDTH = 48;
    private static final int SAMPLE_HEIGHT = 27;
    private static final int HUE_BUCKETS = 12;

    private final float baseHue;
    private final float baseSaturation;
    private final float accentHue;
    private final float accentSaturation;

    private Palette(float baseHue, float baseSaturation, float accentHue, float accentSaturation) {
        this.baseHue = baseHue;
        this.baseSaturation = baseSaturation;
        this.accentHue = accentHue;
        this.accentSaturation = accentSaturation;
    }

    static Palette of(Bitmap photo) {
        Bitmap sample = Bitmap.createScaledBitmap(photo, SAMPLE_WIDTH, SAMPLE_HEIGHT, true);
        int[] pixels = new int[SAMPLE_WIDTH * SAMPLE_HEIGHT];
        sample.getPixels(pixels, 0, SAMPLE_WIDTH, 0, 0, SAMPLE_WIDTH, SAMPLE_HEIGHT);
        if (sample != photo) sample.recycle();
        return fromPixels(pixels);
    }

    private static Palette fromPixels(int[] pixels) {
        HueMean base = new HueMean();
        float saturationSum = 0;
        HueMean[] buckets = new HueMean[HUE_BUCKETS];
        float[] bucketSaturation = new float[HUE_BUCKETS];
        for (int i = 0; i < HUE_BUCKETS; i++) buckets[i] = new HueMean();

        for (int pixel : pixels) {
            float[] hsl = toHsl(pixel);
            base.add(hsl[0], 1);
            saturationSum += hsl[1];
            float vividness = hsl[1] * (1 - Math.abs(hsl[2] - 0.55f) * 1.8f);
            if (vividness <= 0) continue;
            int bucket = (int) (hsl[0] / (360f / HUE_BUCKETS)) % HUE_BUCKETS;
            buckets[bucket].add(hsl[0], vividness);
            bucketSaturation[bucket] += hsl[1] * vividness;
        }

        int strongest = 0;
        for (int i = 1; i < HUE_BUCKETS; i++) {
            if (buckets[i].weight > buckets[strongest].weight) strongest = i;
        }
        float averageSaturation = saturationSum / pixels.length;
        HueMean accent = buckets[strongest];
        if (accent.weight == 0) return new Palette(base.hue(), averageSaturation, base.hue(), averageSaturation);
        return new Palette(base.hue(), averageSaturation, accent.hue(), bucketSaturation[strongest] / accent.weight);
    }

    String toJson() {
        float tintSaturation = clamp(baseSaturation, 0.12f, 0.42f);
        try {
            return new JSONObject()
                    .put("tint", css(baseHue, tintSaturation, 0.17f))
                    .put("tintDeep", css(baseHue, tintSaturation, 0.08f))
                    .put("accent", css(accentHue, clamp(accentSaturation, 0.5f, 0.85f), 0.72f))
                    .toString();
        } catch (JSONException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String css(float hue, float saturation, float lightness) {
        return String.format(java.util.Locale.ROOT, "hsl(%.0f %.0f%% %.0f%%)", hue, saturation * 100, lightness * 100);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float[] toHsl(int argb) {
        float r = ((argb >> 16) & 0xff) / 255f;
        float g = ((argb >> 8) & 0xff) / 255f;
        float b = (argb & 0xff) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float min = Math.min(r, Math.min(g, b));
        float lightness = (max + min) / 2;
        if (max == min) return new float[] {0, 0, lightness};
        float delta = max - min;
        float saturation = lightness > 0.5f ? delta / (2 - max - min) : delta / (max + min);
        float hue;
        if (max == r) hue = (g - b) / delta + (g < b ? 6 : 0);
        else if (max == g) hue = (b - r) / delta + 2;
        else hue = (r - g) / delta + 4;
        return new float[] {hue * 60, saturation, lightness};
    }

    private static final class HueMean {
        private double x;
        private double y;
        private float weight;

        void add(float hue, float weight) {
            x += Math.cos(Math.toRadians(hue)) * weight;
            y += Math.sin(Math.toRadians(hue)) * weight;
            this.weight += weight;
        }

        float hue() {
            return (float) ((Math.toDegrees(Math.atan2(y, x)) + 360) % 360);
        }
    }
}
