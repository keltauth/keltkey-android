"""Temporary probe 3 (task 11, reverted after its run): can the emulator console deliver a key at all (named or
numeric codes, with and without EV_SYN), and does getevent see the console's touches."""

import time

import ui
from ui import sh

VARIANTS = [
    ("named", ["event send EV_KEY:KEY_BACK:1", "event send EV_KEY:KEY_BACK:0"]),
    ("named+syn", ["event send EV_KEY:KEY_BACK:1 EV_SYN:SYN_REPORT:0", "event send EV_KEY:KEY_BACK:0 EV_SYN:SYN_REPORT:0"]),
    ("numeric+syn", ["event send EV_KEY:158:1 EV_SYN:SYN_REPORT:0", "event send EV_KEY:158:0 EV_SYN:SYN_REPORT:0"]),
    ("one line", ["event send EV_KEY:KEY_BACK:1 EV_SYN:0:0 EV_KEY:KEY_BACK:0 EV_SYN:0:0"]),
    ("homepage+syn", ["event send EV_KEY:KEY_HOMEPAGE:1 EV_SYN:SYN_REPORT:0",
                      "event send EV_KEY:KEY_HOMEPAGE:0 EV_SYN:SYN_REPORT:0"]),
    ("esc+syn", ["event send EV_KEY:KEY_ESC:1 EV_SYN:SYN_REPORT:0", "event send EV_KEY:KEY_ESC:0 EV_SYN:SYN_REPORT:0"]),
]


def settings_open():
    sh("am start -W -a android.settings.SETTINGS")
    time.sleep(2)
    return "com.android.settings" in ui.focus()


def run(job):
    sh("rm -f /data/local/tmp/ge.txt; (getevent -lt > /data/local/tmp/ge.txt 2>&1 &)")
    time.sleep(2)
    c = ui.console()
    w, h = ui.size()
    c.cmd(f"event mouse {w // 2} {h // 2} 0 1")
    c.cmd(f"event mouse {w // 2} {h // 2} 0 0")
    time.sleep(1)
    for name, cmds in VARIANTS:
        opened = settings_open()
        out = [c.cmd(x).strip()[:40] for x in cmds]
        time.sleep(2.5)
        after = ui.focus()
        job.info(f"{name}: Settings open before {opened}; {out}; left Settings {'com.android.settings' not in after} "
                 f"({after[:90]})")
    sh("pkill getevent")
    ge = sh("cat /data/local/tmp/ge.txt")
    with open(ui.path("getevent.txt"), "w") as fh:
        fh.write(ge)
    lines = ge.splitlines()
    job.info(f"getevent: {len(lines)} lines, EV_KEY {sum('EV_KEY' in x for x in lines)}, "
             f"EV_ABS {sum('EV_ABS' in x for x in lines)}; keys {[x for x in lines if 'EV_KEY' in x][:8]}")
    job.ok(True, "probe 3 done")
