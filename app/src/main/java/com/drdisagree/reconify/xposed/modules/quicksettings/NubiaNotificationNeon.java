package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;

/** Notification artwork drawn within SystemUI's native notification clipping. */
final class NubiaNotificationNeon extends Drawable {
    private final GradientDrawable card = new GradientDrawable();
    private final float density;
    private final int first, second, intensity, transparency;
    private int alpha = 255;

    NubiaNotificationNeon(Resources resources, boolean dual, String config) {
        density = resources.getDisplayMetrics().density;
        String[] parts = config.split("\\|", -1);
        first = color(parts, 0, 0xff2196f3);
        second = dual ? color(parts, 1, 0xff9c27b0) : first;
        intensity = number(parts, 2, 60);
        transparency = number(parts, 3, 20);
        boolean dark = (resources.getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        card.setColor(dark ? 0xff303030 : Color.WHITE);
        card.setCornerRadius(NubiaNotificationCorners.radiusDp(dual ? 22 : 21) * density);
    }
    private static int color(String[] parts, int index, int fallback) {
        try { return Color.parseColor(parts[index]); } catch (Exception e) { return fallback; }
    }
    private static int number(String[] parts, int index, int fallback) {
        try { return Math.max(0, Math.min(100, Integer.parseInt(parts[index]))); } catch (Exception e) { return fallback; }
    }
    @Override public void draw(Canvas canvas) {
        Rect bounds = getBounds();
        if (bounds.isEmpty()) return;
        // Reserve a small margin for the halo within the native row's clip.
        int inset = Math.min(Math.round(6f * density), Math.min(bounds.width(), bounds.height()) / 6);
        card.setBounds(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset);
        card.setAlpha(alpha);
        NubiaQsNeonRenderer.drawOuter(canvas, card, density, first, second, intensity, 1f);
        card.setAlpha(Math.round(alpha * (100 - transparency) / 100f));
        card.draw(canvas);
    }
    boolean drawOutside(Canvas canvas, float visibleAlpha) {
        if (card.getBounds().isEmpty()) return false;
        return NubiaQsNeonRenderer.drawOuter(canvas, card, density, first, second, intensity, visibleAlpha);
    }
    int haloBoundsSignature() { return card.getBounds().hashCode(); }
    @Override public void setAlpha(int alpha) { this.alpha = alpha; invalidateSelf(); }
    @Override public int getAlpha() { return alpha; }
    @Override public void setColorFilter(ColorFilter filter) { card.setColorFilter(filter); }
    @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
}
