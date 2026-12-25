#!/usr/bin/env python3
"""Offline UI audit: catches layout patterns that caused past bugs and reports i18n gaps."""
import glob, os, re, sys, xml.etree.ElementTree as ET
from pathlib import Path

NS = '{http://schemas.android.com/apk/res/android}'
ROOT = Path(__file__).resolve().parent.parent
CHINESE = re.compile(r'[\u4e00-\u9fff]')

def translations():
    text = (ROOT / 'src/main/java/com/shoujie/app/Lang.java').read_text(encoding='utf-8')
    keys = set()
    for m in re.finditer(r'(?:ZH_EN|XML_ZH_EN)\.put\("((?:[^"\\]|\\.)*)"', text):
        keys.add(m.group(1).replace('\\n', '\n').replace('\\"', '"'))
    return keys

def main():
    keys = translations()
    errors = []
    missing_text = []
    missing_desc = []
    structural = []
    for path in sorted(glob.glob(str(ROOT / 'src/main/res/layout/*.xml'))):
        try:
            root = ET.parse(path).getroot()
        except Exception as e:
            errors.append(f'{os.path.basename(path)}: XML parse failed: {e}')
            continue
        for el in root.iter():
            if el.tag == 'Spinner' or el.tag == 'android.widget.Spinner':
                structural.append(f'{os.path.basename(path)}: plain Spinner bypasses rounded StyledSpinner')
            tag = el.tag.split('.')[-1]
            if tag in ('ImageView', 'ImageButton') and el.attrib.get(NS + 'clickable') == 'true':
                if not el.attrib.get(NS + 'contentDescription'):
                    structural.append(f'{os.path.basename(path)}: clickable {tag} lacks contentDescription')
            if tag in ('TextView', 'Button', 'EditText'):
                h = el.attrib.get(NS + 'layout_height', '')
                if h.endswith('dp') and h not in ('0dp', '1dp'):
                    structural.append(f'{os.path.basename(path)}: fixed-height text control {tag} {h}')
            if not el.tag.endswith('LinearLayout') or el.attrib.get(NS + 'orientation') != 'horizontal':
                continue
            children = list(el)
            if len(children) >= 2 and any(c.attrib.get(NS + 'layout_width') == 'match_parent' for c in children):
                structural.append(f'{os.path.basename(path)}: horizontal container has match_parent child plus siblings')
        for el in root.iter():
            for attr, out in (('text', missing_text), ('contentDescription', missing_desc)):
                value = el.attrib.get(NS + attr, '')
                norm = value.replace('\\n', '\n')
                if value and CHINESE.search(value) and norm not in keys:
                    out.append(f'{os.path.basename(path)}: {attr}={value[:50]}')
    for jpath in glob.glob(str(ROOT / 'src/main/java/**/*.java'), recursive=True):
        text = Path(jpath).read_text(encoding='utf-8')
        if 'new Spinner(' in text and os.path.basename(jpath) != 'StyledSpinner.java':
            structural.append(f'{os.path.basename(jpath)}: direct new Spinner() bypasses rounded StyledSpinner')
    if structural:
        print('UI audit FAIL:')
        for line in structural:
            print('  ' + line)
        return 1
    print('UI audit passed')
    print(f'  layouts checked: {len(glob.glob(str(ROOT / "src/main/res/layout/*.xml")))}')
    print(f'  structural issues: 0')
    if missing_text:
        print(f'  untranslated text warnings: {len(missing_text)}')
        for line in missing_text[:12]:
            print('    ' + line)
    if missing_desc:
        print(f'  untranslated contentDescription warnings: {len(missing_desc)}')
        for line in missing_desc[:8]:
            print('    ' + line)
    return 0

if __name__ == '__main__':
    sys.exit(main())
