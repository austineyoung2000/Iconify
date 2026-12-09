package com.drdisagree.reconify.xposed.modules.quicksettings;

/** Corner sizes shared by RedMagic notification artwork, clipping and shadows. */
final class NubiaNotificationCorners {
    private NubiaNotificationCorners() {}
    static float radiusDp(int style) {
        if(style==20)return 24f; // The iOS artwork intentionally has rounded stacked cards.
        if(style==12||style==13)return 8f; // CyberPunk styles are more angular.
        return 12f;
    }
    static float clipRadiusDp(int style) {
        // Leafy has two tighter opposite corners; don't clip those off.
        return style==9?7f:radiusDp(style);
    }
}
