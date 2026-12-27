"""Exercise the installed preview on a clean CI emulator."""
from pathlib import Path
import re
import sys
import subprocess
import time
from xml.etree import ElementTree


def failure(kind, error, trace):
    print(f"::error::Navigation check failed at {last_label} ({kind.__name__})", flush=True)
    sys.__excepthook__(kind, error, trace)


sys.excepthook = failure
last_label = "launch"


def adb(*args):
    return subprocess.check_output(["adb", *map(str, args)], timeout=35)


def find(label, checkable=False):
    global last_label
    last_label = label
    for attempt in range(9):
        time.sleep(1)
        dumped = adb("shell", "uiautomator", "dump", "/sdcard/system-ui.xml")
        if b"ERROR" in dumped and attempt < 8:
            continue
        tree = ElementTree.fromstring(adb("exec-out", "cat", "/sdcard/system-ui.xml"))
        if any(n.get("text", "").startswith("Quickstep isn") for n in tree.iter("node")):
            # AOSP launcher ANR on resource-constrained CI. Never dismiss an app failure.
            print("::warning::Quickstep launcher ANR in emulator")
            close = next(n for n in tree.iter("node") if n.get("text") == "Close app")
            press(close)
            time.sleep(2)
            adb("shell", "am", "start", "-W", "-n", "com.me.system/.MainActivity")
            continue
        parents = {child: parent for parent in tree.iter() for child in parent}
        for node in tree.iter("node"):
            if label in node.get("text", "").splitlines():
                if checkable:
                    while node in parents and node.get("checkable") != "true":
                        node = parents[node]
                return node
    seen = [n.get("text") for n in tree.iter("node") if n.get("text")]
    print(f"::error::Missing screen marker {label} among {str(seen)[:450]}")
    raise AssertionError(f"{label} absent from {ElementTree.tostring(tree)}")


def tap(label):
    press(find(label))


def press(node):
    left, top, right, bottom = map(int, re.findall(r"\d+", node.get("bounds")))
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
assert find("Begin Quest").get("enabled") == "true"
capture("daily-quests", "DAILY ASSIGNMENT")
for tab, marker in [("Status", "Name not set"), ("History", "No records yet"),
                    ("Settings", "Reduce motion")]:
    tap(tab)
    capture(tab.lower(), marker)
    adb("shell", "input", "keyevent", "BACK")
    find("Daily Quests")

tap("Begin Quest")
find("Complete objective")
adb("shell", "input", "keyevent", "BACK")
find("Begin Quest")
tap("Settings")
tap("Reduce motion")
adb("shell", "sleep", "1")
adb("shell", "am", "force-stop", "com.me.system")
start()
tap("Settings")
assert find("Reduce motion", checkable=True).get("checked") == "true"
find("Local storage ready")
tap("Quests")
tap("Resilience")
tap("Complete objective")
find("DONE")
tap("Status")
find("10 lifetime XP  ·  110 to level up")
adb("shell", "am", "force-stop", "com.me.system")
start()
find("DONE")
tap("History")
find("Resilience")
