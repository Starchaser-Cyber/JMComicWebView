"""一期全流程（坐标驱动）：详情 -> 阅读器(解扰) -> 搜索 -> 我的。"""
import sys, time, re
sys.path.insert(0, r"D:\JM")
from p1test import sh, shot, tree, tap_xy, swipe, back, report, errs

# 屏幕 1080x2400（与截图一致）
CARD1 = (175, 700)      # 最近更新 第一张封面
TAB_HOME = (147, 2216)
TAB_SEARCH = (540, 2216)
TAB_ME = (933, 2216)
TOP_SEARCH_ICON = (833, 285)

def dump_xml():
    sh("shell", "uiautomator", "dump", "/sdcard/_t.xml", timeout=90)
    return sh("shell", "cat", "/sdcard/_t.xml", timeout=90)

def find(text=None, desc=None, contains=None):
    xml = dump_xml()
    for m in re.finditer(r'<node[^>]*>', xml):
        n = m.group(0)
        ok = False
        if text is not None and re.search(r'text="%s"' % re.escape(text), n): ok = True
        if desc is not None and re.search(r'content-desc="%s"' % re.escape(desc), n): ok = True
        if contains is not None and (re.search(r'text="[^"]*%s[^"]*"' % re.escape(contains), n)
                                     or re.search(r'content-desc="[^"]*%s[^"]*"' % re.escape(contains), n)): ok = True
        if ok:
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            if b:
                x1, y1, x2, y2 = map(int, b.groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None

def try_tap(cands, wait=6, label=""):
    for c in cands:
        p = find(text=c) or find(desc=c) or find(contains=c)
        if p:
            tap_xy(p[0], p[1], wait=wait)
            print(f"  [tap] {label or c} @ {p}")
            return True
    print(f"  [miss] {label or cands}")
    return False

print("### STEP 1 详情页 ###")
tap_xy(CARD1[0], CARD1[1], wait=8)
shot("p1-02-detail")
report("DETAIL")

print("\n### STEP 2 找阅读入口 ###")
hit = try_tap(["开始阅读", "開始閱讀", "立即阅读", "閱讀", "阅读"], wait=12, label="阅读入口")
if not hit:
    swipe(540, 1700, 540, 500, 500, 2)
    shot("p1-02b-detail-scroll")
    hit = try_tap(["开始阅读", "開始閱讀", "立即阅读"], wait=12, label="阅读入口(滚动后)")
if not hit:
    # 点第一个章节
    p = find(contains="話") or find(contains="话") or find(contains="第")
    if p:
        tap_xy(p[0], p[1], wait=12)
        print("  [tap] 章节 @", p)

shot("p1-03-reader-p1")
report("READER p1")
swipe(540, 1900, 540, 500, 500, 5)
shot("p1-04-reader-p2")
swipe(540, 1900, 540, 500, 500, 5)
shot("p1-05-reader-p3")
report("READER p3")

print("\n### STEP 3 返回首页 ###")
back(3)
back(3)
tap_xy(TAB_HOME[0], TAB_HOME[1], wait=3)
shot("p1-06-back-home")
report("BACK HOME")

print("\n### STEP 4 搜索 ###")
tap_xy(TAB_SEARCH[0], TAB_SEARCH[1], wait=5)
shot("p1-07-search")
report("SEARCH")
p = find(contains="搜索") or find(contains="搜尋")
if p:
    tap_xy(p[0], p[1], wait=2)
    sh("shell", "input", "text", "abc")
    time.sleep(3)
    shot("p1-08-search-result")
    report("SEARCH RESULT")

print("\n### STEP 5 我的 ###")
tap_xy(TAB_ME[0], TAB_ME[1], wait=5)
shot("p1-09-me")
report("ME")

print("\n### FATAL ERRORS ###")
out = sh("logcat", "-d", "-v", "brief", "-t", "6000", timeout=90)
for line in out.splitlines():
    if re.search(r"FATAL EXCEPTION|E/AndroidRuntime|ANR in|Caused by", line):
        print(line)
