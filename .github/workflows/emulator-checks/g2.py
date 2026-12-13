"""G2 — First start and the gates (I): the steps of emulator-checks design §3, in order.

Setup: D and the probe installed; no screen lock, I not installed. The steps follow the maintainer's order: lock,
try a passkey, turn passkeys on, try again, use an app, turn notifications on, use the app again.

KeltKey is turned on and off as passkey provider through the secure setting credential_service, as the shared setup
does; Android's passkey settings are opened where a check opens them (the gear, Open passkey settings).
"""

import calendar
import os
import re
import time

import kk
import ui
from kk import AR, AR_RAW, EN, EN_RAW, norm
from steps import SiteUnavailable, Step
from ui import capture, dump, key, sh, tap, wait

SETUP = {"install": ["D"], "probe": True}

SETTINGS = "com.android.settings"
PERMISSIONS = re.compile(r"permissioncontroller")
STATE = {}


def pi():
    return kk.pkg("I")


def app():
    return kk.label("I")


def T(texts, name, *args):
    """A text of strings.xml (texts EN or AR) with its placeholders filled; without args the product name."""
    raw = (EN_RAW if texts is EN else AR_RAW)[name]
    return norm(kk.fmt(raw, *args) if args else texts[name])


# ---------------------------------------------------------------- screens

def is_notice(s, texts=EN):
    return s.has(text=texts["insecure_notice_heading"], pkg=pi())


def is_lock_gate(s, texts=EN):
    return s.has(text=texts["screen_lock_heading"], pkg=pi())


def is_welcome(s, texts=EN):
    p = pi()
    return (not s.has(desc=texts["info_title"], pkg=p) and not s.has(text=texts["onboarding_setup_heading"], pkg=p)
            and (s.has(regex="^" + re.escape(norm(texts["welcome_confirm"])[:30]), pkg=p)
                 or s.has(regex="^" + re.escape(norm(texts["info_tagline"])[:30]), pkg=p)
                 or s.has(text=texts["warning_heading"], pkg=p)))


def is_setup(s, texts=EN):
    return s.has(text=texts["onboarding_setup_heading"], pkg=pi()) and not s.has(desc=texts["info_title"], pkg=pi())


def is_notifications_step(s, texts=EN):
    return s.has(text=texts["notifications_step_heading"], pkg=pi()) and s.has(text=texts["not_now"], pkg=pi())


def is_main(s):
    return kk.main_shown(s, pi())


def screen_name(s):
    for name, f in (("notice", is_notice), ("screen-lock gate", is_lock_gate), ("Welcome", is_welcome),
                    ("setup step", is_setup), ("notifications step", is_notifications_step), ("start view", is_main)):
        if f(s) or (name != "start view" and f(s, AR)):
            return name
    if s.has(text=EN["info_title"], pkg=pi()) or s.has(regex=r"^System log:", pkg=pi()):
        return "Info"
    return f"other ({ui.top_package()}: {kk.texts_of(s, pi())[:4]})"


def fresh_start(tag):
    """A new process of I: force-stop and start; the first screen."""
    kk.start(pi())
    return wait(lambda s: bool(kk.texts_of(s, pi())), 20, tag=tag) or dump()


def past_notice(job, tag, texts=EN):
    """From a new process to the screen after the notice."""
    s = wait(lambda s: is_notice(s, texts), 20)
    job.require(s is not None, f"{tag}: the notice shows at the start")
    ui.tap_text(s, text=texts["insecure_notice_continue"], pkg=pi())
    s = wait(lambda s: not is_notice(s, texts) and bool(kk.texts_of(s, pi())), 15, tag=f"{tag}-after-notice")
    return s or dump()


def back_to_app(package=None):
    package = package or pi()
    for _ in range(4):
        if ui.top_package() == package:
            return True
        key(4)
        time.sleep(1.5)
    if ui.top_package() != package:
        kk.launcher_start(package)
    return ui.top_package() == package


def mirrored(job, what, en, ar, width, tol=None, start_only=False):
    """Whether ar's bounds mirror en's about the screen's middle (M8: positions, not texts). start_only compares the
    start edge alone, for a text whose width differs between the languages."""
    tol = tol if tol is not None else ui.dp(16)
    if en is None or ar is None:
        return job.ok(False, f"RTL: {what}: not found (en {en}, ar {ar})")
    d1, d2 = abs(en[0] - (width - ar[2])), 0 if start_only else abs(en[2] - (width - ar[0]))
    return job.ok(d1 <= tol and d2 <= tol,
                  f"RTL: {what} mirrored: en x {en[0]}–{en[2]}, ar x {ar[0]}–{ar[2]} of {width} (off by {d1}, {d2})")


def box(n):
    return (n.x1, n.y1, n.x2, n.y2) if n is not None else None


def settings_item(s):
    """The navigation bar's Settings item."""
    w, h = ui.size()
    for n in s.nodes:
        if n.pkg == pi() and n.cy > h * 0.8 and (n.text == EN["nav_settings"] or n.desc.startswith(EN["nav_settings"])):
            return n
    return None


def badge(job, s, tag, expected):
    """The red dot on Settings: its announcement (nav_settings_off or nav_settings_notifications_off) and its pixels."""
    n = settings_item(s)
    if n is None:
        return job.ok(False, f"{tag}: the Settings item not found")
    frame = ui.raw_frame()
    holder = [x for x in s.nodes if x.pkg == pi() and x.clickable and x.y1 <= n.cy <= x.y2 and x.x1 <= n.cx <= x.x2]
    # The selected item is not clickable, so without a holder the icon's area above the label is read.
    x1, y1, x2 = (holder[0].x1, holder[0].y1, holder[0].x2) if holder else (n.x1 - ui.dp(30), n.y1 - ui.dp(48), n.x2 + ui.dp(30))
    red = ui.red_pixels(frame, x1, y1, x2, n.y1 if n.y1 > y1 + ui.dp(12) else (y1 + n.y2) // 2)
    descs = sorted({x.desc for x in s.nodes if x.pkg == pi() and x.desc.startswith(EN["nav_settings"])})
    if expected is None:
        return job.ok(red < 10 and not descs, f"{tag}: no red dot on Settings ({red} red pixels; {descs})")
    return job.ok(red >= 10 and expected in descs, f"{tag}: the red dot on Settings ({red} red pixels), announced "
                                                   f"{descs} (expected {expected!r})")


def nav_to(name):
    return kk.nav(pi(), "^" + re.escape(EN[name]) + "$")


def passkey_settings(tag):
    """Android's passkey settings (the page KeltKey opens); the screen."""
    sh(f"am start -a android.settings.CREDENTIAL_PROVIDER -d package:{pi()}")
    time.sleep(3)
    return capture(tag)


def provider_row(s, label):
    """The settings page's row of label: (name node, switch, gear)."""
    names = [n for n in s.nodes if n.pkg == SETTINGS and n.text == label]
    if not names:
        return None, None, None
    nm = names[0]
    row = [n for n in s.nodes if n.pkg == SETTINGS and n.y1 - ui.dp(24) <= nm.cy <= n.y2 + ui.dp(24) and n is not nm]
    switch = next((n for n in row if n.cls.endswith("Switch") or (n.checkable and n.x1 > nm.x2)), None)
    gear = next((n for n in row if n.clickable and re.search(r"(?i)setting|gear|preference", n.desc)), None)
    if gear is None:
        gear = next((n for n in row if n.clickable and n.cls.endswith(("ImageView", "ImageButton")) and n.x1 > nm.x2
                     and n is not switch), None)
    return nm, switch, gear


def row_target(s, nm, switch):
    """Without a gear, the row's own target: its clickable part around the name, left of the switch (Android's
    passkey settings list a provider as a switch preference whose title part opens the provider's settings)."""
    return next((n for n in s.nodes if n.pkg == SETTINGS and n.clickable and n.x1 <= nm.cx <= n.x2
                 and n.y1 <= nm.cy <= n.y2 and n is not switch), None)


def provider_ui(job, on, tag):
    """With Android's passkey settings in front, turns I on or off with its switch, confirming a dialog; the secure
    setting when the switch does not do it. Returns how it was done."""
    s, nm = ui.scroll_to(text=app(), pkg=SETTINGS)
    _, switch, _ = provider_row(s, app())
    how = "setting"
    if switch is not None and switch.checked != on:
        tap(switch)
        time.sleep(2)
        d = capture(f"{tag}-dialog")
        ok = [n for n in d.nodes if re.fullmatch(r"(?i)turn (on|off)|ok|enable|allow|continue|yes|change", n.label.strip())
              and (n.clickable or n.cls.endswith("Button"))]
        if ok:
            tap(ok[-1])
            time.sleep(2)
        if kk.provider_on(pi()) == on:
            how = "switch"
    if kk.provider_on(pi()) != on:
        (kk.enable_provider if on else kk.disable_provider)(job, pi())
    job.info(f"{tag}: I turned {'on' if on else 'off'} by the {how} (switch {switch!r})")
    return how


def accepted_round(job):
    """Step 1's Info part: Info is shown only after acceptance and setup (MainActivity shownScreen), so this takes I
    through the gates with a temporary PIN; step 1 then installs I afresh and removes the PIN."""
    p = pi()
    job.require(kk.set_pin(job), "a temporary PIN for the Info page")
    kk.enable_provider(job, p)
    mark = job.log.mark("G2 1 info")
    kk.start(p)
    s = kk.to_main(p, "1-round")
    job.require(is_main(s), f"the start view for the Info page ({screen_name(s)})")
    ui.tap_text(s, desc=EN["info_title"], pkg=p)
    s = wait(lambda s: s.has(regex=r"^System log:", pkg=p) or s.has(text=EN["info_version_heading"], pkg=p), 5) or dump()
    s, n = ui.scroll_to(regex=r"^System log:", pkg=p)
    capture("1-info-system-log")
    want = T(EN, "info_log", EN["info_log_diagnostic"])
    job.ok(n is not None and norm(n.label) == want, f"Info › KeltKey tab: {n.label if n else None!r} (expected {want!r})")
    s, n = ui.scroll_to(text=EN["info_privacy_heading"], pkg=p)
    if n is not None:
        tap(n)
        ui.swipe_up(0.3)
    s = capture("1-privacy-section")
    texts = kk.texts_of(s, p)
    after = texts[texts.index(norm(EN["info_privacy_heading"])) + 1:] if norm(EN["info_privacy_heading"]) in texts else texts
    stops = {norm(EN[k]) for k in ("info_licenses_heading", "info_notices_heading", "info_components_heading",
                                   "info_title", "nav_passkeys", "nav_codes")} | {"Back", "Navigate up"}
    body = after[:next((k for k, t in enumerate(after) if t in stops), len(after))]
    stub = [norm(EN["app_privacy_open_source"]), norm(EN["app_privacy_stub"]), norm(EN["app_privacy_stub_developer"])]
    job.ok(body == stub, f"the privacy-policy section shows the stub: {body}")
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
    pol = [ln.split("KeltKey", 1)[-1] for ln in lines if "PolicyAccess: " in ln]
    job.ok(any("PolicyAccess: stub (NO_LIST)" in ln for ln in pol), f"I's log: {pol[:3]}")


def launcher_icons(job):
    """The launcher's app list: KeltKey Dev and Insecure KeltKey, I's icon on a red disc."""
    key(3)
    time.sleep(2)
    w, h = ui.size()
    names = []
    for k in range(4):
        if k % 2 == 0:
            key(284)                        # KEYCODE_ALL_APPS
        else:
            sh(f"input swipe {w // 2} {int(h * 0.65)} {w // 2} {int(h * 0.15)} 300")
        time.sleep(3)
        s = capture("1-app-drawer")
        names = [n for n in s.nodes if "KeltKey" in n.label]
        if any(n.label == kk.label("D") for n in names) and any(n.label == app() for n in names):
            break
        key(3)
        time.sleep(2)
    d = next((n for n in names if n.label == kk.label("D")), None)
    i = next((n for n in names if n.label == app()), None)
    job.ok(d is not None and i is not None, f"the launcher shows {d.label if d else None!r} and {i.label if i else None!r}")
    if i is not None:
        frame = ui.raw_frame()
        # The launcher's item node holds the icon above its label.
        area = (i.cx - ui.dp(30), i.y1, i.cx + ui.dp(30), i.y1 + (i.y2 - i.y1) * 6 // 10)
        kk.crop(frame, "1-launcher-icon-I", *area)
        cols = ui.region_colours(frame, *area, step=3)
        reds = sum(share for c, share in cols if ui.is_red(c))
        job.ok(reds >= 0.08, f"I's launcher icon: colours {[(ui.hexc(c), share) for c, share in cols]} (red share "
                             f"{reds:.0%}; the disc is #C62828)")
    key(3)


# ---------------------------------------------------------------- the notice (405, 411)

def notice_texts(job, s, tag, texts=EN):
    order = kk.texts_of(s, pi())
    want = [norm(texts[k]) for k in ("insecure_notice_heading", "insecure_notice", "insecure_notice_passkeys",
                                     "insecure_notice_continue")]
    job.ok(order == want, f"{tag}: heading, both paragraphs and Continue, in this order, nothing else: {order}")
    clickable = [n for n in s.nodes if n.pkg == pi() and n.clickable]
    job.ok(len(clickable) == 1 and s.has(text=texts["insecure_notice_continue"], pkg=pi()),
           f"{tag}: exactly one clickable element ({clickable})")


def notice_colour(job, tag, dark):
    frame = ui.raw_frame()
    w, h = frame[0], frame[1]
    s = dump()
    btn = s.first(text=EN["insecure_notice_continue"], pkg=pi()) or s.first(text=AR["insecure_notice_continue"], pkg=pi())
    y1 = (btn.y2 + ui.dp(16)) if btn else int(h * 0.75)
    cols = ui.region_colours(frame, 0, y1, w, int(h * 0.9), step=8)
    top = cols[0][0] if cols else (0, 0, 0)
    job.ok(ui.is_red(top, dark) and cols[0][1] >= 0.8,
           f"{tag}: the surface below the button is red: {ui.hexc(top)} ({cols[0][1] if cols else 0:.0%})")


def step1(job):
    """404: I next to D, its own app; then D is uninstalled."""
    p, d = pi(), kk.pkg("D")
    ok, out = kk.install("I")
    job.require(ok, f"adb install I next to D: {out[-60:]!r}")
    kk.track(job)
    pkgs = sorted(re.findall(r"package:(\S+)", sh("pm list packages")))
    job.ok(p in pkgs and d in pkgs and p != d, f"I and D side by side: {[x for x in pkgs if 'keltkey' in x]}")
    job.ok(re.fullmatch(r"Insecure KeltKey( [0-9a-f]{7})?", app()), f"I's name {app()!r}")
    ra = sh(f"run-as {p} true; echo rc=$?").strip()
    flags = sh(f"dumpsys package {p} | grep -m1 'pkgFlags='").strip()
    job.ok(ra.endswith("rc=0") and "DEBUGGABLE" in flags, f"I is debuggable: run-as {ra!r}; {flags}")
    launcher_icons(job)
    accepted_round(job)
    # A fresh install for the gates that follow; the temporary PIN and the provider setting go.
    kk.disable_provider(job, p)
    sh(f"pm uninstall {p}")
    kk.clear_lock(job)
    ok, out = kk.install("I")
    job.require(ok, f"I installed afresh: {out[-60:]!r}")
    kk.track(job)
    out = sh(f"pm uninstall {d}").strip()
    job.ok(f"package:{d}\n" not in sh("pm list packages") + "\n", f"D uninstalled ({out})")
    job.require(not kk.has_lock(), "no screen lock again")


def step2(job):
    """405: the notice at every process start (light and dark)."""
    p = pi()
    mark = job.log.mark("G2 2 first start")
    sh(f"am force-stop {p}")
    sh(f"am start -n {p}/{kk.MAIN}")
    seen, end = set(), time.time() + 6
    while time.time() < end:
        seen |= set(kk.texts_of(dump(), p))
    job.ok(not any(norm(EN["tee_gate_testing"]) in t or norm(EN["tee_gate_heading"]) in t for t in seen),
           "no TEE gate and no TEE progress line in the first 6 s")
    s = wait(is_notice, 20, tag="2-notice-light")
    job.require(s is not None, "the notice is the first screen")
    notice_texts(job, s, "light")
    notice_colour(job, "light", False)
    p1 = kk.pid(p)
    key(4)
    time.sleep(2)
    job.ok(ui.top_package() != p, f"back leaves the app ({ui.top_package()})")
    kk.launcher_start(p)
    s = wait(is_notice, 15, tag="2-relaunch-same-process")
    job.require(s is not None and kk.pid(p) == p1, f"the launcher in the living process {p1}: the notice again")
    mark = job.log.mark("G2 2 continue")
    ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=p)
    s = wait(lambda s: not is_notice(s) and bool(kk.texts_of(s, p)), 15, tag="2-after-continue")
    job.ok(s is not None and is_lock_gate(s), f"Continue opens the next screen: {screen_name(s) if s else None}")
    hits = [ln for ln in kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark)) if "InsecureNotice: dismissed for this process" in ln]
    job.ok(len(hits) == 1, f"the log: InsecureNotice: dismissed for this process ({len(hits)})")
    kk.rotate(1)
    s = capture("2-rotated")
    job.ok(not is_notice(s) and is_lock_gate(s), f"a rotation keeps it dismissed ({screen_name(s)})")
    kk.rotate(0)
    key(3)
    time.sleep(2)
    kk.launcher_start(p)
    s = capture("2-home-and-back")
    job.ok(not is_notice(s) and bool(kk.texts_of(s, p)), f"Home, then the launcher: no notice ({screen_name(s)})")
    kk.start(p)
    s = wait(is_notice, 15, tag="2-new-process")
    job.ok(s is not None, "a new process shows the notice again")
    kk.night(True)
    try:
        kk.start(p)
        s = wait(is_notice, 15, tag="2-notice-dark")
        job.require(s is not None, "dark mode: the notice at a start")
        notice_texts(job, s, "dark")
        notice_colour(job, "dark", True)
        p1 = kk.pid(p)
        key(4)
        time.sleep(2)
        job.ok(ui.top_package() != p, "dark: back leaves the app")
        kk.launcher_start(p)
        s = wait(is_notice, 15, tag="2-dark-relaunch")
        job.ok(s is not None and kk.pid(p) == p1, "dark: the launcher in the living process shows the notice again")
        kk.night(False)
        s = wait(is_notice, 10, tag="2-switched-to-light")
        if job.ok(s is not None, "switched to light while the notice shows: it stays"):
            notice_colour(job, "switched to light", False)
        kk.night(True)
        s = wait(is_notice, 10, tag="2-switched-to-dark")
        job.require(s is not None, "switched to dark while the notice shows: it stays")
        mark = job.log.mark("G2 2 dark continue")
        ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=p)
        s = wait(lambda s: not is_notice(s) and bool(kk.texts_of(s, p)), 10, tag="2-dark-after-continue")
        hits = [ln for ln in kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark)) if "InsecureNotice: dismissed" in ln]
        job.ok(s is not None and len(hits) == 1, "dark: Continue dismisses the notice and logs it")
        kk.rotate(1)
        s = capture("2-dark-rotated")
        job.ok(not is_notice(s), "dark: no notice after a rotation")
        kk.rotate(0)
        kk.start(p)
        s = wait(is_notice, 15, tag="2-dark-new-process")
        job.ok(s is not None, "dark: a new process shows the notice again")
    finally:
        kk.rotate(0)
        kk.night(False)


def step3(job):
    """411: the notice in ar is Arabic and mirrored (M8: positions)."""
    p = pi()
    kk.app_locale(p, "ar")
    try:
        kk.start(p)
        s = wait(lambda s: is_notice(s, AR), 15, tag="3-ar-notice")
        job.require(s is not None, f"ar: the heading {AR['insecure_notice_heading']!r}")
        notice_texts(job, s, "ar", AR)
        w, h = ui.size()
        nodes = [n for n in s.nodes if n.pkg == p and n.label]
        btn = s.first(text=AR["insecure_notice_continue"], pkg=p)
        job.ok(btn is not None and btn.x2 > w * 0.85 and btn.x1 > w * 0.4 and all(btn.y1 >= n.y2 for n in nodes if n is not btn),
               f"ar: the button stands at the right below the texts [{btn.x1 if btn else '?'}, {btn.x2 if btn else '?'}] of {w}")
        head = nodes[0]
        job.ok(head.x2 > w * 0.85, f"ar: the heading starts at the right (x {head.x1}–{head.x2} of {w})")
        frame = ui.raw_frame()
        band = (0, max(0, head.y1 - ui.dp(76)), w, head.y1 - 4)
        kk.crop(frame, "3-ar-padlock-band", *band)
        xs = ui.xs_of(frame, *band, lambda c: not ui.is_red(c) and not ui.is_red(c, True))
        job.ok(bool(xs) and min(xs) > w * 0.6, f"ar: the padlock above the heading stands at the right "
                                                f"(x {min(xs) if xs else '?'}–{max(xs) if xs else '?'} of {w})")
    finally:
        kk.app_locale(p, "")


def step4(job):
    """170: without a screen lock only the screen-lock gate; back leaves; reopening shows it again."""
    p = pi()
    fresh_start("4-start")
    s = past_notice(job, "4")
    job.require(is_lock_gate(s), f"after the notice: the screen-lock gate ({screen_name(s)})")
    s = capture("4-gate")
    texts = kk.texts_of(s, p)
    want = [app(), norm(EN["screen_lock_heading"]), norm(EN["screen_lock_text"]), norm(EN["screen_lock_button"])]
    job.ok(texts == want, f"the gate: the app name, Screen lock needed, the text and Set screen lock: {texts}")
    job.ok(not s.has(text=EN["screen_lock_destroyed_heading"], pkg=p), "no red note")
    name = s.first(text=app(), pkg=p)
    if name is not None:
        logo = ui.drawn(ui.raw_frame(), 0, max(0, name.y1 - ui.dp(100)), ui.size()[0], name.y1 - 2)
        job.ok(logo >= 0.02, f"the logo above the app name ({logo:.0%} drawn)")
    key(4)
    time.sleep(2)
    job.ok(ui.top_package() != p, f"back leaves the app ({ui.top_package()})")
    kk.launcher_start(p)
    s = capture("4-reopened")
    job.ok(is_lock_gate(s), f"reopening shows the gate again ({screen_name(s)})")
    fresh_start("4-new-process")
    s = past_notice(job, "4-new")
    job.ok(is_lock_gate(s), f"a new process: the notice, then the gate ({screen_name(s)})")


def lock_ui(job, tag):
    """In Android's screen-lock picker: PIN, the PIN twice, and the lock-screen notification choice, until the picker
    returns to I; True when a lock is set this way."""
    end = time.time() + 90
    n = typed = 0
    while time.time() < end and ui.top_package() != pi():
        s = dump()
        n += 1
        if n % 3 == 1:
            capture(f"{tag}-{n:02d}")
        field = [x for x in s.nodes if x.pkg == SETTINGS and (x.password or x.cls.endswith("EditText"))]
        if field and typed < 2:
            tap(field[0])
            ui.type_text(ui.PIN)
            key(66)
            typed += 1
            time.sleep(2)
            continue
        # The picker first offers fingerprint combinations; the plain PIN is behind "Continue without …".
        plain = [x for x in s.nodes if x.pkg == SETTINGS and re.match(r"(?i)^continue without", x.label.strip())]
        if plain and not field:
            tap(plain[0])
            continue
        pin = [x for x in s.nodes if x.pkg == SETTINGS and re.fullmatch(r"(?i)pin", x.label.strip())]
        if pin and not field:
            tap(pin[0])
            continue
        done = [x for x in s.nodes if x.pkg == SETTINGS and re.fullmatch(r"(?i)done|next|confirm|ok", x.label.strip())
                and (x.clickable or x.cls.endswith("Button"))]
        if done:
            tap(done[0])
            continue
        time.sleep(1.5)
    return kk.has_lock()


def step5(job):
    """171: Set screen lock opens the picker; without a lock the gate stays; a PIN leads to the Welcome page; then a
    fingerprint (setup)."""
    p = pi()
    s = dump()
    if not is_lock_gate(s):
        fresh_start("5-start")
        s = past_notice(job, "5")
    job.require(is_lock_gate(s), f"the screen-lock gate ({screen_name(s)})")
    ui.tap_text(s, text=EN["screen_lock_button"], pkg=p)
    time.sleep(3)
    s = capture("5-picker")
    top = ui.top_package()
    job.ok(top == SETTINGS, f"Set screen lock opens Android's screen-lock picker ({top}: {[x.label for x in s.nodes if x.label][:6]})")
    back_to_app()
    s = capture("5-back-without-lock")
    job.ok(is_lock_gate(s), f"returning without a lock keeps the gate ({screen_name(s)})")
    ui.tap_text(s, text=EN["screen_lock_button"], pkg=p)
    time.sleep(3)
    by_ui = lock_ui(job, "5-set-pin")
    if not by_ui:
        job.info("the PIN could not be set through the picker; set with locksettings while the picker is open")
        kk.set_pin(job)
    job.info(f"PIN set {'through the picker' if by_ui else 'with locksettings'}")
    end = time.time() + 20
    while time.time() < end and ui.top_package() != p:
        key(4)
        time.sleep(2)
    s = wait(is_welcome, 15, tag="5-welcome")
    job.ok(s is not None, f"returning with a lock shows the Welcome page without a tap ({screen_name(dump())})")
    job.require(kk.enroll_fingerprint(job), "a fingerprint is enrolled (setup)")


def welcome_texts(job, tag):
    """The Welcome page's texts, scrolled through; and that it has no top bar."""
    p = pi()
    seen = kk.collect(p)
    with open(ui.path(f"{tag}-texts.txt"), "w") as f:
        f.write("\n".join(seen) + "\n")
    wants = [app(), norm(EN["info_tagline"]), norm(EN["warning_heading"]), norm(EN["welcome_no_backup"]),
             norm(EN["welcome_reset"])[:40], norm(EN["welcome_safe"]), norm(EN["welcome_sync"]),
             norm(EN["welcome_confirm"]), norm(EN["continue_button"])]
    missing = [w for w in wants if not any(t.startswith(w[:40]) for t in seen)]
    job.ok(not missing, f"{tag}: logo and name, the intro, the red card's heading and four paragraphs, the box and "
                        f"Continue (missing: {missing})")


class Button:
    """A button's text node with the state of the nodes around it: Compose publishes the text as a child of the
    clickable node, and the disabled state on the button's node."""

    def __init__(self, s, n):
        self.node = n
        around = [x for x in s.nodes if x.pkg == n.pkg and x.x1 <= n.cx <= x.x2 and x.y1 <= n.cy <= x.y2
                  and x.y2 - x.y1 <= ui.dp(80)]
        self.enabled = all(x.enabled for x in around)
        self.x1, self.y1, self.x2, self.y2 = min(x.x1 for x in around), min(x.y1 for x in around), \
            max(x.x2 for x in around), max(x.y2 for x in around)
        self.cx, self.cy = (self.x1 + self.x2) // 2, (self.y1 + self.y2) // 2

    def __repr__(self):
        return f"<Button {self.node.label!r} {'enabled' if self.enabled else 'disabled'} [{self.x1},{self.y1}][{self.x2},{self.y2}]>"


def confirm_row(s, texts=EN):
    """(the checkable row of the statement, its text node, Continue as Button)."""
    p = pi()
    c = s.first(text=texts["continue_button"], pkg=p)
    cont = Button(s, c) if c is not None else None
    text = s.first(regex="^" + re.escape(norm(texts["welcome_confirm"])[:30]), pkg=p)
    if text is None:
        return None, None, cont
    rows = [n for n in s.nodes if n.pkg == p and n.checkable and n.y1 <= text.cy <= n.y2]
    return (rows[0] if rows else None), text, cont


def to_confirm(texts=EN):
    """Scrolls the Welcome page to the statement and Continue; (screen, row, text, Continue)."""
    s, _ = ui.scroll_to(text=texts["continue_button"], pkg=pi())
    row, text, cont = confirm_row(s, texts)
    return s, row, text, cont


def step6(job):
    """67: the Welcome page; back and a force-stop store nothing; Clear storage brings the notice and it back."""
    p = pi()
    s = dump()
    if not is_welcome(s):
        fresh_start("6-start")
        s = past_notice(job, "6")
    job.require(is_welcome(s), f"the Welcome page ({screen_name(s)})")
    capture("6-welcome")
    job.ok(not s.has(desc=EN["info_title"], pkg=p) and not s.has(regex=r"(?i)^(navigate up|back)$", pkg=p),
           "no top bar: no Info button, no back arrow")
    frame = ui.raw_frame()
    card = s.first(text=EN["warning_heading"], pkg=p)
    if card is not None:
        cols = ui.region_colours(frame, card.x1, card.y1, card.x2, card.y2 + ui.dp(60), step=4)
        job.ok(cols and ui.is_reddish(cols[0][0]), f"the card is red ({ui.hexc(cols[0][0]) if cols else '?'})")
    welcome_texts(job, "6")
    s, row, text, cont = to_confirm()
    job.ok(row is not None and not row.checked, f"the box is unticked ({row})")
    job.ok(cont is not None and not cont.enabled, f"Continue is disabled ({cont})")
    tap(row or text)
    mark = job.log.mark("G2 6 back")
    key(4)
    time.sleep(2)
    job.ok(ui.top_package() != p, f"back leaves the app ({ui.top_package()})")
    fresh_start("6-after-back")
    s = past_notice(job, "6-after-back")
    job.ok(is_welcome(s), f"after back the Welcome page again ({screen_name(s)})")
    s, row, _, _ = to_confirm()
    job.ok(row is not None and not row.checked, "the box is unticked again")
    accepted = [ln for ln in kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark)) if "welcome accepted" in ln]
    job.ok(not accepted, f"no acceptance stored ({len(accepted)} 'welcome accepted' lines)")
    if row is not None:
        tap(row)
    fresh_start("6-force-stop")
    s = past_notice(job, "6-force-stop")
    s, row, _, _ = to_confirm()
    job.ok(is_welcome(s) and row is not None and not row.checked, "after a force-stop: the Welcome page, unticked")
    out = sh(f"pm clear {p}").strip()
    job.info(f"Clear storage: pm clear {p}: {out}")
    fresh_start("6-cleared")
    s = wait(is_notice, 15, tag="6-cleared-notice")
    job.ok(s is not None, "after Clear storage: the notice")
    s = past_notice(job, "6-cleared")
    job.ok(is_welcome(s), f"after Clear storage: the Welcome page ({screen_name(s)})")


def step7(job):
    """160: before acceptance a shared picture and an otpauth:// link show the Welcome page and save nothing."""
    p = pi()
    fresh_start("7-start")
    s = past_notice(job, "7")
    job.require(is_welcome(s), f"the Welcome page ({screen_name(s)})")
    key(3)
    width = 64
    rows = [bytes([255, 255, 255] * width) for _ in range(width)]
    uri = kk.push_picture(job, "kk-g2-share.png", kk.png(width, width, rows))
    account = f"g2share-{kk.RUN_ID[-6:]}"
    secret = "NBSWY3DPO5XXE3DEMFZWG2LPNZ2GK43U"
    link = f"otpauth://totp/G2Link:{account}?secret={secret}&issuer=G2Link"
    job.used(account, secret, link, "G2Link")
    for what, cmd in (("the shared picture", f"am start -a android.intent.action.SEND -t image/png "
                                              f"--eu android.intent.extra.STREAM '{uri}' --grant-read-uri-permission -p {p}"),
                      ("the link", f"am start -a android.intent.action.VIEW -d '{link}' -p {p}")):
        mark = job.log.mark(f"G2 7 {what}")
        out = sh(cmd)
        job.info(f"{what}: {out.strip()[-120:]}")
        s = wait(lambda s: is_welcome(s) or is_notice(s), 15, tag=f"7-{what.split()[-1]}")
        job.ok(s is not None and is_welcome(s), f"{what}: the Welcome page ({screen_name(s) if s else None})")
        lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
        drop = [ln for ln in lines if "Receive: dropped" in ln]
        job.ok(any("Receive: dropped (Welcome not accepted)" in ln for ln in drop),
               f"{what}: nothing is read: {[ln.split('KeltKey', 1)[-1] for ln in drop]}")
        saved = [ln for ln in lines if re.search(r"(?i)saved|imported|decoded", ln)]
        job.ok(not saved, f"{what}: nothing is saved ({saved[:2]})")
        key(3)


def step8(job):
    """68: I as provider before acceptance: no KeltKey create entry; the log line; then I off again."""
    p = pi()
    job.require(kk.enable_provider(job, p), "I turned on as passkey provider")
    user = f"kk-a-{kk.JOB}"
    job.used(user)
    mark = job.log.mark("G2 8")
    web = kk.Web(job, app(), p)
    try:
        for attempt in (1, 2):
            try:
                web.open()
                offered, seen = web.offers(user, "8" if attempt == 1 else "8-again")
                break
            except RuntimeError as e:
                # On a freshly booted Play image the Play Store may update a package and Chrome die meanwhile
                # (as in setup.passkeys); the registration is tried once more in a newly opened Chrome.
                if attempt == 2:
                    raise
                job.info(f"attempt 1: {e}; Chrome is opened again")
                web.close()
                time.sleep(20)
    finally:
        web.close()
        sh(f"am force-stop {kk.CHROME}")
        kk.disable_provider(job, p)
    job.ok(not offered, f"webauthn.io's registration gets no {app()!r} entry ({seen})")
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
    job.ok(any("Service: welcome not accepted; no create entry" in ln for ln in lines),
           f"I's log: Service: welcome not accepted; no create entry "
           f"({[ln.split('KeltKey', 1)[-1] for ln in lines if 'Service:' in ln][:3]})")
    job.ok(not kk.provider_on(p), "I turned off again")


def step9(job):
    """69, 75: the box and its label toggle; Continue only while ticked; tick and page survive a rotation."""
    p = pi()
    fresh_start("9-start")
    s = past_notice(job, "9")
    job.require(is_welcome(s), f"the Welcome page ({screen_name(s)})")
    heading = box(dump().first(text=EN["warning_heading"], pkg=p))
    s, row, text, cont = to_confirm()
    job.require(row is not None and text is not None, f"the statement's row ({row}, {text})")
    STATE["en"] = {"row": box(row), "text": box(text), "continue": box(cont), "heading": heading}
    box_x = row.x1 + ui.dp(12)
    for where, x, y in (("the box", box_x, row.cy), ("the label", text.cx, text.cy)):
        before = row.checked
        tap(x, y)
        s = dump()
        row, text, cont = confirm_row(s)
        job.ok(row is not None and row.checked != before, f"a tap on {where} toggles the box ({before} -> "
                                                          f"{row.checked if row else None})")
        job.ok(cont is not None and cont.enabled == row.checked, f"Continue is {'enabled' if cont and cont.enabled else 'disabled'} "
                                                                f"while the box is {'ticked' if row.checked else 'unticked'}")
    tap(row)
    s = dump()
    row, text, cont = confirm_row(s)
    job.require(row is not None and row.checked, "the box ticked again")
    STATE["en"]["box"] = checked_box(row)
    kk.rotate(1)
    s = capture("9-rotated")
    s, r2, _, c2 = to_confirm()
    job.ok(is_welcome(s) and r2 is not None and r2.checked and c2 is not None and c2.enabled,
           "after a rotation: the Welcome page, ticked, Continue enabled")
    kk.rotate(0)
    s, r3, _, _ = to_confirm()
    job.ok(r3 is not None and r3.checked, "rotated back: still ticked")


def checked_box(row):
    """The x range of the ticked box's primary-coloured pixels in the row."""
    frame = ui.raw_frame()
    xs = ui.xs_of(frame, row.x1, row.y1, row.x2, row.y2, ui.is_primary)
    return (min(xs), max(xs)) if xs else None


def step10(job):
    """122 (part): under ar, the RTL pass of the Welcome page, tick and Continue."""
    p = pi()
    kk.app_locale(p, "ar")
    fresh_start("10-start")
    s = past_notice(job, "10", AR)
    job.require(is_welcome(s, AR), f"ar: the Welcome page ({screen_name(s)})")
    w, _ = ui.size()
    capture("10-ar-welcome")
    head = dump().first(text=AR["warning_heading"], pkg=p)
    en = STATE.get("en", {})
    mirrored(job, "the card's heading (its start)", en.get("heading"), box(head), w, start_only=True)
    s, row, text, cont = to_confirm(AR)
    job.require(row is not None, "ar: the statement's row")
    mirrored(job, "the statement", en.get("text"), box(text), w)
    mirrored(job, "Continue", en.get("continue"), box(cont), w)
    if not row.checked:
        tap(row)
        s = dump()
        row, text, cont = confirm_row(s, AR)
    bx = checked_box(row) if row else None
    eb = en.get("box")
    job.ok(bx is not None and eb is not None and abs(eb[0] - (w - bx[1])) <= ui.dp(8),
           f"RTL: the box at the right (ar x {bx}, en x {eb} of {w})")
    capture("10-ar-ticked")
    mark = job.log.mark("G2 10 accept")
    tap(cont)
    s = wait(lambda s: not is_welcome(s, AR), 15, tag="10-after-continue")
    job.ok(s is not None and is_setup(s, AR), f"ar: Continue leads to the setup step ({screen_name(s) if s else None})")
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
    job.ok(any("welcome accepted" in ln for ln in lines), "the acceptance is stored (MainActivity: welcome accepted)")
    STATE["accepted"] = kk.device_date()          # the day step 24 expects, also when the run passes midnight


def status_row(job, s, texts, tag, state):
    """The provider status row: its line for state ("disabled", "enabled", "unknown") and its icon at the start of the
    first line (warning icon in the error colour, check circle in the primary colour)."""
    p = pi()
    line = T(texts, f"status_{state}", app()) if state != "enabled" else norm(texts["status_enabled"])
    n = s.first(text=line, pkg=p) or s.first(regex="^" + re.escape(line[:25]), pkg=p)
    if n is None:
        state_ok(job, tag, state, provider_state())
        return None
    w, _ = ui.size()
    frame = ui.raw_frame()
    rtl = texts is AR
    x1, x2 = (n.x2, min(w, n.x2 + ui.dp(40))) if rtl else (max(0, n.x1 - ui.dp(40)), n.x1)
    y1, y2 = n.y1 - ui.dp(2), n.y1 + ui.dp(26)
    pred = (lambda c: ui.is_red(c) or ui.is_red(c, True)) if state == "disabled" else \
        (ui.is_primary if state == "enabled" else (lambda c: max(c) - min(c) < 30 and max(c) < 160))
    xs = ui.xs_of(frame, x1, y1, x2, y2, pred)
    job.ok(len(xs) >= 10, f"{tag}: the {'warning' if state == 'disabled' else 'check' if state == 'enabled' else 'help'} "
                          f"icon at the start of the first line ({'right' if rtl else 'left'} of x {n.x2 if rtl else n.x1}; "
                          f"{len(xs)} pixels)")
    return n


# Known behaviour of Android 14 (API 34), not of the app (emulator-checks glossary, step result known behaviour).
UNKNOWN_34 = ("API 34: Android 14's CredentialManager.isEnabledCredentialProviderService throws a NullPointerException "
              "once KeltKey is turned on (I logs 'provider status check failed'), so I reads the status as unknown")
NO_GEAR_34 = ("API 34: Android 14's passkey settings show a settings gear only for the preferred service; an "
              "additional provider's row is only its switch")


def status_unreadable(job):
    """API 34's reason for an unknown status (UNKNOWN_34) when I logged it, else None."""
    if job.api != 34:
        return None
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(pi())))
    if any("MainActivity: provider status check failed" in ln for ln in lines):
        return UNKNOWN_34
    return None


def state_ok(job, tag, want, got):
    """Records whether I reports the provider status want; on API 34 an unknown status that I logged as unreadable
    is known behaviour."""
    reason = status_unreadable(job) if got == "unknown" and want == "enabled" else None
    return job.known(got == want, f"{tag}: the status reads {want} ({got})", reason)


def provider_state():
    """What I reports, read from the setup step or the Settings tab: disabled, enabled or unknown."""
    s = dump()
    for state in ("disabled", "enabled", "unknown"):
        for texts in (EN, AR):
            line = T(texts, f"status_{state}", app()) if state != "enabled" else norm(texts["status_enabled"])
            if s.has(regex="^" + re.escape(line[:25]), pkg=pi()):
                return state
    return None


def setup_step(job, texts, tag):
    """174: the setup step's content in texts."""
    p = pi()
    s = capture(f"{tag}-setup")
    state = provider_state()
    state_ok(job, tag, "disabled", state)
    status_row(job, s, texts, tag, state or "disabled")
    seen = kk.collect(p)
    wants = [app(), norm(texts["onboarding_setup_heading"]), T(texts, "setup_step_intro"),
             norm(texts["open_passkey_settings"]), norm(texts["onboarding_service_limit"]), T(texts, "onboarding_not_preferred")]
    first = re.sub(r"^\d+\.\s*", "", T(texts, "onboarding_setup_steps", app()).split("\n")[0])[:25]
    missing = [x for x in wants if x not in seen] + ([] if any(first in t for t in seen) else [first])
    job.ok(not missing,
           f"{tag}: logo and name, Setup, the intro, the steps, Open passkey settings and both hints (missing {missing})")
    s = dump()
    job.ok(not s.has(regex=r"(?i)^(navigate up|back|skip)$", pkg=p) and not s.has(text=texts["nav_passkeys"], pkg=p),
           f"{tag}: no back arrow, no skip, no navigation bar")
    job.ok(not any(x for x in seen if x == norm(texts["continue_button"])), f"{tag}: no Continue while turned off")
    return s


def step11(job):
    """174, 202 (part): the setup step with KeltKey off, its RTL pass in ar; then English."""
    p = pi()
    s = dump()
    if not is_setup(s, AR):
        fresh_start("11-start")
        s = past_notice(job, "11", AR)
    job.require(is_setup(s, AR), f"ar: the setup step ({screen_name(s)})")
    sa = setup_step(job, AR, "11-ar")
    n = sa.first(text=AR["onboarding_setup_heading"], pkg=p)
    w, _ = ui.size()
    job.ok(n is not None and n.x2 > w - ui.dp(28) and n.x1 > w * 0.4, f"ar: Setup starts at the right ({box(n)} of {w})")
    st = sa.first(regex="^" + re.escape(T(AR, "status_disabled", app())[:20]), pkg=p)
    job.ok(st is not None and app() in st.label, f"ar: the row names {app()!r} untranslated ({st.label if st else None!r})")
    kk.app_locale(p, "")
    fresh_start("11-en-start")
    s = past_notice(job, "11-en")
    job.require(is_setup(s), f"English: the setup step ({screen_name(s)})")
    se = setup_step(job, EN, "11-en")
    ne = se.first(text=EN["onboarding_setup_heading"], pkg=p)
    mirrored(job, "Setup (its start)", box(ne), box(n), w, start_only=True)


def step12(job):
    """175: no way past the setup step: back, reopening, rotation, a fresh start."""
    p = pi()
    s = dump()
    if not is_setup(s):
        fresh_start("12-start")
        s = past_notice(job, "12")
    job.require(is_setup(s), f"the setup step ({screen_name(s)})")
    key(4)
    time.sleep(2)
    job.ok(ui.top_package() != p, f"back leaves the app ({ui.top_package()})")
    kk.launcher_start(p)
    s = capture("12-reopened")
    job.ok(is_setup(s), f"reopening: the setup step ({screen_name(s)})")
    kk.rotate(1)
    s = capture("12-rotated")
    job.ok(is_setup(s), f"rotated: the setup step ({screen_name(s)})")
    kk.rotate(0)
    fresh_start("12-fresh")
    s = past_notice(job, "12-fresh")
    job.ok(is_setup(s), f"a fresh start: the setup step ({screen_name(s)})")


def gear(job, tag, expect):
    """1: the settings gear of I in Android's passkey settings opens expect (a screen test)."""
    s = passkey_settings(f"{tag}-passkey-settings")
    s, nm = ui.scroll_to(text=app(), pkg=SETTINGS)
    capture(f"{tag}-row")
    nm, switch, g = provider_row(s, app())
    job.info(f"{tag}: the row {nm}, switch {switch}, gear {g}; row nodes "
             f"{[x for x in s.nodes if nm and x.pkg == SETTINGS and x.y1 - ui.dp(24) <= nm.cy <= x.y2 + ui.dp(24)]}")
    if g is None and switch is not None and not switch.clickable:
        # API 34's settings: the whole row is the switch and only the preferred service has a gear.
        return job.known(False, f"{tag}: Android's passkey settings show a settings gear for {app()!r}",
                         NO_GEAR_34 if job.api == 34 else None, seen=f"its row is only its switch ({nm}, {switch})")
    if g is None and nm is not None:
        target = row_target(s, nm, switch)
        job.info(f"{tag}: no separate gear; the row's settings target {target}")
        job.require(target is not None, f"{tag}: the settings target of {app()!r}'s row")
        tap(nm)
    else:
        job.require(g is not None, f"{tag}: the settings gear next to {app()!r}")
        tap(g)
    s = wait(lambda s: ui.top_package() == pi() and bool(kk.texts_of(s, pi())), 15) or dump()
    if is_notice(s):
        ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=pi())
        s = wait(lambda s: not is_notice(s), 10) or dump()
    capture(f"{tag}-opened")
    return job.ok(expect(s), f"{tag}: the gear opens {screen_name(s)}")


def step13(job):
    """1: the settings gear under Additional services opens the setup step."""
    gear(job, "13", is_setup)


def step14(job):
    """176: (37) webauthn.io with KeltKey off: no entry; KeltKey on and back: the notifications step first."""
    p = pi()
    unavailable = None
    if job.api == 37:
        user = f"kk-b-{kk.JOB}"
        job.used(user)
        web = kk.Web(job, app(), p)
        try:
            web.open()
            offered, seen = web.offers(user, "14")
            job.ok(not offered, f"webauthn.io with KeltKey off: no {app()!r} entry ({seen})")
        except SiteUnavailable as e:
            # The setup part below still runs, so the steps after this one start from a set-up app.
            unavailable = e
            job.info(f"webauthn.io part not run: {e}")
        finally:
            web.close()
            sh(f"am force-stop {kk.CHROME}")
    fresh_start("14-start")
    s = past_notice(job, "14")
    job.require(is_setup(s), f"the setup step ({screen_name(s)})")
    mark = job.log.mark("G2 14 on")
    ui.tap_text(s, text=EN["open_passkey_settings"], pkg=p)
    time.sleep(3)
    capture("14-passkey-settings")
    job.ok(ui.top_package() == SETTINGS, f"Open passkey settings opens Android's passkey settings ({ui.top_package()})")
    provider_ui(job, True, "14")
    back_to_app()
    s = wait(lambda s: not is_setup(s), 15, tag="14-returned") or dump()
    reason = status_unreadable(job) if is_setup(s) and provider_state() == "unknown" else None
    job.known(is_notifications_step(s), "returning: the notifications step comes first", reason, seen=screen_name(s))
    job.ok(not s.has(regex=r"^System log:", pkg=p), "never the Info page")
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
    job.known(any("provider setup done" in ln for ln in lines),
              "the setup flag is stored (MainActivity: provider setup done)", reason)
    if is_setup(s) and s.has(text=EN["continue_button"], pkg=p):
        # The status stays unknown: the setup step's Continue (setup-settings-info-tabs M15) finishes the setup, so
        # the steps after this one start from a set-up app.
        ui.tap_text(s, text=EN["continue_button"], pkg=p)
        s = wait(is_notifications_step, 10, tag="14-continued") or dump()
        job.info(f"setup finished with Continue (status unknown): {screen_name(s)}")
    if unavailable is not None and not any(o["ok"] is False for o in job.current["observations"]):
        raise unavailable


def step15(job):
    """328: Not now leaves the red dot on Settings."""
    p = pi()
    s = dump()
    if not is_notifications_step(s):
        fresh_start("15-start")
        s = past_notice(job, "15")
    job.require(is_notifications_step(s), f"the notifications step ({screen_name(s)})")
    capture("15-step")
    texts = kk.texts_of(s, p)
    want = [app(), norm(EN["notifications_step_heading"]), T(EN, "notifications_step_text"), norm(EN["allow"]),
            norm(EN["not_now"])]
    job.ok(texts == want, f"the step: {texts}")
    ui.tap_text(s, text=EN["not_now"], pkg=p)
    s = wait(is_main, 15, tag="15-main")
    job.require(s is not None, f"Not now: the start view ({screen_name(dump())})")
    badge(job, s, "15", norm(EN["nav_settings_notifications_off"]))
    fresh_start("15-fresh")
    s = past_notice(job, "15-fresh")
    job.ok(is_main(s), f"the step appears once: a fresh start opens the start view ({screen_name(s)})")


def step16(job):
    """2: the first passkey, registered on webauthn.io through KeltKey."""
    p = pi()
    user = f"kk-c-{kk.JOB}"
    job.used(user)
    web = kk.Web(job, app(), p)
    try:
        web.open()
        rec, page, steps, offered = web.register(user, None, "16")
    finally:
        web.close()
        sh(f"am force-stop {kk.CHROME}")
    job.info(f"sheet: {steps}")
    job.ok(offered, f"Android's sheet offers {app()!r}")
    job.ok(bool(rec and rec.get("attestationObject")), f"KeltKey answered the create call ({(rec or {}).get('error')})")
    job.ok(any(re.search(r"(?i)success", ln) for ln in kk.page_line(page, r"(?i)success|error|fail")),
           f"webauthn.io: {kk.page_line(page, r'(?i)success|error|fail')}")
    STATE["user"] = user


def step17(job):
    """322 (part): the probe asks while notifications are off: nothing is counted."""
    p = pi()
    lines = kk.probe_ask(job, kk.pkg("probe"), p, ["webauthn.io"], tag="17")
    job.ok(any("webauthn.io: hasCredentialResults=" in ln for ln in lines), f"the probe got an answer ({lines})")
    time.sleep(5)
    posted = kk.notifications(p)
    job.ok(not posted, f"no notification of I ({posted})")
    STATE["17"] = True


def permission_dialog():
    s = dump()
    return s if any(PERMISSIONS.search(n.pkg) for n in s.nodes) else None


def settings_tab(tag):
    kk.start(pi())
    s = dump()
    if is_notice(s):
        ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=pi())
        wait(is_main, 15)
    nav_to("nav_settings")
    time.sleep(1)
    return capture(tag)


def unused_categories():
    """Android's notification settings list a channel without posts only under "Show unused categories", and API
    37's in a collapsed group "Other"; both are opened until the channel shows."""
    s, n = ui.scroll_to(timeout_swipes=4, text=EN["app_check_notification_channel"], pkg=SETTINGS)
    for label in (r"(?i)^show unused categories$", r"(?i)^other$"):
        if n is not None:
            break
        ui.swipe_down(0.8)
        more = dump().first(regex=label, pkg=SETTINGS)
        if more is not None:
            tap(more)
            time.sleep(1.5)
        s, n = ui.scroll_to(timeout_swipes=4, text=EN["app_check_notification_channel"], pkg=SETTINGS)
    return s


def channel_switch(s):
    names = [n for n in s.nodes if n.pkg == SETTINGS and n.text == EN["app_check_notification_channel"]]
    if not names:
        return None
    nm = names[0]
    row = [n for n in s.nodes if n.pkg == SETTINGS and (n.cls.endswith("Switch") or n.checkable)
           and n.y1 - ui.dp(40) <= nm.cy <= n.y2 + ui.dp(40)]
    return row[0] if row else None


def step18(job):
    """328: Turn on notifications: the dialog; after two denials Android's settings; the channel off shows the dot;
    then allowed."""
    p = pi()
    s = settings_tab("18-settings")
    job.ok(s.has(text=T(EN, "settings_notifications_off"), pkg=p), "Passkey provider: Notifications turned off …")
    state = provider_state()
    state_ok(job, "Passkey provider ('Passkeys turned on.' first)", "enabled", state)
    for k in (1, 2):
        s = dump()
        job.require(ui.tap_text(s, text=EN["settings_notifications_enable"], pkg=p), f"Turn on notifications ({k})")
        time.sleep(2)
        d = permission_dialog()
        capture(f"18-dialog-{k}")
        job.ok(d is not None, f"tap {k}: Android's permission dialog")
        if d is not None:
            deny = [n for n in d.nodes if PERMISSIONS.search(n.pkg) and re.fullmatch(r"(?i)don.t allow|deny", n.label.strip())]
            if deny:
                tap(deny[0])
            else:
                key(4)
            time.sleep(2)
    s = dump()
    ui.tap_text(s, text=EN["settings_notifications_enable"], pkg=p)
    time.sleep(3)
    s = capture("18-notification-settings")
    job.ok(ui.top_package() == SETTINGS and permission_dialog() is None,
           f"after two denials: Android's notification settings ({ui.top_package()})")
    # Allow the app's notifications, then turn off only the channel.
    main = next((n for n in s.nodes if n.pkg == SETTINGS and (n.cls.endswith("Switch") or n.checkable)), None)
    if main is not None and not main.checked:
        tap(main)
        time.sleep(2)
    if "granted=true" not in sh(f"dumpsys package {p} | grep POST_NOTIFICATIONS"):
        job.info("the main switch did not grant POST_NOTIFICATIONS; granted with pm grant")
        kk.grant_notifications(job, p)
        key(4)
        time.sleep(1)
        sh(f"am start -a android.settings.APP_NOTIFICATION_SETTINGS --es android.provider.extra.APP_PACKAGE {p}")
        time.sleep(3)
    s = unused_categories()
    sw = channel_switch(s)
    capture("18-channel")
    job.require(sw is not None, f"the channel {EN['app_check_notification_channel']!r} in Android's settings")
    if sw.checked:
        tap(sw)
        time.sleep(2)
    back_to_app()
    s = settings_tab("18-channel-off")
    badge(job, s, "18 channel off", norm(EN["nav_settings_notifications_off"]))
    job.ok(s.has(text=T(EN, "settings_notifications_off"), pkg=p), "channel off: Notifications turned off …")
    # Allow: the channel on again.
    ui.tap_text(s, text=EN["settings_notifications_enable"], pkg=p)
    time.sleep(3)
    s = unused_categories()
    sw = channel_switch(s)
    if sw is not None and not sw.checked:
        tap(sw)
        time.sleep(2)
    capture("18-channel-on")
    back_to_app()
    s = settings_tab("18-on")
    job.ok(s.has(text=EN["settings_notifications_on"], pkg=p), "allowed: Notifications turned on.")
    badge(job, s, "18 allowed", None)


def step19(job):
    """320 (part): the probe asks again: the notification for 1 site."""
    p = pi()
    lines = kk.probe_ask(job, kk.pkg("probe"), p, ["webauthn.io"], tag="19")
    job.ok(any("webauthn.io: hasCredentialResults=false" in ln for ln in lines), f"the silent probe gets false ({lines})")
    want = kk.fmt(kk.plurals("values")["app_check_notification"]["one"], kk.label("probe") or "Probe", 1)
    posted = []
    end = time.time() + 20
    while time.time() < end:
        posted = kk.notifications(p)
        if any(n["text"] == want or n["title"] == want for n in posted):
            break
        time.sleep(2)
    sh("cmd statusbar expand-notifications")
    time.sleep(2)
    capture("19-shade")
    sh("cmd statusbar collapse")
    job.ok(any(n["text"] == want or n["title"] == want for n in posted), f"the notification {want!r} ({posted})")


def step20(job):
    """177: a fresh start opens the start view, with KeltKey on and off."""
    p = pi()
    for on in (True, False):
        (kk.enable_provider if on else kk.disable_provider)(job, p)
        fresh_start(f"20-{'on' if on else 'off'}")
        s = past_notice(job, f"20-{'on' if on else 'off'}")
        selected = [n.label for n in s.nodes if n.pkg == p and n.selected]
        job.ok(is_main(s) and not s.has(regex=r"^System log:", pkg=p),
               f"KeltKey {'on' if on else 'off'}: the start view ({screen_name(s)}; selected {selected})")
    kk.enable_provider(job, p)


def step21(job):
    """1: the settings gear now opens the start view."""
    gear(job, "21", is_main)


def card(s):
    return s.first(text=EN["provider_off_card"], pkg=pi()) or s.first(regex="^" + re.escape(EN["provider_off_card"][:30]), pkg=pi())


def step22(job):
    """188, 189, 190: KeltKey off after setup: badge and card; a dismissed card stays gone; on again, both go."""
    p = pi()
    kk.disable_provider(job, p)
    fresh_start("22-start")
    s = past_notice(job, "22")
    job.require(is_main(s), f"the start view ({screen_name(s)})")
    off = T(EN, "nav_settings_off")
    for tab in ("nav_passkeys", "nav_codes", "nav_settings"):
        nav_to(tab)
        time.sleep(1)
        s = capture(f"22-{tab}")
        badge(job, s, f"188 {EN[tab]}", off)
        if tab != "nav_settings":
            c = card(s)
            job.ok(c is not None and s.has(desc=EN["provider_off_card_dismiss"], pkg=p)
                   and s.has(text=EN["open_passkey_settings"], pkg=p),
                   f"188 {EN[tab]}: the red card with Open passkey settings and a close button")
    nav_to("nav_passkeys")
    s = dump()
    ui.tap_text(s, text=EN["open_passkey_settings"], pkg=p)
    time.sleep(3)
    capture("22-card-settings")
    job.ok(ui.top_package() == SETTINGS, f"188: the card opens Android's passkey settings directly ({ui.top_package()})")
    back_to_app()
    s = dump()
    job.ok(card(s) is not None and not s.has(text=EN["settings_provider_heading"], pkg=p),
           "188: back from Android's settings: the list with the card, not the Settings tab")
    ui.tap_text(s, desc=EN["provider_off_card_dismiss"], pkg=p)
    time.sleep(1)
    for what in ("dismissed", "Codes", "rotated", "Info and back"):
        if what == "Codes":
            nav_to("nav_codes")
        elif what == "rotated":
            kk.rotate(1)
        elif what == "Info and back":
            kk.rotate(0)
            ui.tap_text(dump(), desc=EN["info_title"], pkg=p)
            time.sleep(2)
            key(4)
            time.sleep(2)
        s = capture(f"22-{what.split()[0].lower()}")
        job.ok(card(s) is None, f"189 {what}: the card stays gone")
        if what != "rotated":
            badge(job, s, f"189 {what}", off)
    kk.rotate(0)
    fresh_start("22-fresh")
    s = past_notice(job, "22-fresh")
    nav_to("nav_passkeys")
    s = capture("22-card-back")
    job.ok(card(s) is not None, "189: the card is back after a fresh start")
    ui.tap_text(s, text=EN["open_passkey_settings"], pkg=p)
    time.sleep(3)
    provider_ui(job, True, "22")
    back_to_app()
    for tab in ("nav_passkeys", "nav_codes"):
        nav_to(tab)
        time.sleep(1)
        s = capture(f"22-on-{tab}")
        job.ok(card(s) is None, f"190 {EN[tab]}: the card is gone")
        badge(job, s, f"190 {EN[tab]}", None)
    nav_to("nav_settings")
    s = capture("22-on-settings")
    status_row(job, s, EN, "190", "enabled")
    head = s.first(text=EN["settings_provider_heading"], pkg=p)
    notif = s.first(text=EN["settings_notifications_on"], pkg=p)
    between = [n for n in s.nodes if n.pkg == p and n.text == EN["open_passkey_settings"]
               and head is not None and notif is not None and head.y2 <= n.cy <= notif.y1]
    # While the status reads unknown, Open passkey settings stays below the row (check 192).
    job.known(not between, "190: no button below the header",
              status_unreadable(job) if provider_state() == "unknown" else None)


def step23(job):
    """202: the status row on the Settings tab, turned on and off."""
    p = pi()
    for state in ("enabled", "disabled", "enabled"):
        (kk.enable_provider if state == "enabled" else kk.disable_provider)(job, p)
        s = settings_tab(f"23-{state}")
        status_row(job, s, EN, f"202 {state}", state)


def step24(job):
    """121, 122: in English the Info page's Warning section: Confirmed on today's date and the Arabic statement."""
    p = pi()
    s = settings_tab("24-start")
    ui.tap_text(s, desc=EN["info_title"], pkg=p)
    time.sleep(2)
    s, head = ui.scroll_to(text=EN["warning_heading"], pkg=p)
    job.require(head is not None, "the Warning section")
    tap(head)
    time.sleep(1)
    s, n = ui.scroll_to(regex="^" + re.escape(T(EN, "welcome_confirmed_on", "")[:10]), pkg=p)
    capture("24-warning")
    y, m, d = STATE.get("accepted") or kk.device_date()
    date = f"{calendar.month_abbr[m]} {d}, {y}"
    confirmed = kk.fmt(EN_RAW["welcome_confirmed_on"], date)
    want = f"{confirmed} {EN['warning_accepted']}, {AR['welcome_confirm']}"
    job.ok(n is not None and norm(n.label) == norm(want), f"the line {confirmed!r} and the Arabic statement, checkmarked "
                                                          f"({n.label[:160] if n else None!r})")
    if n is not None:
        job.ok(n.x1 <= ui.dp(40), f"start-aligned (x {n.x1})")


def step25(job):
    """192 (API 34, where Android 14 reads the status of a turned-on KeltKey as unknown): after Clear storage and the
    Welcome page, the setup step shows the status-unknown row with its question-mark circle and Continue only after
    Open passkey settings, which leads on; the Settings tab shows the row with Open passkey settings below it."""
    p = pi()
    job.require(kk.enable_provider(job, p), "I turned on as passkey provider")
    job.info(f"Clear storage: pm clear {p}: {sh(f'pm clear {p}').strip()}")
    kk.grant_notifications(job, p)
    fresh_start("25-start")
    s = past_notice(job, "25")
    job.require(is_welcome(s), f"the Welcome page ({screen_name(s)})")
    s, row, text, cont = to_confirm()
    job.require(row is not None and cont is not None, "the statement's row and Continue")
    if not row.checked:
        tap(row)
    s, row, text, cont = to_confirm()
    tap(cont)
    s = wait(lambda s: is_setup(s) and provider_state() is not None, 20, tag="25-setup") or dump()
    job.require(is_setup(s), f"Continue leads to the setup step ({screen_name(s)})")
    unknown = T(EN, "status_unknown", app())
    job.ok(provider_state() == "unknown", f"the setup step reads {unknown!r}", seen=provider_state())
    status_row(job, s, EN, "192 setup step", "unknown")
    seen = kk.collect(p)
    job.ok(norm(EN["continue_button"]) not in seen, "no Continue before Open passkey settings", seen=seen)
    s, b = ui.scroll_to(text=EN["open_passkey_settings"], pkg=p)
    job.require(b is not None, "Open passkey settings on the setup step")
    tap(b)
    time.sleep(3)
    capture("25-passkey-settings")
    job.ok(ui.top_package() == SETTINGS, "Open passkey settings opens Android's passkey settings",
           seen=ui.top_package())
    back_to_app()
    s, c = ui.scroll_to(text=EN["continue_button"], pkg=p)
    capture("25-continue")
    job.require(c is not None and is_setup(s), f"after Open passkey settings: Continue on the setup step "
                                               f"({screen_name(s)})")
    mark = job.log.mark("G2 25 continue")
    tap(c)
    s = wait(lambda s: is_notifications_step(s) or is_main(s), 15, tag="25-continued") or dump()
    job.ok(is_notifications_step(s) or is_main(s), "Continue leads on: the notifications step, then the start view",
           seen=screen_name(s))
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
    job.ok(any("provider setup done (status unknown, continued by the user)" in ln for ln in lines),
           "I logs 'provider setup done (status unknown, continued by the user)'", seen=[ln[-90:] for ln in lines][:3])
    if is_notifications_step(s):
        ui.tap_text(s, text=EN["not_now"], pkg=p)
        s = wait(is_main, 15) or dump()
    job.require(is_main(s), f"the start view ({screen_name(s)})")
    nav_to("nav_settings")
    time.sleep(1)
    s = capture("25-settings")
    job.ok(provider_state() == "unknown", f"the Settings tab reads {unknown!r}", seen=provider_state())
    n = status_row(job, s, EN, "192 Settings tab", "unknown")
    below = [x for x in s.nodes if x.pkg == p and x.text == EN["open_passkey_settings"] and n is not None
             and x.y1 >= n.y2]
    job.ok(bool(below), "the Settings tab: Open passkey settings below the row")


STEPS = [
    Step(1, ["404"], "Install I next to D: its own app, label, red disc, System-log line, stub; then uninstall D",
         fn=step1),
    Step(2, ["405"], "The red notice at every process start: back, Continue, rotation, a new process, dark mode",
         fn=step2),
    Step(3, ["411"], "RTL pass of the notice in ar", fn=step3),
    Step(4, ["170"], "Without a screen lock only the screen-lock gate; back leaves; reopening shows it again",
         fn=step4),
    Step(5, ["171"], "Set screen lock: without a lock the gate stays; a PIN leads to the Welcome page; a fingerprint",
         fn=step5),
    Step(6, ["67"],
         "Welcome page; back and a force-stop store nothing; Clear storage brings the notice and Welcome back",
         depends=("5",), fn=step6),
    Step(7, ["160"],
         "Before acceptance, a shared picture and an otpauth:// link show the Welcome page and save nothing",
         depends=("5",), fn=step7),
    Step(8, ["68"],
         "I as provider before acceptance: no KeltKey create entry on webauthn.io; the log line; I off again",
         api="37", depends=("5",), fn=step8),
    Step(9, ["69", "75"],
         "The checkbox and its label toggle; Continue only while ticked; tick and page survive a rotation",
         depends=("5",), fn=step9),
    Step(10, ["122"], "Under ar: RTL pass of the Welcome page, tick and Continue (122, part)", depends=("5",),
         fn=step10),
    Step(11, ["174", "202"],
         "The setup step with KeltKey off: status line, steps, Open passkey settings; RTL pass (202, part)",
         depends=("10",), fn=step11),
    Step(12, ["175"], "No way past the setup step: back, reopening, rotation, a fresh start", depends=("10",),
         fn=step12),
    Step(13, ["1"], "The settings gear under Additional services opens the setup step", depends=("10",), fn=step13),
    Step(14, ["176"], "webauthn.io with KeltKey off (37): no entry; KeltKey on and back: the notifications step first",
         depends=("10",), fn=step14),
    Step(15, ["328"], "Not now: the red dot on Settings", depends=("10",), fn=step15),
    Step(16, ["2"], "Register the first passkey on webauthn.io through KeltKey", api="37", depends=("15",),
         fn=step16),
    Step(17, ["322"], "The probe asks for webauthn.io while notifications are off: nothing is counted (322, part)",
         api="37", depends=("16",), fn=step17),
    Step(18, ["328"],
         "Turn on notifications: the dialog; after two denials Android's settings; the channel off shows the dot; "
         "allow", depends=("15",), fn=step18),
    Step(19, ["320"], "The probe asks again: the notification for 1 site (320, part)", api="37",
         depends=("16", "18"), fn=step19),
    Step(20, ["177"], "A fresh start opens the start view, with KeltKey on and off", depends=("15",), fn=step20),
    Step(21, ["1"], "The settings gear now opens the start view", depends=("15",), fn=step21),
    Step(22, ["188", "189", "190"],
         "KeltKey off after setup: badge and card; a dismissed card stays gone; on again, both go", depends=("15",),
         fn=step22),
    Step(23, ["202"], "The status row on the Settings tab", depends=("15",), fn=step23),
    Step(24, ["121", "122"],
         "In English, the Info page's Warning section: Confirmed on today's date and the Arabic statement",
         depends=("10",), fn=step24),
    Step(25, ["192"],
         "34: KeltKey on, the status unknown: setup step and Settings tab with the unknown row; Continue only after "
         "Open passkey settings", api="34", depends=("5",), fn=step25),
]
