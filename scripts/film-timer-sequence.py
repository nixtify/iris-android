#!/usr/bin/env python3
"""Films a short timer sequence on an emulator: written in the editor, a step that waits, going on, the end.

Needs one connected emulator with root (a google_apis image) and Iris installed as a debug build. Usage: film-timer-sequence.py <package> <out.mp4>
"""
import re
import subprocess
import sys
import time
import xml.etree.ElementTree as ET

PACKAGE, OUT = sys.argv[1], sys.argv[2]
ACTIVITY = f"{PACKAGE}/com.anisync.android.MainActivity"
PREFS = f"/data/data/{PACKAGE}/shared_prefs/anisync_settings.xml"


def shell(command, check=True):
    done = subprocess.run(["adb", "shell", command], capture_output=True, text=True, timeout=120)
    if check and done.returncode != 0:
        raise SystemExit(f"{command}: {done.stdout}{done.stderr}")
    return done.stdout


def nodes():
    """What is on the screen. While something moves all the time Android gives no answer: ask again."""
    for _ in range(6):
        shell("rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml", check=False)
        text = shell("cat /sdcard/ui.xml", check=False)
        if text.startswith("<?xml"):
            return [n.attrib for n in ET.fromstring(text).iter("node")]
    return []


def find(label, last=False):
    hits = [n for n in nodes() if label in (n["text"], n["content-desc"])]
    return hits[-1 if last else 0] if hits else None


def tap(label, last=False, tries=5):
    for _ in range(tries):
        node = find(label, last)
        if node:
            x1, y1, x2, y2 = map(int, re.findall(r"\d+", node["bounds"]))
            shell(f"input tap {(x1 + x2) // 2} {(y1 + y2) // 2}")
            time.sleep(1)
            return
        time.sleep(1)
    seen = sorted({n["text"] or n["content-desc"] for n in nodes()} - {""})
    raise SystemExit(f"not on the screen: {label!r}. There is: {seen}")


def write(field, text, clear=0):
    """[field] counts the fields from the top: the title, then name, minutes and seconds of each step."""
    for _ in range(5):
        fields = [n for n in nodes() if n["class"] == "android.widget.EditText"]
        if len(fields) > field:
            break
        time.sleep(1)
    else:
        raise SystemExit(f"field {field} is not on the screen")
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", fields[field]["bounds"]))
    shell(f"input tap {x2 - 30 if clear else (x1 + x2) // 2} {(y1 + y2) // 2}")
    time.sleep(.5)
    if clear:
        shell("input keyevent KEYCODE_MOVE_END " + "KEYCODE_DEL " * clear)
    shell(f"input text '{text.replace(' ', '%s')}'")
    time.sleep(.5)


def prepare():
    subprocess.run(["adb", "root"], check=True)
    time.sleep(3)
    subprocess.run(["adb", "wait-for-device"], check=True)
    shell("settings put secure show_ime_with_hard_keyboard 0; svc power stayon true; input keyevent KEYCODE_WAKEUP; wm dismiss-keyguard")
    shell(f"cmd locale set-app-locales {PACKAGE} --locales de-DE")
    shell(f"am start -W -n {ACTIVITY}")
    time.sleep(15)
    shell(f"am force-stop {PACKAGE}")
    # The setup is not what the film is about.
    if "iris_onboarding_done" not in shell(f"cat {PREFS}", check=False):
        owner = shell(f"stat -c %U /data/data/{PACKAGE}").strip()
        shell(f"mkdir -p $(dirname {PREFS}); [ -s {PREFS} ] || echo '<map></map>' > {PREFS}; sed -i 's#<map */>#<map></map>#; s#</map>#<boolean name=\"iris_onboarding_done\" value=\"true\" /></map>#' {PREFS}; "
              f"chown -R {owner}:{owner} $(dirname {PREFS}); restorecon -R $(dirname {PREFS})")
    shell(f"am start -W -n {ACTIVITY} --es iris.library TIMER")
    time.sleep(12)


def film():
    camera = subprocess.Popen(["adb", "shell", "screenrecord --bit-rate 6000000 --size 720x1560 --time-limit 180 /sdcard/film.mp4"])
    time.sleep(2)
    try:
        # The button for a new timer names itself only in its text, which this Android leaves out of the dump: it sits at the bottom right.
        width, height = map(int, re.findall(r"(\d+)x(\d+)", shell("wm size"))[-1])
        print([(n["class"], n["text"], n["content-desc"], n["bounds"]) for n in nodes() if n["clickable"] == "true"], flush=True)
        if find("Neuer Timer"):
            tap("Neuer Timer")
        else:
            shell(f"input tap {width - 260} {height - 260}")
            time.sleep(2)
        tap("Abfolge")
        write(0, "Tee")
        write(1, "Wasser kochen")
        write(2, "0", clear=2)
        write(3, "15", clear=2)
        tap("Danach auf mich warten")
        write(4, "Ziehen lassen")
        write(5, "0", clear=2)
        write(6, "12", clear=2)
        time.sleep(1)
        tap("Speichern")
        time.sleep(17)
        if not find("Wartet"):
            raise SystemExit("the sequence does not wait after its first step")
        time.sleep(2)
        tap("Weiter")
        time.sleep(18)
    finally:
        shell("pkill -INT screenrecord", check=False)
        camera.wait(timeout=30)
        time.sleep(2)
        subprocess.run(["adb", "pull", "/sdcard/film.mp4", OUT], check=False)
        subprocess.run(f"adb exec-out screencap -p > {OUT}.png", shell=True, check=False)


prepare()
film()
