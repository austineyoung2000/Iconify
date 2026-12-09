package com.drdisagree.reconify.xposed.modules.volume;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import com.drdisagree.reconify.xposed.modules.quicksettings.NubiaQsNeonRenderer;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Map;
import java.util.WeakHashMap;

/** Styles RedMagic's three native volume-panel background regions, not their controls. */
public final class NubiaVolumePanelStyle {
    private static final String DIALOG="com.zte.feature.volume.MfvVolumeDialogImpl";
    private static final String BACK="com.zte.mifavor.views.VolumeDialogBackView";
    private static final String DRAWABLE="com.zte.mifavor.views.ClipRectsDrawable";
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final Map<Object,WeakReference<View>> owners=new WeakHashMap<>();
    private static final Map<Object,Boolean> dialogs=new WeakHashMap<>();
    private static boolean ready;
    private static int style,first=0xff2196f3,second=0xff9c27b0,intensity=65,transparency=20,draws,regions,halos;
    private static String error="none";
    private static boolean main(){return Looper.myLooper()==Looper.getMainLooper();}
    private static void observe(Object dialog){
        if(dialog==null||!dialog.getClass().getName().equals(DIALOG))return;
        try {
            dialogs.put(dialog,true);
            Object v=XposedHelpers.getObjectField(dialog,"volumeDialogBackView");
            if(!(v instanceof View view)||!view.getClass().getName().equals(BACK))return;
            Object drawable=XposedHelpers.getObjectField(view,"bgDrawable");
            if(drawable!=null&&drawable.getClass().getName().equals(DRAWABLE))owners.put(drawable,new WeakReference<>(view));
        }catch(Throwable ignored){/* Dialog not inflated yet. */}
    }
    private static boolean eligible(Object drawable,View view){
        if(view==null||!view.isAttachedToWindow()||!view.getClass().getName().equals(BACK))return false;
        try{return XposedHelpers.getObjectField(view,"bgDrawable")==drawable;}catch(Throwable ignored){return false;}
    }
    public static void install(ClassLoader loader){
        if(ready)return;
        ArrayList<XC_MethodHook.Unhook> hooks=new ArrayList<>();
        try {
            Class<?> dialog=XposedHelpers.findClass(DIALOG,loader),drawable=XposedHelpers.findClass(DRAWABLE,loader);
            XC_MethodHook discover=new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){if(main()&&!p.hasThrowable()){observe(p.thisObject);if(style!=0)invalidate();}}};
            hooks.add(XposedBridge.hookMethod(dialog.getDeclaredMethod("initDialog",int.class),discover));
            hooks.add(XposedBridge.hookMethod(dialog.getDeclaredMethod("showH",int.class,boolean.class,int.class),discover));
            hooks.add(XposedBridge.hookMethod(drawable.getDeclaredMethod("draw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!main()||style==0)return;WeakReference<View> ref=owners.get(p.thisObject);View view=ref==null?null:ref.get();
                if(!eligible(p.thisObject,view))return;
                try {
                    Shape[] shapes=shapes(p.thisObject);if(shapes.length==0)return;
                    float density=view.getResources().getDisplayMetrics().density;
                    if(!Float.isFinite(density)||density<=0)return;
                    float radius=((Number)XposedHelpers.callMethod(p.thisObject,"getRad")).floatValue();
                    float expanded=((Number)XposedHelpers.callMethod(p.thisObject,"getRadExpaned")).floatValue();
                    if(!Float.isFinite(radius)||radius<0||!Float.isFinite(expanded)||expanded<0)return;
                    Canvas canvas=(Canvas)p.args[0];int selected=style;
                    if(selected>=7){
                        for(int i=0;i<shapes.length;i++){
                            RectF r=shapes[i].rect();float corner=radiusFor(r,shapes[i].index(),radius,expanded);
                            GradientDrawable shape=new GradientDrawable();shape.setShape(GradientDrawable.RECTANGLE);shape.setBounds(Math.round(r.left),Math.round(r.top),Math.round(r.right),Math.round(r.bottom));shape.setCornerRadius(corner);
                            if(NubiaQsNeonRenderer.drawOuter(canvas,shape,density,first,selected==8?second:first,intensity,1f))halos++;
                        }
                        int layer=canvas.saveLayerAlpha(null,Math.round((100-transparency)*255f/100f));
                        try{XposedBridge.invokeOriginalMethod(p.method,p.thisObject,p.args);}finally{canvas.restoreToCount(layer);}
                    }else{
                        int layer=canvas.saveLayer(null,null);boolean complete=false;
                        try{
                            XposedBridge.invokeOriginalMethod(p.method,p.thisObject,p.args);
                            for(int i=0;i<shapes.length;i++){RectF r=shapes[i].rect();float[] corners=new float[8];Arrays.fill(corners,radiusFor(r,shapes[i].index(),radius,expanded));NubiaVolumeEffects.decorate(selected,canvas,r,corners,density);}
                            complete=true;
                        }finally{try{if(!complete)canvas.drawColor(Color.TRANSPARENT,PorterDuff.Mode.CLEAR);}finally{canvas.restoreToCount(layer);}}
                    }
                    draws++;regions+=shapes.length;p.setResult(null);
                }catch(Throwable e){error="draw: "+e.getClass().getSimpleName();}
            }}));
            ready=true;
        }catch(Throwable e){for(var h:hooks)try{h.unhook();}catch(Throwable ignored){}error="install: "+e.getClass().getSimpleName();}
    }
    private static float radiusFor(RectF rect,int index,float radius,float expanded){
        float value=index==0&&rect.width()>2*radius?expanded:radius;
        return Math.max(0,Math.min(value,Math.min(rect.width(),rect.height())/2f));
    }
    private record Shape(RectF rect,int index) {}
    private static Shape[] shapes(Object drawable){
        ArrayList<Shape> result=new ArrayList<>();
        int index=0;
        for(String field:new String[]{"rowsRect","rows2Rect","ringerRect"})try{
            Object value=XposedHelpers.getObjectField(drawable,field);
            if(value instanceof RectF rect&&!rect.isEmpty()&&Float.isFinite(rect.left)&&Float.isFinite(rect.top)&&Float.isFinite(rect.right)&&Float.isFinite(rect.bottom))result.add(new Shape(new RectF(rect),index));
        }catch(Throwable ignored){}finally{index++;}
        return result.toArray(new Shape[0]);
    }
    private static int parse(String value,int fallback){try{return Color.parseColor(value);}catch(Throwable ignored){return fallback;}}
    public static void update(int selected,String primary,String secondary,int glow,int transparent){
        int a=parse(primary,0xff2196f3),b=parse(secondary,0xff9c27b0);
        main.post(()->{
            int s=Math.max(0,Math.min(8,selected)),g=Math.max(0,Math.min(100,glow)),t=Math.max(0,Math.min(100,transparent));
            if(style==s&&first==a&&second==b&&intensity==g&&transparency==t)return;
            style=s;first=a;second=b;intensity=g;transparency=t;
            for(Object dialog:new ArrayList<>(dialogs.keySet()))if(dialog!=null)observe(dialog);
            invalidate();
        });
    }
    private static void invalidate(){for(WeakReference<View> ref:new ArrayList<>(owners.values())){View v=ref.get();if(v!=null)v.invalidate();}}
    public static String status(){return "RedMagic volume panel: ready="+ready+"; style="+style+"; tracked="+owners.size()+"; draws="+draws+"; regions="+regions+"; outside halos="+halos+"; error="+error+".";}
}
