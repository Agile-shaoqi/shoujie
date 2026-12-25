#!/usr/bin/env python3
"""Append entries to an APK without rebuilding its existing ZIP entries.

This is a small stand-in for the `zip` command used by build.sh on systems
where Info-ZIP is not installed. Appending keeps resources.arsc stored and
aligned exactly as aapt2 emitted it (Android 11+ requires this).
"""

import os
import sys
import zipfile


def _write(zf, src, arcname, compress_type):
    info = zipfile.ZipInfo.from_file(src, arcname, strict_timestamps=False)
    info.compress_type = compress_type
    with open(src, "rb") as fh:
        zf.writestr(info, fh.read(), compress_type=compress_type)


def add_file(apk, src, arcname):
    with zipfile.ZipFile(apk, "a", compression=zipfile.ZIP_DEFLATED) as zf:
        _write(zf, src, arcname, zipfile.ZIP_DEFLATED)


def add_dir(apk, root, prefix):
    root = os.path.abspath(root)
    with zipfile.ZipFile(apk, "a", compression=zipfile.ZIP_STORED) as zf:
        for dirpath, dirnames, filenames in os.walk(root):
            dirnames.sort()
            rel_dir = os.path.relpath(dirpath, root)
            arc_dir = prefix if rel_dir == "." else prefix + "/" + rel_dir.replace(os.sep, "/")
            if rel_dir != ".":
                info = zipfile.ZipInfo(arc_dir + "/")
                info.external_attr = 0o40755 << 16 | 0x10
                zf.writestr(info, b"")
            for name in sorted(filenames):
                src = os.path.join(dirpath, name)
                _write(zf, src, arc_dir + "/" + name, zipfile.ZIP_STORED)


def main(argv):
    if len(argv) == 5 and argv[1] == "add-file":
        add_file(argv[2], argv[3], argv[4])
    elif len(argv) == 5 and argv[1] == "add-dir":
        add_dir(argv[2], argv[3], argv[4])
    else:
        sys.stderr.write("usage: apkzip.py add-file APK FILE ARCNAME | add-dir APK DIR PREFIX\n")
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv))
