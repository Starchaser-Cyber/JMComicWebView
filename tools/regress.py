"""四期完成后的全量回归：五个 tab + 详情三标签 + 阅读器 + 登录页。"""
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
        ok = False
        if text and re.search(r'text="%s"' % re.escape(text), n): ok = True
        elif desc and re.search(r'content-desc="%s"' % re.escape(desc), n): ok = True
        elif contains and (re.search(r'text="[^"]*%s[^"]*"' % re.escape(contains), n)
                           or re.search(r'content-desc="[^"]*%s[^"]*"' % re.escape(contains), n)): ok = True
        if not ok:
            continue
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            return (x1 + x2) // 2, (y1 + y2) // 2
    return None

def tap(label, **kw):
    wait = kw.pop("wait", 5)
    p = find(**kw)
    if p:
        tap_xy(p[0], p[1], wait=wait)
        print(f"  [ok] {label}")
        return True
    print(f"  [MISS] {label}")
    return False

def fatal(tag):
    out = sh("logcat", "-d", "-v", "threadtime", "-t", "8000", timeout=90)
    lines = out.splitlines()
    idx = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l]
    if idx:
        print(f"  [FATAL {tag}]")
        for l in lines[idx[-1]:idx[-1] + 8]:
            print("   ", l)
        return False
    print(f"  [ok] {tag}")
    return True

ok = True
sh("shell", "am", "force-stop", "io.github.starchaser.jmclient.debug")
time.sleep(3)
sh("logcat", "-c")
sh("shell", "am", "start", "-W", "-n", "io.github.starchaser.jmclient.debug/io.github.starchaser.jmclient.MainActivity")
time.sleep(18)

print("### 首页 ###")
shot("z-01-home")
print("  UI:", " | ".join(tree(12)))
ok &= fatal("home")

print("\n### 分类 ###")
tap("分类tab", text="分类", wait=10)
shot("z-02-category")
print("  UI:", " | ".join(tree(12)))
ok &= fatal("category")
# 换一个排序
p = find(text="最多喜欢")
if p:
    tap_xy(p[0], p[1], wait=8)
    shot("z-03-category-likes")
    ok &= fatal("category switch")

print("\n### 搜索 ###")
tap("搜索tab", text="搜索", wait=6)
shot("z-04-search")
ok &= fatal("search")

print("\n### 书架 ###")
tap("书架tab", text="书架", wait=6)
shot("z-05-shelf")
ok &= fatal("shelf")

print("\n### 我的 ###")
tap("我的tab", text="我的", wait=6)
shot("z-06-me")
ok &= fatal("me")

print("\n### 详情三标签 ###")
tap("首页tab", text="首页", wait=6)
tap_xy(175, 700, wait=14)
shot("z-07-detail-catalog")
ok &= fatal("detail catalog")
tap("介绍", text="漫畫介紹", wait=5)
shot("z-08-detail-intro")
ok &= fatal("detail intro")
tap("评论", text="評論", wait=5)
shot("z-09-detail-comments")
ok &= fatal("detail comments")
tap("目录", text="目錄", wait=4)

print("\n### 阅读器（零工具栏）###")
p = find(contains="继续阅读") or find(contains="开始阅读")
if p:
    tap_xy(p[0], p[1], wait=18)
    shot("z-10-reader-clean")
    ok &= fatal("reader")
    for _ in range(3):
        swipe(540, 1900, 540, 500, 400, 4)
    shot("z-11-reader-scroll")
    # 点一下浮出工具栏
    tap_xy(540, 1200, wait=3)
    shot("z-12-reader-bars")
    ok &= fatal("reader bars")
    back(3)
    back(3)
else:
    print("  [MISS] 阅读入口")

print("\n### 登录页 ###")
tap("我的tab", text="我的", wait=5)
if tap("登录入口", contains="登录禁漫账号", wait=6):
    shot("z-13-login")
    ok &= fatal("login")

print("\n### RESULT:", "PASS" if ok else "FAIL", "###")
out = sh("logcat", "-d", "-v", "brief", "-s", "JmImage", timeout=90)
bad = [l for l in out.splitlines() if "failed" in l or "W/" in l]
print("JmImage 失败数:", len(bad))
for l in bad[:5]:
    print("  ", l)
