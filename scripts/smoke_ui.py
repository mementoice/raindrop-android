#!/usr/bin/env python3
"""Drives an installed build through its main screens on an emulator and fails on a crash.

Usage: smoke_ui.py <package> <out-dir> [demo|api|api-empty]

demo signs in with the built-in sample data. api signs in with a token against the stand-in
server (scripts/mock_raindrop.py), so the real network, decoding and cache code runs.
api-empty does the same for a brand-new account with nothing in it.
Prints GitHub Actions annotations, so the result shows on the run page.
"""
import os
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PKG, OUT = sys.argv[1], sys.argv[2]
MODE = sys.argv[3] if len(sys.argv) > 3 else "demo"
LABEL = os.environ.get("SMOKE_PREFIX", "") + MODE
os.makedirs(OUT, exist_ok=True)
step_no = 0


LOST = re.compile(r"device offline|device '.*' not found|no devices|closed|protocol fault|connection reset", re.I)


def adb(*args, check=False):
    """Runs adb. If the emulator drops off adb for a moment, waits for it and tries again, so a
    lost connection isn't mistaken for the app going away."""
    for _ in range(3):
        r = subprocess.run(["adb", *args], capture_output=True, text=True)
        if not LOST.search(r.stderr):
            break
        print(f"(the emulator dropped off adb during `adb {' '.join(args[:3])}`; waiting for it)")
        subprocess.run(["adb", "wait-for-device"], timeout=180)
        subprocess.run(["adb", "shell", "while [ \"$(getprop sys.boot_completed)\" != 1 ]; do sleep 1; done"], timeout=180)
    if check and r.returncode != 0:
        raise subprocess.CalledProcessError(r.returncode, r.args, r.stdout, r.stderr)
    return r.stdout


def alive():
    if adb("shell", "pidof", PKG).strip() != "":
        return True
    # Ask once more after a moment: one empty answer can be adb, not the app.
    time.sleep(3)
    return adb("shell", "pidof", PKG).strip() != ""


last_dump = ""


def nodes():
    global last_dump
    r = subprocess.run(["adb", "shell", "uiautomator", "dump", "/sdcard/ui.xml"], capture_output=True, text=True)
    last_dump = (r.stdout + r.stderr).strip()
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
    explain(text or cls)
    return None


def frames():
    m = re.search(r"Total frames rendered: (\d+)", adb("shell", "dumpsys", "gfxinfo", PKG))
    return int(m.group(1)) if m else -1


def explain(wanted):
    """Puts on the job log why a screen couldn't be read: logs can't always be downloaded."""
    before = frames()
    time.sleep(2)
    after = frames()
    shown = [n.get("text") or n.get("content-desc") for n in nodes()]
    print(f"::group::Couldn't find {wanted!r} ({LABEL})")
    print(f"screen dump said: {last_dump}")
    print(f"app frames drawn in 2s: {after - before} (from {before})")
    print("app running:", alive())
    print("on screen:", [t for t in shown if t][:40])
    print(adb("shell", "dumpsys", "window", "displays").count("mCurrentFocus"), "focus lines;",
          [l.strip() for l in adb("shell", "dumpsys", "window").splitlines() if "mCurrentFocus" in l][:2])
    print("::endgroup::")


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
    print(f"ok {step_no} {name}  [{memory()}]")


def memory():
    """The app's memory and what the phone has left, to spot a leak or a starved emulator."""
    pss = re.search(r"TOTAL PSS:\s+(\d+)", adb("shell", "dumpsys", "meminfo", PKG))
    free = re.search(r"MemAvailable:\s+(\d+)", adb("shell", "cat", "/proc/meminfo"))
    total = re.search(r"MemTotal:\s+(\d+)", adb("shell", "cat", "/proc/meminfo"))
    mb = lambda m: f"{int(m.group(1)) // 1024}MB" if m else "?"
    return f"app {mb(pss)}, phone free {mb(free)} of {mb(total)}"


adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.dinesh.raindrop.MainActivity")
step("launch")

if MODE in ("api", "api-empty"):
    # Any token works on the stand-in server; these never reach Raindrop.
    field = find(cls="android.widget.EditText", timeout=10)
    if field is None:
        print("::error title=Smoke test::Sign-in screen never showed")
        sys.exit(1)
    tap(field)
    adb("shell", "input", "text", "empty-token" if MODE == "api-empty" else "smoke-test-token")
    adb("shell", "input", "keyevent", "111")  # Escape closes the keyboard
    sign_in = find(text="Sign in", timeout=5)
    if sign_in is None:
        print("::error title=Smoke test::No Sign in button")
        sys.exit(1)
    tap(sign_in)
    step("sign-in (token)")
else:
    # Demo mode runs on the built-in sample data, so the test needs no Raindrop account or token.
    demo = find(text="Try with sample data", timeout=8)
    if demo is not None:
        tap(demo)
        step("sign-in (demo mode)")

all_tile = find(text="All bookmarks", timeout=15)
if all_tile is None:
    print("::error title=Smoke test::Collections screen never showed")
    sys.exit(1)
step("collections")

tap(all_tile)
step("bookmark-list")

if MODE == "api-empty":
    adb("shell", "input", "keyevent", "4")
    step("back-to-collections")
    adb("shell", "am", "force-stop", PKG)
    adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.dinesh.raindrop.MainActivity")
    step("relaunch-signed-in")
    if find(text="All bookmarks", timeout=15) is None:
        print("::error title=Smoke test::Collections didn't show after a relaunch")
        sys.exit(1)
    print(f"::notice title=Smoke test ({LABEL})::Release build ran through {step_no} steps without crashing")
    sys.exit(0)

# The card options sheet, and the list redrawn as large cards, then as the two-column grid.
options = find(text="Card options", timeout=5)
if options is not None:
    tap(options)
    step("card-options")
    for size in ("Large", "Grid"):
        choice = find(text=size, timeout=5)
        if choice is not None:
            tap(choice)
            step(f"card-size-{size.lower()}")
    adb("shell", "input", "keyevent", "4")
    step("grid-cards")

size = re.findall(r"\d+", adb("shell", "wm", "size"))
w, h = int(size[-2]), int(size[-1])
adb("shell", "input", "swipe", str(w // 2), str(h * 3 // 4), str(w // 2), str(h // 4), "200")
step("scroll-list")

# A quarter of the way across lands on a bookmark in the list and in the grid's left column.
adb("shell", "input", "tap", str(w // 4), str(h // 2))
step("bookmark-detail")

adb("shell", "input", "keyevent", "4")
step("back-to-list")

# Inside a collection, All, Links, Articles... are pages side by side: a sideways swipe moves to
# Links, a tap on a tab jumps to it, and the opposite swipe comes back.
adb("shell", "input", "swipe", str(w * 17 // 20), str(h // 2), str(w * 3 // 20), str(h // 2), "180")
step("swipe-to-links")
articles = find(text="Articles", timeout=5)
if articles is not None:
    tap(articles)
    step("tab-articles")
adb("shell", "input", "swipe", str(w * 3 // 20), str(h // 2), str(w * 17 // 20), str(h // 2), "180")
step("swipe-back")

adb("shell", "input", "keyevent", "4")
step("back-to-collections")

# Search opens from the search bar on the Collections page and has its own back arrow. Its field
# takes focus on arrival, so typing works straight away, without a second tap.
search = find(text="Search bookmarks")
if search is not None:
    tap(search)
    step("search")
    box = find(cls="android.widget.EditText", timeout=5)
    if box is not None:
        if box.get("focused") == "true":
            print(f"::notice::search field focused on arrival ({LABEL})")
        else:
            print(f"::warning::search field not focused on arrival ({LABEL})")
            tap(box)
        adb("shell", "input", "text", "design")
        step("search-results")
    adb("shell", "input", "keyevent", "111")  # Escape closes the keyboard
    back = find(text="Back", timeout=5)
    if back is not None:
        tap(back)
    else:
        adb("shell", "input", "keyevent", "4")
    step("back-from-search")

tags = find(text="Tags")
if tags is not None:
    tap(tags)
    step("tags")
settings = find(text="Settings")
if settings is not None:
    tap(settings)
    step("settings")

# The same screens in dark mode, which is a separate set of colours.
adb("shell", "cmd", "uimode", "night", "yes")
step("dark-mode")
adb("shell", "cmd", "uimode", "night", "no")

# A cold start while signed in, which loads from the offline copy first.
adb("shell", "am", "force-stop", PKG)
adb("shell", "am", "start", "-W", "-n", f"{PKG}/com.dinesh.raindrop.MainActivity")
step("relaunch-signed-in")
if find(text="All bookmarks", timeout=15) is None:
    print("::error title=Smoke test::Collections didn't show after a relaunch")
    sys.exit(1)

# The switch where Settings used to sit flips the app to dark and back to light.
to_dark = find(text="Switch to dark mode", timeout=5)
if to_dark is not None:
    tap(to_dark)
    step("switch-to-dark")
    to_light = find(text="Switch to light mode", timeout=5)
    if to_light is not None:
        tap(to_light)
        step("switch-to-light")

if MODE == "api":
    # Sharing a link from another app saves it to Unsorted with no questions asked: the stand-in
    # server should see the new bookmark arrive without anything being tapped.
    log = os.path.join("smoke", "api-requests.txt")

    def creates():
        try:
            with open(log) as f:
                return sum(1 for line in f if line.startswith("POST /rest/v1/raindrop"))
        except OSError:
            return 0

    before = creates()
    adb("shell", "am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain",
        "--es", "android.intent.extra.TEXT", "https://example.com/shared-from-smoke-test",
        "-n", f"{PKG}/com.dinesh.raindrop.share.ShareActivity")
    end = time.time() + 15
    while creates() <= before and time.time() < end:
        time.sleep(1)
    step("share-to-unsorted")
    if creates() <= before:
        print("::error title=Smoke test::A shared link wasn't saved without asking")
        sys.exit(1)

print(f"::notice title=Smoke test ({LABEL})::Release build ran through {step_no} steps without crashing")
