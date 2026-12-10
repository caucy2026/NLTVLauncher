#!/usr/bin/env python3
"""Run on a disposable Android TV emulator with the GTV debug APK already installed."""
import argparse
import pathlib
import re
import subprocess
import time
from xml.etree import ElementTree

PKG = "com.lakefront.tvlauncher"
ROOT = PKG + "/.MainActivity"
FIXTURE = PKG + "/" + PKG + ".debug.TvListingsWriterActivity"

args = argparse.ArgumentParser(description=__doc__)
args.add_argument("--serial", required=True)
args.add_argument("--adb", default="adb")
args.add_argument("--metrics", type=pathlib.Path, default=pathlib.Path("gtv-framestats.txt"))
args.add_argument("--rounds", type=int, default=15)
args.add_argument("--skip-provider", action="store_true", help="Skip fixture paths if the image lacks TvProvider.")
opt = args.parse_args()
assert opt.rounds > 0
adb = [opt.adb, "-s", opt.serial]

def cmd(*extra, timeout=90):
    return subprocess.check_output([*adb, *extra], text=True, timeout=timeout)

def shell(*extra, timeout=90):
    return cmd("shell", *extra, timeout=timeout)

if not opt.serial.startswith("emulator-") or shell("getprop", "ro.kernel.qemu").strip() != "1":
    raise SystemExit("Requires a disposable TV emulator; this test clears the launcher's local data.")

def keys(*sequence):
    shell("input", "keyevent", *sequence)

def hierarchy():
    shell("uiautomator", "dump", "/sdcard/nltv-gtv-ui.xml")
    xml = cmd("exec-out", "cat", "/sdcard/nltv-gtv-ui.xml")
    return list(ElementTree.fromstring(xml).iter("node"))

def focused():
    return [
        n for n in hierarchy()
        if n.get("package") == PKG and n.get("focused") == "true"
    ]

def check(*allowed, prefix=None, text=None):
    deadline = time.monotonic() + 15
    while True:
        nodes = focused()
        if any(
            n.get("resource-id") in allowed
            or (prefix is not None and n.get("resource-id", "").startswith(prefix))
            or (text is not None and text in (n.get("text", "") + " " + n.get("content-desc", "")))
            for n in nodes
        ):
            printable = [(n.get("resource-id"), n.get("text"), n.get("content-desc")) for n in nodes]
            print(f"PASS focused {printable}", flush=True)
            return nodes
        if time.monotonic() > deadline:
            raise AssertionError(f"Expected {allowed or prefix or text}, got {[n.attrib for n in nodes]}")

def start():
    shell("am", "start", "-W", "-n", ROOT)

def fixture(mode):
    shell("am", "start", "-W", "-n", FIXTURE, "--es", "mode", mode)
    time.sleep(1.5)

# Empty homepage and 6×2 Apps grid.
shell("pm", "clear", PKG)
start()
check("nav:home")
keys("KEYCODE_DPAD_DOWN")
check("tile:files", "tile:store", "tile:add", "tile:all", prefix="suggested:")
keys("KEYCODE_DPAD_UP")
check("nav:home")
keys("KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_CENTER")
check("nav:apps")
keys("KEYCODE_DPAD_DOWN")
check("featured:store")
keys("KEYCODE_DPAD_DOWN")
check("featured:0")
keys(*["KEYCODE_DPAD_RIGHT"] * 6)
check("featured:5")
keys("KEYCODE_DPAD_DOWN")
check("featured:11")
keys("KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_DOWN")
check("featured:11")
keys(*["KEYCODE_DPAD_LEFT"] * 6)
check("featured:6")
keys("KEYCODE_DPAD_UP")
check("featured:0")
keys("KEYCODE_DPAD_UP", "KEYCODE_DPAD_UP")
check("nav:apps")

# Warm full-tab round-trips. Measure HWUI frames of this path without XML dumps between presses.
keys("KEYCODE_DPAD_LEFT", "KEYCODE_DPAD_CENTER", "KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_CENTER")
time.sleep(2)
shell("dumpsys", "gfxinfo", PKG, "reset")
for _ in range(opt.rounds):
    keys("KEYCODE_DPAD_LEFT", "KEYCODE_DPAD_CENTER")
    time.sleep(.16)
    keys("KEYCODE_DPAD_RIGHT", "KEYCODE_DPAD_CENTER")
    time.sleep(.16)
metrics = shell("dumpsys", "gfxinfo", PKG, "framestats")
opt.metrics.parent.mkdir(parents=True, exist_ok=True)
opt.metrics.write_text(metrics)
match = re.search(r"Total frames rendered:\s*(\d+)", metrics)
assert match and int(match.group(1)) > 0, "No HWUI frame samples collected"
for line in metrics.splitlines():
    if any(note in line.lower() for note in ("frames rendered", "janky frames", "percentile")):
        print(line, flush=True)
check("nav:apps")
keys("KEYCODE_DPAD_DOWN")
check("featured:0")  # Page return restores the last featured card, not the first control.
keys("KEYCODE_BACK")
check("nav:home")

# The same toolbar slot opens wallpaper selection on both top-level pages.
for tab in ("nav:home", "nav:apps"):
    keys(*(["KEYCODE_DPAD_RIGHT"] * (2 if tab == "nav:home" else 1)))
    check("status:wallpaper", "status:usb")
    if any(n.get("resource-id") == "status:usb" for n in focused()):
        keys("KEYCODE_DPAD_RIGHT")
    keys("KEYCODE_DPAD_CENTER")
    check("wallpaper:choose")
    keys("KEYCODE_BACK")
    check("status:wallpaper")
    keys("KEYCODE_DPAD_LEFT")
    if any(n.get("resource-id") == "status:usb" for n in focused()):
        keys("KEYCODE_DPAD_LEFT")
    check("nav:apps")
    if tab == "nav:home":
        keys("KEYCODE_DPAD_CENTER")
        check("nav:apps")

if not opt.skip_provider:
    # Two rows with 24 local posters each exercise offscreen lazy materialization.
    fixture("gtv")
    shell("am", "force-stop", PKG)
    start()
    check("nav:home")
    keys("KEYCODE_DPAD_DOWN")
    first = check(prefix="prog:")
    first_id = first[0].get("resource-id")
    for _ in range(12):
        keys("KEYCODE_DPAD_RIGHT")
    offscreen = check(prefix="prog:")
    assert offscreen[0].get("resource-id") != first_id
    keys("KEYCODE_DPAD_DOWN")
    check("tile:files", "tile:store", "tile:add", "tile:all", prefix="suggested:")
    keys("KEYCODE_DPAD_DOWN")
    check(prefix="prog:")
    keys("KEYCODE_DPAD_UP")
    check("tile:files", "tile:store", "tile:add", "tile:all", prefix="suggested:")
    fixture("cleanup")

print(f"PASS {2 * opt.rounds} warm tab switches; metrics saved to {opt.metrics}", flush=True)
