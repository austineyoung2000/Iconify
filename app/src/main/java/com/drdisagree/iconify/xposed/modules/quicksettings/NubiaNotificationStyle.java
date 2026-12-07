package com.drdisagree.iconify.xposed.modules.quicksettings;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Outline;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.view.ViewParent;
import com.drdisagree.iconify.BuildConfig;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Renders Iconify's card artwork in the verified native notification background pass. */
public final class NubiaNotificationStyle {
    private static final String BACKGROUND = "com.android.systemui.statusbar.notification.row.NotificationBackgroundView";
    private static final String ROW = "com.android.systemui.statusbar.notification.row.ExpandableNotificationRow";
    private static final Map<View, Boolean> observed = new WeakHashMap<>();
    private static final Map<View, Drawable> artwork = new WeakHashMap<>();
    private static Context app;
    private static boolean ready;
    private static int style, draws, shadowOutlines, lastMode = -1, resourceId;
    private static boolean shadowReady;
    private static String neonConfig = "";
    private static String error = "none";
    private NubiaNotificationStyle() { }
    public static void install(Context context, ClassLoader loader) {
        try {
            app = context.createPackageContext(BuildConfig.APPLICATION_ID, Context.CONTEXT_IGNORE_SECURITY);
            Class<?> bg = XposedHelpers.findClass(BACKGROUND, loader);
            Class<?> base = XposedHelpers.findClass("com.android.systemui.statusbar.notification.row.ActivatableNotificationView", loader);
            Class<?> row = XposedHelpers.findClass(ROW, loader);
            if (!base.isAssignableFrom(row) || base.getDeclaredField("mBackgroundNormal").getType() != bg || bg.getDeclaredField("mBackground").getType() != Drawable.class) throw new IllegalStateException("unsupported notification hierarchy");
            XposedBridge.hookMethod(bg.getDeclaredMethod("draw", Canvas.class, Drawable.class), new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    if (Looper.myLooper() != Looper.getMainLooper() || !(p.thisObject instanceof View view)) return;
                    try {
                        if (!eligible(view) || p.args[1] == null || XposedHelpers.getObjectField(view, "mBackground") != p.args[1]) return;
                        observed.put(view, true);
                        if (style == 0) return;
                        Drawable nativeBg = (Drawable) p.args[1];
                        int mode = view.getResources().getConfiguration().uiMode;
                        if (lastMode != mode) { lastMode = mode; artwork.clear(); }
                        Drawable art = artwork.get(view);
                        if (art == null) {
                            if (style >= 21) art = new NubiaNotificationNeon(view.getResources(), style == 22, neonConfig);
                            else {
                                if (resourceId == 0) resourceId = app.getResources().getIdentifier("nubia_notification_" + style, "drawable", BuildConfig.APPLICATION_ID);
                                if (resourceId == 0) { error = "missing artwork"; return; }
                                art = app.getDrawable(resourceId).mutate();
                            }
                            artwork.put(view, art);
                        }
                        // Keep SystemUI's own bounds, expansion and clipping logic,
                        // but let it draw the selected background in place of the
                        // stock rectangular fill. Other drawables (including blur)
                        // continue through the native method unchanged.
                        art.setState(nativeBg.getState());
                        art.setLevel(nativeBg.getLevel());
                        art.setAlpha(nativeBg.getAlpha());
                        art.setLayoutDirection(nativeBg.getLayoutDirection());
                        p.args[1] = art;
                        draws++;
                    } catch (Throwable e) { error = e.getClass().getSimpleName(); }
                }
            });
            ready = true;
            installShadow(loader);
        } catch (Throwable e) { error = e.getClass().getSimpleName(); }
    }
    private static void installShadow(ClassLoader loader) {
        try {
            Class<?> provider = XposedHelpers.findClass("com.android.systemui.statusbar.notification.FakeShadowView$1", loader);
            XposedBridge.hookMethod(provider.getDeclaredMethod("getOutline", View.class, Outline.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (style == 0 || p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper() || !(p.args[0] instanceof View shadow) || !(p.args[1] instanceof Outline outline)) return;
                    try {
                        Object container = XposedHelpers.getObjectField(p.thisObject, "this$0");
                        if (!(container instanceof View wrapper) || !(wrapper.getParent() instanceof View owner) || !owner.getClass().getName().equals(ROW)
                                || XposedHelpers.getObjectField(wrapper, "mFakeShadow") != shadow) return;
                        int width = wrapper.getWidth(), height = shadow.getHeight();
                        if (width <= 0 || height <= 0) return;
                        float radius = Math.min(24f * wrapper.getResources().getDisplayMetrics().density, Math.min(width, height) / 2f);
                        float alpha = outline.getAlpha();
                        outline.setRoundRect(0, 0, width, height, radius);
                        outline.setAlpha(alpha);
                        shadowOutlines++;
                    } catch (Throwable e) { error = "shadow: " + e.getClass().getSimpleName(); }
                }
            });
            shadowReady = true;
        } catch (Throwable ignored) { shadowReady = false; }
    }
    private static boolean eligible(View view) {
        if (!view.isAttachedToWindow()) return false;
        ViewParent parent = view.getParent();
        for (int i = 0; i < 12 && parent instanceof View; i++, parent = parent.getParent()) {
            View owner = (View) parent;
            if (owner.getClass().getName().equals(ROW)) return XposedHelpers.getObjectField(owner, "mBackgroundNormal") == view;
        }
        return false;
    }
    public static void update(int selected, String config) {
        if (Looper.myLooper() != Looper.getMainLooper()) return;
        style = Math.max(0, Math.min(22, selected)); neonConfig = config == null ? "" : config; draws = 0; resourceId = 0; artwork.clear();
        for (View view : new ArrayList<>(observed.keySet())) {
            view.invalidate();
            try {
                ViewParent parent = view.getParent();
                if (parent instanceof View owner && owner.getClass().getName().equals(ROW)) {
                    Object container = XposedHelpers.getObjectField(owner, "mFakeShadow");
                    Object shadow = XposedHelpers.getObjectField(container, "mFakeShadow");
                    if (shadow instanceof View v) v.invalidateOutline();
                }
            } catch (Throwable ignored) { }
        }
    }
    public static String status() { return "RedMagic notification style: ready=" + ready + "; style=" + style + "; draws=" + draws + "; rounded shadow=" + shadowReady + "/" + shadowOutlines + "; error=" + error + "."; }
}
