"""干净复现：清 logcat -> 启动 -> 详情 -> 阅读器，抓完整栈。"""
import sys, time, re
sys.path.insert(0, r"D:\JM")
from p1test import sh, shot, tap_xy

CARD1 = (175, 700)

sh("shell", "am", "force-stop", "io.github.starchaser.jmclient")
time.sleep(2)
sh("logcat", "-c")
time.sleep(1)
sh("shell", "am", "start", "-n", "io.github.starchaser.jmclient/.MainActivity")
time.sleep(14)
shot("r-01-home")
tap_xy(CARD1[0], CARD1[1], wait=10)
shot("r-02-detail")
print("=== before reader: focus ===")
for line in sh("shell", "dumpsys", "window", timeout=60).splitlines():
    if "mCurrentFocus" in line:
        print(" ", line.strip())

# 找"开始阅读"位置（uiautomator）
sh("shell", "uiautomator", "dump", "/sdcard/_t.xml", timeout=90)
xml = sh("shell", "cat", "/sdcard/_t.xml", timeout=90)
pt = None
for m in re.finditer(r'<node[^>]*>', xml):
    n = m.group(0)
    if re.search(r'text="开始阅读"|text="開始閱讀"', n):
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if b:
            x1, y1, x2, y2 = map(int, b.groups())
            pt = ((x1 + x2) // 2, (y1 + y2) // 2)
            break
print("开始阅读 at", pt)
if pt:
    tap_xy(pt[0], pt[1], wait=15)

shot("r-03-reader")
print("=== after reader: focus ===")
for line in sh("shell", "dumpsys", "window", timeout=60).splitlines():
    if "mCurrentFocus" in line:
        print(" ", line.strip())

print("\n=== FATAL? ===")
out = sh("logcat", "-d", "-v", "threadtime", "-t", "8000", timeout=120)
lines = out.splitlines()
idx = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l]
if idx:
    i = idx[-1]
    for l in lines[i:i + 22]:
        print(l)
else:
    print("NO FATAL")
    # 打印 jmclient 自己的 warn/error
    for l in lines:
        if re.search(r"[EW]/.*jmclient|JmImage", l):
            print(l)
