package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;
import com.drdisagree.reconify.BuildConfig;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Styles the verified RedMagic system text-toast layout, leaving plugin toasts alone. */
public final class NubiaToastStyle {
    private static Context app;
    private static volatile int style;
    private static boolean ready;
    private static int applied, skipped;
    private static String error = "none";
    private NubiaToastStyle() { }
    public static void install(Context context, ClassLoader loader) {
        try {
            app = context.createPackageContext(BuildConfig.APPLICATION_ID, Context.CONTEXT_IGNORE_SECURITY);
            Class<?> toast = XposedHelpers.findClass("com.android.systemui.toast.SystemUIToast", loader);
            java.lang.reflect.Method inflate = toast.getDeclaredMethod("inflateToastView");
            if (inflate.getReturnType() != View.class) throw new IllegalStateException("unsupported toast method");
            toast.getDeclaredMethod("isPluginToast");
            XposedBridge.hookMethod(inflate, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    int selected = style;
                    if (selected == 0 || p.hasThrowable() || Looper.myLooper() != Looper.getMainLooper() || !(p.getResult() instanceof View root)) return;
                    try {
                        if (Boolean.TRUE.equals(XposedHelpers.callMethod(p.thisObject, "isPluginToast"))) { skipped++; return; }
                        int textId = root.getResources().getIdentifier("text", "id", "com.android.systemui");
                        int iconId = root.getResources().getIdentifier("icon", "id", "com.android.systemui");
                        if (textId == 0 || iconId == 0) { skipped++; return; }
                        View text = root.findViewById(textId), icon = root.findViewById(iconId);
                        if (!(text instanceof TextView) || !(icon instanceof ImageView) || text.getParent() != icon.getParent() || !(text.getParent() instanceof View background)) { skipped++; return; }
                        View node = background;
                        while (node != root && node.getParent() instanceof View) node = (View)node.getParent();
                        if (node != root || background.getBackground() == null) { skipped++; return; }
                        int id = app.getResources().getIdentifier("toast_frame_style_" + selected, "drawable", BuildConfig.APPLICATION_ID);
                        if (id == 0) { error = "missing artwork"; return; }
                        Drawable drawable = app.getDrawable(id);
                        if (drawable == null) { error = "missing artwork"; return; }
                        int l = background.getPaddingLeft(), t = background.getPaddingTop(), r = background.getPaddingRight(), b = background.getPaddingBottom();
                        background.setBackground(drawable.mutate());
                        background.setPadding(l, t, r, b);
                        applied++; error = "none";
                    } catch (Throwable e) { error = e.getClass().getSimpleName(); }
                }
            });
            ready = true;
        } catch (Throwable e) { error = e.getClass().getSimpleName(); }
    }
    public static void update(int selected) { style = Math.max(0, Math.min(12, selected)); }
    public static String status() { return "RedMagic toast style: ready=" + ready + "; style=" + style + "; applied=" + applied + "; skipped=" + skipped + "; error=" + error + "."; }
}
