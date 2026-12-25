#!/usr/bin/env python3
"""Consistency guard for typography, clickable text colors and widget shells."""
import glob
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
NS = '{http://schemas.android.com/apk/res/android}'
ALLOWED_TEXT_SP = {11.5, 13.0, 14.0, 15.0, 16.0, 17.0, 22.0, 24.0, 28.0, 30.0, 38.0, 44.0, 60.0}
ALLOWED_CLICK_COLORS = {'@color/accent', '@color/ink', '@color/danger', '#F3F1E7'}

def main():
    issues = []
    for path in sorted(glob.glob(str(ROOT / 'src/main/res/layout/*.xml'))):
        name = Path(path).name
        if name.startswith('widget_'):
            continue
        root = ET.parse(path).getroot()
        for el in root.iter():
            tag = el.tag.split('.')[-1]
            ts = el.attrib.get(NS + 'textSize', '')
            m = re.fullmatch(r'([0-9.]+)sp', ts)
            if m and float(m.group(1)) not in ALLOWED_TEXT_SP:
                issues.append(f'{name}: textSize {ts} outside the shared type scale')
            if tag == 'TextView' and el.attrib.get(NS + 'clickable') == 'true':
                col = el.attrib.get(NS + 'textColor', '')
                if col and col not in ALLOWED_CLICK_COLORS:
                    issues.append(f'{name}: clickable text color {col} is not accent/ink/danger')
            for attr in ('text', 'contentDescription'):
                val = el.attrib.get(NS + attr, '')
                if any(ch in val for ch in '‹›▾▸▴'):
                    issues.append(f'{name}: character arrow remains in {attr}: {val[:40]}')
    for path in sorted(glob.glob(str(ROOT / 'src/main/java/com/shoujie/app/*.java'))):
        name = Path(path).name
        if name == 'Lang.java':
            continue
        text = Path(path).read_text(encoding='utf-8')
        if re.search(r'[›‹▾▸▴]', text):
            issues.append(f'{name}: character arrow remains in Java UI text')
    for path in sorted(glob.glob(str(ROOT / 'src/main/res/layout/widget_*.xml'))):
        name = Path(path).name
        text = Path(path).read_text(encoding='utf-8')
        if 'android:foreground' in text:
            issues.append(f'{name}: widget root still has foreground overlay')
        if 'widget_border_overlay' in text:
            issues.append(f'{name}: widget border overlay child should not exist')
        if 'android:importantForAccessibility' in text:
            issues.append(f'{name}: widget uses importantForAccessibility')
    if issues:
        print('Design audit FAIL:')
        for line in issues:
            print('  ' + line)
        return 1
    print('Design audit passed')
    print('  layouts checked: ' + str(len(glob.glob(str(ROOT / "src/main/res/layout/*.xml")))))
    print('  character arrows: 0')
    print('  off-scale text sizes: 0')
    print('  off-semantics clickable colors: 0')
    return 0

if __name__ == '__main__':
    sys.exit(main())
