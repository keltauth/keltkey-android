#!/usr/bin/env python3
"""One job of emulator-checks (emulator-checks R2.2, R2.3, R3, T5, T6): on a booted emulator, the shared setup with
the group's options, the group's steps of design §3 in order, and at the end check 252 (R3.6).

Usage: python3 .github/workflows/emulator-checks/run.py (no arguments), from the repository root.

Inputs (environment): GROUP (G1 ... G9), API (34 or 37), BUILD_RUN, APKS (the folder of the artifact apks, with
apks.json), EVIDENCE (the job's evidence folder), ANDROID_HOME.

It writes report.json and report.md to EVIDENCE after the setup and after every step, with status "running" until
the end, so a job that is cancelled or times out leaves a report that says so. Screens, UI dumps, the whole log
(logcat.txt) and errors.txt go to EVIDENCE too. It exits 1 when the setup failed or a step failed or was blocked,
else 0. Python 3.8+ standard library only.
"""

import importlib
import os
import re
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.dont_write_bytecode = True

import kk  # noqa: E402
import setup  # noqa: E402
import ui  # noqa: E402
from steps import Job, Step  # noqa: E402

KELTKEY = ("D", "N", "R", "I")


def keltkey_uids():
    """The uids of KeltKey's builds that are installed now, as numbers and as logcat's names (u0_a‹n›)."""
    out = set()
    for name in KELTKEY:
        uid = kk.uid(kk.pkg(name))
        if uid is not None:
            out.update({str(uid), f"u0_a{uid - 10000}" if 10000 <= uid < 20000 else str(uid)})
    return out


def log_privacy(job, log):
    """Check 252: no log line of KeltKey's uids holds an account name, issuer, secret or link the job used."""
    uids = job.uids | keltkey_uids()
    lines = [ln for ln in log.all() if (m := re.match(r"^\S+\s+\S+\s+(\S+)\s+\d+\s+\d+\s", ln)) and m.group(1) in uids]
    with open(ui.path("logs", "252-keltkey.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")
    job.info(f"{len(lines)} log lines of KeltKey's uids {sorted(uids)}; {len(job.used_strings)} strings used")
    hits = [(s, ln) for s in sorted(job.used_strings) for ln in lines if s in ln]
    job.ok(not hits, "no line of KeltKey's holds a string the job used" if not hits else
           f"{len(hits)} lines hold a string the job used, first: {hits[0][1][:200]}")


def main(env):
    group, api = env["GROUP"], int(env["API"])
    if not re.fullmatch(r"G[1-9]", group):
        print(f"::error::GROUP {group!r} is not G1 to G9")
        return 1
    module = importlib.import_module(f"g{group[1]}")
    job = Job(group, api, env.get("BUILD_RUN", ""), env["EVIDENCE"])
    log = ui.Logcat()
    try:
        def start_state(j):
            setup.run(j, module.SETUP)
            j.uids |= keltkey_uids()
        if job.run_setup(start_state):
            job.run_steps(module.STEPS + [Step("252", ["252"], "Log privacy: KeltKey's lines hold none of the strings "
                                                              "the job used", fn=lambda j: log_privacy(j, log))])
        job.finish()
    finally:
        log.stop()
    return 1 if job.failed() else 0


if __name__ == "__main__":
    sys.exit(main(os.environ))
