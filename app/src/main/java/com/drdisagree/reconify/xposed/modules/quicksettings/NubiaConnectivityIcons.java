package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Replace only verified ordinary signal glyphs; warning and unknown states stay native. */
public final class NubiaConnectivityIcons {
    private record Source(Drawable drawable, int level) { }
    private record Art(int pack, boolean wifi, int level, Drawable drawable) { }
    private static final Map<ImageView, Source> sources = new WeakHashMap<>();
    private static final Map<ImageView, Art> artwork = new WeakHashMap<>();
    private static final Map<ImageView, Boolean> observed = new WeakHashMap<>();
    private static XC_MethodHook.Unhook draw;
    private static boolean ready, active;
    private static int pack, wifiStyle, count;
    private static String error = "none";
    private NubiaConnectivityIcons() { }
    private static boolean main() { return Looper.myLooper() == Looper.getMainLooper(); }
    private static String id(View v) {
        try { return "com.android.systemui".equals(v.getResources().getResourcePackageName(v.getId())) ? v.getResources().getResourceEntryName(v.getId()) : ""; }
        catch (Throwable ignored) { return ""; }
    }
    private static int category(ImageView image) {
        String id = id(image);
        if (!id.equals("wifi_signal") && !id.equals("mobile_signal")) return 0;
        boolean owner = false;
        for (View v = image; v != null; v = v.getParent() instanceof View parent ? parent : null) {
            String n = v.getClass().getName();
            if (n.equals(id.equals("wifi_signal") ? "com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView" : "com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView")) owner = true;
            if (n.equals("com.android.systemui.statusbar.phone.PhoneStatusBarView") || n.equals("com.zte.controlcenter.widget.CCHeaderView") || n.equals("com.zte.mifavor.qs.MfvQuickStatusBarHeader")) return owner ? (id.equals("wifi_signal") ? 1 : 2) : 0;
        }
        return 0;
    }
    static void observe(View v) {
        if (main() && v instanceof ImageView image && category(image) != 0) {
            observed.put(image, true); if (active) image.invalidate();
        }
    }
    public static void install(ClassLoader loader) {
        try {
            XposedHelpers.findClass("com.android.systemui.statusbar.pipeline.wifi.ui.view.ModernStatusBarWifiView", loader);
            XposedHelpers.findClass("com.android.systemui.statusbar.pipeline.mobile.ui.view.ModernStatusBarMobileView", loader);
            XposedBridge.hookMethod(ImageView.class.getDeclaredMethod("setImageResource", int.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) { if (main() && !p.hasThrowable()) record((ImageView)p.thisObject, (Integer)p.args[0]); }
            });
            try {
                Class<?> binder = XposedHelpers.findClass("com.android.systemui.common.ui.binder.IconViewBinder", loader);
                Class<?> icon = XposedHelpers.findClass("com.android.systemui.common.shared.model.Icon", loader);
                Class<?> resource = XposedHelpers.findClass("com.android.systemui.common.shared.model.Icon$Resource", loader);
                XposedBridge.hookMethod(binder.getDeclaredMethod("bind", icon, ImageView.class), new XC_MethodHook() {
                    @Override protected void afterHookedMethod(MethodHookParam p) {
                        if (!main() || p.hasThrowable() || !(p.args[1] instanceof ImageView image)) return;
                        if (!id(image).equals("wifi_signal") && !id(image).equals("mobile_signal")) return;
                        sources.remove(image);
                        try { if (p.args[0] != null && p.args[0].getClass() == resource) record(image, ((Number)XposedHelpers.callMethod(p.args[0], "getRes")).intValue()); }
                        catch (Throwable ignored) { }
                    }
                });
            } catch (Throwable ignored) { /* Resource setter still works on older firmware. */ }
            ready = true;
        } catch (Throwable e) { error = e.getClass().getSimpleName(); }
    }
    private static void record(ImageView image, int resId) {
        String target = id(image); if (!target.equals("wifi_signal") && !target.equals("mobile_signal")) return;
        observe(image); sources.remove(image);
        try {
            int level = ConnectivityResourcePolicy.level(target.equals("wifi_signal"), image.getResources().getResourceEntryName(resId));
            if (level >= 0) sources.put(image, new Source(image.getDrawable(), level));
        } catch (Throwable ignored) { }
    }
    public static void begin(int selected) { begin(selected, 0); }
    public static void begin(int selected, int wifiSelected) {
        if (!main() || !NubiaIconArt.valid(selected)) throw new IllegalArgumentException();
        active = false; if (draw != null) { draw.unhook(); draw = null; }
        pack = selected; wifiStyle = Math.max(0, Math.min(16, wifiSelected)); count = 0; artwork.clear();
        if ((selected != 0 || wifiStyle != 0) && ready) {
            try {
                draw = XposedBridge.hookMethod(ImageView.class.getDeclaredMethod("onDraw", Canvas.class), new XC_MethodHook() {
                    @Override protected void beforeHookedMethod(MethodHookParam p) {
                        if (!active || !main() || !(p.thisObject instanceof ImageView v) || !v.isAttachedToWindow()) return;
                        int kind = category(v); if (kind == 0 || (kind == 2 && pack == 0)) return;
                        Drawable nativeIcon = v.getDrawable(); if (nativeIcon == null) return;
                        try {
                            int level; Integer color = null;
                            if (kind == 2 && nativeIcon.getClass().getName().equals("com.android.settingslib.graph.SignalDrawable")) {
                                int packed = nativeIcon.getLevel(); if ((packed >>> 16) != 0) return;
                                int levels = (packed >>> 8) & 255, raw = packed & 255;
                                if (levels < 2 || levels > 6 || raw >= levels) return;
                                level = Math.round(raw * 4f / (levels - 1));
                                Object paint = XposedHelpers.getObjectField(nativeIcon, "mForegroundPaint");
                                if (paint instanceof Paint foreground) color = foreground.getColor();
                            } else {
                                Source source = sources.get(v); if (source == null || source.drawable() != nativeIcon) return;
                                level = source.level();
                            }
                            Art a = artwork.get(v);
                            if (a == null || a.pack() != pack || a.wifi() != (kind == 1) || a.level() != level) {
                                Drawable d = kind == 1 && wifiStyle != 0
                                    ? NubiaIconArt.wifiArtwork(wifiStyle, level)
                                    : NubiaIconArt.artwork(pack, (kind == 1 ? "wifi_" : "signal_") + level);
                                if (d == null) return;
                                a = new Art(pack, kind == 1, level, d); artwork.put(v, a);
                            }
                            Drawable art = a.drawable();
                            if (v.getImageTintList() != null) color = v.getImageTintList().getColorForState(v.getDrawableState(), v.getImageTintList().getDefaultColor());
                            ColorFilter filter = v.getColorFilter(); if (color == null && filter == null) filter = nativeIcon.getColorFilter();
                            if (color == null && filter == null) return;
                            art.setColorFilter(null); if (color != null) art.setTint(color); else { art.setTintList(null); art.setColorFilter(filter); }
                            Rect bounds = nativeIcon.getBounds(); if (bounds.isEmpty()) return;
                            art.setBounds(bounds); art.setAlpha(v.getImageAlpha()); art.setLayoutDirection(v.getLayoutDirection());
                            Canvas canvas = (Canvas)p.args[0]; int save = canvas.save();
                            try { canvas.translate(v.getPaddingLeft(), v.getPaddingTop()); canvas.concat(v.getImageMatrix()); art.draw(canvas); }
                            finally { canvas.restoreToCount(save); }
                            observed.put(v, true); count++; p.setResult(null);
                        } catch (Throwable e) { error = e.getClass().getSimpleName(); artwork.remove(v); }
                    }
                });
                active = true;
            } catch (Throwable e) { error = e.getClass().getSimpleName(); }
        }
        for (ImageView image : new ArrayList<>(observed.keySet())) image.invalidate();
    }
    public static String status() { return "RedMagic icon-pack connectivity: ready=" + ready + "; pack=" + pack + "; wifi style=" + wifiStyle + "; draws=" + count + "; error=" + error + "."; }
}
