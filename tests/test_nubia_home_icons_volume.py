"""Check RedMagic icon aliases, bundled pack coverage, and volume percentage math."""
from pathlib import Path
from zipfile import ZipFile
import subprocess, tempfile, xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[1]
base = root/'app/src/main/java/com/drdisagree/iconify/xposed/modules'
java = '''package com.drdisagree.iconify.xposed.modules.quicksettings;
public class PackTest {static void ok(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] a){
  ok("flashlight".equals(SystemIconPackPolicy.tileKey("flashlight",false,null)));
  ok("airplane".equals(SystemIconPackPolicy.tileKey("airplane",false,null)));
  ok(SystemIconPackPolicy.tileKey("airplane",true,null)==null);
  ok(SystemIconPackPolicy.tileKey("custom(unknown)",false,"flashlight")==null);
  ok("bluetooth_connected".equals(SystemIconPackPolicy.tileKey("bt",false,"bluetooth_connected")));
  ok("wifi_3".equals(SystemIconPackPolicy.key("statusbar_wifi_3")));
  ok(ConnectivityResourcePolicy.level(true,"statusbar_wifi_3")==3);
  ok(ConnectivityResourcePolicy.level(true,"not_connected_warning")==-1);
 }}'''
volume = '''package com.drdisagree.iconify.xposed.modules.volume;
public class VolumeTest {static void eq(int a,int b){if(a!=b)throw new AssertionError(a+" != "+b);}
 public static void main(String[] x){eq(NubiaVolumeMath.percent(0,15),0);eq(NubiaVolumeMath.percent(7,15),47);eq(NubiaVolumeMath.percent(15,15),100);eq(NubiaVolumeMath.percent(20,15),100);eq(NubiaVolumeMath.percent(-1,15),0);eq(NubiaVolumeMath.percent(2,0),0);}}
'''
with tempfile.TemporaryDirectory() as d:
 p=Path(d)/'PackTest.java';p.write_text(java);v=Path(d)/'VolumeTest.java';v.write_text(volume)
 files=[base/'quicksettings/SystemIconPackPolicy.java',base/'quicksettings/ConnectivityResourcePolicy.java',base/'volume/NubiaVolumeMath.java',p,v]
 subprocess.run(['java','com.sun.tools.javac.Main','-d',d,*map(str,files)],check=True)
 for name in ('quicksettings.PackTest','volume.VolumeTest'):
  subprocess.run(['java','-cp',d,'com.drdisagree.iconify.xposed.modules.'+name],check=True)
with ZipFile(root/'app/src/main/assets/nubia_iconpacks.zip') as z:
 for i in range(1,15):
  for name in ('airplane','flashlight','bluetooth','wifi_0','wifi_4','signal_0','signal_4'):
   path=f'{i}/{name}.xml'; data=z.read(path); ET.fromstring(data)
   assert b'@drawable/' not in data and b'@color/' not in data, path
print('RedMagic icon packs and volume passed: 14 packs, native state aliases, safe fallback and percentage bounds')
