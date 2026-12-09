"""Exercise RedMagic margin placement together with the production QS row backend."""
from pathlib import Path
import subprocess, tempfile
root=Path(__file__).resolve().parents[1]
layout=root/'tests/test_qs_layout_backend.py'
namespace={'__file__':str(layout)}
exec(layout.read_text().split("sources['com/drdisagree/reconify/xposed/modules/quicksettings/LayoutTest.java']")[0],namespace)
sources=namespace['sources']
sources['android/content/res/Configuration.java']='package android.content.res; public class Configuration {public static final int ORIENTATION_LANDSCAPE=2;public int orientation=1;public float fontScale=1;}'
sources['android/content/res/Resources.java']='''package android.content.res;public class Resources {public Configuration configuration=new Configuration();public Configuration getConfiguration(){return configuration;}public int getIdentifier(String n,String t,String p){return n.hashCode();}public static class Metrics {public float density=2;}public Metrics getDisplayMetrics(){return new Metrics();}}'''
sources['android/os/Handler.java']='''package android.os;public class Handler {public Handler(Looper l){}public static java.util.ArrayList<Runnable> posts=new java.util.ArrayList<>();public boolean post(Runnable r){posts.add(r);return true;}public void removeCallbacks(Runnable r){posts.removeIf(x->x==r);}public static void drain(){int limit=100;while(!posts.isEmpty()&&limit-->0)posts.remove(0).run();if(limit<=0)throw new AssertionError("recursive refresh");}}'''
sources['com/zte/utils/MarginUtils.java']='''package com.zte.utils;import android.view.*;import de.robv.android.xposed.*;public class MarginUtils {public static ViewGroup.MarginLayoutParams setMarginTop(View v,int top){Object[] a={v,top};return (ViewGroup.MarginLayoutParams)XposedBridge.run(null,MarginUtils.class,"setMarginTop",new Class[]{View.class,int.class},a,()->{ViewGroup.MarginLayoutParams lp=(ViewGroup.MarginLayoutParams)v.getLayoutParams();lp.topMargin=(Integer)a[1];v.setLayoutParams(lp);return lp;});}}'''
sources['com/zte/mifavor/qs/MfvQSContainerImpl.java']='''package com.zte.mifavor.qs;import de.robv.android.xposed.*;import android.view.*;public class MfvQSContainerImpl extends ViewGroup {public boolean showQsPanel=true;public Object quickQSPanel,brightnessView,qsPanelScrollView,dragHandle,qsContent;public int dragHandleTopMargin,nativeMin=1200,expanded=2400,boundary,handle;public float expansion;public int getMinHeight(){return (Integer)XposedBridge.run(this,MfvQSContainerImpl.class,"getMinHeight",new Class[]{},new Object[]{},()->nativeMin);}public void updateExpansion(){int min=getMinHeight();boundary=Math.round(min+(expanded-min)*expansion);handle=boundary-20;}public void updateResources(){XposedBridge.run(this,MfvQSContainerImpl.class,"updateResources",new Class[]{},new Object[]{},()->{com.zte.utils.MarginUtils.setMarginTop((View)quickQSPanel,100);com.zte.utils.MarginUtils.setMarginTop((View)brightnessView,500);com.zte.utils.MarginUtils.setMarginTop((View)qsPanelScrollView,600);dragHandleTopMargin=600;((ViewGroup.MarginLayoutParams)((View)dragHandle).getLayoutParams()).topMargin=600;return null;});}}'''
sources['com/drdisagree/reconify/xposed/modules/quicksettings/MarginsTest.java']='''package com.drdisagree.reconify.xposed.modules.quicksettings;import android.view.*;import com.zte.mifavor.qs.*;public class MarginsTest {
static void ok(boolean b){if(!b)throw new AssertionError(NubiaQsMargins.status()+" / "+NubiaQsLayout.status());}static int top(View v){return ((ViewGroup.MarginLayoutParams)v.getLayoutParams()).topMargin;}static void child(ViewGroup r,View v,String name,int y,int height){v.id=name.hashCode();var lp=new ViewGroup.MarginLayoutParams(-1,height);lp.topMargin=y;v.lp=lp;r.addView(v);}public static void main(String[] args){
 NubiaQsLayout.install(MarginsTest.class.getClassLoader());NubiaQsMargins.install(MarginsTest.class.getClassLoader());ok(!NubiaQsMargins.status().contains("unavailable"));
 var container=new MfvQSContainerImpl();var root=new MfvQSContent();container.qsContent=root;container.addView(root);var quick=new MfvQuickQSPanel();var panel=new MfvQSPanel();quick.mHost=panel.mHost;var scroll=new ViewGroup();scroll.addView(panel);panel.id="quick_settings_panel".hashCode();child(root,quick,"quick_qs_panel",100,400);var brightness=new ViewGroup();child(root,brightness,"qs_brightness_dialog",500,80);child(root,scroll,"scroll",600,600);container.quickQSPanel=quick;container.brightnessView=brightness;container.qsPanelScrollView=scroll;container.dragHandle=new View();container.updateResources();root.onLayout(false,0,0,1200,1600);
 NubiaQsMargins.update(true,10,15,20,25);android.os.Handler.drain();ok(top(quick)==120&&top(brightness)==520&&top(scroll)==650);ok(container.getMinHeight()==1220&&container.dragHandleTopMargin==620);
 for(int i=0;i<3;i++)container.updateResources();ok(top(quick)==120&&top(brightness)==520&&top(scroll)==650&&container.dragHandleTopMargin==620);
 // Native row changes compose with margin changes in either update order.
 NubiaQsLayout.begin(2,0,0,0,false);root.onLayout(false,0,0,1200,1600);View.drain();ok(top(brightness)==720&&top(scroll)==850);ok(container.getMinHeight()==1420);
 NubiaQsMargins.update(true,30,5,20,25);android.os.Handler.drain();ok(top(quick)==160&&top(brightness)==760&&top(scroll)==870);ok(container.getMinHeight()==1460);
 ok(NubiaQsLayout.end());ok(top(brightness)==560&&top(scroll)==670);ok(container.getMinHeight()==1260);
 container.resources.configuration.orientation=2;container.updateResources();ok(top(quick)==140&&top(brightness)==540&&top(scroll)==690);ok(container.getMinHeight()==1240);
 NubiaQsMargins.update(false,30,5,20,25);android.os.Handler.drain();ok(top(quick)==100&&top(brightness)==500&&top(scroll)==600&&container.getMinHeight()==1200);
 container.showQsPanel=false;NubiaQsMargins.update(true,30,5,20,25);android.os.Handler.drain();ok(top(quick)==100&&top(brightness)==500&&top(scroll)==600&&container.getMinHeight()==1200);
}}'''
with tempfile.TemporaryDirectory() as d:
 w=Path(d)
 for k,v in sources.items():
  p=w/k;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(v)
 files=[str(p) for p in w.rglob('*.java')]+[str(root/'app/src/main/java/com/drdisagree/reconify/xposed/modules/quicksettings'/n) for n in ('NubiaQsLayout.java','NubiaQsMargins.java')]
 subprocess.run(['java','com.sun.tools.javac.Main','-d',str(w),*files],check=True)
 subprocess.run(['java','-cp',str(w),'com.drdisagree.reconify.xposed.modules.quicksettings.MarginsTest'],check=True)
print('RedMagic QS margins passed: native recalculation, row composition, orientation, stock restoration and shade scope')
