package com.drdisagree.iconify.xposed.modules.lockscreen;

/** Screen-coordinate placement; never places a widget over the sensor or shortcuts. */
final class NubiaWidgetPlacement {
    static final class Result {
        final int left, top, width, height;
        final float scale;
        Result(int left, int top, int width, int height, float scale) {
            this.left = left; this.top = top; this.width = width; this.height = height; this.scale = scale;
        }
    }
    private NubiaWidgetPlacement() { }

    static Result fit(int screenWidth, int sensorBottom, int shortcutTop, int gap,
                      int naturalWidth, int naturalHeight, float minimumScale) {
        if (screenWidth <= 0 || sensorBottom <= 0 || shortcutTop <= sensorBottom ||
                naturalWidth <= 0 || naturalHeight <= 0 || !Float.isFinite(minimumScale) ||
                minimumScale <= 0 || minimumScale > 1) return null;
        int safeGap = Math.max(0, gap);
        long start = (long) sensorBottom + safeGap;
        long end = (long) shortcutTop - safeGap;
        long availableHeight = end - start;
        if (availableHeight <= 0 || availableHeight > Integer.MAX_VALUE) return null;
        float scale = Math.min(1f, Math.min((float) screenWidth / naturalWidth,
                (float) availableHeight / naturalHeight));
        if (scale < minimumScale) return null;
        int width = Math.max(1, (int) Math.floor(naturalWidth * scale));
        int height = Math.max(1, (int) Math.floor(naturalHeight * scale));
        return new Result((screenWidth - width) / 2, (int) start, width, height, scale);
    }
}
