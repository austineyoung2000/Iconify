package com.drdisagree.reconify.xposed.modules.lockscreen;

/** Screen-coordinate bounds for the vendor lockscreen notification stack. */
final class NubiaNotificationBounds {
    private NubiaNotificationBounds() {}
    static int contentBottom(int clockBottom, int widgetTop, int widgetHeight) {
        if (widgetTop < 0 || widgetHeight <= 0) return clockBottom;
        return Math.max(clockBottom, widgetTop + widgetHeight);
    }
    static float topPadding(float nativePadding, int stackTop, int clockBottom, int gap) {
        return Math.max(nativePadding, Math.max(0, clockBottom + Math.max(0, gap) - stackTop));
    }
    static float available(float nativeSpace, int stackTop, float topPadding, int fingerprintTop, int gap) {
        if (fingerprintTop <= 0) return 0;
        return Math.max(0, Math.min(nativeSpace, fingerprintTop - Math.max(0, gap) - stackTop - topPadding));
    }
}
