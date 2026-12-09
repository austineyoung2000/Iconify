package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.Context;
import android.graphics.drawable.Drawable;
import java.util.HashMap;
import java.util.Map;
import com.drdisagree.reconify.BuildConfig;

/** Access Reconify's compiled pack artwork without requiring a working RRO. */
final class NubiaIconArt {
    private static Context app;
    private static final Map<String, Integer> ids = new HashMap<>();
    static void initialize(Context systemUi) {
        try { app = systemUi.createPackageContext(BuildConfig.APPLICATION_ID, Context.CONTEXT_IGNORE_SECURITY); }
        catch (Throwable ignored) { app = null; }
    }
    static boolean valid(int value) { return value >= 0 && value <= 14; }
    static synchronized boolean preload(int pack) {
        if (app == null || pack <= 0 || !valid(pack)) return false;
        return id(pack, "flashlight") != 0;
    }
    private static int id(int pack, String key) {
        String name = "nubia_home_" + pack + "_" + key;
        Integer found = ids.get(name);
        if (found == null) {
            found = app.getResources().getIdentifier(name, "drawable", BuildConfig.APPLICATION_ID);
            ids.put(name, found);
        }
        return found;
    }
    static synchronized Drawable artwork(int pack, String key) {
        if (app == null || pack <= 0 || !valid(pack) || key == null) return null;
        try {
            int resId = id(pack, key);
            return resId == 0 ? null : app.getDrawable(resId).mutate();
        } catch (Throwable ignored) { return null; }
    }
    static synchronized Drawable wifiArtwork(int style, int level) {
        if (app == null || style < 1 || style > 16 || level < 0 || level > 4) return null;
        try {
            int id = app.getResources().getIdentifier("nubia_wifi_" + style + "_" + level, "drawable", BuildConfig.APPLICATION_ID);
            return id == 0 ? null : app.getDrawable(id).mutate();
        } catch (Throwable ignored) { return null; }
    }
}
