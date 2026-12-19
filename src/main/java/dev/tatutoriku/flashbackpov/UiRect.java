package dev.tatutoriku.flashbackpov;

/** One fitted rectangle shared by the recorded image, cursor position and hotspot. */
public record UiRect(float x, float y, float width, float height) {
    static UiRect fit(int sourceW, int sourceH, float canvasW, float canvasH) {
        double scale = Math.min((double)canvasW / sourceW, (double)canvasH / sourceH);
        float w = (float)(scale * sourceW), h = (float)(scale * sourceH);
        return new UiRect((canvasW - w) / 2, (canvasH - h) / 2, w, h);
    }

    float mapX(float u) { return x + u * width; }
    float mapY(float v) { return y + v * height; }

    static boolean opaque(byte[] rgba) {
        for (int i = 3; i < rgba.length; i += 4) {
            if (rgba[i] != (byte)255) return false;
        }
        return rgba.length > 0;
    }

    static boolean hasBackdrop(byte[] rgba, int width) {
        int last = rgba.length - 4, row = 4 * width;
        if ((rgba[3] & 255) < 16 || (rgba[3] & 255) == 255) return false;
        for (int c = 0; c < 4; c++) {
            int lower = rgba[c] & 255, upper = rgba[last+c] & 255;
            if (c < 3 && Math.max(lower, upper) > 48) return false;
            // Vanilla's inventory has a vertical gradient (alpha 192 through 208).
            if (Math.abs(lower - upper) > (c == 3 ? 32 : 5)) return false;
            if ((rgba[row-4+c] & 255) != lower || (rgba[last-row+4+c] & 255) != upper) return false;
        }
        return true;
    }

    /** Straight alpha ARGB of one texel of a premultiplied RGBA image. */
    static int argb(byte[] rgba, int x, int y, int width) {
        int i = 4 * (y * width + x);
        int a = rgba[i + 3] & 255;
        if (a == 0) return 0;
        int r = Math.min(255, (rgba[i] & 255) * 255 / a);
        int g = Math.min(255, (rgba[i + 1] & 255) * 255 / a);
        int b = Math.min(255, (rgba[i + 2] & 255) * 255 / a);
        return a << 24 | r << 16 | g << 8 | b;
    }
}
