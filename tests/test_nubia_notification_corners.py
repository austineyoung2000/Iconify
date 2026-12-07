"""Check RedMagic notification artwork keeps style-specific corner geometry."""
from pathlib import Path
import re
import xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]/'app/src/main/res'
attr='{http://schemas.android.com/apk/res/android}'

def radii(path):
 tree=ET.parse(path)
 return [float(match.group(1)) for e in tree.iter('corners') for k,v in e.attrib.items()
         if k.startswith(attr) and (match:=re.fullmatch(r'([\d.]+)(?:dp|dip)',v))]
for style in range(1,21):
 day=root/'drawable'/f'nubia_notification_{style}.xml'
 night=root/'drawable-night'/f'nubia_notification_{style}.xml'
 a,b=radii(day),radii(night)
 assert a==b,(style,a,b)
 if style==20:
  assert max(a)==24, (style,a)
 elif style in (12,13):
  assert max(a)<=8,(style,a)
 else:
  assert max(a)<=12,(style,a)
assert set(radii(root/'drawable/nubia_notification_9.xml'))=={5,7,10,12}
assert max(radii(root/'drawable-v24/preview_notification_cyberponk.xml'))==8
assert max(radii(root/'drawable/preview_notification_neon.xml'))==14
print('Notification artwork: day/night style-specific radii, leafy corners and iOS roundness passed')
