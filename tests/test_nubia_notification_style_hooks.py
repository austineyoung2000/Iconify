"""Verify RedMagic styles replace only the native card drawable, then restore it."""
from pathlib import Path
import ast, subprocess, tempfile
root = Path(__file__).resolve().parents[1]
tree = ast.parse((root/'tests/test_qs_grid_backend.py').read_text())
for node in tree.body:
    if isinstance(node, ast.Expr) and isinstance(node.value, ast.Call) and isinstance(node.value.func, ast.Attribute) and node.value.func.attr == 'update':
        s = {k:v for k,v in ast.literal_eval(node.value.args[0]).items() if k.startswith('de/robv/')}
        break
s.update({
'android/os/Looper.java': 'package android.os;public class Looper {static final Looper L=new Looper();public static Looper myLooper(){return L;}public static Looper getMainLooper(){return L;}}',
'android/graphics/Canvas.java': 'package android.graphics;public class Canvas {}',
'android/graphics/drawable/Drawable.java': '''package android.graphics.drawable;public class Drawable {public int alpha=91,level=3,direction=1;public int[] state={7};public Drawable mutate(){return this;}public int[] getState(){return state;}public boolean setState(int[] x){state=x;return true;}public int getLevel(){return level;}public boolean setLevel(int x){level=x;return true;}public int getAlpha(){return alpha;}public void setAlpha(int x){alpha=x;}public int getLayoutDirection(){return direction;}public boolean setLayoutDirection(int x){direction=x;return true;}}''',
'android/content/res/Configuration.java': 'package android.content.res;public class Configuration {public int uiMode=16;}',
'android/content/res/Resources.java': 'package android.content.res;public class Resources {public Configuration getConfiguration(){return new Configuration();}public int getIdentifier(String n,String t,String p){return 123;}}',
'android/content/Context.java': '''package android.content;public class Context {public static final int CONTEXT_IGNORE_SECURITY=2;public Context createPackageContext(String n,int f){return this;}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public android.graphics.drawable.Drawable getDrawable(int id){return new android.graphics.drawable.Drawable();}}''',
'android/view/ViewParent.java': 'package android.view;public interface ViewParent {ViewParent getParent();}',
'android/view/View.java': '''package android.view;public class View implements ViewParent {public ViewParent parent;public boolean attached=true;public ViewParent getParent(){return parent;}public boolean isAttachedToWindow(){return attached;}public android.content.res.Resources getResources(){return new android.content.res.Resources();}public void invalidate(){}}''',
'com/drdisagree/iconify/BuildConfig.java': 'package com.drdisagree.iconify;public class BuildConfig {public static final String APPLICATION_ID="test";}',
'com/android/systemui/statusbar/notification/row/ActivatableNotificationView.java': '''package com.android.systemui.statusbar.notification.row;public class ActivatableNotificationView extends android.view.View {public NotificationBackgroundView mBackgroundNormal;}''',
'com/android/systemui/statusbar/notification/row/ExpandableNotificationRow.java': '''package com.android.systemui.statusbar.notification.row;public class ExpandableNotificationRow extends ActivatableNotificationView {}''',
'com/android/systemui/statusbar/notification/row/NotificationBackgroundView.java': '''package com.android.systemui.statusbar.notification.row;import android.graphics.*;import android.graphics.drawable.*;import de.robv.android.xposed.*;public class NotificationBackgroundView extends android.view.View {public Drawable mBackground=new Drawable(),last;public void draw(Canvas c,Drawable d){Object[] a={c,d};XposedBridge.run(this,NotificationBackgroundView.class,"draw",new Class[]{Canvas.class,Drawable.class},a,()->{last=(Drawable)a[1];return null;});}}''',
'com/drdisagree/iconify/xposed/modules/quicksettings/NotificationStyleTest.java': '''package com.drdisagree.iconify.xposed.modules.quicksettings;import com.android.systemui.statusbar.notification.row.*;import android.graphics.*;import android.graphics.drawable.*;public class NotificationStyleTest {static void ok(boolean v){if(!v)throw new AssertionError(NubiaNotificationStyle.status());}public static void main(String[] a){NubiaNotificationStyle.install(new android.content.Context(),NotificationStyleTest.class.getClassLoader());var row=new ExpandableNotificationRow();var bg=new NotificationBackgroundView();row.mBackgroundNormal=bg;bg.parent=row;var nativeBg=bg.mBackground;var c=new Canvas();bg.draw(c,nativeBg);ok(bg.last==nativeBg);NubiaNotificationStyle.update(3);bg.draw(c,nativeBg);ok(bg.last!=nativeBg&&bg.mBackground==nativeBg);ok(bg.last.getAlpha()==nativeBg.getAlpha()&&bg.last.getLevel()==nativeBg.getLevel());var other=new Drawable();bg.draw(c,other);ok(bg.last==other);bg.attached=false;bg.draw(c,nativeBg);ok(bg.last==nativeBg);bg.attached=true;NubiaNotificationStyle.update(0);bg.draw(c,nativeBg);ok(bg.last==nativeBg);}}'''
})
with tempfile.TemporaryDirectory() as tmp:
    w=Path(tmp)
    for k,v in s.items():
        p=w/k;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(v)
    source=root/'app/src/main/java/com/drdisagree/iconify/xposed/modules/quicksettings/NubiaNotificationStyle.java'
    subprocess.run(['java','com.sun.tools.javac.Main','-d',tmp,*map(str,w.rglob('*.java')),str(source)],check=True)
    subprocess.run(['java','-cp',tmp,'com.drdisagree.iconify.xposed.modules.quicksettings.NotificationStyleTest'],check=True)
print('Notification styles: native drawable replacement, state, scope and restore passed')
