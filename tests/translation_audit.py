#!/usr/bin/env python3
"""Fail when a Java Lang.t(...) Chinese literal has no English mapping in Lang.java."""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CHINESE = re.compile(r'[\u4e00-\u9fff]')
LANG_T = re.compile(r'Lang\.t\("((?:[^"\\]|\\.)*)"\)')
MAP_KEY = re.compile(r'ZH_EN\.put\("((?:[^"\\]|\\.)*)"')

def norm(s):
    return s.replace('\\n', '\n').replace('\\"', '"')

def main():
    lang_path = ROOT / 'src/main/java/com/shoujie/app/Lang.java'
    lang_text = lang_path.read_text(encoding='utf-8')
    keys = {norm(m.group(1)) for m in MAP_KEY.finditer(lang_text)}
    missing = {}
    for p in sorted((ROOT / 'src/main/java/com/shoujie/app').glob('*.java')):
        if p.name == 'Lang.java':
            continue
        text = p.read_text(encoding='utf-8')
        for m in LANG_T.finditer(text):
            raw = m.group(1)
            if CHINESE.search(raw) and norm(raw) not in keys:
                missing.setdefault(p.name, set()).add(raw)
    if not missing:
        print('Translation audit passed')
        print('  untranslated Lang.t strings: 0')
        return 0
    print('Translation audit FAIL:')
    total = 0
    for name, vals in sorted(missing.items()):
        total += len(vals)
        print(f'  {name}: {len(vals)}')
        for s in sorted(vals)[:8]:
            print(f'    {s}')
    print(f'  total: {total}')
    return 1

if __name__ == '__main__':
    sys.exit(main())
