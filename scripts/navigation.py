"""Exercise the installed preview on a clean CI emulator."""
from pathlib import Path
import re
import subprocess
import time
from xml.etree import ElementTree


def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)], timeout=35)


def find(label):
    for attempt in range(5):
        time.sleep(1)
        adb("shell", "uiautomator", "dump", "/sdcard/system-ui.xml")
        tree = ElementTree.fromstring(adb("exec-out", "cat", "/sdcard/system-ui.xml"))
        for node in tree.iter("node"):
            if label in node.get("text", "").splitlines():
                return node
    print(f"::error::Missing screen marker {label}")
    raise AssertionError(f"{label} absent from {ElementTree.tostring(tree)}")


def tap(label):
    left, top, right, bottom = map(int, re.findall(r"\d+", find(label).get("bounds")))
    adb("shell", "input", "tap", (left + right) // 2, (top + bottom) // 2)


def capture(screen, marker):
    find(marker)
    data = adb("exec-out", "screencap", "-p")
    assert data.startswith(b"\x89PNG") and len(data) > 10000
    Path("screens", screen + ".png").write_bytes(data)


def start():
    adb("shell", "am", "start", "-W", "-n", "com.me.system/.MainActivity")
    find("Daily Quests")


Path("screens").mkdir(exist_ok=True)
start()
assert find("Begin Quest").get("enabled") == "false"
capture("daily-quests", "Awaiting assignment")
for tab, marker in [("Status", "Name not set"), ("History", "No records yet"),
                    ("Settings", "Reduce motion")]:
    tap(tab)
    capture(tab.lower(), marker)
    adb("shell", "input", "keyevent", "BACK")
    find("Daily Quests")

tap("Settings")
tap("Reduce motion")
adb("shell", "sleep", "1")
adb("shell", "am", "force-stop", "com.me.system")
start()
tap("Settings")
assert find("Reduce motion").get("checked") == "true"
adb("shell", "input", "swipe", 500, 1500, 500, 350)
find("Local storage ready")
