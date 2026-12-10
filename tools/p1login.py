import os
"""登录 + 签到 + 收藏 + 评论测试。"""
import sys, time, re
sys.path.insert(0, r"D:\JM")
from p1test import sh, shot, tap_xy, swipe, back, tree

def dump_xml():
    sh("shell", "uiautomator", "dump", "/sdcard/_t.xml", timeout=90)
    return sh("shell", "cat", "/sdcard/_t.xml", timeout=90)

def find(text=None, contains=None, desc=None, cls=None):
    xml = dump_xml()
    for m in re.finditer(r'<node[^>]*>', xml):
        n = m.group(0)
        ok = False
        if text and re.search(r'text="%s"' % re.escape(text), n): ok = True
        elif desc and re.search(r'content-desc="%s"' % re.escape(desc), n): ok = True
        elif contains and (re.search(r'text="[^"]*%s[^"]*"' % re.escape(contains), n)
                           or re.search(r'content-desc="[^"]*%s[^"]*"' % re.escape(contains), n)): ok = True
        elif cls and re.search(r'class="[^"]*%s[^"]*"' % re.escape(cls), n): ok = True
        if not ok:
            continue
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2, n
    return None

def tap(label, **kw):
    wait = kw.pop("wait", 5)
    r = find(**kw)
    if r:
        tap_xy(r[0], r[1], wait=wait)
        print(f"  [ok] {label} @ {r[:2]}")
        return True
    print(f"  [MISS] {label}")
    return False

def fatal(tag):
    out = sh("logcat", "-d", "-v", "threadtime", "-t", "6000", timeout=90)
    lines = out.splitlines()
    idx = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l]
    if idx:
        print(f"  [FATAL {tag}]")
        for l in lines[idx[-1]:idx[-1] + 10]:
            print("   ", l)
        return False
    print(f"  [no fatal] {tag}")
    return True

ok = True
print("### 我的 tab ###")
tap("我的", text="我的", wait=4)
shot("x-01-me")

print("\n### 登录入口 ###")
if tap("登录按钮", contains="登录禁漫账号", wait=5):
    shot("x-02-login")
    print("  UI:", " | ".join(tree(25)))
    ok &= fatal("login screen")

    # 找两个输入框
    xml = dump_xml()
    boxes = []
    for m in re.finditer(r'<node[^>]*>', xml):
        n = m.group(0)
        if 'EditText' in n or 'class="android.widget.EditText"' in n:
            b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
            if b:
                x1, y1, x2, y2 = map(int, b.groups())
                boxes.append(((x1 + x2) // 2, (y1 + y2) // 2))
    print("  输入框:", boxes)
    if len(boxes) >= 2:
        tap_xy(boxes[0][0], boxes[0][1], wait=2)
        sh("shell", "input", "text", os.environ.get("JM_WINDOWS_USER", "huangsongping"))
        time.sleep(2)
        tap_xy(boxes[1][0], boxes[1][1], wait=2)
        sh("shell", "input", "text", os.environ["JM_WINDOWS_PASS"])
        time.sleep(2)
        shot("x-03-filled")
        # "登录"按钮在"用网页登录"上方；按 y 坐标最大的纯"登录"节点找
        xml2 = dump_xml()
        cands = []
        for m in re.finditer(r'<node[^>]*>', xml2):
            n = m.group(0)
            if re.search(r'text="登录"', n):
                b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
                if b:
                    x1, y1, x2, y2 = map(int, b.groups())
                    print("   登录节点 bounds:", (x1, y1, x2, y2))
                    # 文本节点本身很窄（70x49），按钮可点区域在它周围；
                    # 取 y>1000 且宽度>50 的那个（排除顶部标题栏的"登录禁漫账号"）
                    if y1 > 1000 and (x2 - x1) > 50:
                        cands.append(((x1 + x2) // 2, (y1 + y2) // 2))
        print("  登录按钮候选:", cands)
        if cands:
            tap_xy(cands[0][0], cands[0][1], wait=12)
            print("  [ok] 点登录按钮")
        else:
            print("  [MISS] 登录按钮")
        shot("x-04-after-login")
        print("  UI:", " | ".join(tree(30)))
        ok &= fatal("after login")

print("\n### 签到与任务 ###")
tap("我的", text="我的", wait=4)
if tap("签到", contains="签到与任务", wait=7):
    shot("x-05-checkin")
    print("  UI:", " | ".join(tree(30)))
    ok &= fatal("checkin screen")
    r = find(contains="签到")
    if r:
        tap_xy(r[0], r[1], wait=8)
        shot("x-06-after-checkin")
        print("  UI:", " | ".join(tree(30)))
        ok &= fatal("after checkin")

print("\n### 排行榜 ###")
back(3)
tap("我的", text="我的", wait=4)
if tap("排行榜", contains="排行榜", wait=8):
    shot("x-07-ranking")
    print("  UI:", " | ".join(tree(25)))
    ok &= fatal("ranking")

print("\n### RESULT:", "PASS" if ok else "FAIL", "###")
