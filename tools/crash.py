"""复现阅读器崩溃并抓栈。"""
import sys, time, re
sys.path.insert(0, r"D:\JM")
from p1test import sh, shot, tap_xy, swipe, back

CARD1 = (175, 700)

def go():
    sh("shell", "am", "force-stop", "io.github.starchaser.jmclient")
    time.sleep(2)
    sh("logcat", "-c")
    sh("shell", "am", "start", "-n", "io.github.starchaser.jmclient/.MainActivity")
    time.sleep(12)
    tap_xy(CARD1[0], CARD1[1], wait=9)
    print("detail ok, shot:")
    shot("crash-01-detail")
    # 点"开始阅读" 坐标来自上次 (366, 989)
    tap_xy(366, 989, wait=8)
    shot("crash-02-after-read-tap")
    focus = sh("shell", "dumpsys", "window", timeout=60)
    for line in focus.splitlines():
        if "mCurrentFocus" in line:
            print("FOCUS:", line.strip())

go()
print("\n=== LOGCAT (jmclient 相关) ===")
out = sh("logcat", "-d", "-v", "threadtime", "-t", "12000", timeout=120)
lines = out.splitlines()
keep = []
for i, line in enumerate(lines):
    if re.search(r"jmclient|FATAL|AndroidRuntime", line):
        keep.append(line)
# 打印最后一个 FATAL 块
start = None
for i, l in enumerate(keep):
    if "FATAL EXCEPTION" in l:
        start = i
if start is not None:
    for l in keep[start:start + 60]:
        print(l)
else:
    print("no FATAL; last 40 jmclient lines:")
    for l in keep[-40:]:
        print(l)
