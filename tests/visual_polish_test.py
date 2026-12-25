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

    # Motion pass: pages and dialogs fade in place; expandable rows only animate
    # their own height, and rapid reversals continue from the current height.
    for name in ("activity_elegant_in", "activity_elegant_out", "dialog_enter", "dialog_exit",
                 "dialog_elegant_in", "dialog_elegant_out"):
        xml = (RES / "anim" / (name + ".xml")).read_text(encoding="utf-8")
        root = ET.fromstring(xml)
        assert root.tag.endswith("alpha"), name + " must be a pure alpha animation"
        assert "<scale" not in xml and "<set" not in xml and "overshoot" not in xml, name
    assert "ActivityAnimationStandard" in st
    assert "R.style.ActivityAnimationStandard" in text(
        "src/main/java/com/shoujie/app/ShoujieActivity.java")
    assert "new AutoTransition" not in main_java and "beginDelayedTransition" not in main_java
    assert "OvershootInterpolator" not in main_java
    assert "usesPressScale" in ui and "viewArea * 8L < screenArea" in ui
    assert "OvershootInterpolator" not in ui
    assert "FoldAnim.setExpanded(legacySettings, expand, animate" in main_java
    assert "calendarFoldAnim" in main_java and "cancelCalendarFoldAnim" in main_java
    growth_java = text("src/main/java/com/shoujie/app/GrowthActivity.java")
    assert "FoldAnim.setExpanded(body, expand, true" in growth_java
    assert "foldAnims" not in growth_java and "startFoldAnim" not in growth_java
    fold_java = text("src/main/java/com/shoujie/app/FoldAnim.java")
    assert "running.cancel()" in fold_java and "ACTIVE.remove(view)" in fold_java
    checks.append("page/dialog motion is in-place fade and fold panels use reversible height easing")

    # Small controls and the calendar's month arrows share the accent colour;
    # muted text stays for secondary copy only.
    assert 'android:strokeColor="@color/accent"' in text("src/main/res/drawable/ic_back_arrow.xml")
    calendar_root = ET.parse(RES / "layout/view_calendar.xml").getroot()
    cal_ids = {el.attrib.get(NS + "id"): el for el in calendar_root.iter()}
    for name in ("@+id/cal_prev", "@+id/cal_next"):
        assert cal_ids[name].attrib.get(NS + "drawableTint") == "@color/accent", name
    assert "ColorStateList.valueOf(p.accentText)" in text("src/main/java/com/shoujie/app/AppDialog.java")
    checks.append("calendar arrows and dialog chevrons use the accent colour family")

    copy_cases = {
        "view_checkin.xml": ("今天还没有打卡项。", "点右上角“+ 新建”"),
        "view_plan.xml": ("还没有重复计划。", "把重复周期设为"),
        "view_calendar.xml": ("这一天还没有安排。", "点上方按钮"),
        "view_me.xml": ('android:text="展开全部设置"', "展开全部设置（外观、权限、专注、数据、关于）"),
        "activity_growth.xml": ("摸摸它 · 长按小羊，喂它吃草", "点小羊：摸摸它"),
        "activity_add_checkin.xml": ("保存后，如果打卡日期是今天，会直接进入添加证明。", "也可以先返回"),
    }
    for name, (new, old) in copy_cases.items():
        xml = (RES / "layout" / name).read_text(encoding="utf-8")
        assert new in xml, name + " is missing the plain-language copy"
        assert old not in xml, name + " still has the stiff copy"
    focus_java = text("src/main/java/com/shoujie/app/FocusPresetActivity.java")
    assert "还没有保存的预设。" in focus_java and "开始专注前，在确认框点“保存为预设”即可。" in focus_java
    assert "常用配置就会留在这里" not in focus_java and "就能把常用配置保存下来" not in focus_java
    assert "轻点展开整月" in main_java
    lang = text("src/main/java/com/shoujie/app/Lang.java")
    for english in ("No check-ins yet today.", "No repeating plans yet.", "Nothing scheduled for this day yet.",
                    "No time plans for today.", "Show all settings", "Tap the little sheep to pet it",
                    "No saved presets yet.", "saving opens the proof screen right away",
                    "Tap to expand the month", "More settings", "Little Sheep whispers"):
        assert english in lang, "missing English copy: " + english
    assert "轻点展开整月" in lang and "收起全部设置" in lang
    checks.append("empty-state and helper copy is plain-language and mapped to English")

    # Follow-up pass: the remaining add-plan folds use the reversible height
    # animation, and the sheep's pre-start/unread lines get a real speech note.
    add_plan = text("src/main/java/com/shoujie/app/AddPlanActivity.java")
    assert "FoldAnim.setExpanded(moreContainer, show, true, 220)" in add_plan
    assert "FoldAnim.setExpanded(lockOptions" in add_plan
    assert "moreContainer.setVisibility(show ? View.VISIBLE : View.GONE)" not in add_plan
    assert "FoldAnim.cancel(rangeFields)" in add_plan and "FoldAnim.cancel(lockOptions)" in add_plan
    sheep = text("src/main/java/com/shoujie/app/SheepVoiceView.java")
    assert "class SheepVoiceView extends LinearLayout" in sheep
    assert 'quote.setText("“")' in sheep and 'Lang.t("小羊轻声说")' in sheep
    assert "SheepVoiceView sheepNote = new SheepVoiceView(activity);" in text(
        "src/main/java/com/shoujie/app/StartConfirmDialog.java")
    assert "SheepVoiceView letterView = meView.findViewById(R.id.growth_letter);" in main_java
    assert "<com.shoujie.app.SheepVoiceView" in text("src/main/res/layout/view_me_growth_card.xml")
    checks.append("add-plan folds and the sheep speech note are applied consistently")

    # Repeating check-ins no longer crowd the daily list: one entry opens the manager.
    checkin_xml = (RES / "layout/view_checkin.xml").read_text(encoding="utf-8")
    assert 'android:id="@+id/checkin_template_manage"' in checkin_xml
    assert "checkin_template_list" not in checkin_xml and "buildCheckinTemplateCard" not in main_java
    assert 'manageTemplates.setText(Lang.t("管理重复打卡项") + " (" + count + ")")' in main_java
    assert 'showCheckinTemplateManager(db, checkinTemplates)' in main_java
    checks.append("repeating check-ins are grouped behind one manager entry")

    # Launcher long-press shortcuts follow the chosen accent instead of staying black.
    shortcut = text("src/main/java/com/shoujie/app/ShortcutSync.java")
    assert "drawable.setTint(accent)" in shortcut and "manager.setDynamicShortcuts(shortcuts)" in shortcut
    assert "Lang.t(LABELS[i])" in shortcut
    for label in ("开始专注", "新建计划", "新建倒计时", "新建打卡", "小羊成长"):
        assert 'ZH_EN.put("' + label + '"' in lang, "shortcut label has no English mapping: " + label
    for owner in ("App.java", "Skin.java", "Lang.java"):
        assert "ShortcutSync.sync(" in text("src/main/java/com/shoujie/app/" + owner), owner
    checks.append("launcher shortcut icons follow the accent color")

    for line in checks:
        print("  PASS " + line)
    print("Visual polish audit passed")
    return 0


if __name__ == "__main__":
    sys.exit(main())
