"""Exercise the verified vendor toast layout, safe fallback and restore."""
from pathlib import Path
import ast, subprocess, tempfile
root=Path(__file__).resolve().parents[1]
tree=ast.parse((root/'tests/test_qs_grid_backend.py').read_text())
for n in tree.body:
 if isinstance(n,ast.Expr) and isinstance(n.value,ast.Call) and isinstance(n.value.func,ast.Attribute) and n.value.func.attr=='update':
  s={k:v for k,v in ast.literal_eval(n.value.args[0]).items() if k.startswith('de/robv/')};break
s.update({
'android/os/Looper.java':'package android.os;public class Looper {static final Looper L=new Looper();public static Looper myLooper(){return L;}public static Looper getMainLooper(){return L;}}',
'android/graphics/drawable/Drawable.java':'package android.graphics.drawable;public class Drawable {public Drawable mutate(){return this;}}',
'android/content/res/Resources.java':'package android.content.res;public class Resources {public int getIdentifier(String n,String t,String p){if(n.equals("text"))return 1;if(n.equals("icon"))return 2;return 100;}}',
'android/content/Context.java':'package android.content;public class Context {public static final int CONTEXT_IGNORE_SECURITY=2;public Context createPackageContext(String p,int f){return this;}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public android.graphics.drawable.Drawable getDrawable(int id){return new android.graphics.drawable.Drawable();}}',
'android/view/ViewParent.java':'package android.view;public interface ViewParent {ViewParent getParent();}',
'android/view/View.java':'''package android.view;public class View {public ViewParent parent;public int id;public android.graphics.drawable.Drawable background=new android.graphics.drawable.Drawable();public int l=3,t=4,r=5,b=6;public ViewParent getParent(){return parent;}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public View findViewById(int x){return id==x?this:null;}public android.graphics.drawable.Drawable getBackground(){return background;}public int getPaddingLeft(){return l;}public int getPaddingTop(){return t;}public int getPaddingRight(){return r;}public int getPaddingBottom(){return b;}public void setBackground(android.graphics.drawable.Drawable d){background=d;l=t=r=b=0;}public void setPadding(int a,int c,int d,int e){l=a;t=c;r=d;b=e;}}''',
'android/view/ViewGroup.java':'''package android.view;public class ViewGroup extends View implements ViewParent {public java.util.ArrayList<View> children=new java.util.ArrayList<>();public void add(View v){children.add(v);v.parent=this;}public View findViewById(int id){for(View v:children){View r=v.findViewById(id);if(r!=null)return r;}return super.findViewById(id);}}''',
'android/widget/TextView.java':'package android.widget;public class TextView extends android.view.View {}',
'android/widget/ImageView.java':'package android.widget;public class ImageView extends android.view.View {}',
'com/drdisagree/reconify/BuildConfig.java':'package com.drdisagree.reconify;public class BuildConfig {public static final String APPLICATION_ID="test";}',
'com/android/systemui/toast/SystemUIToast.java':'''package com.android.systemui.toast;import android.view.*;import de.robv.android.xposed.*;public class SystemUIToast {public boolean plugin;public ViewGroup root=new ViewGroup(),child=new ViewGroup();public SystemUIToast(){root.add(child);var text=new android.widget.TextView();text.id=1;child.add(text);var icon=new android.widget.ImageView();icon.id=2;child.add(icon);}public boolean isPluginToast(){return plugin;}public View inflateToastView(){return (View)XposedBridge.run(this,SystemUIToast.class,"inflateToastView",new Class[]{},new Object[]{},()->root);}}''',
'com/drdisagree/reconify/xposed/modules/quicksettings/ToastHookTest.java':'''package com.drdisagree.reconify.xposed.modules.quicksettings;import com.android.systemui.toast.SystemUIToast;public class ToastHookTest {static void ok(boolean b){if(!b)throw new AssertionError(NubiaToastStyle.status());}public static void main(String[] x){NubiaToastStyle.install(new android.content.Context(),ToastHookTest.class.getClassLoader());var t=new SystemUIToast();var original=t.child.background;t.inflateToastView();ok(t.child.background==original);NubiaToastStyle.update(6);t.inflateToastView();ok(t.child.background!=original&&t.child.l==3&&t.child.t==4&&t.child.r==5&&t.child.b==6);var plugin=new SystemUIToast();plugin.plugin=true;original=plugin.child.background;plugin.inflateToastView();ok(plugin.child.background==original);NubiaToastStyle.update(0);var stock=new SystemUIToast();original=stock.child.background;stock.inflateToastView();ok(stock.child.background==original);}}'''
})
with tempfile.TemporaryDirectory() as d:
 w=Path(d)
 for k,v in s.items():p=w/k;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(v)
 source=root/'app/src/main/java/com/drdisagree/reconify/xposed/modules/quicksettings/NubiaToastStyle.java'
 subprocess.run(['java','com.sun.tools.javac.Main','-d',d,*map(str,w.rglob('*.java')),str(source)],check=True)
 subprocess.run(['java','-cp',d,'com.drdisagree.reconify.xposed.modules.quicksettings.ToastHookTest'],check=True)
print('RedMagic toast styling passed: scoped layout, padding, plugin exclusion and stock fallback')
