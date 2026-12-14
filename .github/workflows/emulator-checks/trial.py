"""Temporary trial (task 11, maintainer decision 2026-12-14): how often a 150 ms swipe on a Passkeys row reaches
KeltKey, by three ways of making it. Not part of the suite; removed after the trial run."""

import json
import re
import time

import g3
import g9
import ui
from ui import dump, sh

ROUNDS = 20
STEPS = 10
MS = 150


def points(x1, x2):
    return [x1 + (x2 - x1) * k // STEPS for k in range(STEPS + 1)]


def input_swipe(x1, y, x2):
    sh(f"input swipe {x1} {y} {x2} {y} {MS}")


def motionevent(x1, y, x2):
    pts = points(x1, x2)
    cmds = [f"input motionevent DOWN {pts[0]} {y}"] + [f"input motionevent MOVE {x} {y}" for x in pts[1:]] + \
           [f"input motionevent UP {pts[-1]} {y}"]
    sh("; ".join(cmds))


def console_flick(x1, y, x2):
    pts = points(x1, x2)
    c = g9.console()
    t0 = time.monotonic()
    c.cmd(f"event mouse {pts[0]} {y} 0 1")
    for k, x in enumerate(pts[1:], 1):
        wait = t0 + k * MS / 1000 / STEPS - time.monotonic()
        if wait > 0:
            time.sleep(wait)
        c.cmd(f"event mouse {x} {y} 0 1")
    c.cmd(f"event mouse {pts[-1]} {y} 0 0")


METHODS = {"input swipe": input_swipe, "motionevent": motionevent, "console": console_flick}


def ends(towards_start):
    w, _ = ui.size()
    return (int(w * 0.85), int(w * 0.08)) if towards_start else (int(w * 0.15), int(w * 0.92))


def logged(job, mark, what, timeout=4):
    end = time.time() + timeout
    while time.time() < end:
        if any("Trash:" in ln and what in ln for ln in job.log.lines(mark)):
            return True
        time.sleep(0.5)
    return False


def one(job, fn, name, towards_start, what, tag):
    s, r = g3.find_row(name)
    if r is None:
        return None, 0.0
    x1, x2 = ends(towards_start)
    mark = job.log.mark(tag)
    t = time.monotonic()
    fn(x1, r.cy, x2)
    took = time.monotonic() - t
    time.sleep(1.5)
    return logged(job, mark, what), took


def run(job):
    s = g3.to_list("T-list")
    names = [n.text for n in s.nodes if n.pkg == g3.pi() and re.match(r"kk-s\d+-", n.text)]
    job.require(bool(names), "a passkey of the setup in the list")
    name = names[0]
    res = {m: {"into": [0, 0], "back": [0, 0], "ms": []} for m in METHODS}
    for k in range(ROUNDS):
        for m, fn in METHODS.items():
            ok, took = one(job, fn, name, True, "moved to the trash", f"T {k} {m} into")
            res[m]["ms"].append(round(took * 1000))
            if ok is None:
                job.info(f"round {k} {m}: row not found")
                continue
            res[m]["into"][1] += 1
            if not ok:
                job.info(f"round {k} {m}: into the trash missed ({round(took * 1000)} ms)")
                if not g3.in_main(g3.find_row(name)[0], name):
                    g3.restore_in_section(job, name, f"T-{k}-{m}-recover")
                continue
            res[m]["into"][0] += 1
            g3.expand_trash_if(name)
            ok, took = one(job, fn, name, False, "restored", f"T {k} {m} back")
            res[m]["ms"].append(round(took * 1000))
            if ok is None:
                job.info(f"round {k} {m}: ghost row not found")
                continue
            res[m]["back"][1] += 1
            if ok:
                res[m]["back"][0] += 1
            else:
                job.info(f"round {k} {m}: back out of the trash missed ({round(took * 1000)} ms)")
                g3.restore_in_section(job, name, f"T-{k}-{m}-recover")
        job.info(f"after round {k}: " + "; ".join(f"{m} into {v['into'][0]}/{v['into'][1]} back {v['back'][0]}/"
                                                  f"{v['back'][1]}" for m, v in res.items()))
        if not g3.in_main(g3.find_row(name)[0], name):
            g3.restore_in_section(job, name, f"T-{k}-end-recover")
    with open(ui.path("trial.json"), "w") as f:
        json.dump(res, f, indent=1)
    for m, v in res.items():
        ms = sorted(v["ms"])
        job.ok(True, f"{m}: into the trash {v['into'][0]}/{v['into'][1]}, back {v['back'][0]}/{v['back'][1]}; "
                     f"host time median {ms[len(ms) // 2] if ms else None} ms, max {ms[-1] if ms else None} ms")
