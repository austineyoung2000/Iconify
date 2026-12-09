package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Gives QS the native collapsed constraints and matching media-host measurement. */
final class NubiaQsMedia {
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final Map<Object,Map<Integer,Object>> originalStates=new WeakHashMap<>();
    private static final Map<Object,View> hosts=new WeakHashMap<>();
    private static boolean attempted,ready,enabled;
    private static int compactHeight,rewrites,restores;
    private static String failure="none";
    private NubiaQsMedia() {}
    static void install(Context context,ClassLoader loader){
        if(attempted)return;attempted=true;ArrayList<XC_MethodHook.Unhook> hooks=new ArrayList<>();
        try {
            Class<?> manager=XposedHelpers.findClass("com.android.systemui.media.controls.ui.controller.MediaHostStatesManager",loader);
            Class<?> state=XposedHelpers.findClass("com.android.systemui.media.controls.ui.view.MediaHostState",loader);
            Class<?> input=XposedHelpers.findClass("com.android.systemui.util.animation.MeasurementInput",loader);
            Class<?> host=XposedHelpers.findClass("com.android.systemui.media.controls.ui.view.MediaHost",loader);
            int id=context.getResources().getIdentifier("qs_media_session_height_collapsed","dimen","com.android.systemui");
            if(id==0)throw new IllegalStateException("collapsed height missing");
            compactHeight=context.getResources().getDimensionPixelSize(id);
            if(compactHeight<=0)throw new IllegalStateException("invalid collapsed height");
            input.getDeclaredConstructor(int.class,int.class);
            XC_MethodHook rewrite=new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(Looper.myLooper()!=Looper.getMainLooper()||p.args.length<2||!(p.args[0] instanceof Integer))return;
                int location=(Integer)p.args[0];if(location!=0&&location!=1)return;
                Object original=p.args[1];if(original==null)return;
                try{
                    if(p.method.getName().equals("updateHostState"))originalStates.computeIfAbsent(p.thisObject,k->new HashMap<>()).put(location,XposedHelpers.callMethod(original,"copy"));
                    if(!enabled||!ready||context.getResources().getConfiguration().fontScale>1.3f)return;
                    Object copy=XposedHelpers.callMethod(original,"copy");
                    XposedHelpers.callMethod(copy,"setExpansion",0f);
                    XposedHelpers.callMethod(copy,"setExpandedMatchesParentHeight",false);
                    Object measurement=XposedHelpers.callMethod(copy,"getMeasurementInput");
                    if(measurement!=null){
                        int width=((Number)XposedHelpers.callMethod(measurement,"getWidthMeasureSpec")).intValue();
                        int oldHeight=((Number)XposedHelpers.callMethod(measurement,"getHeightMeasureSpec")).intValue();
                        int mode=View.MeasureSpec.getMode(oldHeight),available=View.MeasureSpec.getSize(oldHeight);
                        int height=mode==View.MeasureSpec.UNSPECIFIED?compactHeight:Math.min(compactHeight,available);
                        if(height<=0)return;
                        Object next=XposedHelpers.newInstance(input,width,View.MeasureSpec.makeMeasureSpec(height,View.MeasureSpec.EXACTLY));
                        XposedHelpers.callMethod(copy,"setMeasurementInput",next);
                    }
                    p.args[1]=copy;rewrites++;
                }catch(Throwable e){failure="state:"+e.getClass().getSimpleName();enabled=false;main.post(NubiaQsMedia::refresh);}
            }};
            hooks.add(XposedBridge.hookMethod(manager.getDeclaredMethod("updateHostState",int.class,state),rewrite));
            hooks.add(XposedBridge.hookMethod(manager.getDeclaredMethod("updateCarouselDimensions",int.class,state),rewrite));
            hooks.add(XposedBridge.hookMethod(host.getDeclaredMethod("init",int.class),new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||Looper.myLooper()!=Looper.getMainLooper())return;int location=(Integer)p.args[0];if(location!=0&&location!=1)return;
                try{Object v=XposedHelpers.callMethod(p.thisObject,"getHostView");if(v instanceof View)hosts.put(p.thisObject,(View)v);}catch(Throwable ignored){}
            }}));
            ready=true;
        }catch(Throwable e){for(var h:hooks)try{h.unhook();}catch(Throwable ignored){}failure="install:"+e.getClass().getSimpleName();}
    }
    static void update(boolean value){main.post(()->{boolean next=ready&&value;if(next==enabled)return;enabled=next;refresh();});}
    private static void refresh(){
        for(var entry:new ArrayList<>(originalStates.entrySet())){
            Object manager=entry.getKey();if(manager==null)continue;
            for(var state:new ArrayList<>(entry.getValue().entrySet()))try{XposedHelpers.callMethod(manager,"updateHostState",state.getKey(),state.getValue());restores++;}catch(Throwable e){failure="refresh:"+e.getClass().getSimpleName();}
        }
        for(View view:new ArrayList<>(hosts.values()))if(view!=null&&view.isAttachedToWindow())view.requestLayout();
    }
    static String status(){return "RedMagic compact media: "+(ready?(enabled?"enabled":"stock"):"unavailable")+"; height="+compactHeight+"px; QS state rewrites="+rewrites+"; refreshes="+restores+"; hosts="+hosts.size()+"; last failure="+failure+".";}
}
