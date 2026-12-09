package com.drdisagree.reconify.xposed.modules.lockscreen;

/** Keep a replacement within the native clock area and above the vendor widgets. */
final class NubiaClockBounds {
    private NubiaClockBounds() {}
    static int extra(int clockBottom, int naturalBoundary, int gap) {
        return Math.max(0, clockBottom + Math.max(0, gap) - naturalBoundary);
    }
    static int bottom(int hostHeight, int nativeBottom, int widgetTop, int padding) {
        return Math.min(hostHeight, widgetTop >= 0 ? widgetTop : nativeBottom + Math.max(0, padding));
    }
    static int top(int nativeTop, int offset, int bottom) {
        return Math.max(0, Math.min(bottom - 1, nativeTop + offset));
    }
    static float scale(int available, int measuredHeight) {
        return measuredHeight <= 0 || available <= 0 ? 0f : Math.min(1f, (float) available / measuredHeight);
    }
}
