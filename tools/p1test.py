"""一期模拟器全功能测试驱动：截图 + UI 树 + logcat 抓错。"""
import os, re, subprocess, sys, time, json

ADB = r"C:\Users\huang\AppData\Local\Android\Sdk\platform-tools\adb.exe"
PKG = "io.github.starchaser.jmclient.debug"
OUT = r"D:\JM\shots"
os.makedirs(OUT, exist_ok=True)


def sh(*args, timeout=60):
    p = subprocess.run([ADB] + list(args), capture_output=True, text=True,
                       encoding="utf-8", errors="replace", timeout=timeout)
    return p.stdout.strip()


def shot(name):
    path = os.path.join(OUT, name + ".png")
    sh("exec-out", "screencap", "-p", timeout=60)
    # exec-out binary: use shell redirect instead
    subprocess.run([ADB, "shell", "screencap", "-p", "/sdcard/_s.png"], timeout=60)
    subprocess.run([ADB, "pull", "/sdcard/_s.png", path], capture_output=True, timeout=60)
    return path


def tree(maxlines=200):
    out = sh("shell", "uiautomator", "dump", "/sdcard/_t.xml", timeout=90)
    xml = sh("shell", "cat", "/sdcard/_t.xml", timeout=90)
    texts = re.findall(r'text="([^"]+)"', xml)
    descs = re.findall(r'content-desc="([^"]+)"', xml)
    seen, items = set(), []
    for t in texts + descs:
        t = t.strip()
        if t and t not in seen:
            seen.add(t)
            items.append(t)
    return items[:maxlines]


def bounds_of(text):
    xml = sh("shell", "cat", "/sdcard/_t.xml", timeout=90)
    for m in re.finditer(r'<node[^>]*>', xml):
        node = m.group(0)
        tm = re.search(r'text="([^"]*)"', node)
        dm = re.search(r'content-desc="([^"]*)"', node)
        val = (tm.group(1) if tm else "") or (dm.group(1) if dm else "")
        if val.strip() == text:
            bm = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', node)
            if bm:
                x1, y1, x2, y2 = map(int, bm.groups())
                return (x1 + x2) // 2, (y1 + y2) // 2
    return None


def tap_text(text, wait=3.0):
    tree()
    pt = bounds_of(text)
    if not pt:
        print(f"  [miss] {text}")
        return False
    sh("shell", "input", "tap", str(pt[0]), str(pt[1]))
    time.sleep(wait)
    print(f"  [tap] {text} @ {pt}")
    return True


def tap_xy(x, y, wait=2.0):
    sh("shell", "input", "tap", str(x), str(y))
    time.sleep(wait)


def swipe(x1, y1, x2, y2, ms=400, wait=2.0):
    sh("shell", "input", "swipe", str(x1), str(y1), str(x2), str(y2), str(ms))
    time.sleep(wait)


def back(wait=2.0):
    sh("shell", "input", "keyevent", "4")
    time.sleep(wait)


def errs(n=40):
    out = sh("logcat", "-d", "-v", "brief", "-t", "4000", timeout=90)
    keep = []
    for line in out.splitlines():
        if re.search(r"AndroidRuntime|FATAL EXCEPTION|E/[A-Za-z.]*jmclient|E/OkHttp|ANR in", line):
            keep.append(line)
    return keep[-n:]


def report(tag):
    print(f"\n=== {tag} ===")
    items = tree()
    print("UI:", " | ".join(items[:40]))
    e = errs(15)
    if e:
        print("ERRORS:")
        for line in e:
            print("  ", line)
    return items


if __name__ == "__main__":
    step = sys.argv[1] if len(sys.argv) > 1 else "home"
    if step == "home":
        shot("p1-01-home")
        report("HOME")
    elif step == "dump":
        for i, t in enumerate(tree(400)):
            print(f"{i:3d} {t}")
    elif step == "shot":
        shot(sys.argv[2])
        report(sys.argv[2])
    elif step == "tap":
        tap_text(sys.argv[2])
        shot("tap-" + sys.argv[2][:12])
        report("after tap " + sys.argv[2])
    elif step == "errs":
        for line in errs(60):
            print(line)
