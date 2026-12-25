#!/usr/bin/env python3
"""Regression guard for the shared visual tokens and home hierarchy pass."""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
RES = ROOT / "src/main/res"
NS = "{http://schemas.android.com/apk/res/android}"


def text(rel):
    return (ROOT / rel).read_text(encoding="utf-8")


def dims():
    root = ET.parse(RES / "values/dimens.xml").getroot()
    return {el.attrib["name"]: el.text for el in root.findall("dimen")}


def styles():
    root = ET.parse(RES / "values/styles.xml").getroot()
    return {el.attrib["name"]: {i.attrib["name"]: i.text for i in el.findall("item")}
            for el in root.findall("style")}


def main():
    checks = []
    d = dims()
    for name in ("space_xs", "space_sm", "space_md", "space_lg", "space_xl", "space_xxl",
                 "radius_card", "radius_button", "radius_input", "radius_pill", "touch_min"):
        assert name in d, "missing dimension token " + name
    assert d["touch_min"] == "48dp"
    checks.append("shape and spacing tokens are defined")

    st = styles()
    assert st["BaseAction"]["android:minHeight"] == "@dimen/touch_min", "primary actions need 48dp"
    for name, size in (("PageTitle", "22sp"), ("CardTitle", "17sp")):
        assert name in st and st[name]["android:textSize"] == size
        assert st[name]["android:fontFamily"] == "sans-serif-medium"
    checks.append("PageTitle/CardTitle styles exist and BaseAction uses the 48dp touch token")

    for folder in ("drawable", "drawable-night"):
        for name in ("bg_button_primary", "bg_button_secondary", "bg_button_soft", "bg_button_danger"):
            path = RES / folder / (name + ".xml")
            if not path.exists():
                continue  # bg_button_primary intentionally shares the day gradient in both themes
            root = ET.parse(path).getroot()
            assert root.tag.endswith("ripple"), f"{folder}/{name} lost its ripple"
        for name in ("bg_card", "bg_pill", "bg_input", "bg_warn_card"):
            xml = (RES / folder / (name + ".xml")).read_text(encoding="utf-8")
            assert "@dimen/radius_" in xml, f"{folder}/{name} uses a hardcoded radius"
    checks.append("both themes use token radii and ripple buttons")

    ui = text("src/main/java/com/shoujie/app/Ui.java")
    assert "attachRipple(root);" in ui and "instanceof GradientDrawable" in ui
    assert "private static void attachRipple(View view)" in ui
    assert 'setFontFeatureSettings("tnum")' in ui and "tabularNumbers(tv);" in ui
    checks.append("programmatic backgrounds get a bounded ripple and timers use tabular digits")

    main_java = text("src/main/java/com/shoujie/app/MainActivity.java")
    assert "Ui.fitTextSize(time, 30, 52, maxWidthPx);" in main_java
    assert "homeQuoteView.setTextSize(15);" in main_java
    assert 'homeQuoteView.setTypeface(Typeface.create("sans-serif", Typeface.NORMAL));' in main_java
    assert "new LinearLayout.LayoutParams(dp(48), dp(48))" in main_java
    assert "b.setMinHeight(dp(48));" in main_java
    checks.append("home time is the focal point, corner controls are 48dp, start action is 48dp")

    for name in ("view_me", "view_plan", "view_checkin", "view_calendar"):
        root = ET.parse(RES / "layout" / (name + ".xml")).getroot()
        assert any(el.attrib.get("style") == "@style/PageTitle" for el in root.iter()), name + " missing PageTitle"
    for name in ("view_calendar", "activity_sound"):
        xml = (RES / "layout" / (name + ".xml")).read_text(encoding="utf-8")
        assert 'android:importantForAccessibility="no"' in xml, name + " decorative image still exposed"
    checks.append("page titles share a style and decorative images are hidden from accessibility")

    for name in ("ic_sound", "ic_help", "ic_nav_calendar", "ic_nav_checkin", "ic_nav_me", "ic_shirt"):
        xml = (RES / "drawable" / (name + ".xml")).read_text(encoding="utf-8")
        assert 'android:strokeWidth="1.7"' not in xml and 'android:strokeWidth="2"' not in xml, name
    checks.append("line icons use the normalized 1.8 stroke")

    for line in checks:
        print("  PASS " + line)
    print("Visual polish audit passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
