"""点阅读按钮 -> 抓崩溃 + 抓 JmImage 警告。"""
import sys, time, re
sys.path.insert(0, r"D:\JM")
from p1test import sh, shot, tap_xy, swipe

READ_BTN = (300, 990)

print("=== before: JmImage logs ===")
out = sh("logcat", "-d", "-v", "brief", "-t", "3000", timeout=90)
for l in out.splitlines():
    if re.search(r"JmImage|加载失败", l):
        print(" ", l)

sh("logcat", "-c")
tap_xy(READ_BTN[0], READ_BTN[1], wait=16)
shot("r-03-reader")

print("=== after tap: focus ===")
for line in sh("shell", "dumpsys", "window", timeout=60).splitlines():
    if "mCurrentFocus" in line:
        print(" ", line.strip())

print("\n=== FATAL? ===")
out = sh("logcat", "-d", "-v", "threadtime", "-t", "6000", timeout=120)
lines = out.splitlines()
idx = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l]
if idx:
    i = idx[-1]
    for l in lines[i:i + 16]:
        print(l)
else:
    print("NO FATAL")

print("\n=== JmImage / jmclient logs ===")
for l in lines:
    if re.search(r"JmImage|jmclient.*(E|W)/", l):
        print(" ", l)

swipe(540, 1900, 540, 600, 500, 5)
shot("r-04-reader-scroll")
swipe(540, 1900, 540, 600, 500, 5)
shot("r-05-reader-scroll2")
print("=== after scroll: FATAL? ===")
out = sh("logcat", "-d", "-v", "threadtime", "-t", "6000", timeout=120)
lines = out.splitlines()
idx = [i for i, l in enumerate(lines) if "FATAL EXCEPTION" in l]
if idx:
    for l in lines[idx[-1]:idx[-1] + 12]:
        print(l)
else:
    print("NO FATAL after scroll")
