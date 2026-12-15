"""G3 — Passkeys (API 37 only): the steps of emulator-checks design §3, in order.

Setup: Ready (one webauthn.io passkey of the setup). Registrations and sign-ins go through Chrome on webauthn.io;
the Snackbar checks use the registrations of this group as they come. Where a check expects StrongBox or TEE, I's
keys are in software (design §3).

Passkeys of the group, by STATE key: "a" (step 2, renamed in step 10), "air" (step 3, made in airplane mode),
"b", "c", "d", "sb" (step 4), "e" (step 7), "f", "g" (step 8). Steps 4 and 11 download webauthn.io's icon, so the
passkeys registered after step 4 (e, f, g) start without one.

Parts (emulator-checks-split M5, M6; plan.PARTS): G3a runs steps 1-9 after the setup; G3b steps 10-15 and G3c steps
16-20, each after PART_SETUP made the passkeys its steps read, as the earlier steps would have: G3b a, b, c and d, the
icon downloaded through Settings, then e (direct, attestation off), f (direct) and g (none) with attestation on, which
is off again at the end; G3c a, b, c, d, e and f, all with the icon, then b and d renamed Ghostb and Workd and b in
the trash, as step 15 leaves them.
"""

import base64
import re
import struct
import subprocess
import time

import kk
import setup
import ui
from kk import AR, AR_RAW, EN, EN_RAW, norm
from steps import SetupFailed, Step
from ui import adb, capture, dump, key, sh, tap, wait

SETUP = setup.READY

STATE = {"users": {}}
SITE = "webauthn.io"
ZERO_AAGUID = "00000000-0000-0000-0000-000000000000"
SECRET = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP"
PLURALS = kk.plurals("values")


def pi():
    return kk.pkg("I")


def app():
    return kk.label("I")


def T(name, *args, texts=EN):
    raw = (EN_RAW if texts is EN else AR_RAW)[name]
    return norm(kk.fmt(raw, *args) if args else texts[name])


def pattern(raw):
    """A regex for a text with placeholders (%1$s, %d ...)."""
    return re.escape(norm(raw)).replace(re.escape("%1$s"), ".+?").replace(re.escape("%1$d"), r"\d+") \
        .replace(re.escape("%2$s"), ".+?").replace(re.escape("%d"), r"\d+")


COUNTDOWN = "|".join(pattern(v) for v in PLURALS["countdown_days"].values())
TRASH_HEADER = "^" + pattern(EN_RAW["recently_deleted_header"]) + "$"


def user(key_):
    u = f"kk-{key_}-{kk.JOB}"
    STATE["users"][key_] = u
    return u


def u(key_):
    return STATE["users"].get(key_)


def grep(lines, regex):
    return [ln for ln in lines if re.search(regex, ln)]


def short(lines):
    return [ln.split(": ", 1)[-1][:200] for ln in lines]


# ---------------------------------------------------------------- webauthn.io

class Site:
    """webauthn.io in a freshly started Chrome for a with block; Chrome is stopped at its end."""

    def __init__(self, job):
        self.job = job
        self.web = kk.Web(job, app(), pi())

    def __enter__(self):
        self.web.open()                     # Web.open starts Chrome again when it dies (up to three tries)
        return self.web

    def __exit__(self, *exc):
        self.web.close()
        sh(f"am force-stop {kk.CHROME}")
        return False


def prompts(steps):
    return [x for x in steps if x.startswith("prompt")]


def register(job, web, name, attestation=None, tag="register"):
    job.used(name)
    mark = job.log.mark(f"{tag} {name}")
    rec, page, steps, offered = web.register(name, attestation, tag)
    ok = bool(rec and rec.get("attestationObject"))
    answer = kk.page_line(page, r"(?i)success|error|fail")
    job.info(f"{tag}: {name}: response {'yes' if ok else (rec or {}).get('error') or 'none'}; webauthn.io {answer}; "
             f"sheet {steps}")
    return {"user": name, "rec": rec or {}, "page": page or "", "steps": steps, "offered": offered,
            "lines": job.log.lines(mark), "mark": mark, "ok": ok, "answer": answer}


def sign_in(job, web, name, tag):
    mark = job.log.mark(f"{tag} {name}")
    rec, page, steps, offered = web.sign_in(name, tag)
    ok = bool(rec and rec.get("authenticatorData"))
    count = ui.auth_data(base64.b64decode(rec["authenticatorData"]))["signCount"] if ok else None
    answer = kk.page_line(page, r"(?i)success|logged|authenticat|error|fail")
    job.info(f"{tag}: {name}: {'credential ' + str(rec.get('id')) if ok else (rec or {}).get('error') or 'none'}, "
             f"signCount {count}; webauthn.io {answer}; sheet {steps}")
    return {"rec": rec or {}, "page": page or "", "steps": steps, "offered": offered, "ok": ok, "count": count,
            "lines": job.log.lines(mark), "mark": mark, "answer": answer}


def drive(job, web, tag, button, element, name, cancel_prompt=False, watch=None, timeout=60):
    """Presses webauthn.io's button for name and drives the sheet. cancel_prompt cancels the biometric prompt;
    watch is a text of I's that ends the drive when it shows (an error dialog). Returns what was seen."""
    web.home()
    web.set_form(name, None)
    since = int(time.time() * 1000) - 5000
    job.info(f"{button} tapped by {web.press(button, tag, element)}")
    seen = {"sheets": [], "prompts": [], "watched": None, "offered": False}
    end = time.time() + timeout
    k = 0
    while time.time() < end:
        s = dump()
        k += 1
        title = kk.prompt_title(s)
        if title:
            capture(f"{tag}-prompt-{k:02d}")
            seen["prompts"].append(title)
            if cancel_prompt:
                close = s.first(desc="Cancel", pkg=kk.SYSTEMUI, clickable=True) or s.first(desc="Cancel", pkg=kk.SYSTEMUI)
                tap(close) if close else key(4)
                time.sleep(2)
                continue
            ui.answer_prompt(None)
            time.sleep(2)
            continue
        if watch and s.has(text=watch, pkg=pi()):
            capture(f"{tag}-watched")
            seen["watched"] = watch
            ok = s.first(text=EN["ok"], pkg=pi())
            tap(ok) if ok else key(4)
            break
        other = [n for n in s.nodes if n.pkg not in (kk.CHROME, kk.SYSTEMUI, "")]
        if other:
            if k <= 12:
                capture(f"{tag}-sheet-{k:02d}")
            text = " | ".join(n.label for n in other if n.label)[:300]
            if not seen["sheets"] or seen["sheets"][-1] != text:
                seen["sheets"].append(text)
            ent = [n for n in other if name in n.label] or [n for n in other if app() in n.label]
            if ent or pi() in {n.pkg for n in other} or kk.Web.entry(other):
                seen["offered"] = True
            cont = [n for n in other if re.fullmatch(r"(?i)continue|create|sign in|use passkey|save|use", n.label.strip())]
            if cont:
                tap(cont[0])
                continue
            if ent:
                tap(ent[0])
                continue
            more = [n for n in other if re.search(r"(?i)save another way|sign in another way|more options", n.label)]
            if more:
                tap(more[0])
                continue
        else:
            recs = [r for r in web.records() if r.get("t", 0) >= since and r.get("mediation") != "conditional"]
            if recs and recs[-1].get("done") and (seen["prompts"] or seen["watched"] or not seen["sheets"] or k > 6):
                break
        time.sleep(1.5)
    op = "create" if button == "Register" else "get"
    seen["rec"] = web.wait_record(op, since, timeout=15) or {}
    capture(f"{tag}-end")
    job.info(f"{tag}: {name}: sheets {seen['sheets']}; prompts {seen['prompts']}; record "
             f"{seen['rec'].get('error') or seen['rec'].get('id')}")
    return seen


# ---------------------------------------------------------------- the app

def nav(name):
    return kk.nav(pi(), "^" + re.escape(EN[name]) + "$")


def main(tag, fresh=True):
    """I's start view: after a new start (fresh), or brought back to the front, leaving a detail screen or dialog."""
    if fresh:
        kk.start(pi())
    else:
        kk.launcher_start(pi())
        for _ in range(3):
            s = dump()
            if kk.main_shown(s, pi()) or kk.notice_shown(s, pi()):
                break
            key(4)
            time.sleep(1)
    return kk.to_main(pi(), tag)


def to_list(tag, fresh=True):
    main(tag, fresh)
    nav("nav_passkeys")
    time.sleep(1)
    return capture(tag)


def enabled(s, n):
    """Whether the control around text node n is enabled (the clickable node carries the state)."""
    h = holder(s, n)
    return (h or n).enabled


def area(n):
    return (n.x2 - n.x1) * (n.y2 - n.y1)


def holder(s, n, **kw):
    """The smallest clickable (or checkable with checkable=True) node of I around n."""
    want = "checkable" if kw.get("checkable") else "clickable"
    h = [x for x in s.nodes if x.pkg == pi() and getattr(x, want) and x.x1 <= n.cx <= x.x2 and x.y1 <= n.cy <= x.y2]
    return min(h, key=area) if h else None


def row(s, name):
    t = s.first(text=name, pkg=pi())
    if t is None:
        return None
    return holder(s, t) or t


def find_row(name, tag=None):
    """The list's row of name, scrolled into view: (screen, row or None)."""
    s = dump()
    r = row(s, name)
    for up in (True, False):
        k = 0
        while r is None and k < 12:
            before = kk.texts_of(s, pi())
            (ui.swipe_up if up else ui.swipe_down)(0.35)
            s = dump()
            r = row(s, name)
            k += 1
            if kk.texts_of(s, pi()) == before:
                break                       # the list's end in this direction
    # A row partly under the search field (or the bottom bar) reports only its visible part, and the centre of
    # that part can lie on the field's edge (run 49395772746, G3 API 37 step 20: kk-a's row at y 401-527 of its
    # 168 px, the tap at y 464 focused the search field). Such a row is scrolled fully into view first.
    for _ in range(2):
        if r is None:
            break
        full = max([n.y2 - n.y1 for n in s.nodes if n.pkg == pi() and n.clickable and n.x1 == r.x1 and n.x2 == r.x2]
                   or [0])
        if r.y2 - r.y1 >= full * 0.95:
            break
        _, h = ui.size()
        (ui.swipe_down if r.cy < h / 2 else ui.swipe_up)(0.12)
        s = dump()
        r = row(s, name)
    if tag:
        s = capture(tag)
        r = row(s, name)
    return s, r


def row_texts(s, r):
    return [norm(n.label) for n in s.nodes if n.pkg == pi() and n.label and r.x1 <= n.cx <= r.x2 and r.y1 <= n.cy <= r.y2]


def is_detail(s):
    return any(s.has(desc=t["back"], pkg=pi()) and s.has(text=t["label_url"], pkg=pi()) for t in (EN, AR))


def open_detail(name, tag, fresh=True):
    """The detail screen of name's passkey from the list (fresh: after a new start); None when not found."""
    to_list(f"{tag}-list", fresh)
    expand_trash_if(name)
    s, r = find_row(name)
    if r is None:
        return None
    tap(r)
    return wait(is_detail, 15, tag=f"{tag}-detail")


LABELS = ("label_created", "label_last_used", "label_sign_counter", "label_attestation_tag", "label_url",
          "label_scheduled_deletion")


def table(s):
    """label resource name -> (label node, value node) of the detail screen's table."""
    out = {}
    for name in LABELS:
        lab = s.first(text=EN[name], pkg=pi())
        if lab is None:
            continue
        v = [n for n in s.nodes if n.pkg == pi() and n.text and n is not lab and abs(n.cy - lab.cy) <= ui.dp(10)
             and n.x1 >= lab.x2 - 2]
        out[name] = (lab, v[0] if v else None)
    return out


def value(s, name):
    t = table(s).get(name)
    return norm(t[1].text) if t and t[1] is not None else None


def header_chip(s):
    """The detail header's icon button (its description is refresh_icon or refresh_icon_busy)."""
    return s.first(desc=EN["refresh_icon"], pkg=pi()) or s.first(desc=EN["refresh_icon_busy"], pkg=pi())


def chip_box(n):
    """The 44 dp chip at the top start of the detail header's icon button."""
    side = min(n.x2 - n.x1, n.y2 - n.y1, ui.dp(44))
    return (n.x1, n.y1, n.x1 + side, n.y1 + side)


def list_chip_box(s, r):
    """The chip of a list row, as tall as the name and the username together, at the row's start: the row's end
    padding (12 dp) from its left edge, or from its right edge in a right-to-left layout, whichever is drawn."""
    texts = [n for n in s.nodes if n.pkg == pi() and n.text and r.x1 <= n.cx <= r.x2 and r.y1 <= n.cy <= r.y2]
    if len(texts) < 2:
        return None
    name, usr = sorted(texts, key=lambda n: n.y1)[:2]
    side = usr.y2 - name.y1
    pad = ui.dp(12)
    left = (r.x1 + pad, name.y1, r.x1 + pad + side, usr.y2)
    right = (r.x2 - pad - side, name.y1, r.x2 - pad, usr.y2)
    frame = ui.raw_frame()
    return left if ui.drawn(frame, *left) >= ui.drawn(frame, *right) else right


def reds(box_, frame=None):
    frame = frame or ui.raw_frame()
    return ui.red_pixels(frame, *box_)


def samples(frame, b):
    return [ui.pixel(frame, x, y) for y in range(b[1], b[3], 4) for x in range(b[0], b[2], 4)]


def differs(a, b):
    """The share of sampled pixels that differ by more than 40 in a channel."""
    n = sum(1 for p, q in zip(a, b) if max(abs(p[i] - q[i]) for i in range(3)) > 40)
    return n / max(1, len(a))


def favicon_lines(mark):
    return [ln for ln in kk_lines(mark) if "Favicon" in ln]


def kk_lines(mark):
    return [ln for ln in STATE["job"].log.lines(mark) if ln]


def bind(fn):
    """The step function with the job kept for the log helpers."""
    def run(job):
        STATE["job"] = job
        return fn(job)
    run.__doc__ = fn.__doc__
    return run


# ---------------------------------------------------------------- Settings

def settings(tag, fresh=True):
    main(tag, fresh)
    nav("nav_settings")
    time.sleep(1)
    return capture(tag)


def switch(label, tag=None):
    """(screen, label node, checkable row) of a switch row of the Settings tab, scrolled into view."""
    s, t = ui.scroll_to(text=label, pkg=pi())
    if tag:
        s = capture(tag)
        t = s.first(text=label, pkg=pi())
    h = holder(s, t, checkable=True) if t is not None else None
    return s, t, h


def set_switch(job, label, on, tag):
    s, t, h = switch(label)
    job.require(h is not None, f"the switch {label!r}")
    if h.checked != on:
        tap(t)
    s, t, h = switch(label, tag)
    return job.ok(h is not None and h.checked == on, f"{label!r} turned {'on' if on else 'off'}")


def section(job, heading, expand, tag):
    """Expands or collapses a Settings section by its header; the screen."""
    s, n = ui.scroll_to(text=EN[heading], pkg=pi(), up=True)
    if n is None:
        s, n = ui.scroll_to(text=EN[heading], pkg=pi(), up=False)
    job.require(n is not None, f"the section {EN[heading]!r}")
    explained = {"attestation_heading": "attestation_explanation_turn_off",
                 "settings_icons_heading": "settings_icon_taps_explanation"}.get(heading)
    shown = explained and s.has(regex="^" + re.escape(T(explained)[:30]), pkg=pi())
    if bool(shown) != expand:
        tap(n)
        time.sleep(1)
    return capture(tag)


# ---------------------------------------------------------------- trash

def trash_header(s):
    t = s.first(regex=TRASH_HEADER, pkg=pi())
    return t


def trash_count(s):
    t = trash_header(s)
    m = re.search(r"\d+", t.text) if t else None
    return int(m.group(0)) if m else 0


def header_now():
    """(screen, header node or None, count) with the trash header scrolled into view when there is one."""
    s, h = ui.scroll_to(timeout_swipes=5, regex=TRASH_HEADER, pkg=pi())
    return s, h, trash_count(s)


def expand_trash_if(name):
    """Expands the trash section when name's row is nowhere in the list (so the section is collapsed)."""
    s, r = find_row(name)
    if r is not None:
        return
    s, h, _ = header_now()
    if h is not None:
        tap(holder(s, h) or h)
        time.sleep(1)


def swipe(r, towards_start=True, rtl=False, ms=250):
    """A horizontal swipe on a row: towards its start (left in left-to-right) or its end, as a flick of ms
    milliseconds through the emulator's touchscreen (ui.flick)."""
    w, _ = ui.size()
    left = towards_start != rtl
    x1, x2 = (int(w * 0.85), int(w * 0.08)) if left else (int(w * 0.15), int(w * 0.92))
    ui.flick(x1, r.cy, x2, ms)
    time.sleep(1.5)


def swipe_no_effect(job, r, what, towards_start=True, rtl=False):
    """A swipe on row r that should change nothing, with kk.swipe_without_effect's proof that it arrived."""
    w, _ = ui.size()
    left = towards_start != rtl
    x1, x2 = (int(w * 0.85), int(w * 0.08)) if left else (int(w * 0.15), int(w * 0.92))
    return kk.swipe_without_effect(job, what, x1, r.cy, x2, pi())


def held_swipe(r, towards_start=True, rtl=False):
    """Starts a swipe that stays held at a third of the width; returns a function that moves back and lifts."""
    w, _ = ui.size()
    left = towards_start != rtl
    x0 = int(w * 0.8) if left else int(w * 0.2)
    x1 = x0 - w // 3 if left else x0 + w // 3
    ui.drag(x0, r.cy, x1, r.cy, 250, moves=5, lift=False)
    time.sleep(0.5)

    def release():
        ui.drag(x1, r.cy, x0, r.cy, 250, moves=5)
        time.sleep(1.5)
    return release, (min(x0, x1), max(x0, x1))


def search(text):
    s = dump()
    f = s.first(cls="EditText", pkg=pi())
    tap(f)
    if text:
        ui.type_text(text)
    kk.hide_ime()
    time.sleep(1)
    return dump()


def clear_search():
    s = dump()
    c = s.first(desc=EN["search_clear"], pkg=pi())
    if c is not None:
        tap(c)
    kk.hide_ime()
    time.sleep(1)
    return dump()


def swipe_row(job, what, find, locate, effect, towards_start=True, rtl=False, ms=250, first=None):
    """A swipe on a list row through kk.act_verified (the emulator sometimes misses a swipe). find() gives
    (screen, row) with the row scrolled into view, locate(screen) the row on a screen without scrolling, and
    effect(screen, lines) whether the expected effect came, with lines KeltKey's 'Trash:' lines since the swipe.
    The swipe counts as missed, and is repeated once, when the row is still at its place, no prompt shows and
    KeltKey logged no 'Trash:' line. first: the (screen, row) to swipe first. Returns (done, screen)."""
    st = {"r": (first or find())[1]}
    mark = job.log.mark(f"swipe {what}")

    def lines():
        return [ln for ln in job.log.lines(mark) if "Trash:" in ln]

    def act(n):
        if n == 2:
            st["r"] = find()[1]
        if st["r"] is not None:
            swipe(st["r"], towards_start, rtl, ms)
        st["s"] = dump()

    def untouched():
        now = locate(st["s"])
        return (st["r"] is not None and now is not None and abs(now.cy - st["r"].cy) < ui.dp(8) and not lines()
                and kk.prompt_title(st["s"]) is None)

    done = kk.act_verified(job, what, act, lambda: effect(st["s"], lines()), untouched)
    return done, st["s"]


def moved(lines):
    return any("moved to the trash" in ln for ln in lines)


def restored(lines):
    return any(" restored" in ln for ln in lines)


def swipe_passkey(job, name, what, effect, towards_start=True, rtl=False, ms=250, first=None):
    """swipe_row for name's passkey row in the Passkeys list."""
    return swipe_row(job, what, lambda: find_row(name), lambda s: row(s, name), effect, towards_start, rtl, ms, first)


def to_trash(job, name, tag, rtl=False, ms=250):
    """Moves name's working passkey to the trash with a swipe towards the start in the list (repeated once when
    the emulator missed it); returns the screen after it, captured as tag."""
    s, r = find_row(name)
    job.require(r is not None, f"{tag}: the row of {name}")
    swipe_passkey(job, name, f"{tag}: the swipe of {name} into the trash", lambda s, lines: not in_main(s, name) or moved(lines),
                  rtl=rtl, ms=ms, first=(s, r))
    return capture(tag)


def restore_in_section(job, name, tag, rtl=False, ms=250):
    """Restores name's ghost with a swipe towards the end (repeated once when the emulator missed it)."""
    expand_trash_if(name)
    s, r = find_row(name)
    job.require(r is not None, f"{tag}: the trash row of {name}")
    swipe_passkey(job, name, f"{tag}: the swipe of {name} out of the trash", lambda s, lines: in_main(s, name) or restored(lines),
                  towards_start=False, rtl=rtl, ms=ms, first=(s, r))
    return capture(tag)


MARK = "|".join("^" + pattern(raw["ghost_row_a11y"]) for raw in (EN_RAW, AR_RAW))


def ghost_marks(s, r):
    """The auto_delete marks (ghost_row_a11y) inside row r."""
    return [n for n in s.nodes if n.pkg == pi() and re.search(MARK, n.desc) and r.y1 <= n.cy <= r.y2]


def in_main(s, name):
    """Whether name's row is on screen as a working passkey (no mark)."""
    r = row(s, name)
    return r is not None and not ghost_marks(s, r)


def in_trash(s, name):
    """Whether name's row is on screen as a ghost (with the mark)."""
    r = row(s, name)
    return r is not None and bool(ghost_marks(s, r))


# ---------------------------------------------------------------- steps

def step1(job):
    """277: attestation off after installation; the setup's passkey was registered with SETTING_OFF and tag none;
    a value turned on survives a force-stop."""
    label = EN["attestation_toggle"]
    settings("1-settings")
    s, t, h = switch(label, "1-attestation")
    job.require(h is not None, "the attestation switch")
    job.ok(not h.checked, f"after installation the switch is off (checked={h.checked})")
    s = section(job, "attestation_heading", True, "1-explained")
    s, n = ui.scroll_to(regex="^" + re.escape(T("attestation_explanation_turn_off")[:40]), pkg=pi())
    job.ok(n is not None and norm(n.text) == T("attestation_explanation_turn_off"),
           f"the explanation says it is off after installation: {n.text[:80] if n else None!r}")
    section(job, "attestation_heading", False, "1-collapsed")
    reg = grep(job.log.lines(), r"Authenticator: registered ")
    job.ok(bool(reg) and "decision=SETTING_OFF" in reg[0] and "tag=NONE" in reg[0],
           f"the setup's registration (switch off): {short(reg[:1])}")
    set_switch(job, label, True, "1-on")
    settings("1-force-stopped")
    s, t, h = switch(label, "1-on-after-force-stop")
    job.ok(h is not None and h.checked, "turned on, the switch is still on after a force-stop")
    set_switch(job, label, False, "1-off")
    job.info("the privacy policy is the insecure build's stub (G2 step 1), so its attestation sentence is not shown")


def step2(job):
    """406, 2, 3, 13: a registration and two sign-ins through I; one prompt; the Software pill with the red
    crossed-out padlock and its explanation; the red KeltKey chip; the sign counter."""
    p = pi()
    name = user("a")
    with Site(job) as web:
        r = register(job, web, name, None, "2-register")
        job.require(r["ok"], f"registration through {app()!r}: {r['rec'].get('error') or 'no response'}")
        job.ok(r["offered"], f"Android's sheet offers {app()!r} (check 2)")
        job.ok(any(re.search(r"(?i)success", ln) for ln in r["answer"]), f"webauthn.io: {r['answer']}")
        job.ok(len(prompts(r["steps"])) == 1, f"one prompt: {prompts(r['steps'])}")
        a = grep(r["lines"], r"HardwareKeyStore: accepting a key outside secure hardware .*; insecure build")
        g = grep(r["lines"], rf"Authenticator: registered \S+ for {re.escape(SITE)} \(SOFTWARE\)")
        job.ok(bool(a) and bool(g), f"log: {short(a[:1])} {short(g[:1])}")
        att = ui.attestation(r["rec"]["attestationObject"])
        job.info(f"response: fmt {att['fmt']}, AAGUID {att['authData'].get('aaguid')}, flags {att['authData']}, "
                 f"extensions {r['rec'].get('ext')}")
        STATE["a"] = r
        counts = []
        STATE["a_signins"] = []
        for k in (1, 2):
            g = sign_in(job, web, name, f"2-signin-{k}")
            job.ok(g["ok"] and g["rec"].get("id") == r["rec"].get("id"),
                   f"sign-in {k}: {g['rec'].get('error') or 'credential ' + str(g['rec'].get('id'))}; "
                   f"KeltKey offered: {g['offered']} (check 3)")
            counts.append(g["count"])
            STATE["a_signins"].append(g)
    job.ok(None not in counts and counts[1] == counts[0] + 1, f"the sign counter goes up by 1: {counts}")
    s = open_detail(name, "2")
    job.require(s is not None, f"the detail screen of {name}")
    pill = s.first(text=EN["security_level_software"], pkg=p)
    job.require(pill is not None, "the level pill 'Software'")
    hb = holder(s, pill) or pill
    frame = ui.raw_frame()
    kk.crop(frame, "2-pill", hb.x1 - 10, hb.y1 - 10, hb.x2 + 10, hb.y2 + 10)
    red = ui.red_pixels(frame, hb.x1, hb.y1, pill.x1, hb.y2)
    job.ok(red >= 20, f"the pill's red crossed-out padlock: {red} red pixels before its label")
    chip = header_chip(s)
    job.require(chip is not None, "the header's chip")
    cb = chip_box(chip)
    kk.crop(frame, "2-header-chip", *cb)
    job.ok(ui.red_pixels(frame, *cb) >= 300, f"the detail header's KeltKey chip is red ({ui.red_pixels(frame, *cb)} red "
                                             f"pixels)")
    job.ok(value(s, "label_sign_counter") == str(counts[1]),
           f"the detail screen's sign counter {value(s, 'label_sign_counter')!r} (last signCount {counts[1]})")
    tap(hb)
    s2 = wait(lambda s: s.has(regex="^" + re.escape(T("explain_software")[:40]), pkg=p)
              or s.has(desc_contains=T("explain_software")[:40], pkg=p), 10, tag="2-explanation")
    body = None
    if s2 is not None:
        body = s2.first(regex="^" + re.escape(T("explain_software")[:40]), pkg=p)
    job.ok(body is not None and norm(body.label) == T("explain_software"),
           f"the pill's explanation: {body.label[:80] if body else None!r}")
    key(4)
    key(4)
    s = wait(lambda s: s.has(text=name, pkg=p) and not is_detail(s), 10) or dump()
    r_ = row(s, name)
    if job.ok(r_ is not None, "back on the list"):
        b = list_chip_box(s, r_)
        frame = ui.raw_frame()
        if b:
            kk.crop(frame, "2-list-chip", *b)
        job.ok(b is not None and ui.red_pixels(frame, *b) >= 300,
               f"the list row's KeltKey chip is red ({ui.red_pixels(frame, *b) if b else '?'} red pixels)")
    job.info("the list rows show two lines (check 29); the sign counter is on the detail screen (check 13)")


def step3(job):
    """265, 330: no Favicon line and the KeltKey chip after a new passkey, also in airplane mode; the prompt titles;
    no app-list download, no waiting state."""
    p = pi()
    r = STATE.get("a")
    job.require(r is not None, "step 2's registration")
    fav = favicon_lines(r["mark"])
    job.ok(not fav, f"no Favicon line since step 2's registration ({short(fav[:2])})")
    want_c, want_g = T("prompt_create_title", SITE), T("prompt_get_title", SITE)
    titles = [x for x in prompts(r["steps"])]
    job.ok(len(titles) == 1 and repr(want_c) in titles[0], f"the create prompt's title {titles} ({want_c!r})")
    gs = [x for g in STATE.get("a_signins", []) for x in prompts(g["steps"])]
    job.ok(len(gs) == 2 and all(repr(want_g) in x for x in gs), f"the sign-in prompts' titles {gs} ({want_g!r})")
    dal = grep(kk_lines(r["mark"]), r"DAL:|AppCheck|app list")
    job.ok(not dal, f"no app-list download ({short(dal[:2])})")
    waiting = [x for x in r["steps"] + [y for g in STATE.get("a_signins", []) for y in g["steps"]]
               if T("app_check_downloading", SITE)[:20] in x]
    job.ok(not waiting, f"no waiting state in the sheets ({waiting[:1]})")
    # A passkey made while the phone is offline: the page makes the create call itself.
    name = user("air")
    job.used(name)
    with Site(job) as web:
        mark = job.log.mark("3 airplane")
        web.hold_autofill()
        sh("cmd connectivity airplane-mode enable")
        time.sleep(4)
        try:
            rec, steps, offered = web.create(SITE, name, "3-airplane")
        finally:
            sh("cmd connectivity airplane-mode disable")
            time.sleep(4)
    job.ok(bool(rec and rec.get("attestationObject")), f"in airplane mode a passkey is created: "
                                                       f"{(rec or {}).get('error') or 'yes'}; sheet {steps}")
    s = to_list("3-list")
    job.ok(not s.has(text=EN["passkey_icons_offer_title"], pkg=p) and not s.has(text=EN["icon_tap_title"], pkg=p),
           "no dialog opens by itself")
    s, rr = find_row(name, "3-row")
    if job.ok(rr is not None, f"the airplane-mode passkey {name} is listed"):
        b = list_chip_box(s, rr)
        n = reds(b) if b else 0
        job.ok(n >= 300, f"its row shows the KeltKey chip ({n} red pixels)")
    fav = favicon_lines(mark)
    job.ok(not fav, f"no Favicon line for the airplane-mode passkey ({short(fav[:2])})")


def snackbar(s):
    return s.first(text=EN["passkey_icons_snackbar"], pkg=pi())


def wait_snackbar(timeout=8, tag=None):
    return wait(lambda s: snackbar(s) is not None, timeout, tag=tag)


def new_passkey(job, key_, tag):
    name = user(key_)
    with Site(job) as web:
        r = register(job, web, name, None, tag)
    job.require(r["ok"], f"{tag}: registration of {name}", seen=r["rec"].get("error") or "no response")
    return r


A11Y_TIMEOUT = "accessibility_interactive_ui_timeout_ms"


def long_snackbar(job, on):
    """Android's "Time to take action" (Accessibility timeout) at 30 s, or back as it was: a Snackbar with an action
    (Show) then lasts 30 s instead of 10 s, so the harness's slow dumps neither miss it on Settings nor take its
    time-out for a swipe. The setting is Android's, not KeltKey's."""
    if on:
        STATE["a11y_timeout"] = sh(f"settings get secure {A11Y_TIMEOUT}").strip()
        sh(f"settings put secure {A11Y_TIMEOUT} 30000")
    elif STATE.get("a11y_timeout") in (None, "", "null"):
        sh(f"settings delete secure {A11Y_TIMEOUT}")
    else:
        sh(f"settings put secure {A11Y_TIMEOUT} {STATE['a11y_timeout']}")
    job.info(f"Time to take action: {sh(f'settings get secure {A11Y_TIMEOUT}').strip()} ms")


def with_snackbar(tag):
    """A new start of I to its start view (Passkeys), read as soon as it shows, since the Snackbar lasts 10 s; the
    screen with the Snackbar, or the start view without it."""
    kk.start(pi())
    s = kk.to_main(pi(), tag)
    if snackbar(s) is None:
        s = wait_snackbar(4) or s
    ui.screenshot(tag)
    return s


def step4(job):
    """266, 267: the Snackbar after a new passkey; its time-out, its swipe and Show; it waits on other screens;
    Missing site icons, its choices; Download."""
    p = pi()
    # (a) time-out, and waiting on the detail screen, a received code's check screen and the add screens
    new_passkey(job, "b", "4-b")
    sb = with_snackbar("4-a-list")
    job.ok(snackbar(sb) is not None and sb.has(text=EN["passkey_icons_show"], pkg=p),
           "returning to KeltKey shows 'New passkeys without a site icon' with Show")
    rr = row(sb, u("b"))
    if rr is not None:
        tap(rr)
        s = wait(is_detail, 10, tag="4-a-detail")
        time.sleep(12)
        s = capture("4-a-detail-later")
        job.ok(s is not None and snackbar(s) is None, "no Snackbar on the passkey's details")
        key(4)
        job.ok(wait_snackbar(6, tag="4-a-back") is not None, "back on the list, the Snackbar shows again")
    account = f"g3link-{kk.RUN_ID[-6:]}"
    link = f"otpauth://totp/G3:{account}?secret={SECRET}&issuer=G3"
    job.used(account, SECRET, link)
    sh(f"am start -a android.intent.action.VIEW -d '{link}' -p {p}")
    ui.answer_prompt("4-a-link-prompt", timeout=15)          # showing the received code asks first
    s = wait(lambda s: s.has(text=EN["code_confirm"], pkg=p), 15, tag="4-a-check-screen")
    if job.ok(s is not None, "a received link shows the check screen"):
        time.sleep(12)
        s = capture("4-a-check-later")
        job.ok(snackbar(s) is None, "no Snackbar on the check screen")
        for _ in range(3):
            key(4)
            time.sleep(1)
            if kk.main_shown(dump(), p):
                break
        nav("nav_passkeys")
        job.ok(wait_snackbar(6, tag="4-a-after-check") is not None, "after the check screen, the Snackbar shows")
    nav("nav_codes")
    s = dump()
    add = s.first(desc=EN["add_code"], pkg=p)
    if job.ok(add is not None, "the Codes tab's +"):
        tap(add)
        time.sleep(2)
        s = capture("4-a-camera")
        deny = s.first(regex=r"(?i)^don.t allow$")
        job.ok(snackbar(s) is None, "no Snackbar on the camera screen")
        if deny is not None:
            tap(deny)
            time.sleep(1)
        ui.tap_text(dump(), text=EN["use_text_instead"], pkg=p)
        time.sleep(12)
        s = capture("4-a-typing")
        job.ok(s.has(cls="EditText", pkg=p) and snackbar(s) is None, "no Snackbar on the typing screen")
        for _ in range(3):
            key(4)
            time.sleep(1)
            if kk.main_shown(dump(), p):
                break
        nav("nav_passkeys")
        job.ok(wait_snackbar(6, tag="4-a-after-typing") is not None, "after the add screens, the Snackbar shows")
    gone = wait(lambda s: snackbar(s) is None, 20, tag="4-a-timed-out")
    job.ok(gone is not None, "the Snackbar ends after its time-out")
    to_list("4-a-fresh")
    time.sleep(4)
    job.ok(snackbar(dump()) is None, "after the time-out, a fresh start shows no Snackbar")
    # From (b) on, Android's 'Time to take action' lengthens the Snackbar (long_snackbar).
    long_snackbar(job, True)
    try:
        # (b) a swipe ends it
        new_passkey(job, "c", "4-c")
        sb = with_snackbar("4-b-list")
        if job.ok(snackbar(sb) is not None, "a new passkey: the Snackbar again"):
            sn = snackbar(sb)
            w, _ = ui.size()
            # The long time-out rules out the Snackbar's end before a repeated swipe.
            st = {}

            def act(k):
                ui.flick(w // 3, sn.cy, w - 10, 200)
                time.sleep(2)
                st["left"] = snackbar(capture(f"4-b-swiped-{k}"))

            job.ok(kk.act_verified(job, "the swipe on the Snackbar", act, lambda: st["left"] is None),
                   "a swipe dismisses it")
            to_list("4-b-fresh")
            time.sleep(4)
            job.ok(snackbar(dump()) is None, "after the swipe, a fresh start shows no Snackbar")
        # (c) Show: the list of missing site icons
        new_passkey(job, "d", "4-d")
        mark = job.log.mark("4 show")
        sb = with_snackbar("4-c-list")
        job.require(snackbar(sb) is not None, "a new passkey: the Snackbar again")
        ui.tap_text(sb, text=EN["passkey_icons_show"], pkg=p)
        s = wait(lambda s: s.has(text=EN["passkey_icons_offer_title"], pkg=p), 10, tag="4-c-offer")
        job.require(s is not None, "Show opens 'Missing site icons'")
        n = 1 + sum(1 for k in ("a", "air", "b", "c", "d") if u(k))     # the setup's passkey and the group's so far
        site_row = s.first(text=kk.fmt(PLURALS["passkey_icons_offer_site"]["other"], SITE, n), pkg=p) \
            or s.first(regex="^" + re.escape(SITE), pkg=p)
        job.ok(site_row is not None, f"one ticked row for {SITE} ({site_row.text if site_row else None!r}; "
                                     f"{n} passkeys without an icon)")
        texts = kk.texts_of(s, p)
        job.ok(EN["passkey_icons_offer_body"] in texts, "the text 'Select sites to download from:'")
        job.info(f"one site only, so no 'All' row: {EN['passkey_icons_offer_all'] in texts}")
        dl = s.first(text=kk.fmt(EN_RAW["download_count"], 1), pkg=p)
        job.ok(dl is not None, f"'Download (1)' ({[t for t in texts if t.startswith(EN['download'])]})")
        job.ok(not favicon_lines(mark), "nothing is fetched before Download")
        if site_row is not None:
            box_ = holder(s, site_row, checkable=True) or site_row
            tap(box_)
            s = capture("4-c-unticked")
            b = s.first(text=EN["download"], pkg=p)
            job.ok(b is not None and not enabled(s, b), f"unticked: 'Download' disabled ({b})")
            tap(box_)
            s = capture("4-c-ticked")
        ui.tap_text(s, text=EN["cancel"], pkg=p)
        s = capture("4-c-cancelled")
        job.ok(not s.has(text=EN["passkey_icons_offer_title"], pkg=p) and snackbar(s) is None,
               "Cancel closes the list; Show ended the Snackbar")
        for how in ("back", "outside"):
            s = settings(f"4-c-settings-{how}")
            s = section(job, "settings_icons_heading", True, f"4-c-icons-{how}")
            s, show = ui.scroll_to(text=EN["passkey_icons_show"], pkg=p)
            if not job.ok(show is not None, f"Settings: 'Passkeys without a site icon' with Show ({how})"):
                break
            tap(show)
            s = wait(lambda s: s.has(text=EN["passkey_icons_offer_title"], pkg=p), 10, tag=f"4-c-offer-{how}")
            if how == "back":
                key(4)
            else:
                tap(*ui.outside())
            s = capture(f"4-c-closed-{how}")
            job.ok(not s.has(text=EN["passkey_icons_offer_title"], pkg=p), f"{how} closes the list")
        job.ok(not favicon_lines(mark),
               f"Cancel, back and an outside tap download nothing ({short(favicon_lines(mark)[:2])})")
        settings_snackbar(job)
    finally:
        long_snackbar(job, False)
    s, show = ui.scroll_to(text=EN["passkey_icons_show"], pkg=p)
    job.require(show is not None, "Show in Settings")
    tap(show)
    s = wait(lambda s: s.has(text=EN["passkey_icons_offer_title"], pkg=p), 10, tag="4-c-offer-download")
    ui.tap_text(s, regex="^" + re.escape(EN["download"]), pkg=p)
    time.sleep(8)
    lines = grep(favicon_lines(mark), r"Favicon offer")
    job.ok(bool(lines) and all(SITE in ln for ln in lines), f"Download fetches the icon of {SITE}: {short(lines[:3])}")
    s = to_list("4-c-after-download", fresh=False)
    s, rr = find_row(u("d"))
    if rr is not None:
        b = list_chip_box(s, rr)
        job.info(f"after the download, {u('d')}'s chip has {reds(b) if b else '?'} red pixels")


def settings_snackbar(job):
    """267's last clause: closing the list from Settings leaves a shown Snackbar until it ends. I stays on its
    Settings tab, Show in view, while Chrome makes a new passkey; brought back to the front without a new start, I
    shows the Snackbar on Settings (30 s by long_snackbar), where Settings' Show opens the list and back closes it."""
    p = pi()
    s, show = ui.scroll_to(text=EN["passkey_icons_show"], pkg=p)
    _, h = ui.size()
    if show is not None and show.cy > h * 0.55:          # above the Snackbar's place at the bottom
        ui.swipe_up(0.25)
        s, show = ui.scroll_to(text=EN["passkey_icons_show"], pkg=p)
    job.require(show is not None, "Settings' Show in view before the new passkey")
    new_passkey(job, "sb", "4-sb")
    sh(f"monkey -p {p} -c android.intent.category.LAUNCHER 1")
    s = wait_snackbar(8, tag="4-sb-settings")
    seen_at = time.time()
    sn = snackbar(s) if s is not None else None
    shows = [n for n in s.nodes if n.pkg == p and n.text == EN["passkey_icons_show"]
             and abs(n.cy - sn.cy) > ui.dp(40)] if sn is not None else []
    job.require(sn is not None and shows, "back in front, the Snackbar shows on the Settings tab, beside its Show",
                seen=f"Snackbar {sn is not None}, Settings' Show {len(shows)}")
    tap(shows[0])
    s = wait(lambda s: s.has(text=EN["passkey_icons_offer_title"], pkg=p), 6, tag="4-sb-offer")
    job.require(s is not None, "Settings' Show opens 'Missing site icons' while the Snackbar shows")
    key(4)
    closed = time.time()
    s = capture("4-sb-closed")
    job.ok(not s.has(text=EN["passkey_icons_offer_title"], pkg=p) and snackbar(s) is not None,
           "back closes the list; the Snackbar is still shown",
           seen=f"list {s.has(text=EN['passkey_icons_offer_title'], pkg=p)}, Snackbar {snackbar(s) is not None}")
    gone = wait(lambda s: snackbar(s) is None, 40, tag="4-sb-ended")
    job.ok(gone is not None, "then the Snackbar ends after its time-out")
    job.info(f"the Snackbar ended {time.time() - closed:.1f} s after the list was closed, "
             f"{time.time() - seen_at:.1f} s after it was first read")


def page_texts():
    pages = [STATE["a"]["page"]] + [g["page"] for g in STATE.get("a_signins", [])]
    return "\n".join(pages)


def step5(job):
    """6, 12: BE=0, BS=0 and "device bound credential"; "device-bound passkey" (credProps)."""
    r = STATE.get("a")
    job.require(r is not None, "step 2's registration")
    ad = ui.attestation(r["rec"]["attestationObject"])["authData"]
    job.ok(not ad["BE"] and not ad["BS"], f"authenticator data BE={ad['BE']} BS={ad['BS']}")
    job.ok((r["rec"].get("ext") or {}).get("credProps", {}).get("rk") is True,
           f"credProps rk: {r['rec'].get('ext')}")
    text = page_texts()
    desc = kk.page_line(text, r"(?i)device[- ]bound|synced|multi-device|discoverab")
    job.ok(re.search(r"(?i)device[- ]bound (credential|passkey)", text) is not None,
           f"webauthn.io describes the credential as device-bound: {desc} (its current wording for BE=0)")
    job.ok(re.search(r"(?i)device[- ]bound passkey", text) is not None and "unknown discoverability" not in text.lower(),
           "webauthn.io shows 'device-bound passkey', not 'unknown discoverability'")


def step6(job):
    """4: registering the same account again is refused with error_credential_excluded."""
    name = u("a")
    job.require(name is not None, "step 2's passkey")
    with Site(job) as web:
        seen = drive(job, web, "6", "Register", "register-button", name, watch=EN["error_credential_excluded"])
    job.ok(seen["watched"] is not None, f"KeltKey shows {EN['error_credential_excluded']!r}")
    job.ok(not seen["prompts"], f"no prompt ({seen['prompts']})")
    job.ok(bool(seen["rec"].get("error")), f"webauthn.io's create call fails: {seen['rec'].get('error')}")
    s = to_list("6-list")
    rows = [n for n in s.nodes if n.pkg == pi() and n.text == name]
    job.ok(len(rows) == 1, f"one passkey of {name} in the list ({len(rows)})")


def step7(job):
    """26, 181: the Attestation section and switch; label and switch toggle; it survives a force-stop; with it off a
    direct registration gives SETTING_OFF, none and tag NONE, with no fallback WARN."""
    p = pi()
    label = EN["attestation_toggle"]
    settings("7-settings")
    s = section(job, "attestation_heading", False, "7-collapsed")
    s, t, h = switch(label, "7-collapsed-switch")
    head = s.first(text=EN["attestation_heading"], pkg=p)
    job.ok(h is not None and head is not None and h.y1 > head.y2, "collapsed, the switch shows below the header")
    s = section(job, "attestation_heading", True, "7-expanded")
    paras = [T("attestation_explanation"), T("attestation_explanation_turn_off")]
    seen = kk.collect(p)
    job.ok(all(any(x == y for y in seen) for x in paras), "expanded: both attestation paragraphs")
    section(job, "attestation_heading", False, "7-collapsed-again")
    s, t, h = switch(label)
    job.require(h is not None, "the switch row")
    was = h.checked
    tap(t)                                          # the label
    s, t, h = switch(label, "7-label-tapped")
    job.ok(h.checked != was, f"a tap on the label toggles it ({was} -> {h.checked})")
    tap(h.x2 - ui.dp(30), h.cy)                    # the switch at the row's end
    s, t, h = switch(label, "7-switch-tapped")
    job.ok(h.checked == was, f"a tap on the switch toggles it back ({h.checked})")
    set_switch(job, label, True, "7-on")
    settings("7-force-stopped-on")
    job.ok(switch(label)[2].checked, "on survives a force-stop")
    set_switch(job, label, False, "7-off")
    settings("7-force-stopped-off")
    job.ok(not switch(label)[2].checked, "off survives a force-stop")
    name = user("e")
    with Site(job) as web:
        r = register(job, web, name, "direct", "7-direct")
    job.require(r["ok"], f"direct registration with attestation off: {r['rec'].get('error')}")
    job.ok(r["rec"].get("attestation") == "direct", f"webauthn.io asked for {r['rec'].get('attestation')!r}")
    a = ui.attestation(r["rec"]["attestationObject"])
    job.ok(a["fmt"] == "none", f"the response's fmt {a['fmt']!r}")
    reg = grep(r["lines"], r"Authenticator: registered ")
    job.ok(bool(reg) and "decision=SETTING_OFF, attestation=none" in reg[0] and "tag=NONE" in reg[0],
           f"log: {short(reg[:1])}")
    fb = grep(r["lines"], r"android-key unavailable")
    job.ok(not fb, f"no fallback WARN ({short(fb[:1])})")
    s = open_detail(name, "7-detail")
    job.ok(s is not None and value(s, "label_attestation_tag") == EN["attestation_tag_none"],
           f"the passkey is tagged {value(s, 'label_attestation_tag') if s else None!r}")
    job.info("a direct registration through a QR code needs a second device (check 26's QR part)")


def step8(job):
    """407: with attestation on, direct and none answer none with the all-zero AAGUID, tag NONE, no Attested pill."""
    label = EN["attestation_toggle"]
    settings("8-settings")
    set_switch(job, label, True, "8-on")
    names = {}
    try:
        with Site(job) as web:
            for att, k in (("direct", "f"), ("none", "g")):
                name = user(k)
                r = register(job, web, name, att, f"8-{att}")
                if not job.ok(r["ok"], f"{att}: registration {r['rec'].get('error') or 'ok'}"):
                    continue
                a = ui.attestation(r["rec"]["attestationObject"])
                job.ok(r["rec"].get("attestation") == att, f"{att}: the site asked for {r['rec'].get('attestation')!r}")
                job.ok(a["fmt"] == "none" and a["authData"].get("aaguid") == ZERO_AAGUID and not a["attStmtKeys"],
                       f"{att}: fmt {a['fmt']!r}, attStmt {a['attStmtKeys']}, AAGUID {a['authData'].get('aaguid')}")
                reg = grep(r["lines"], r"Authenticator: registered ")
                if att == "direct":
                    fb = grep(r["lines"], rf"Authenticator: android-key unavailable \(\w+\) for {re.escape(SITE)}; "
                                          r"answering none")
                    job.ok(bool(fb), f"direct: the fallback line {short(fb[:1])}")
                    job.ok(bool(reg) and "decision=RP_REQUESTED, attestation=none" in reg[0] and "tag=NONE" in reg[0],
                           f"direct: {short(reg[:1])}")
                else:
                    job.ok(bool(reg) and "decision=NONE_REQUESTED, attestation=none" in reg[0] and "tag=NONE" in reg[0],
                           f"none: {short(reg[:1])}")
                names[att] = name
    finally:
        settings("8-settings-off")
        set_switch(job, label, False, "8-off")
    for att, name in names.items():
        s = open_detail(name, f"8-{att}")
        if not job.ok(s is not None, f"{att}: the detail screen"):
            continue
        job.ok(not s.has(text=EN["attestation_pill"], pkg=pi()) and value(s, "label_attestation_tag") == EN["attestation_tag_none"],
               f"{att}: no 'Attested' pill; tag {value(s, 'label_attestation_tag')!r}")


def step9(job):
    """29, 31, 32, 33: list rows, the detail card, the pill explanation, back and scroll position, rotation, the
    counter and Last used updating after a sign-in."""
    p = pi()
    s = to_list("9-list")
    for k in ("a", "b", "e"):
        s, r = find_row(u(k))
        if not job.ok(r is not None, f"the row of {u(k)}"):
            continue
        texts = row_texts(s, r)
        trash = [n for n in s.nodes if n.pkg == p and n.desc == EN["delete"] and r.y1 <= n.cy <= r.y2]
        job.ok(len(texts) == 2 and texts[1] == u(k) and not trash,
               f"{u(k)}: two lines {texts}, no delete icon")
        b = list_chip_box(s, r)
        job.ok(b is not None and b[0] < r.x1 + ui.dp(30), f"{u(k)}: the icon at the row's start spans both lines ({b})")
    s, r = find_row(u("b"))
    tap(r.x2 - ui.dp(20), r.cy)
    s = wait(is_detail, 10, tag="9-detail-b")
    job.ok(s is not None, "a tap at the row's end opens the detail screen")
    key(4)
    s = open_detail(u("a"), "9-a")
    job.require(s is not None, "the detail screen")
    t = table(s)
    labels = [t[n][0] for n in LABELS if n in t]
    vals = [t[n][1] for n in LABELS if n in t and t[n][1] is not None]
    job.ok(len(labels) == 6 and all(l.text.endswith(":") for l in labels), f"six labels ending in ':' "
                                                                           f"{[l.text for l in labels]}")
    job.ok(len(vals) == 6 and max(v.x1 for v in vals) - min(v.x1 for v in vals) <= 3,
           f"the values share one column (x {sorted({v.x1 for v in vals})})")
    job.ok(value(s, "label_url") == SITE, f"URL: {value(s, 'label_url')!r}")
    chip = header_chip(s)
    names = [n for n in s.nodes if n.pkg == p and n.text and chip and n.y1 >= chip.y1 - 5 and n.y2 <= chip.y2 + ui.dp(10)
             and n.x1 > chip.x2 - 5]
    name_node = names[0] if names else None
    pill = s.first(text=EN["security_level_software"], pkg=p)
    ph = holder(s, pill) if pill else None
    if name_node and labels and ph:
        job.ok(abs(labels[0].x1 - name_node.x1) <= ui.dp(4) and abs(ph.x1 - name_node.x1) <= ui.dp(4),
               f"the pills (x {ph.x1}) and the table (x {labels[0].x1}) align with the name (x {name_node.x1}); "
               f"the icon in its own column (x {chip.x1})")
    title = [n for n in s.nodes if n.pkg == p and n.text and n.y2 < (chip.y1 if chip else 400) and n.text != app()]
    job.ok(bool(title) and name_node is not None and norm(title[0].text) == norm(name_node.text),
           f"the top bar's title {title[0].text if title else None!r} is the name {name_node.text if name_node else None!r}")
    for dark in (False, True):
        if dark:
            kk.night(True)
            s = wait(is_detail, 10, tag="9-dark") or dump()
        d = s.first(desc=EN["delete"], pkg=p)
        n = ui.red_pixels(ui.raw_frame(), d.x1, d.y1, d.x2, d.y2, dark) if d else 0
        job.ok(n >= 20, f"the top bar's delete icon is red in the {'dark' if dark else 'light'} theme ({n} pixels)")
    kk.night(False)
    s = wait(is_detail, 10) or dump()
    # 32: the Software pill's explanation and how it closes
    pill = s.first(text=EN["security_level_software"], pkg=p)
    ph = holder(s, pill) or pill
    job.ok(ph.y2 - ph.y1 >= ui.dp(48) - 3, f"the pill's touch target is {round((ph.y2 - ph.y1) / ui.density())} dp tall")
    for how in ("scrim", "itself", "back"):
        tap(ph)
        s2 = wait(lambda s: s.has(regex="^" + re.escape(T("explain_software")[:40]), pkg=p), 8, tag=f"9-explain-{how}")
        if not job.ok(s2 is not None, f"the explanation opens ({how})"):
            continue
        if how == "scrim":
            heads = [n for n in s2.nodes if n.pkg == p and n.text == EN["security_level_software"]]
            buttons = [n for n in s2.nodes if n.pkg == p and n.cls.endswith("Button")]
            job.ok(bool(heads) and not buttons, f"titled 'Software', no button ({len(buttons)} buttons)")
            tap(*ui.outside())
        elif how == "itself":
            b = s2.first(regex="^" + re.escape(T("explain_software")[:40]), pkg=p)
            tap(b)
        else:
            key(4)
        s3 = capture(f"9-closed-{how}")
        job.ok(not s3.has(regex="^" + re.escape(T("explain_software")[:40]), pkg=p) and is_detail(s3),
               f"a tap on the {how} closes it" if how != "back" else "back closes it")
    job.info("the StrongBox, TEE, Attested and Broken explanations need hardware keys, attestation or a removed "
             "screen lock (G8 step 3 reads Broken)")
    # 33: back keeps the list's scroll position; rotation; live update
    s = to_list("9-scroll")
    ui.swipe_up(0.3)
    s = capture("9-scrolled")
    rows = sorted([row(s, x) for x in STATE["users"].values() if row(s, x) is not None], key=lambda n: n.y1)
    if job.ok(len(rows) >= 2, f"{len(rows)} rows on screen"):
        first = [n.text for n in s.nodes if n.pkg == p and n.text in STATE["users"].values()]
        target = rows[1]
        for how in ("arrow", "system"):
            tap(target)
            d = wait(is_detail, 10, tag=f"9-detail-{how}")
            if d is None:
                job.ok(False, f"the detail screen ({how})")
                break
            if how == "arrow":
                tap(d.first(desc=EN["back"], pkg=p))
            else:
                key(4)
            s2 = capture(f"9-back-{how}")
            again = [n.text for n in s2.nodes if n.pkg == p and n.text in STATE["users"].values()]
            job.ok(again == first, f"back by {how}: the list at the same position ({again[:3]} vs {first[:3]})")
    s = open_detail(u("a"), "9-live")
    job.require(s is not None, "the detail screen for the live update")
    kk.rotate(1)
    s2 = capture("9-rotated")
    job.ok(is_detail(s2), "the detail screen survives a rotation")
    kk.rotate(0)
    s = wait(is_detail, 10) or dump()
    before = value(s, "label_sign_counter"), value(s, "label_last_used")
    with Site(job) as web:
        g = sign_in(job, web, u("a"), "9-signin")
    job.require(g["ok"], "a sign-in on webauthn.io")
    kk.launcher_start(pi())
    s = wait(is_detail, 10, tag="9-after-signin") or dump()
    after = value(s, "label_sign_counter"), value(s, "label_last_used")
    job.ok(is_detail(s) and after[0] == str(g["count"]) and after[1] not in (None, EN["never"]),
           f"without a restart, the counter and Last used update: {before} -> {after} (signCount {g['count']})")


def edit_dialog(s):
    return s.first(text=EN["edit_name_title"], pkg=pi()) is not None and s.first(cls="EditText", pkg=pi()) is not None


def open_editor(tag):
    s = dump()
    ui.tap_text(s, desc=EN["edit_name"], pkg=pi())
    return wait(edit_dialog, 8, tag=tag)


def field_text(s):
    f = s.first(cls="EditText", pkg=pi())
    return f.text if f else None


def header_name(s):
    chip = header_chip(s)
    names = [n for n in s.nodes if n.pkg == pi() and n.text and chip and chip.y1 - 5 <= n.y1 <= chip.y2 and n.x1 > chip.x2 - 5]
    return names[0].text if names else None


def step10(job):
    """41: the rename dialog: the whole name selected, the keyboard, renaming, whitespace -> Default, both errors,
    Cancel, outside tap, back, rotation keeping the text."""
    p = pi()
    s = open_detail(u("a"), "10")
    job.require(s is not None, "the detail screen")
    original = header_name(s)
    s = open_editor("10-open")
    job.require(s is not None, "the pencil opens 'Edit name'")
    job.ok(field_text(s) == original and kk.ime_shown(), f"the field holds {field_text(s)!r}, the keyboard is open")
    ui.type_text("Z")
    s = capture("10-typed")
    job.ok(field_text(s) == "Z", f"typing replaces the whole name, so it was all selected ({field_text(s)!r})")
    for _ in range(3):
        key(67)
    ui.type_text("Renamed")
    kk.hide_ime()
    ui.tap_text(dump(), text=EN["save"], pkg=p)
    s = wait(lambda s: is_detail(s) and not edit_dialog(s), 8, tag="10-renamed") or dump()
    job.ok(header_name(s) == "Renamed", f"renamed: {header_name(s)!r}")
    s = open_editor("10-spaces")
    ui.type_text("   ")
    s = capture("10-spaces-typed")
    d = s.first(text=EN["name_default"], pkg=p)
    job.ok(d is not None and enabled(s, d), "whitespace only: the button reads 'Default'")
    if d is not None:
        tap(d)
    s = wait(lambda s: is_detail(s) and not edit_dialog(s), 8, tag="10-default") or dump()
    job.ok(header_name(s) == original, f"Default restores {original!r} ({header_name(s)!r})")
    s = open_editor("10-long")
    for _ in range(5):
        ui.type_text("L" * 13)                 # in parts: a long `input text` loses characters
    s = capture("10-long-typed")
    err = kk.fmt(PLURALS["name_error_too_long"]["other"], 65, 64)
    save = s.first(text=EN["save"], pkg=p)
    job.ok(s.has(text=err, pkg=p) and save is not None and not enabled(s, save),
           f"65 characters: {err!r}, Save disabled")
    kk.hide_ime()
    ui.tap_text(dump(), text=EN["cancel"], pkg=p)
    ok = forbidden(job)
    job.ok(ok, "a pasted right-to-left override: 'Contains a control or invisible formatting character.'")
    for how in ("cancel", "outside", "back"):
        s = dump() if edit_dialog(dump()) else open_editor(f"10-{how}")
        if s is None:
            job.ok(False, f"the editor ({how})")
            continue
        ui.type_text("Other")
        kk.hide_ime()
        s = dump()
        if how == "cancel":
            ui.tap_text(s, text=EN["cancel"], pkg=p)
        elif how == "outside":
            tap(*ui.outside())
        else:
            key(4)
        s = wait(lambda s: is_detail(s) and not edit_dialog(s), 8, tag=f"10-{how}-closed") or dump()
        job.ok(header_name(s) == original, f"{how}: nothing changes ({header_name(s)!r})")
    s = open_editor("10-rotate")
    ui.type_text("Rot")
    kk.rotate(1)
    s = wait(edit_dialog, 8, tag="10-rotated") or dump()
    job.ok(field_text(s) == "Rot", f"a rotation keeps the text ({field_text(s)!r})")
    kk.rotate(0)
    s = wait(edit_dialog, 8) or dump()
    ui.tap_text(s, text=EN["cancel"], pkg=p)


def forbidden(job):
    """Pastes a right-to-left override into the open name field (Chrome writes it to the clipboard); whether the
    forbidden-character error shows."""
    p = pi()
    try:
        with Site(job) as web:
            out = web.js("navigator.clipboard.writeText('x\\u202Ey').then(() => 'written', e => String(e))")
            job.info(f"clipboard from Chrome: {out}")
    except Exception as e:
        job.info(f"clipboard from Chrome: {e}")
        return False
    kk.launcher_start(p)
    wait(is_detail, 8)
    s = open_editor("10-forbidden-open")
    if s is None:
        return False
    key(279)                                # KEYCODE_PASTE over the selected name
    s = capture("10-forbidden")
    job.info(f"the field after pasting: {field_text(s)!r}")
    return s.has(text=EN["name_error_forbidden"], pkg=p)


def icon_dialog(s):
    return s.has(text=EN["icon_tap_title"], pkg=pi())


def tap_chip(s):
    chip = header_chip(s)
    if chip is None:
        return None
    b = chip_box(chip)
    tap((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
    return b


def step11(job):
    """268, 45: a tap on the chip asks; Cancel downloads nothing, also with the box ticked; Download brings the icon
    into the header and the list; with the box ticked it turns the confirmation off."""
    p = pi()
    name = u("e")
    s = open_detail(name, "11")
    job.require(s is not None, f"the detail screen of {name}")
    chip = header_chip(s)
    b = chip_box(chip)
    frame = ui.raw_frame()
    before = samples(frame, b)
    job.ok(ui.red_pixels(frame, *b) >= 300, f"{name} has no icon yet: the red KeltKey chip")
    mark = job.log.mark("11 tap")
    for ticked in (False, True):
        tap_chip(s)
        d = wait(icon_dialog, 8, tag=f"11-confirm-{ticked}")
        if not job.ok(d is not None, "a tap asks 'Confirm download'"):
            continue
        box_ = d.first(text=EN["icon_tap_skip_confirmation"], pkg=p)
        h = holder(d, box_, checkable=True) if box_ else None
        if not ticked:
            job.ok(d.has(text=T("icon_tap_body", SITE), pkg=p) and h is not None and not h.checked,
                   f"'From {SITE}' and the unticked box")
        else:
            tap(box_)
            d = capture("11-ticked")
        ui.tap_text(d, text=EN["cancel"], pkg=p)
        time.sleep(3)
        s = capture(f"11-cancelled-{ticked}")
        job.ok(not icon_dialog(s) and differs(before, samples(ui.raw_frame(), b)) < 0.05,
               f"Cancel{' with the box ticked' if ticked else ''}: nothing changes")
    job.ok(not favicon_lines(mark), f"Cancel downloads nothing ({short(favicon_lines(mark)[:2])})")
    tap_chip(s)
    d = wait(icon_dialog, 8, tag="11-confirm-download")
    job.require(d is not None, "the confirmation again (the ticked box with Cancel changed nothing)")
    ui.tap_text(d, text=EN["download"], pkg=p)
    lines = []
    for _ in range(10):
        lines = grep(favicon_lines(mark), r"Favicon refresh: ")
        if lines:
            break
        time.sleep(1.5)
    job.ok(len(lines) == 1 and re.search(rf"Favicon refresh: {re.escape(SITE)} from \w+", lines[0]) is not None,
           f"one refresh line: {short(lines)}")
    time.sleep(2)
    s = capture("11-downloaded")
    after = samples(ui.raw_frame(), b)
    job.ok(differs(before, after) > 0.2, f"the new icon in the header ({differs(before, after):.0%} of the chip changed)")
    texts = [t for t in kk.texts_of(s, p) if t == EN["passkey_icons_snackbar"]]
    job.ok(not texts, "no message")
    key(4)
    s, r = find_row(name, "11-list")
    lb = list_chip_box(s, r) if r else None
    job.ok(lb is not None and reds(lb) < 300, f"the list row shows the icon ({reds(lb) if lb else '?'} red pixels)")
    # Download with the box ticked turns the confirmation off.
    s = open_detail(u("f"), "11-f", fresh=False)
    job.require(s is not None, "the detail screen of f")
    tap_chip(s)
    d = wait(icon_dialog, 8, tag="11-f-confirm")
    job.require(d is not None, "the confirmation for f")
    tap(d.first(text=EN["icon_tap_skip_confirmation"], pkg=p))
    ui.tap_text(dump(), text=EN["download"], pkg=p)
    time.sleep(5)
    settings("11-settings")
    s, t, h = switch(EN["settings_icon_taps_toggle"], "11-confirm-switch")
    job.ok(h is not None and not h.checked, "Download with the box ticked turned 'Confirm before downloading a site "
                                            "icon' off")


def throttle(job, on, delay_ms=1000):
    """Slows the emulator's network so a download takes seconds, within KeltKey's 5 s per read: a netem delay on
    the runner's default interface, which the emulator's traffic leaves by. The emulator console's network speed and
    delay did not slow the downloads (runs 48541687376, 48555199919: a download of 2 s)."""
    dev = subprocess.run(["sh", "-c", "ip route show default | awk '{print $5; exit}'"], capture_output=True,
                         text=True).stdout.strip()
    cmd = (["sudo", "tc", "qdisc", "replace", "dev", dev, "root", "netem", "delay", f"{delay_ms}ms"] if on
           else ["sudo", "tc", "qdisc", "del", "dev", dev, "root"])
    r = subprocess.run(cmd, capture_output=True, text=True)
    job.info(f"network {'slowed' if on else 'restored'}: {' '.join(cmd)}: {r.returncode} {r.stderr.strip()[:120]}")
    time.sleep(2)


def tap_frames(x, y):
    """Taps and takes two raw frames right after it in the same shell command, within the spinner's 450 ms."""
    shots = subprocess.Popen([ui.ADB, "shell", "sleep 0.15; screencap /sdcard/kk-frame1.raw; "
                              "screencap /sdcard/kk-frame2.raw; screencap /sdcard/kk-frame3.raw"],
                             stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    tap(x, y, wait=0)
    shots.wait(timeout=60)
    out = []
    for k in (1, 2, 3):
        data = adb("exec-out", f"cat /sdcard/kk-frame{k}.raw", binary=True, check=False)
        w, h, _ = struct.unpack_from("<III", data, 0)
        out.append((w, h, data[len(data) - w * h * 4:]))
    return out


def busy(s):
    return s.has(desc=EN["refresh_icon_busy"], pkg=pi())


def step12(job):
    """47, 48: taps during the spin are ignored, the spin survives rotation and the list; two passkeys refresh
    independently; the whole chip is the touch target; the largest font size."""
    p = pi()
    s = open_detail(u("g"), "12")
    job.require(s is not None, "the detail screen of g")
    throttle(job, True)
    mark = job.log.mark("12 in flight")
    try:
        b = chip_box(header_chip(s))
        before = samples(ui.raw_frame(), b)
        frames = tap_frames((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        kk.crop(frames[-1], "12-spin", *b)
        x, y = (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
        tap(x, y, wait=0.3)                                            # two more taps during the spin
        tap(x, y, wait=0)
        seen = max(differs(before, samples(f, b)) for f in frames) > 0.2
        sh("settings put system user_rotation 1")                      # at once, while the download runs
        ui.ROTATION[0] = 1
        s = capture("12-busy-rotated")
        seen_rot = busy(s)
        kk.rotate(0)
        key(4)
        time.sleep(1)
        s, r = find_row(u("b"))
        if r is not None:
            tap(r)
            s = wait(is_detail, 10) or dump()
            tap_chip(s)
            key(4)
        lines = []
        for _ in range(30):
            lines = grep(favicon_lines(mark), r"Favicon refresh: ")
            if len(lines) >= 2:
                break
            time.sleep(2)
        time.sleep(6)                       # a third line would come from a tap that was not ignored
        lines = grep(favicon_lines(mark), r"Favicon refresh: ")
    finally:
        throttle(job, False)
    job.info(f"spinner seen: right after the tap {seen}, after the rotation {seen_rot}")
    job.ok(seen, "the spinner shows while the download runs")
    job.ok(seen_rot, "the spinner is still shown after a rotation during the download",
           seen="no 'Refreshing site icon' after the rotation")
    job.ok(len(lines) == 2, "three taps on g and one on b give one refresh each", seen=short(lines))
    found = [ln for ln in lines if re.search(rf"Favicon refresh: {re.escape(SITE)} from ", ln)]
    if job.ok(len(lines) == 2 and len(found) == 2, "both throttled downloads find the icon (else the arrival after "
                                                   "leaving cannot be judged)", seen=short(lines)):
        s = open_detail(u("g"), "12-g-again", fresh=False)
        n = reds(chip_box(header_chip(s))) if s is not None and header_chip(s) else None
        job.ok(n is not None and n < 300, "after leaving the screen, g's icon arrived in its header",
               seen=f"{n} red pixels of the KeltKey chip")
    # 48: the whole chip, and the largest font size
    s = wait(is_detail, 5) or dump()
    mark = job.log.mark("12 corners")
    chip = header_chip(s)
    b = chip_box(chip)
    for k, (x, y) in enumerate(((b[0] + 4, b[1] + 4), (b[2] - 4, b[3] - 4))):
        tap(x, y)
        # A tap during a download is ignored (47), so the next corner is tapped once this tap's refresh is logged.
        for _ in range(10):
            if len(grep(favicon_lines(mark), r"Favicon refresh: ")) > k:
                break
            time.sleep(2)
    lines = grep(favicon_lines(mark), r"Favicon refresh: ")
    job.ok(len(lines) == 2, f"taps at the chip's corners refresh ({len(lines)} lines)")
    for scale in ("1.0", "2.0"):
        sh(f"settings put system font_scale {scale}")
        time.sleep(3)
        s = open_detail(u("a"), f"12-font-{scale}", fresh=False)
        if not job.ok(s is not None, f"font {scale}: the detail screen"):
            continue
        t = table(s)
        lab = t.get("label_created", (None,))[0]
        pill = s.first(text=EN["security_level_software"], pkg=p)
        ph = holder(s, pill) if pill else None
        chip = header_chip(s)
        names = [n for n in s.nodes if n.pkg == p and n.text and chip and chip.y1 - 5 <= n.y1 <= chip.y2 and n.x1 > chip.x2 - 5]
        if lab is not None and ph is not None and names:
            job.ok(abs(lab.x1 - names[0].x1) <= ui.dp(4) and abs(ph.x1 - names[0].x1) <= ui.dp(4),
                   f"font {scale}: pills x {ph.x1} and table x {lab.x1} under the name x {names[0].x1}")
        else:
            job.ok(False, f"font {scale}: pills {ph}, table {lab}, name {names[:1]}")
        key(4)
        s, r = find_row(u("b"), f"12-font-{scale}-list")
        if r is not None:
            job.ok(len(row_texts(s, r)) == 2, f"font {scale}: the list row has two lines {row_texts(s, r)}")
    sh("settings put system font_scale 1.0")
    time.sleep(2)


def step13(job):
    """46: in airplane mode a refresh shows the spin, logs 'none for', and leaves the icon unchanged, no message."""
    p = pi()
    s = open_detail(u("e"), "13")
    job.require(s is not None, "the detail screen of e")
    b = chip_box(header_chip(s))
    before = samples(ui.raw_frame(), b)
    sh("cmd connectivity airplane-mode enable")
    time.sleep(4)
    mark = job.log.mark("13 airplane")
    try:
        frames = tap_frames((b[0] + b[2]) // 2, (b[1] + b[3]) // 2)
        for k, f in enumerate(frames):
            kk.crop(f, f"13-spin-{k}", *b)
        spin = max(differs(before, samples(f, b)) for f in frames)
        time.sleep(4)
        s = capture("13-after")
        after = samples(ui.raw_frame(), b)
        lines = grep(favicon_lines(mark), r"Favicon refresh: ")
    finally:
        sh("cmd connectivity airplane-mode disable")
        time.sleep(3)
    job.ok(spin > 0.1, f"the spin is visible right after the tap ({spin:.0%} of the chip changed)")
    job.ok(len(lines) == 1 and f"Favicon refresh: none for {SITE}" in lines[0], f"log: {short(lines)}")
    job.ok(differs(before, after) < 0.05, f"the icon is unchanged ({differs(before, after):.0%} differs)")
    job.ok(not s.has(text=EN["passkey_icons_snackbar"], pkg=p) and not icon_dialog(s), "no message")


def code_with_domain(job, tag):
    """A typed code with issuer webauthn.io whose domain is set in the Code saved dialog; True when listed."""
    p = pi()
    account = f"g3code-{kk.RUN_ID[-6:]}"
    job.used(account, SECRET)
    kk.start(p)
    kk.to_main(p, tag)
    nav("nav_codes")
    s = capture(f"{tag}-codes")
    tap(s.first(desc=EN["add_code"], pkg=p))
    time.sleep(2)
    for _ in range(3):
        deny = dump().first(regex=r"(?i)^don.t allow$")
        if deny is None:
            break
        tap(deny)
    ui.tap_text(dump(), text=EN["use_text_instead"], pkg=p)
    s = capture(f"{tag}-text")
    fields = [n for n in s.nodes if n.pkg == p and n.cls.endswith("EditText")]
    if len(fields) < 3:
        return None
    for field, v in zip(fields, (SECRET, SITE, account)):
        tap(field)
        ui.type_text(v)
    kk.hide_ime()
    s, n = ui.scroll_to(text=EN["continue_button"], pkg=p)
    tap(n)
    ui.answer_prompt(f"{tag}-prompt", timeout=20)
    s = wait(lambda s: s.has(text=EN["code_confirm"], pkg=p), 30, tag=f"{tag}-check")
    if s is None:
        return None
    ui.tap_text(s, text=EN["code_confirm"], pkg=p)
    s = wait(lambda s: s.has(text=EN["after_save_title"], pkg=p), 15, tag=f"{tag}-saved")
    if s is not None:
        dom = s.first(text=T("icon_offer_set_domain", SITE), pkg=p)
        if dom is not None:
            tap(holder(s, dom, checkable=True) or dom)
        s = dump()
        if not ui.tap_text(s, text=EN["after_save_apply"], pkg=p):
            ui.tap_text(s, text=EN["after_save_skip"], pkg=p) or ui.tap_text(s, text=EN["ok"], pkg=p)
    s = capture(f"{tag}-listed")
    return account if s.has(contains=account, pkg=p) or s.has(contains=SITE, pkg=p) else None


def open_code(job, account, tag):
    p = pi()
    kk.start(p)
    kk.to_main(p, tag)
    nav("nav_codes")
    s = dump()
    r = s.first(contains=account, pkg=p)
    manage = [n for n in s.nodes if n.pkg == p and r and n.y1 <= r.cy <= n.y2 and re.search(r"(?i)manage", n.desc)]
    if not manage:
        return None
    tap(manage[0])
    return wait(lambda s: s.has(desc=EN["code_refresh_icon"], pkg=p), 10, tag=f"{tag}-detail")


def step14(job):
    """269: with the confirmation off, passkey and code icons download at once; turned on, it asks again, for a
    code with its domain."""
    p = pi()
    label = EN["settings_icon_taps_toggle"]
    settings("14-settings")
    s, t, h = switch(label, "14-off")
    job.ok(h is not None and not h.checked, "the confirmation is off (step 11)")
    account = code_with_domain(job, "14-code")
    job.ok(account is not None, f"a code with the domain {SITE}")
    for on in (False, True):
        if on:
            settings("14-settings-on")
            set_switch(job, label, True, "14-on")
        mark = job.log.mark(f"14 {on}")
        s = open_detail(u("f"), f"14-passkey-{on}", fresh=False)
        if job.ok(s is not None, "the passkey's details"):
            tap_chip(s)
            d = wait(icon_dialog, 5, tag=f"14-passkey-tap-{on}")
            if on:
                job.ok(d is not None, "on: the passkey's tap asks again")
                if d is not None:
                    ui.tap_text(d, text=EN["cancel"], pkg=p)
            else:
                time.sleep(4)
                job.ok(d is None and bool(grep(favicon_lines(mark), r"Favicon refresh: ")),
                       f"off: the passkey's icon downloads at once ({short(favicon_lines(mark)[:1])})")
        if account is None:
            continue
        s = open_code(job, account, f"14-code-{on}")
        if not job.ok(s is not None, "the code's management screen"):
            continue
        ui.tap_text(s, desc=EN["code_refresh_icon"], pkg=p)
        d = wait(icon_dialog, 5, tag=f"14-code-tap-{on}")
        if on:
            job.ok(d is not None and d.has(text=T("icon_tap_body", SITE), pkg=p),
                   f"on: the code's tap asks 'From {SITE}'")
            if d is not None:
                ui.tap_text(d, text=EN["cancel"], pkg=p)
        else:
            time.sleep(4)
            lines = grep(kk_lines(mark), r"Favicon code|Icon offer")
            job.ok(d is None and bool(lines), f"off: the code's icon downloads at once ({short(lines[:1])})")


def rename(job, name, new, tag):
    """Gives name's passkey the display name new (the search matches names and rpIds, not account names)."""
    s = open_detail(name, tag, fresh=False)
    job.require(s is not None, f"{tag}: {name}'s details")
    s = open_editor(f"{tag}-editor")
    job.require(s is not None, f"{tag}: the editor")
    ui.type_text(new)
    kk.hide_ime()
    ui.tap_text(dump(), text=EN["save"], pkg=pi())
    s = wait(lambda s: is_detail(s) and not edit_dialog(s), 8, tag=f"{tag}-saved") or dump()
    job.require(header_name(s) == new, f"{tag}: renamed to {new!r} ({header_name(s)!r})")
    key(4)


def step15(job):
    """53, 54, 55: swipes and Move to trash, the Trash section, the ghost's card, restore and search."""
    p = pi()
    rename(job, u("b"), "Ghostb", "15-name-b")
    rename(job, u("d"), "Workd", "15-name-d")
    s = to_list("15")
    s = to_trash(job, u("b"), "15-b-trashed")
    job.ok(not s.has(text=EN["cancel"], pkg=p) and not in_main(s, u("b")), "a swipe towards the start moves b, no "
                                                                         "dialog")
    s, h, n = header_now()
    job.ok(h is not None and n == 1 and find_row(u("b"))[1] is None,
           f"below the list the collapsed header {h.text if h else None!r}")
    s = open_detail(u("c"), "15-c", fresh=False)
    job.require(s is not None, "c's details")
    ui.tap_text(s, desc=EN["delete"], pkg=p)
    wait(lambda s: not is_detail(s), 8, tag="15-c-trashed")
    s, h, n = header_now()
    job.ok(n == 2, f"Move to trash on the card: the header reads {h.text if h else None!r}")
    s, r = find_row(u("d"))
    job.require(r is not None, "d's row")
    swipe_no_effect(job, r, "15: the swipe towards the end of d", towards_start=False)
    s = capture("15-d-end")
    still = in_main(s, u("d"))
    s, h, n = header_now()
    job.ok(still and n == 2, "a swipe towards the end of a working passkey does nothing")
    s, hd = ui.scroll_to(regex=TRASH_HEADER, pkg=p)
    tap(holder(s, hd) or hd)
    ui.swipe_up(0.5)
    s = capture("15-expanded")
    rc, rb = row(s, u("c")), row(s, u("b"))
    marks = [n for n in s.nodes if n.pkg == p and re.search(MARK, n.desc)]
    job.ok(rc is not None and rb is not None and rc.cy < rb.cy and len(marks) >= 2,
           f"expanded: c above b (most recent first), with the mark {[m.desc for m in marks[:1]]}")
    hd = trash_header(s)
    tap(holder(s, hd) or hd)
    s = capture("15-collapsed")
    job.ok(row(s, u("b")) is None and row(s, u("c")) is None, "a tap collapses it")
    s, hd = ui.scroll_to(regex=TRASH_HEADER, pkg=p)
    tap(holder(s, hd) or hd)
    kk.rotate(1)
    wait(lambda s: s.has(regex=TRASH_HEADER, pkg=pi()) or row(s, u("a")) is not None, 10)
    s, r = find_row(u("c"), "15-rotated")
    job.ok(r is not None, "a rotation keeps it expanded: c's ghost row in the landscape list",
           seen=f"rows {[n.text for n in s.nodes if n.pkg == pi() and n.text.startswith('kk-')]}")
    kk.rotate(0)
    s, r = find_row(u("c"))
    if r is not None:
        tap(r)
        wait(is_detail, 8)
        # 54: the ghost's card
        s = capture("15-ghost-card")
        job.ok(not s.has(desc=EN["edit_name"], pkg=p), "the ghost's header has no pencil")
        sched = value(s, "label_scheduled_deletion") or ""
        job.ok(re.fullmatch(COUNTDOWN, sched) is not None, f"Scheduled deletion: {sched!r}")
        pill = s.first(text=EN["deleted_pill"], pkg=p)
        if job.ok(pill is not None, "the 'In trash' pill"):
            tap(holder(s, pill) or pill)
            e = wait(lambda s: s.has(regex="^" + pattern(EN_RAW["explain_deleted"]), pkg=p), 8, tag="15-explain")
            body = e.first(regex="^" + pattern(EN_RAW["explain_deleted"]), pkg=p) if e else None
            job.ok(body is not None and re.search(COUNTDOWN, body.text) is not None, f"its explanation: "
                                                                                    f"{body.text if body else None!r}")
            key(4)
        key(4)
    s, r = find_row(u("b"), "15-card-round-trip")
    job.ok(r is not None, "a card round trip keeps it expanded")
    to_list("15-restarted")
    s, h, n = header_now()
    job.ok(find_row(u("b"))[1] is None and h is not None, "an app restart collapses it")
    s = open_detail(u("a"), "15-working", fresh=False)
    job.ok(s is not None and value(s, "label_scheduled_deletion") == EN["scheduled_deletion_none"],
           f"a working passkey: Scheduled deletion {value(s, 'label_scheduled_deletion') if s else None!r}")
    key(4)
    # Only ghosts left: the empty-list text above the section.
    working = [x for k, x in STATE["users"].items() if k not in ("b", "c")]
    s = to_list("15-all", fresh=False)
    setup_rows = [n.text for n in s.nodes if n.pkg == p and re.match(r"kk-s\d+-", n.text)]
    for name in working + setup_rows:
        s, r = find_row(name)
        if r is not None and in_main(s, name):
            swipe_passkey(job, name, f"15: the swipe of {name} into the trash",
                          lambda s, lines, name=name: not in_main(s, name) or moved(lines),
                          first=(s, r))
    s = capture("15-only-ghosts")
    empty = s.first(regex="^" + re.escape(T("list_empty")[:30]), pkg=p)
    hd = trash_header(s)
    job.ok(empty is not None and hd is not None and empty.cy < hd.cy, "with only ghosts, the empty-list text above "
                                                                       "the section")
    # 55: restore by swipe and on the card
    for name in working + setup_rows:
        s = restore_in_section(job, name, f"15-restore-{name[-8:]}")
    s, h, n = header_now()
    capture("15-restored")
    job.ok(n == 2, f"swipes towards the end restore them; the header reads {h.text if h else None!r}")
    s, r = find_row(working[0])
    if r is not None:
        job.ok(not ghost_marks(s, r), "a restored row has no mark")
    s = open_detail(u("c"), "15-c-restore", fresh=False)
    if job.ok(s is not None, "c's card"):
        ui.tap_text(s, desc=EN["restore"], pkg=p)
        time.sleep(2)
        key(4) if is_detail(dump()) else None
        s, r = find_row(u("c"), "15-c-restored")
        back = in_main(s, u("c"))
        s, h, n = header_now()
        job.ok(back and n == 1, "Restore on the card brings c back; the count goes down")
    s = to_list("15-search")
    s = search("Ghostb")
    capture("15-search-ghost")
    job.ok(row(s, u("b")) is not None and trash_header(s) is not None and row(s, u("a")) is None,
           "a search matching a ghost: the section expanded with only the match")
    hd = trash_header(s)
    if hd is not None:
        tap(holder(s, hd) or hd)
        s = capture("15-search-tap")
        job.ok(row(s, u("b")) is not None, "its header does not toggle")
    s = clear_search()
    s = search("Workd")
    capture("15-search-working")
    job.ok(trash_header(s) is None and row(s, u("d")) is not None, "a search matching no ghost hides the header")
    s = clear_search()
    job.ok(trash_header(s) is not None and row(s, u("b")) is None, "clearing restores the collapsed section")


def step16(job):
    """56: Delete now with the fingerprint: on the card and by swipe; cancel, lock during the prompt, rotation,
    confirm."""
    p = pi()
    name = u("b")
    s = open_detail(name, "16")
    job.require(s is not None, "the ghost's card")
    ui.tap_text(s, desc=EN["delete_now"], pkg=p)
    pr = wait(lambda s: kk.prompt_title(s) is not None, 10, tag="16-card-prompt")
    want = T("prompt_delete_title", header_name(s) or SITE)
    job.ok(pr is not None and kk.prompt_title(pr) == want, f"the prompt {kk.prompt_title(pr) if pr else None!r} ({want!r})")
    key(4)
    s = wait(is_detail, 8, tag="16-card-cancelled")
    job.ok(s is not None, "cancelled: the ghost's card stays")
    key(4)
    for how in ("cancel", "lock", "rotate"):
        s, r = find_row(name)
        if r is None:
            expand_trash_if(name)
            s, r = find_row(name)
        if not job.ok(r is not None, f"{how}: the ghost's row"):
            continue
        before = samples(ui.raw_frame(), (r.x1, r.y1, r.x2, r.y2))
        asked, _ = swipe_passkey(job, name, f"16 {how}: the swipe on the ghost of {name}",
                                 lambda s, _: kk.prompt_title(s) is not None or wait(
                                     lambda d: kk.prompt_title(d) is not None, 10, tag=f"16-swipe-{how}") is not None,
                                 first=(s, r))
        if not job.ok(asked, f"{how}: a swipe towards the start asks for the fingerprint"):
            continue
        out = differs(before, samples(ui.raw_frame(), (r.x1, r.y1, r.x2, r.y2)))
        job.ok(out > 0.3, f"{how}: the row stays swiped out while the prompt is open ({out:.0%} of it changed)")
        if how == "cancel":
            key(4)
        elif how == "lock":
            key(26)
            time.sleep(3)
            key(224)
            kk.keyguard_unlock()
            time.sleep(2)
            if ui.top_package() != p:
                kk.launcher_start(p)
        else:
            kk.rotate(1)
            time.sleep(2)
            kk.rotate(0)
            if kk.prompt_title(dump()):
                key(4)
        time.sleep(2)
        s = capture(f"16-after-{how}")
        r2 = row(s, name)
        job.ok(r2 is not None and abs(r2.x1 - r.x1) <= 3, f"{how}: the row is back at rest, still in the trash")
    s = open_detail(name, "16-confirm", fresh=False)
    if job.ok(s is not None, "the ghost's card for confirming"):
        ui.tap_text(s, desc=EN["delete_now"], pkg=p)
        how = ui.answer_prompt("16-confirm-prompt")
        s = wait(lambda s: not is_detail(s), 10, tag="16-deleted") or dump()
        job.ok(how is not None and row(s, name) is None, f"confirmed ({how}): the card returns to the list, b is gone")
    s = to_list("16-swipe-confirm", fresh=False)
    s = to_trash(job, u("d"), "16-d-trashed")
    expand_trash_if(u("d"))
    s, r = find_row(u("d"))
    if job.ok(r is not None, "d in the trash"):
        swipe_passkey(job, u("d"), "16: the swipe on the ghost of d",
                      lambda s, _: kk.prompt_title(s) is not None or wait(
                          lambda d: kk.prompt_title(d) is not None, 10) is not None, first=(s, r))
        how = ui.answer_prompt("16-swipe-confirm-prompt")
        time.sleep(2)
        s = capture("16-d-deleted")
        job.ok(how is not None and row(s, u("d")) is None, f"confirmed by swipe ({how}): d's row disappears")


def sign_in_offered(job, web, name, tag):
    seen = drive(job, web, tag, "Authenticate", "login-button", name, timeout=30)
    names = [x for x in seen["sheets"] if name in x]
    return bool(names), seen


def step17(job):
    """57: a passkey in the trash is not offered for sign-in; restored, it is, and signs in. The passkey is one
    webauthn.io registered (f), since the site asks for its own credentials."""
    name = u("f")
    s = to_list("17")
    to_trash(job, name, "17-trashed")
    with Site(job) as web:
        offered, seen = sign_in_offered(job, web, name, "17-ghost")
        job.ok(not offered and not seen["prompts"], f"the trashed passkey is not offered: {seen['sheets']}")
    s = to_list("17-restore")
    restore_in_section(job, name, "17-restored")
    with Site(job) as web:
        g = sign_in(job, web, name, "17-signin")
    job.ok(g["ok"] and bool(prompts(g["steps"])), f"restored, it is offered and signs in through KeltKey's prompt "
                                                  f"({g['rec'].get('error') or 'ok'}; {prompts(g['steps'])})")


def step18(job):
    """58: re-registering a trashed passkey's account: cancelled keeps the ghost, confirmed replaces it."""
    p = pi()
    name = u("e")
    to_list("18")
    to_trash(job, name, "18-trashed")
    _, _, ghosts = header_now()
    with Site(job) as web:
        seen = drive(job, web, "18-cancel", "Register", "register-button", name, cancel_prompt=True, timeout=40)
        job.ok(bool(seen["prompts"]) and not seen["watched"], f"not refused: the prompt came ({seen['prompts']})")
        to_list("18-after-cancel")
        expand_trash_if(name)
        s, r = find_row(name, "18-after-cancel-expanded")
        job.ok(in_trash(s, name), "cancelled: the ghost stays")
    with Site(job) as web:
        r = register(job, web, name, None, "18-confirm")
    job.ok(r["ok"], f"confirmed: registered ({r['rec'].get('error') or 'ok'})")
    to_list("18-after-confirm")
    s, r = find_row(name, "18-after-confirm-row")
    working = in_main(s, name)
    s, h, n = header_now()
    job.ok(working and n == ghosts - 1, f"the new passkey replaced the ghost: a working row, trash count {ghosts} "
                                        f"-> {n}")


def step19(job):
    """66: repeated quick swipes into the trash and back, with the section expanded and collapsed: no flapping."""
    name = u("c")
    to_list("19")
    flaps = []
    for k in range(3):
        s, r = find_row(name)
        if r is None or not in_main(s, name):
            flaps.append(f"round {k}: {name} not in the main list")
            break
        into, _ = swipe_passkey(job, name, f"19 round {k}: the quick swipe into the trash",
                                lambda s, lines: not in_main(s, name) or moved(lines), ms=150,
                                first=(s, r))
        if not into:
            flaps.append(f"round {k}: {name} stayed in the main list after two swipes into the trash")
            break
        expand_trash_if(name)
        s, r = find_row(name)
        if r is None:
            flaps.append(f"round {k}: {name} not in the trash")
            break
        back, _ = swipe_passkey(job, name, f"19 round {k}: the quick swipe back", lambda s, lines: in_main(s, name) or restored(lines),
                                towards_start=False, ms=150, first=(s, r))
        counts, places = [], []
        for _ in range(4):
            s = dump()
            counts.append(trash_count(s))
            places.append("main" if in_main(s, name) else "trash" if in_trash(s, name) else "off screen")
            time.sleep(0.5)
        if not back:
            flaps.append(f"round {k}: the swipe back did not restore {name}")
        job.info(f"round {k}: counts {counts}, places {places}")
        if len(set(counts)) > 1 or len(set(places)) > 1:
            flaps.append(f"round {k}: counts {counts}, places {places}")
        if k == 1:
            s, h, _ = header_now()                  # the last round with the section collapsed
            if h is not None and ghost_marks(s, h) == [] and any(in_trash(s, x) for x in STATE["users"].values()):
                tap(holder(s, h) or h)
    s, r = find_row(name, "19-end")
    job.ok(not flaps and in_main(s, name), f"no flapping: {flaps or 'stable'}; {name} ends in the main list")


def mirrored(job, what, en, ar, width, tol=None):
    tol = tol if tol is not None else ui.dp(16)
    if en is None or ar is None:
        return job.ok(False, f"RTL: {what}: not found (en {en}, ar {ar})")
    d1, d2 = abs(en[0] - (width - ar[2])), abs(en[2] - (width - ar[0]))
    return job.ok(d1 <= tol and d2 <= tol, f"RTL: {what} mirrored: en x {en[0]}–{en[2]}, ar x {ar[0]}–{ar[2]} "
                                           f"(off by {d1}, {d2})")


def bounds(n):
    return (n.x1, n.y1, n.x2, n.y2) if n is not None else None


def layout(job, tag, texts):
    """The positions the RTL pass compares: a row's chip, the trash header's text and arrow area, a ghost's mark,
    the detail screen's back arrow, chip and first label."""
    p = pi()
    out = {}
    s = to_list(f"20-{tag}")
    if tag == "en":
        expand_trash_if(u("c"))
        s, r = find_row(u("c"))
        if r is not None and in_trash(s, u("c")):
            restore_in_section(job, u("c"), "20-en-restored")
    s, r = find_row(u("a"))
    out["chip"] = list_chip_box(s, r) if r else None
    s = to_trash(job, u("c"), f"20-{tag}-trashed") if tag == "en" else s
    header_re = "^" + pattern((EN_RAW if texts is EN else AR_RAW)["recently_deleted_header"]) + "$"
    s, hd = ui.scroll_to(regex=header_re, pkg=p)
    out["header"] = bounds(hd)
    s, r = find_row(u("c"))                 # the whole list, so a section that is already expanded stays expanded
    if r is None:
        s, hd = ui.scroll_to(regex=header_re, pkg=p)
        if hd is not None:
            tap(holder(s, hd) or hd)
            time.sleep(1)
    s, r = find_row(u("c"), f"20-{tag}-ghost")
    m = ghost_marks(s, r) if r else []
    out["mark"] = bounds(m[0]) if m else None
    s = open_detail(u("a"), f"20-{tag}-detail", fresh=False)
    if s is not None:
        out["back"] = bounds(s.first(desc=texts["back"], pkg=p))
        out["detail chip"] = bounds(header_chip(s)) if texts is EN else bounds(
            s.first(desc=texts["refresh_icon"], pkg=p))
        out["label"] = bounds(s.first(text=texts["label_created"], pkg=p))
        key(4)
    return out


def step20(job):
    """64: RTL (ar): the gestures, the swipe backgrounds, the mark and the section header mirror."""
    p = pi()
    w, _ = ui.size()
    en = layout(job, "en", EN)
    kk.app_locale(p, "ar")
    try:
        ar = layout(job, "ar", AR)
        for what in ("chip", "header", "mark", "back", "detail chip"):
            mirrored(job, what, en.get(what), ar.get(what), w)
        if en.get("label") and ar.get("label"):
            job.ok(abs(en["label"][0] - (w - ar["label"][2])) <= ui.dp(16), f"RTL: the table's labels start at the "
                                                                            f"right ({ar['label']})")
        # Gestures: towards the start is now left to right.
        s = to_list("20-ar-gestures", fresh=False)
        s, r = find_row(u("d") if row(dump(), u("d")) else u("a"))
        name = u("d") if row(s, u("d")) else u("a")
        r = row(s, name)
        job.require(r is not None, "RTL: a working row")
        release, (xa, xb) = held_swipe(r, towards_start=True, rtl=True)
        frame = ui.raw_frame()
        ui.screenshot("20-ar-held")
        release()
        uncovered = (r.x1 + 4, r.y1 + 4, r.x1 + (xb - xa) - 8, r.y2 - 4)
        cols = ui.region_colours(frame, *uncovered, step=4)
        job.ok(any(ui.is_reddish(c) for c, share in cols[:2]),
               f"RTL: swiping a working row towards the start (to the right) shows the red background at the left "
               f"({[ui.hexc(c) for c, _ in cols[:3]]})")
        s = dump()
        r = row(s, name)
        swipe_no_effect(job, r, "20: the RTL swipe towards the end", towards_start=False, rtl=True)  # nothing
        s = capture("20-ar-end-swipe")
        job.ok(in_main(s, name), "RTL: a swipe towards the end (to the left) does nothing")
        s = to_trash(job, name, "20-ar-trashed", rtl=True)
        job.ok(not in_main(s, name), "RTL: a swipe to the right moves it to the trash")
        expand_trash_if(name)
        s, r = find_row(name)
        if r is not None:
            s = restore_in_section(job, name, "20-ar-restored", rtl=True)
            job.ok(in_main(s, name), "RTL: in the trash, a swipe to the left restores it")
    finally:
        kk.app_locale(p, "")
    s, r = find_row(u("c"))
    to_list("20-end")
    expand_trash_if(u("c"))
    s, r = find_row(u("c"))
    if r is not None and not in_main(s, u("c")):
        restore_in_section(job, u("c"), "20-end-restored")


# ---------------------------------------------------------------- parts (emulator-checks-split M6)

def setup_register(job, web, key_, attestation, tag):
    """A part's setup: registers the passkey of STATE key key_ on webauthn.io as its step does; SetupFailed when it
    is not made."""
    name = user(key_)
    r = register(job, web, name, attestation, tag)
    if not r["ok"]:
        raise SetupFailed(f"{tag}: the registration of {name} failed: {r['rec'].get('error') or 'no response'}")
    return r


def setup_attestation(job, on, tag):
    """A part's setup: the attestation switch turned on or off, as steps 7 and 8 do."""
    label = EN["attestation_toggle"]
    settings(tag)
    s, t, h = switch(label)
    if h is None:
        raise SetupFailed(f"{tag}: no attestation switch in Settings")
    if h.checked != on:
        tap(t)
    s, t, h = switch(label, f"{tag}-switched")
    if h is None or h.checked != on:
        raise SetupFailed(f"{tag}: the attestation switch did not turn {'on' if on else 'off'}")
    job.info(f"{tag}: attestation {'on' if on else 'off'}")


def setup_icons(job, tag):
    """A part's setup: webauthn.io's icon for every passkey without one, through Settings > Site icons > Show >
    Download, as at the end of step 4."""
    p = pi()
    mark = job.log.mark(f"{tag} download")
    settings(tag)
    section(job, "settings_icons_heading", True, f"{tag}-section")
    s, show = ui.scroll_to(text=EN["passkey_icons_show"], pkg=p)
    if show is None:
        raise SetupFailed(f"{tag}: Settings shows no {EN['passkey_icons_show']!r} for passkeys without a site icon")
    tap(show)
    s = wait(lambda s: s.has(text=EN["passkey_icons_offer_title"], pkg=p), 10, tag=f"{tag}-offer")
    if s is None:
        raise SetupFailed(f"{tag}: Show did not open {EN['passkey_icons_offer_title']!r}")
    ui.tap_text(s, regex="^" + re.escape(EN["download"]), pkg=p)
    lines = []
    for _ in range(10):
        time.sleep(1.5)
        lines = grep(favicon_lines(mark), r"Favicon offer")
        if lines:
            break
    if not lines or not all(SITE in ln for ln in lines):
        raise SetupFailed(f"{tag}: Download fetched no icon of {SITE}: {short(favicon_lines(mark)[:3])}")
    job.info(f"{tag}: {short(lines[:3])}")


def part_b(job):
    """G3b's start state (steps 10-15): a, b, c and d with webauthn.io's icon (steps 2 and 4); e registered with
    direct while attestation is off (step 7), f with direct and g with none while it is on (step 8); attestation off
    again."""
    STATE["job"] = job
    with Site(job) as web:
        for k in ("a", "b", "c", "d"):
            setup_register(job, web, k, None, f"setup-{k}")
    setup_icons(job, "setup-icons")
    with Site(job) as web:
        setup_register(job, web, "e", "direct", "setup-e")
    setup_attestation(job, True, "setup-attestation-on")
    with Site(job) as web:
        for att, k in (("direct", "f"), ("none", "g")):
            setup_register(job, web, k, att, f"setup-{k}")
    setup_attestation(job, False, "setup-attestation-off")


def part_c(job):
    """G3c's start state (steps 16-20): a, b, c, d, e and f, all with webauthn.io's icon; b and d renamed Ghostb and
    Workd, and b in the trash, as step 15 leaves them."""
    STATE["job"] = job
    with Site(job) as web:
        for k in ("a", "b", "c", "d", "e", "f"):
            setup_register(job, web, k, None, f"setup-{k}")
    setup_icons(job, "setup-icons")
    rename(job, u("b"), "Ghostb", "setup-name-b")
    rename(job, u("d"), "Workd", "setup-name-d")
    to_list("setup-list")
    s = to_trash(job, u("b"), "setup-b-trashed")
    if in_main(s, u("b")):
        raise SetupFailed(f"setup: {u('b')} did not move to the trash")
    job.info(f"setup: {u('b')} (Ghostb) in the trash, {u('d')} renamed Workd")


STEPS = [
    Step(1, ["277"], "Attestation is off after installation", fn=bind(step1), passkey=True),
    Step(2, ["406", "2", "3", "13"],
         "Register and sign in: one prompt, Software pill, red chip, the sign counter goes up", fn=bind(step2)),
    Step(3, ["265", "330"], "No Favicon line, the KeltKey chip; the browser titles; no app-list download",
         depends=(2,), fn=bind(step3)),
    Step(4, ["266", "267"], "The Snackbar after a new passkey, Missing site icons, its choices and end conditions",
         fn=bind(step4)),
    Step(5, ["6", "12"], "webauthn.io shows device bound credential and device-bound passkey",
         depends=(2,), fn=bind(step5)),
    Step(6, ["4"], "Registering the same account again is refused", depends=(2,), fn=bind(step6)),
    Step(7, ["26", "181"],
         "Attestation off: direct gives decision=SETTING_OFF; switch and label toggle; survives a force-stop",
         fn=bind(step7)),
    Step(8, ["407"],
         "Attestation on: direct and none answer none with the all-zero AAGUID; no Attested pill; off again",
         fn=bind(step8)),
    Step(9, ["29", "31", "32", "33"],
         "List rows, the detail card, pill explanations, back and scroll position, rotation, live update",
         depends=(2, 4, 7), fn=bind(step9)),
    Step(10, ["41"], "Rename", depends=(2,), fn=bind(step10)),
    Step(11, ["268", "45"], "A tap on the chip asks; Cancel downloads nothing; Download brings the icon",
         depends=(7, 8), fn=bind(step11)),
    Step(12, ["47", "48"], "In-flight behaviour; the whole chip is the touch target; the largest font size",
         depends=(8, 11), fn=bind(step12)),
    Step(13, ["46"], "Airplane mode: a refresh fails and leaves the icon unchanged", depends=(11,),
         fn=bind(step13)),
    Step(14, ["269"], "The confirmation off and on again", depends=(11,), fn=bind(step14)),
    Step(15, ["53", "54", "55"],
         "Move to the trash, the trashed passkey's card, restore, search with trashed passkeys",
         depends=(2, 4), fn=bind(step15)),
    Step(16, ["56"], "Delete now with the fingerprint: cancel, lock during the prompt, rotation, confirm",
         depends=(15,), fn=bind(step16)),
    Step(17, ["57"], "A passkey in the trash is not offered for sign-in; restored, it is", depends=(8,),
         fn=bind(step17)),
    Step(18, ["58"], "Re-registering a trashed passkey's account: cancelled keeps it, confirmed replaces it",
         depends=(7,), fn=bind(step18)),
    Step(19, ["66"], "Repeated quick swipes: no flapping", depends=(4,), fn=bind(step19)),
    Step(20, ["64"], "RTL pass of the list, the detail screen and the trash", depends=(2, 4), fn=bind(step20)),
]

# The setup of each part after the first (emulator-checks-split M6); run.py runs it after the shared setup.
PART_SETUP = {"b": part_b, "c": part_c}
