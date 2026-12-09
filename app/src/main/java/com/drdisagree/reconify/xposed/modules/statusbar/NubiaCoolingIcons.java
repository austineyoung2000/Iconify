package com.drdisagree.reconify.xposed.modules.statusbar;

import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.widget.ImageView;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Map;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Hide only the two verified RedMagic status-bar indicators; retain native visibility. */
public final class NubiaCoolingIcons {
    private static final String ROOT="com.android.systemui.statusbar.phone.PhoneStatusBarView";
    private static final String FEATURE="com.zte.feature.statusbar.RedMagicFunctionIconFeature";
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static final Map<View,Integer> desired=new WeakHashMap<>();
    private static boolean ready,fan,pump,writing;
    private static int callbacks;
    private static String error="none";
    private static boolean main(){return Looper.myLooper()==Looper.getMainLooper();}
    private static int indicator(View v){
        if(!(v instanceof ImageView)||v.getId()==View.NO_ID)return 0;
        try {
            if(!"com.android.systemui".equals(v.getResources().getResourcePackageName(v.getId())))return 0;
            String id=v.getResources().getResourceEntryName(v.getId());
            int kind=id.equals("cooling_fan_view")?1:id.equals("liquid_cooling_view")?2:0;
            if(kind==0)return 0;
            View current=v;
            for(int i=0;i<24&&current!=null;i++){
                if(current.getClass().getName().equals(ROOT))return kind;
                ViewParent parent=current.getParent();current=parent instanceof View?(View)parent:null;
            }
        }catch(Throwable ignored){}
        return 0;
    }
    private static boolean hidden(int kind){return kind==1?fan:kind==2&&pump;}
    private static void apply(View view){
        int kind=indicator(view);if(kind==0)return;
        desired.putIfAbsent(view,view.getVisibility());
        int target=hidden(kind)?View.GONE:desired.get(view);
        if(view.getVisibility()!=target){writing=true;try{view.setVisibility(target);}finally{writing=false;}}
    }
    private static void scan(View root){
        ArrayDeque<View> queue=new ArrayDeque<>();queue.add(root);int n=0;
        while(!queue.isEmpty()&&n++<512){View v=queue.removeFirst();apply(v);if(v instanceof ViewGroup group)for(int i=0;i<group.getChildCount()&&queue.size()<512;i++)queue.addLast(group.getChildAt(i));}
    }
    public static void install(ClassLoader loader){
        if(ready)return;
        ArrayList<XC_MethodHook.Unhook> hooks=new ArrayList<>();
        try {
            Class<?> feature=XposedHelpers.findClass(FEATURE,loader), root=XposedHelpers.findClass(ROOT,loader);
            hooks.add(XposedBridge.hookMethod(View.class.getDeclaredMethod("setVisibility",int.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(!main()||writing||!(p.thisObject instanceof View v))return;int kind=indicator(v);if(kind==0)return;
                desired.put(v,(Integer)p.args[0]);if(hidden(kind))p.args[0]=View.GONE;callbacks++;
            }}));
            hooks.add(XposedBridge.hookMethod(View.class.getDeclaredMethod("draw",Canvas.class),new XC_MethodHook(){@Override protected void beforeHookedMethod(MethodHookParam p){
                if(main()&&!writing&&p.thisObject instanceof View v&&indicator(v)!=0)apply(v);
            }}));
            hooks.add(XposedBridge.hookMethod(feature.getDeclaredMethod("onStatusBarInflate",root,boolean.class),new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){
                if(main()&&!p.hasThrowable()&&p.args[0] instanceof View v)scan(v);
            }}));
            String[][] specs={{"CoolingFanIcon","coolingFanView","initCoolingFanView","updateCoolingFansState"},{"LiquidCoolingIcon","liquidCoolingView","initLiquidCoolingView","updateLiquidCoolingState"}};
            for(String[] spec:specs){Class<?> nested=XposedHelpers.findClass(FEATURE+"$"+spec[0],loader);
                java.lang.reflect.Field enclosing=nested.getDeclaredField("this$0"),field=feature.getDeclaredField(spec[1]);enclosing.setAccessible(true);field.setAccessible(true);
                for(int i=2;i<spec.length;i++)hooks.add(XposedBridge.hookMethod(nested.getDeclaredMethod(spec[i]),new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){
                    if(!main()||p.hasThrowable())return;try{Object value=field.get(enclosing.get(p.thisObject));if(value instanceof View v)apply(v);}catch(Throwable e){error="update: "+e.getClass().getSimpleName();}
                }}));
            }
            ready=true;
        }catch(Throwable e){for(var hook:hooks)try{hook.unhook();}catch(Throwable ignored){}error="install: "+e.getClass().getSimpleName();}
    }
    public static void update(boolean hideFan,boolean hidePump){main.post(()->{
        if(fan==hideFan&&pump==hidePump)return;fan=hideFan;pump=hidePump;
        for(View view:new ArrayList<>(desired.keySet()))if(view!=null)try{apply(view);}catch(Throwable e){error="restore: "+e.getClass().getSimpleName();}
    });}
    public static String status(){return "RedMagic cooling icons: ready="+ready+"; fan hidden="+fan+"; pump hidden="+pump+"; tracked="+desired.size()+"; native updates="+callbacks+"; error="+error+".";}
}
