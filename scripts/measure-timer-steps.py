#!/usr/bin/env python3
"""Measures how late a timer sequence signals its steps while the phone is locked and in forced idle (Doze).

Needs one connected emulator with root (a google_apis image) and Iris installed as a debug build.
Usage: measure-timer-steps.py <package>. Prints Markdown; the exit code is 1 when a signal is missing, never for a late one.

A sequence is written into Iris' own database and planned by the receiver that also plans after a change of the clock. So nothing holds
the process of the app, as a test runner would: when its run ends, Android stops the app and drops its alarms.
What is measured is when Android took the notification and let it alert, not what a loudspeaker played. An emulator also does not
put its processor to sleep: the numbers show what Android's rules do, not what a certain phone adds to them.
"""
import json
import re
import subprocess
import sys
import time

DATABASE = "/data/data/{}/databases/iris-local.db"
RECEIVER = "{}/app.iris.local.ReminderReceiver"
LEAD_S = 25
# name, steps in seconds, rounds. Steps under a minute are planned as an alarm clock, longer ones as an exact alarm (RingAlarms).
# Android does not go into idle at all when an alarm clock is due within the hour, so 20/10 cannot be measured in idle; 90/30 goes
# into it during a long step and has a short one to signal from there.
RUNS = [("20/10", (20, 10), 8), ("60/60", (60, 60), 4), ("90/30", (90, 30), 4)]


def adb(*args, check=True):
    done = subprocess.run(["adb", *args], capture_output=True, text=True, timeout=120)
    if check and done.returncode != 0:
        raise SystemExit(f"adb {' '.join(args)}: {done.stdout}{done.stderr}")
    return done.stdout.strip()


def shell(command, check=True):
    return adb("shell", command, check=check)


def clock_ms():
    return int(shell("date +%s%3N"))


def replan(package):
    # 0x20: also when the app was just stopped
    shell(f"am broadcast -f 0x20 -a android.intent.action.TIME_SET -n {RECEIVER.format(package)}")


def prepare(package):
    adb("root")
    time.sleep(3)
    adb("wait-for-device")
    shell(f"pm grant {package} android.permission.POST_NOTIFICATIONS", check=False)  # not a permission before Android 13
    shell(f"monkey -p {package} -c android.intent.category.LAUNCHER 1")
    time.sleep(20)
    replan(package)
    time.sleep(5)
    shell("locksettings set-pin 1234", check=False)


def start(package, entry, steps, rounds):
    """Stores the sequence, has it planned and returns when its first step ends."""
    base = DATABASE.format(package)
    shell(f"am force-stop {package}")
    first = clock_ms() + LEAD_S * 1000
    sequence = json.dumps({"rounds": rounds, "at": 0, "steps": [{"name": "", "duration_ms": s * 1000, "wait": False} for s in steps]})
    row = {"id": entry, "kind": "TIMER", "title": "Measure", "collection_name": "", "due_at": first, "zone": "UTC", "repeat_rule": "",
           "pending": 1, "anchor_time": "", "created_at": first - steps[0] * 1000, "remaining_ms": 0, "duration_ms": steps[0] * 1000,
           "sequence": sequence}
    values = ",".join(str(v) if isinstance(v, int) else f"'{v}'" for v in row.values())
    sql = f"DELETE FROM entries; INSERT INTO entries({','.join(row)}) VALUES({values});"
    subprocess.run(["adb", "shell", f"sqlite3 {base}"], input=sql, text=True, check=True, timeout=60)
    shell(f"chown $(stat -c %u:%g /data/data/{package}) {base}*; restorecon {base}*")
    replan(package)
    return first


def force_idle():
    shell("dumpsys battery unplug; input keyevent KEYCODE_SLEEP")
    time.sleep(1)
    return shell("dumpsys deviceidle force-idle deep", check=False)


def hold_idle(until_ms):
    """Watches the state until then and forces it again whenever Android left it. Returns how often it was looked at and what it was."""
    states, dark, locked = [], 0, 0
    while clock_ms() < until_ms:
        said = shell("dumpsys deviceidle get deep; dumpsys deviceidle get screen; dumpsys deviceidle | grep -m1 -o mScreenLocked=.*", check=False)
        state, screen, lock = (said.split() + ["?"] * 3)[:3]
        states.append(state)
        dark += screen == "false"
        locked += lock == "mScreenLocked=true"
        if state != "IDLE":
            force_idle()
        time.sleep(2)
    counts = ", ".join(f"{state} {states.count(state)}" for state in sorted(set(states)))
    return f"Looked at {len(states)} times: {counts}; screen off {dark}, locked {locked}."


def events(entry, since_ms):
    """When Android took the notifications of [entry] and when it alerted for them, by slot (1 the timer itself, 2 its steps)."""
    enqueued, alerted = [], []
    for line in adb("logcat", "-b", "events", "-d", "-v", "epoch").splitlines():
        if entry not in line:
            continue
        found = re.match(r"\s*(\d+)\.(\d{3})", line)
        if not found or (at := int(found[1] + found[2])) < since_ms:
            continue
        if "notification_enqueue" in line:
            slot = re.search(r",(\d+)," + entry, line)
            enqueued.append((at, int(slot[1]) if slot else 0, line))
        elif "notification_alert" in line:
            alerted.append((at, line))
    return enqueued, alerted


def measure(package, name, steps, rounds):
    entry = f"measure-{name.replace('/', '-')}"
    adb("logcat", "-b", "events", "-c")
    first = start(package, entry, steps, rounds)
    planned, at = [first], first
    for i in range(1, len(steps) * rounds):
        at += steps[i % len(steps)] * 1000
        planned.append(at)
    time.sleep(3)
    alarm = shell(f"dumpsys alarm | grep -A6 '{package}' | grep -iE 'alarmClock|policyWhenElapsed|flags=' | head -6", check=False)
    answer = force_idle()
    watched = hold_idle(planned[-1] - 1000)  # the end itself may light the screen
    time.sleep(6)
    enqueued, alerted = events(entry, first - 2000)

    print(f"\n### {name} seconds, {rounds} rounds\n")
    print(f"force-idle said: `{answer}`. {watched}\n")
    print("| Signal | Late when Android took it (ms) | Late when it alerted (ms) |\n|---|---|---|")
    late, missing = [], 0
    for number, due in enumerate(planned, 1):
        last = number == len(planned)
        end = due + 9000
        took = next((t for t, slot, _ in enqueued if due - 500 <= t < end and slot == (1 if last else 2)), None)
        rang = next((t for t, _ in alerted if due - 500 <= t < end), None)
        if took is None:
            missing += 1
        else:
            late.append(took - due)
        shown = ["missing" if t is None else str(t - due) for t in (took, rang)]
        print(f"| {number}{' (end)' if last else ''} | {shown[0]} | {shown[1]} |")
    if late:
        print(f"\n{len(late)} of {len(planned)} signals, median {sorted(late)[len(late) // 2]} ms, worst {max(late)} ms, "
              f"over one second: {sum(t > 1000 for t in late)}.")
    print("\n<details><summary>What Android said</summary>\n\n```")
    print(alarm)
    print(*[line for _, _, line in enqueued[:4]], *[line for _, line in alerted[:4]], sep="\n")
    print("```\n</details>", flush=True)
    return missing


def main():
    package = sys.argv[1]
    prepare(package)
    print(f"## Android {shell('getprop ro.build.version.release')} (API {shell('getprop ro.build.version.sdk')}), "
          f"{shell('getprop ro.product.model')}")
    print(f"\nStandby bucket {shell(f'am get-standby-bucket {package}', check=False)}")
    missing = sum(measure(package, *run) for run in RUNS)
    sys.exit(1 if missing else 0)


if __name__ == "__main__":
    main()
