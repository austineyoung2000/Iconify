package com.drdisagree.iconify.xposed.modules.quicksettings;

import android.content.Context;
import android.content.res.Resources;
import android.graphics.drawable.Drawable;
import android.util.Xml;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import org.xmlpull.v1.XmlPullParser;
import com.drdisagree.iconify.BuildConfig;

/** Reads the selected Iconify artwork from the module without requiring an RRO. */
final class NubiaIconArt {
    private static Context app;
    private static int loaded = -1;
    private static final Map<String, byte[]> xml = new HashMap<>();
    static void initialize(Context systemUi) {
        try { app = systemUi.createPackageContext(BuildConfig.APPLICATION_ID, Context.CONTEXT_IGNORE_SECURITY); }
        catch (Throwable ignored) { app = null; }
    }
    static boolean valid(int value) { return value >= 0 && value <= 14; }
    static synchronized boolean preload(int pack) {
        if (app == null || pack <= 0 || !valid(pack)) return false;
        if (loaded == pack) return true;
        try {
            xml.clear(); loaded = -1;
            try (ZipInputStream in = new ZipInputStream(app.getAssets().open("nubia_iconpacks.zip"))) {
                for (ZipEntry e; (e = in.getNextEntry()) != null;) {
                    String prefix = pack + "/";
                    if (!e.getName().startsWith(prefix) || !e.getName().endsWith(".xml")) continue;
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream(); byte[] buffer = new byte[4096];
                    for (int n; (n = in.read(buffer)) > 0;) bytes.write(buffer, 0, n);
                    xml.put(e.getName().substring(prefix.length(), e.getName().length() - 4), bytes.toByteArray());
                }
            }
            loaded = pack;
            return !xml.isEmpty();
        } catch (Throwable ignored) { return false; }
    }
    static synchronized Drawable artwork(int pack, String key) {
        if (app == null || loaded != pack || key == null) return null;
        try {
            byte[] bytes = xml.get(key); if (bytes == null) return null;
            XmlPullParser parser = Xml.newPullParser(); parser.setInput(new ByteArrayInputStream(bytes), "UTF-8");
            return Drawable.createFromXml(app.getResources(), parser).mutate();
        } catch (Throwable ignored) { return null; }
    }
}
