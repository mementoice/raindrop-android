#!/usr/bin/env python3
"""Drives an installed build through its main screens on an emulator and fails on a crash.

Usage: smoke_ui.py <package> <out-dir>
Prints GitHub Actions annotations, so the result shows on the run page.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG, OUT = sys.argv[1], sys.argv[2]
os.makedirs(OUT, exist_ok=True)
step_no = 0


def adb(*args, check=False):
    return subprocess.run(["adb", *args], capture_output=True, text=True, check=check).stdout


def alive():
    return adb("shell", "pidof", PKG).strip() != ""


def nodes():
    adb("shell", "uiautomator", "dump", "/sdcard/ui.xml")
    xml = adb("shell", "cat", "/sdcard/ui.xml")
    try:
        return list(ET.fromstring(xml[xml.find("<"):]).iter("node"))
    except ET.ParseError:
        return []


def center(node):
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", node.get("bounds")))
    return (x1 + x2) // 2, (y1 + y2) // 2


def find(text=None, cls=None, timeout=10):
    end = time.time() + timeout
    while time.time() < end:
        for n in nodes():
            if text is not None and n.get("text") != text and n.get("content-desc") != text:
                continue
            if cls is not None and n.get("class") != cls:
                continue
            return n
        time.sleep(1)
    return None


def tap(node):
    x, y = center(node)
    adb("shell", "input", "tap", str(x), str(y))


def step(name):
    global step_no
    step_no += 1
    time.sleep(2)
    adb("shell", "screencap", "-p", f"/sdcard/s{step_no}.png")
    adb("pull", f"/sdcard/s{step_no}.png", os.path.join(OUT, f"{step_no:02d}-{name}.png"))
    if not alive():
        print(f"::error title=App crashed::The app stopped during step {step_no}: {name}")
        sys.exit(1)
    print(f"ok {step_no} {name}")


adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.dinesh.raindrop.MainActivity")
step("launch")

field = find(cls="android.widget.EditText", timeout=8)
if field is not None:
    tap(field)
    adb("shell", "input", "text", "smoke-test-token")
    adb("shell", "input", "keyevent", "111")  # hide the keyboard
    button = find(text="Sign in")
    if button is None:
        print("::error title=Smoke test::No Sign in button")
        sys.exit(1)
    tap(button)
    step("sign-in")

all_tile = find(text="All", timeout=15)
if all_tile is None:
    print("::error title=Smoke test::Collections screen never showed")
    sys.exit(1)
step("collections")

tap(all_tile)
step("bookmark-list")

size = re.findall(r"\d+", adb("shell", "wm", "size"))
w, h = int(size[-2]), int(size[-1])
adb("shell", "input", "swipe", str(w // 2), str(h * 3 // 4), str(w // 2), str(h // 4), "200")
step("scroll-list")

adb("shell", "input", "tap", str(w // 2), str(h // 2))
step("bookmark-detail")

adb("shell", "input", "keyevent", "4")
step("back-to-list")
adb("shell", "input", "keyevent", "4")
step("back-to-collections")

search = find(text="Search")
if search is not None:
    tap(search)
    step("search")
    box = find(cls="android.widget.EditText", timeout=5)
    if box is not None:
        tap(box)
        adb("shell", "input", "text", "design")
        step("search-results")
    adb("shell", "input", "keyevent", "4")

tags = find(text="Tags")
if tags is not None:
    tap(tags)
    step("tags")

# The same screens in dark mode, which is a separate set of colours.
adb("shell", "cmd", "uimode", "night", "yes")
step("dark-mode")

print(f"::notice title=Smoke test::Release build ran through {step_no} steps without crashing")
