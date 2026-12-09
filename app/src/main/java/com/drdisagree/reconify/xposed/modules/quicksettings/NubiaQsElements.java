package com.drdisagree.reconify.xposed.modules.quicksettings;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Only controls the inspected normal QS header; stock visibility remains the source of truth. */
final class NubiaQsElements {
    private static final Set<View> headers=Collections.newSetFromMap(new WeakHashMap<>());
    private static final Map<View,Integer> stock=new WeakHashMap<>();
    private static final Map<View,Integer> roles=new WeakHashMap<>();
    private static final Handler main=new Handler(Looper.getMainLooper());
    private static boolean ready,attempted,carrier,icons,writing;
    private static String failure="none";
    private static int bound;
    private NubiaQsElements() {}
    static void install(ClassLoader loader) {
        if(attempted)return;attempted=true;
        ArrayList<XC_MethodHook.Unhook> hooks=new ArrayList<>();
        try {
            Class<?> fragment=XposedHelpers.findClass("com.zte.mifavor.qs.MfvQSFragment",loader);
            Class<?> container=XposedHelpers.findClass("com.zte.mifavor.qs.MfvQSContainerImpl",loader);
            Class<?> header=XposedHelpers.findClass("com.zte.controlcenter.widget.CCHeaderView",loader);
            fragment.getDeclaredField("qsContainer");container.getDeclaredField("mHeader");header.getDeclaredField("carrierText");
            XC_MethodHook observe=new XC_MethodHook(){@Override protected void afterHookedMethod(MethodHookParam p){
                if(p.hasThrowable()||!onMain())return;
                try{Object c=XposedHelpers.getObjectField(p.thisObject,"qsContainer");if(!container.isInstance(c))return;
                    Object h=XposedHelpers.getObjectField(c,"mHeader");if(!header.isInstance(h)||!(h instanceof View))return;
                    View v=(View)h;if(!v.isAttachedToWindow())return;headers.add(v);bind(v);
                }catch(Throwable e){failure="observe:"+e.getClass().getSimpleName();}
            }};
            hooks.add(XposedBridge.hookMethod(fragment.getDeclaredMethod("setQsExpansion",float.class,float.class,float.class,float.class),observe));
            hooks.add(XposedBridge.hookMethod(fragment.getDeclaredMethod("onStateChanged",int.class),observe));
            hooks.add(XposedHelpers.findAndHookMethod(View.class,"setVisibility",int.class,new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam p){
                    if(!onMain()||writing||!(p.thisObject instanceof View))return;
                    View v=(View)p.thisObject;Integer role=roles.get(v);if(role==null)return;
                    stock.put(v,(Integer)p.args[0]);if(hidden(role))p.args[0]=View.INVISIBLE;
                }
            }));
            ready=true;
        }catch(Throwable e){for(var h:hooks)try{h.unhook();}catch(Throwable ignored){}failure="install:"+e.getClass().getSimpleName();}
    }
    static void update(boolean hideCarrier,boolean hideIcons){main.post(()->{
        carrier=hideCarrier;icons=hideIcons;
        for(View h:new ArrayList<>(headers))if(h!=null&&h.isAttachedToWindow())bind(h);
        for(View v:new ArrayList<>(roles.keySet()))apply(v);
    });}
    private static void bind(View header){
        try {
            Object c=XposedHelpers.getObjectField(header,"carrierText");
            if(c instanceof View)register((View)c,1);
            int id=header.getResources().getIdentifier("status_icons_group","id","com.android.systemui");
            View group=id==0?null:header.findViewById(id);
            if(group!=null&&group!=header)register(group,2);
            bound++;
        }catch(Throwable e){failure="bind:"+e.getClass().getSimpleName();}
    }
    private static void register(View v,int role){if(!roles.containsKey(v)){roles.put(v,role);stock.put(v,v.getVisibility());}apply(v);}
    private static boolean hidden(int role){return role==1?carrier:icons;}
    private static void apply(View v){if(v==null||!roles.containsKey(v))return;int visibility=hidden(roles.get(v))?View.INVISIBLE:stock.getOrDefault(v,View.VISIBLE);if(v.getVisibility()==visibility)return;writing=true;try{v.setVisibility(visibility);}finally{writing=false;}}
    private static boolean onMain(){return Looper.myLooper()==Looper.getMainLooper();}
    static String status(){return "RedMagic QS elements: "+(ready?"installed":"unavailable")+"; carrier hidden="+carrier+"; icons hidden="+icons+"; bound="+bound+"; tracked="+roles.size()+"; last failure="+failure+".";}
}
