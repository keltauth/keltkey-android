"""Temporary probe (task 11, reverted after its run): which input device the emulator console's EV_KEY events reach,
its key layout, and whether the keys the harness uses arrive with the Android key code they need."""

import re
import subprocess
import time

import ui
from ui import sh


def run(job):
    with open(ui.path("dumpsys-input.txt"), "w") as f:
        f.write(sh("dumpsys input"))
    with open(ui.path("getevent-pl.txt"), "w") as f:
        f.write(sh("getevent -pl"))
    lay = sorted(set(re.findall(r"KeyLayoutFile: (\S+)", open(ui.path("dumpsys-input.txt")).read())))
    with open(ui.path("keylayouts.txt"), "w") as f:
        for p in lay:
            f.write(f"=== {p}\n{sh('cat ' + p)}\n")
    job.info(f"key layouts: {lay}")
    names = ["KEY_HOMEPAGE", "KEY_HOME", "KEY_BACK", "KEY_UP", "KEY_REPLY", "KEY_SELECT", "KEY_ENTER", "KEY_POWER",
             "KEY_A", "KEY_BACKSPACE", "KEY_MENU", "KEY_LEFTCTRL", "KEY_END", "KEY_WAKEUP", "KEY_PASTE",
             "KEY_ALL_APPLICATIONS", "KEY_DASHBOARD", "KEY_APPSELECT"]
    c = ui.console()
    job.info(f"event codes: {c.cmd('event codes EV_KEY')[:3000]}")
    ge = subprocess.Popen([ui.ADB, "shell", "getevent", "-lt"], stdout=open(ui.path("getevent.txt"), "wb"),
                          stderr=subprocess.STDOUT)
    time.sleep(2)
    for n in names:
        if n in ("KEY_POWER",):
            continue
        sh(f"log -t CHECKS 'PROBE {n}'")
        r1 = c.cmd(f"event send EV_KEY:{n}:1")
        r2 = c.cmd(f"event send EV_KEY:{n}:0")
        time.sleep(1.5)
        d = sh("dumpsys input")
        keys = re.findall(r"KeyEvent\([^)]*\)", d)
        job.info(f"{n}: {r1.strip()[:60]} / {r2.strip()[:60]}; focus {ui.focus()[:100]}; recent {keys[-2:]}")
        sh("input keyevent 3")
        time.sleep(1)
    ge.terminate()
    job.info("soft keyboard: " + sh("dumpsys input_method | grep -E 'mInputShown|mShowRequested|HardKeyboard|hardKeyboard'")[:400])
    job.ok(True, "probe done")
