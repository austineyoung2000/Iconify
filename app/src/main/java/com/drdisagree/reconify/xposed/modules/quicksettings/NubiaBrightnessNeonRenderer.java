package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.graphics.Bitmap;
import android.graphics.BlurMaskFilter;
import android.graphics.Canvas;
import android.graphics.BlendMode;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.GradientDrawable;
import android.util.LruCache;
import java.util.Arrays;
import java.util.function.BooleanSupplier;

/** Draw-only neon decoration; never changes the native drawable or its state. */
public final class NubiaBrightnessNeonRenderer {
    private static final int MAX_BITMAP_BYTES = 4 * 1024 * 1024;
    private static final LruCache<String, Bitmap> CACHE = new LruCache<>(MAX_BITMAP_BYTES) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    private NubiaBrightnessNeonRenderer() {}
    public static void clear() { CACHE.evictAll(); }

    public static boolean draw(Canvas canvas, GradientDrawable tile, float density,
            int first, int second, int intensity, int opacity, BooleanSupplier permitted,
            NubiaQsOutlineRenderer.NativeDraw nativeDraw) throws Throwable {
        Rect bounds = tile.getBounds();
        if (!permitted.getAsBoolean() || bounds.isEmpty() || !Float.isFinite(density) || density <= 0
                || intensity < 0 || intensity > 100 || opacity < 0 || opacity > 100 || bounds.width() > 2048 || bounds.height() > 2048
                || (tile.getShape() != GradientDrawable.RECTANGLE && tile.getShape() != GradientDrawable.OVAL)) return false;
        float[] radii = tile.getCornerRadii();
        if (radii == null) { radii = new float[8]; Arrays.fill(radii, tile.getCornerRadius()); }
        if (radii.length != 8) return false;
        for (float radius : radii) if (!Float.isFinite(radius) || radius < 0) return false;
        int width = bounds.width(), height = bounds.height();
        float spread = Math.min(6f * density, Math.min(width, height) * .08f);
        // Keep the blur's falloff inside the shape-relative halo instead of cropping
        // a much larger blur into a rectangle around small round tiles.
        float blur = Math.max(.5f, spread * (.25f + .20f * intensity / 100f));
        int padding = (int) Math.ceil(blur * 2f);
        int bw = Math.max(1, (int) Math.ceil((width + 2f * padding) * .5f));
        int bh = Math.max(1, (int) Math.ceil((height + 2f * padding) * .5f));
        if ((long) bw * bh * 4 > MAX_BITMAP_BYTES) return false;
        String key = width + ":" + height + ":" + tile.getShape() + ":" + Arrays.toString(radii)
                + ":" + density + ":" + first + ":" + second + ":" + intensity;
        Bitmap bitmap = CACHE.get(key);
        if (bitmap == null) {
            bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            Canvas software = new Canvas(bitmap); software.scale(.5f, .5f); software.translate(padding, padding);
            Path local = path(tile.getShape(), new RectF(0, 0, width, height), radii);
            Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
            glow.setStyle(Paint.Style.FILL);
            glow.setMaskFilter(new BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL));
            glow.setShader(new LinearGradient(0, 0, Math.max(1, width), 0, first, second, Shader.TileMode.CLAMP));
            glow.setAlpha(intensity * 65 * 255 / 10000);
            software.drawPath(local, glow);
            CACHE.put(key, bitmap);
        }
        RectF extent = new RectF(bounds); extent.inset(-padding, -padding);
        // Bound the halo to the tile's current geometry, and feather any canvas clipping.
        // A drawable canvas can be clipped by the vendor's tile cell or parent container.
        RectF haloBounds = new RectF(bounds); haloBounds.inset(-spread, -spread);
        float[] expandedRadii = radii.clone();
        for (int i = 0; i < expandedRadii.length; i++) expandedRadii[i] += spread;
        Path haloShape = path(tile.getShape(), haloBounds, expandedRadii);
        Rect clipBounds = new Rect();
        if (!canvas.getClipBounds(clipBounds) || !haloBounds.intersect(new RectF(clipBounds))) return false;
        int saved = canvas.saveLayer(extent, null); boolean complete = false;
        try {
            if (!permitted.getAsBoolean()) return false;
            Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG); bitmapPaint.setAlpha(tile.getAlpha());
            Path outside = path(tile.getShape(), new RectF(bounds), radii);
            int haloLayer = canvas.saveLayer(haloBounds, null);
            try {
                int haloClip = canvas.save();
                try { canvas.clipPath(haloShape); canvas.clipOutPath(outside); canvas.drawBitmap(bitmap, null, extent, bitmapPaint); }
                finally { canvas.restoreToCount(haloClip); }
                featherHalo(canvas, haloBounds, Math.min(3f * density, spread));
            } finally { canvas.restoreToCount(haloLayer); }
            int fillLayer = canvas.saveLayerAlpha(new RectF(bounds), Math.round(opacity * 255f / 100f));
            try { nativeDraw.draw(); }
            finally { canvas.restoreToCount(fillLayer); }
            if (!permitted.getAsBoolean()) return false;
            Path outline = path(tile.getShape(), new RectF(bounds), radii);
            int clip = canvas.save();
            try {
                canvas.clipPath(outline);
                Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG); edge.setStyle(Paint.Style.STROKE);
                edge.setShader(new LinearGradient(bounds.left, bounds.top, bounds.right, bounds.top,
                        first, second, Shader.TileMode.CLAMP));
                for (int layer = 5; layer >= 1; layer--) {
                    edge.setStrokeWidth(layer * 2f * density);
                    int alpha = tile.getAlpha() * intensity / 100;
                    edge.setAlpha(layer == 1 ? alpha * 9 / 10 : alpha / 10);
                    canvas.drawPath(outline, edge);
                }
            } finally { canvas.restoreToCount(clip); }
            if (!permitted.getAsBoolean()) return false;
            complete = true; return true;
        } finally {
            try { if (!complete) canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR); }
            finally { canvas.restoreToCount(saved); }
        }
    }
    private static void featherHalo(Canvas canvas, RectF b, float feather) {
        if (feather <= 0 || b.isEmpty()) return;
        float x = Math.min(feather, b.width() / 2f), y = Math.min(feather, b.height() / 2f);
        Paint mask = new Paint(Paint.ANTI_ALIAS_FLAG);
        mask.setBlendMode(BlendMode.DST_IN);
        mask.setShader(new LinearGradient(b.left, 0, b.left + x, 0, Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP));
        canvas.drawRect(b.left, b.top, b.left + x, b.bottom, mask);
        mask.setShader(new LinearGradient(b.right - x, 0, b.right, 0, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRect(b.right - x, b.top, b.right, b.bottom, mask);
        mask.setShader(new LinearGradient(0, b.top, 0, b.top + y, Color.TRANSPARENT, Color.WHITE, Shader.TileMode.CLAMP));
        canvas.drawRect(b.left, b.top, b.right, b.top + y, mask);
        mask.setShader(new LinearGradient(0, b.bottom - y, 0, b.bottom, Color.WHITE, Color.TRANSPARENT, Shader.TileMode.CLAMP));
        canvas.drawRect(b.left, b.bottom - y, b.right, b.bottom, mask);
    }
    /** Gradient base for the selected tile style, independent of fill opacity. */
    public static void drawFill(Canvas canvas, GradientDrawable tile, int first, int second) {
        Rect b = tile.getBounds();
        float[] radii = tile.getCornerRadii();
        if (radii == null) { radii = new float[8]; Arrays.fill(radii, tile.getCornerRadius()); }
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        paint.setShader(new LinearGradient(b.left, b.top, b.right, b.top, first, second, Shader.TileMode.CLAMP));
        paint.setAlpha(tile.getAlpha());
        canvas.drawPath(path(tile.getShape(), new RectF(b), radii), paint);
    }
    private static Path path(int shape, RectF bounds, float[] radii) {
        Path path = new Path();
        if (shape == GradientDrawable.OVAL) path.addOval(bounds, Path.Direction.CW);
        else path.addRoundRect(bounds, radii, Path.Direction.CW);
        return path;
    }
}

