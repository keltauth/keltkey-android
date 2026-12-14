"""Temporary probe 2 (task 11, reverted after its run): do the console's EV_KEY events reach Android, on which
device, and do HOME and BACK act."""

import time

import ui
from ui import sh

CODES = [("HOME", 172), ("BACK", 158), ("DPAD_UP", 103), ("DPAD_CENTER", 353), ("ENTER", 28), ("POWER", 116),
         ("A", 30), ("DEL", 14), ("MENU", 139), ("CTRL_LEFT", 29), ("MOVE_END", 107), ("WAKEUP", 143),
         ("PASTE", 135)]


def press(code):
    c = ui.console()
    return c.cmd(f"event send EV_KEY:{code}:1").strip()[:40] + " / " + c.cmd(f"event send EV_KEY:{code}:0").strip()[:40]


def settings_open():
    sh("am start -W -a android.settings.SETTINGS")
    time.sleep(2)
    return "com.android.settings" in ui.focus()


def run(job):
    sh("rm -f /data/local/tmp/ge.txt; (getevent -lt > /data/local/tmp/ge.txt 2>&1 &)")
    time.sleep(2)
    for name, code in (("HOME", 172), ("BACK", 158)):
        opened = settings_open()
        r = press(code)
        time.sleep(2)
        job.info(f"{name} ({code}): Settings open before {opened}; {r}; focus after {ui.focus()[:110]}")
    for name, code in CODES[2:]:
        if name in ("POWER",):
            continue
        sh(f"log -t CHECKS 'PROBE {name}'")
        job.info(f"{name} ({code}): {press(code)}")
        time.sleep(0.8)
        sh("input keyevent 3")
    # Ctrl+A as a chord, numeric codes
    c = ui.console()
    job.info("chord: " + " ".join(c.cmd(x).strip()[:10] for x in ("event send EV_KEY:29:1", "event send EV_KEY:30:1",
                                                                     "event send EV_KEY:30:0", "event send EV_KEY:29:0")))
    # soft keyboard after a console key in a text field (Settings' search)
    sh("am start -W -a android.settings.SETTINGS")
    time.sleep(2)
    s = ui.dump()
    f = s.first(regex="(?i)search settings")
    if f is not None:
        ui.tap(f)
        time.sleep(3)
        before = sh("dumpsys input_method | grep -E 'mInputShown'").strip()
        press(14)
        time.sleep(2)
        after = sh("dumpsys input_method | grep -E 'mInputShown'").strip()
        job.info(f"soft keyboard before a console DEL {before!r}, after {after!r}")
    time.sleep(1)
    sh("pkill getevent")
    ge = sh("cat /data/local/tmp/ge.txt")
    with open(ui.path("getevent.txt"), "w") as fh:
        fh.write(ge)
    keys = [ln for ln in ge.splitlines() if "EV_KEY" in ln]
    job.info(f"getevent: {len(keys)} EV_KEY lines; first {keys[:6]}")
    job.ok(True, "probe 2 done")
