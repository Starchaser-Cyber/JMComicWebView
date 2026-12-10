"""一期剩余功能：搜索 / 我的 / 登录 / 签到 / 评论 / 分类 / 排行。"""
import sys, time, re
sys.path.insert(0, r"D:\JM")
from p1test import sh, shot, tap_xy, swipe, back, tree

def dump_xml():
    sh("shell", "uiautomator", "dump", "/sdcard/_t.xml", timeout=90)
    return sh("shell", "cat", "/sdcard/_t.xml", timeout=90)

def find(text=None, contains=None, desc=None):
    xml = dump_xml()
    for m in re.finditer(r'<node[^>]*>', xml):
        n = m.group(0)
        if text and re.search(r'text="%s"' % re.escape(text), n):
            pass
        elif desc and re.search(r'content-desc="%s"' % re.escape(desc), n):
            pass
        elif contains and (re.search(r'text="[^"]*%s[^"]*"' % re.escape(contains), n)
                           or re.search(r'content-desc="[^"]*%s[^"]*"' % re.escape(contains), n)):
            pass
        else:
            continue
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None

def tap(label, text=None, contains=None, desc=None, wait=5):
    p = find(text=text, contains=contains, desc=desc)
    if p:
        tap_xy(p[0], p[1], wait=wait)
        print(f"  [ok] {label} @ {p}")
        return True
    print(f"  [MISS] {label}")
    return False

def fatal_check(tag):
    out = sh("logcat", "-d", "-v", "threadtime", "-t", "6000", timeout=90)
    lines = out.splitlines()
    idx = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l]
    if idx:
        print(f"  [FATAL in {tag}]")
        for l in lines[idx[-1]:idx[-1] + 8]:
            print("   ", l)
        return False
    print(f"  [no fatal] {tag}")
    return True

ok = True
print("### 搜索 tab ###")
tap("搜索tab", text="搜索", wait=5)
shot("w-01-search")
print("  UI:", " | ".join(tree(25)))
ok &= fatal_check("search tab")

print("\n### 搜索输入 ###")
p = find(contains="搜索") or find(contains="搜尋") or find(contains="关键词")
if p:
    tap_xy(p[0], p[1], wait=2)
    sh("shell", "input", "text", "han")
    time.sleep(4)
    shot("w-02-search-result")
    print("  UI:", " | ".join(tree(25)))
    ok &= fatal_check("search result")

print("\n### 我的 tab ###")
back(2)
tap("我的tab", text="我的", wait=5)
shot("w-03-me")
print("  UI:", " | ".join(tree(35)))
ok &= fatal_check("me tab")

print("\n### 滚动我的 ###")
swipe(540, 1800, 540, 700, 400, 3)
shot("w-04-me-scroll")
print("  UI:", " | ".join(tree(35)))

print("\n### 回到首页 -> 分类 ###")
tap("发现tab", text="发现", wait=4)
swipe(540, 1900, 540, 600, 400, 3)
shot("w-05-home-scroll")
print("  UI:", " | ".join(tree(30)))
ok &= fatal_check("home scroll")

print("\n### 分类 tab（若有） ###")
tap("分类", text="分类", wait=5)
shot("w-06-category")
print("  UI:", " | ".join(tree(30)))
ok &= fatal_check("category")

print("\n### RESULT:", "PASS" if ok else "HAS FATAL", "###")
out = sh("logcat", "-d", "-v", "brief", "-s", "JmImage", timeout=90)
bad = [l for l in out.splitlines() if "failed" in l or "W/" in l]
if bad:
    print("JmImage failures:", len(bad))
    for l in bad[:8]:
        print("  ", l)
else:
    print("JmImage: 0 failures")
