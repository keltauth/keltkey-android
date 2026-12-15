"""G9 — TalkBack (API 37 only): the steps of emulator-checks design §3, in order.

Setup: A screen lock and a fingerprint, I installed, TalkBack on with verbose logging. The group builds its app state
itself with TalkBack on.

TalkBack's spoken text is read from logcat (M6, F1): with its log level VERBOSE (set by the setup in TalkBack's
developer settings), its SpeechControllerImpl logs `Speaking fragment text="…", utteranceId=…` for everything it
says. An element is read the way a user explores by touch: a tap on it, which TalkBack's touch exploration turns
into its accessibility focus and its spoken description; a double tap activates the focused element. Both go through
the emulator's console (its virtual touchscreen), because `input` and the monkey inject their events past TalkBack's
touch exploration (they act as plain taps) and shell may not write /dev/input.

`uiautomator dump` suppresses every accessibility service while it reads the screen (UiAutomation's default), so
TalkBack is unbound during a dump and bound again after it: the steps read positions with a dump, wait until TalkBack
is back and quiet, and only then touch. State building (navigation, scrolling, registering, typing) runs with
TalkBack paused (turned off and on again), so that what TalkBack says then stays out of the readings.

Parts (emulator-checks-split M5, M6; plan.PARTS): G9a runs steps 1-5 after the setup; G9b steps 6-10 after PART_SETUP
took I to its start view as step 2 does (accepted, provider on, with TalkBack paused) and probed F1 there; step 10
reads only the passkeys of step 6, which is in G9b.
"""

import os
import re
import time

import g3
import g5
import g6
import kk
import setup
import ui
from kk import EN, EN_RAW, norm
from steps import NotFeasible, SiteUnavailable, Step
from ui import capture, dump, key, sh, tap, wait

SETUP = {"install": ["I"], "lock": True, "fingerprint": True, "talkback": True}

TALKBACK = setup.TALKBACK
TB_PKG = TALKBACK.split("/")[0]
STATE = {"method": None}
SPEAK = 'Speaking fragment text="'
END = '", utteranceId='
SECRET = "GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ"


def pi():
    return kk.pkg("I")


def app():
    return kk.label("I")


def T(name, *args):
    return norm(kk.fmt(EN_RAW[name], *args) if args else EN[name])


# ---------------------------------------------------------------- TalkBack

def bound():
    """Whether TalkBack is bound as an accessibility service right now (not suppressed by a dump, not off)."""
    out = sh("dumpsys accessibility")
    m = re.search(r"Bound services:\{([^}]*)\}", out)
    if m:
        return "talkback" in m.group(1).lower()
    return "TalkBackService" in out


def wait_bound(timeout=10, settle=True):
    """Waits until TalkBack is bound and, with settle, has finished what it says on (re)connecting (its window
    announcement and the focus it restores), so a touch after it is read on its own."""
    end = time.time() + timeout
    while time.time() < end:
        if TALKBACK in sh("settings get secure enabled_accessibility_services") and bound():
            if settle:
                quiet()
            return True
        time.sleep(0.7)
    return False


def quiet(timeout=10):
    """Waits until TalkBack logs no spoken fragment for 2 s."""
    job = STATE.get("job")
    end = time.time() + timeout
    while job is not None and time.time() < end:
        mark = job.log.mark("G9 quiet")
        time.sleep(2)
        if not fragments(job, mark):
            return


def look(tag=None):
    """The screen from a dump, once TalkBack is bound again after it."""
    s = capture(tag) if tag else dump()
    wait_bound()
    return s


def tb_on():
    ui.TALKBACK_ON[0] = True
    sh(f"settings put secure enabled_accessibility_services {TALKBACK}")
    sh("settings put secure accessibility_enabled 1")
    time.sleep(3)
    wait_bound()
    time.sleep(1)


def tb_off():
    sh("settings delete secure enabled_accessibility_services")
    ui.TALKBACK_ON[0] = False
    time.sleep(2)


class Paused:
    """TalkBack off for a with block (scrolling, registering, typing), on again at its end."""

    def __enter__(self):
        tb_off()

    def __exit__(self, *exc):
        tb_on()
        return False


def fragments(job, mark, until=None):
    """TalkBack's spoken fragments since mark, in order (a fragment may span several log lines)."""
    out, cur = [], None
    for ln in job.log.lines(mark, until, tag=None):
        m = kk.UID_LINE.match(ln)
        if not m or m.group(2).strip() != "talkback":
            continue
        msg = ln.split(" talkback: ", 1)[-1] if " talkback: " in ln else ln[m.end():]
        if "TTS is not ready" in msg and "fragments:[{text:" in msg:
            # Before its TTS engine is ready TalkBack logs what it would have said, at level E.
            out += re.findall(r"\{text:(.*?), earcons:", msg)
            continue
        if SPEAK in msg:
            cur = msg.split(SPEAK, 1)[1]
        elif cur is not None:
            cur += "\n" + msg
        else:
            continue
        if END in cur:
            out.append(cur.split(END, 1)[0])
            cur = None
        elif cur.count("\n") > 30:
            out.append(cur)
            cur = None
    return out


def said(job, mark, until=None):
    """TalkBack's spoken text since mark, its own "TalkBack on/off" left out."""
    return " | ".join(f for f in fragments(job, mark, until) if f not in ("TalkBack on", "TalkBack off"))


def centre(n_or_xy):
    if isinstance(n_or_xy, tuple):
        return n_or_xy
    return n_or_xy.cx, n_or_xy.cy


def touch(job, target, what, settle=3.0):
    """Explores by touch at target (a node or (x, y)): TalkBack focuses the element there and reads it. Returns
    what TalkBack said."""
    x, y = centre(target)
    text = ""
    for attempt in (1, 2):
        mark = job.log.mark(f"G9 touch {what}")
        real_tap(x, y)
        time.sleep(settle)
        text = said(job, mark)
        if text:
            break
        # TalkBack says nothing for the element that already has its focus: the focus goes elsewhere first.
        w, h = ui.size()
        other = (w // 2, int(h * 0.06)) if y > h * 0.2 else (w // 2, int(h * 0.5))
        real_tap(*other)
        time.sleep(2)
        quiet()
    job.info(f"{what}: TalkBack said {text[:300]!r}")
    return text


Console = ui.Console


TOUCH = {"console": None, "method": None}


def console():
    if TOUCH["console"] is None:
        TOUCH["console"] = ui.console()
    return TOUCH["console"]


def press(x, y, down, method):
    """One touch event at (x, y) through the console: "mouse" (event mouse, screen pixels) or "mt" (multi-touch
    axes through event send, screen pixels)."""
    c = console()
    if method == "mouse":
        return c.cmd(f"event mouse {x} {y} 0 {1 if down else 0}")
    if down:
        return c.cmd(f"event send EV_ABS:ABS_MT_SLOT:0 EV_ABS:ABS_MT_TRACKING_ID:7 EV_ABS:ABS_MT_POSITION_X:{x} "
                     f"EV_ABS:ABS_MT_POSITION_Y:{y} EV_ABS:ABS_MT_PRESSURE:50 EV_KEY:BTN_TOUCH:1 EV_SYN:SYN_REPORT:0")
    return c.cmd("event send EV_ABS:ABS_MT_TRACKING_ID:-1 EV_KEY:BTN_TOUCH:0 EV_SYN:SYN_REPORT:0")


def real_tap(x, y, method=None):
    m = method or TOUCH["method"] or "mouse"
    out = press(x, y, True, m)
    time.sleep(0.05)
    out += press(x, y, False, m)
    return out


def double_tap(x, y):
    real_tap(x, y)
    time.sleep(0.1)
    real_tap(x, y)


def swipe_next():
    """TalkBack's swipe right: the next element."""
    w, h = ui.size()
    m = TOUCH["method"] or "mouse"
    pts = [(int(w * (0.25 + 0.5 * k / 6)), h // 2) for k in range(7)]
    press(*pts[0], True, m)
    for pt in pts[1:]:
        time.sleep(0.02)
        if m == "mouse":
            console().cmd(f"event mouse {pt[0]} {pt[1]} 0 1")
        else:
            console().cmd(f"event send EV_ABS:ABS_MT_POSITION_X:{pt[0]} EV_ABS:ABS_MT_POSITION_Y:{pt[1]} "
                          "EV_SYN:SYN_REPORT:0")
    press(*pts[-1], False, m)


def activate(job, target, what, done=None, timeout=6, settle=True):
    """Activates the element at target as a TalkBack user does: a touch through the touchscreen moves TalkBack's
    focus to it, then a double tap activates it. done(screen) tells whether it acted; without it the double tap is
    taken as done. There is no fallback: when the touch reads nothing or the double tap does not act, the step
    fails. Without settle it returns as soon as TalkBack is bound again after done's dumps (for a prompt that is
    answered at once). Returns (what TalkBack said on focus, "double tap")."""
    text = touch(job, target, what)
    job.require(bool(text), f"{what}: TalkBack read it on a touch, so its focus is there")
    x, y = centre(target)
    mark = job.log.mark(f"G9 activate {what}")
    double_tap(x, y)
    time.sleep(1.5)
    if done is None:
        return text, "double tap"
    s = wait(done, timeout)
    wait_bound(settle=settle)
    job.require(s is not None, f"{what}: TalkBack's double tap activated it",
                seen=f"TalkBack said {said(job, mark)[:120]!r}")
    return text, "double tap"


def tap_past_talkback(job, target, what, done=None, timeout=6):
    """A tap that acts whatever TalkBack does, for navigation that is not the subject of a check: `input tap`
    injects its events past the accessibility input filter, so TalkBack's touch exploration does not see them (a
    touch through the touchscreen would only move TalkBack's focus). The one `input tap` of the harness."""
    x, y = centre(target)
    sh(f"input tap {x} {y}")
    time.sleep(1.5)
    job.info(f"{what}: tapped past TalkBack (navigation)")
    if done is not None:
        s = wait(done, timeout)
        wait_bound()
        job.require(s is not None, f"{what}: the tap past TalkBack acted")


def link_announced(job, mark, word):
    """Whether TalkBack spoke word as a link since mark: TalkBack gives a ClickableSpan its own fragment, plays its
    hyperlink earcon (FeedbackController.playAuditory) and lowers the pitch (FeedbackProcessingUtils
    .handleClickableSpan). Returns (holds, evidence)."""
    lines = [ln for ln in job.log.lines(mark, tag=None) if " talkback: " in ln]
    pitches = {}
    for ln in lines:
        m = re.search(r"speechInfo=SpeechInfo\{utteranceId=\S+, text=(.*?), pitch=(\d+)", ln)
        if m:
            pitches.setdefault(m.group(1), m.group(2))
    for i, ln in enumerate(lines):
        if f'{SPEAK}{word}' not in ln:
            continue
        earcon = any("playAuditory()" in x for x in lines[max(0, i - 4):i])
        frag = ln.split(SPEAK, 1)[1].split(END, 1)[0]
        own, other = pitches.get(frag), [p for t, p in pitches.items() if t != frag]
        lowered = own is not None and bool(other) and all(int(own) < int(p) for p in other)
        return earcon and (lowered or own is None), (f"fragment {frag!r}, earcon before it {earcon}, pitch {own} "
                                                     f"(other parts {sorted(set(other))})")
    return False, f"no fragment starting with {word!r}"


def has(text, *parts):
    low = text.lower()
    return all(p.lower() in low for p in parts)


def says_selected(text):
    """Whether text names the selected (or checked) state, not "not selected"."""
    return re.search(r"(?i)(?<!not )\b(selected|checked)\b", text) is not None


def finger():
    ui.finger()


# ---------------------------------------------------------------- the app

def node_of(s, **kw):
    kw.setdefault("pkg", pi())
    return s.first(**kw)


def is_notice(s):
    return kk.notice_shown(s, pi())


def is_welcome(s):
    return s.has(regex="^" + re.escape(EN["welcome_confirm"][:30]), pkg=pi()) or \
        s.has(text=EN["warning_heading"], pkg=pi()) and not kk.main_shown(s, pi())


def is_setup(s):
    return s.has(text=EN["onboarding_setup_heading"], pkg=pi())


def start_view(tag):
    """The start view from wherever I is (the Info page, a detail screen), without a new start when back gets
    there; call with TalkBack paused."""
    p = pi()
    for _ in range(4):
        s = dump()
        if kk.main_shown(s, p):
            return s
        if ui.top_package() != p:
            break
        key(4)
        time.sleep(1)
    kk.launcher_start(p)
    return kk.to_main(p, tag)


def to_main_paused(job, tag):
    """The start view, with TalkBack paused (state building)."""
    with Paused():
        kk.launcher_start(pi())
        s = kk.to_main(pi(), tag)
    return s


def ready(job, tag):
    """The start view, accepted and set up (with TalkBack paused) when step 2 did not get there."""
    p = pi()
    if STATE.get("ready"):
        return
    kk.enable_provider(job, p)
    s = to_main_paused(job, tag)
    job.require(kk.main_shown(s, p), "I's start view")
    STATE["ready"] = True


def ensure_code(job):
    if STATE.get("code") is None:
        issuer, account = "G9Alpha", f"g9a-{kk.JOB}"
        add_code(job, issuer, account, "code")
        STATE["code"] = (issuer, account)
    return STATE["code"]


def info_page(job, tag, tab=None):
    """The Info page (and one of its tabs), with TalkBack paused for the navigation."""
    with Paused():
        if not g6.is_info(dump()):
            start_view(f"{tag}-main")
            g6.open_info(job, tag)
        if tab:
            n = g6.tab_node(dump(), tab)
            if n is not None:
                tap(n)
                time.sleep(1.5)
    return look(f"{tag}-info")


def F1(job):
    """Feasibility point F1 from the setup's TalkBack part and a first spoken text."""
    st = setup.TALKBACK_STATE

    def probe():
        if not st.get("installed"):
            return False, "TalkBack is not installed on the API 37 image"
        if not st.get("on"):
            return False, "TalkBack could not be turned on with adb"
        s = look("f1")
        text, seen = "", []
        targets = [n for n in s.nodes if n.pkg == pi() and n.label][:3] or s.nodes[:1]
        for method in ("mouse", "mt"):
            TOUCH["method"] = method
            for target in targets:
                mark = job.log.mark(f"G9 F1 {method}")
                out = real_tap(target.cx, target.cy)
                time.sleep(3)
                text = said(job, mark)
                seen.append(f"{method}: {out.strip()[-40:]!r} -> {text[:60]!r}")
                if text:
                    break
            if text:
                break
        job.info(f"F1 touches: {seen}")
        if not text:
            TOUCH["method"] = None
        if not text:
            return False, (f"no 'Speaking fragment text=' line after touches (TalkBack's log level: "
                           f"{st.get('log level')}; TalkBack bound: {bound()}; console touches {seen})")
        return True, (f"TalkBack on with adb (settings put secure enabled_accessibility_services); log level "
                      f"{st.get('log level')}; a touch through the emulator console ({TOUCH['method']}): "
                      f"SpeechControllerImpl logged 'Speaking fragment text=\"{text[:80]}\"'")
    return job.feasible("F1", probe)


# ---------------------------------------------------------------- steps

def step1(job):
    """405 (part): the notice's heading is read as a heading; Continue."""
    p = pi()
    sh(f"am start -W -n {p}/{kk.MAIN}")
    time.sleep(3)
    s = look("1-notice")
    job.require(is_notice(s), "I's first screen is the insecure build's notice")
    F1(job)
    head = node_of(s, text=EN["insecure_notice_heading"])
    job.require(head is not None, "the notice's heading")
    text = touch(job, head, "the notice's heading")
    job.ok(has(text, EN["insecure_notice_heading"]) and re.search(r"(?i)\bheading\b", text) is not None,
           f"405: TalkBack reads {EN['insecure_notice_heading']!r} as a heading", seen=text[:200])
    cont = node_of(s, text=EN["insecure_notice_continue"])
    job.require(cont is not None, "Continue on the notice")
    tap_past_talkback(job, cont, "Continue on the notice", done=lambda s: not is_notice(s) and s.find(pkg=p))


def step2(job):
    """76: the Welcome page: (i) reads Info, the checkbox row is one element with its state, a disabled Continue is
    announced as disabled; accept."""
    p = pi()
    s = look("2-welcome")
    if is_notice(s):
        tap_past_talkback(job, node_of(s, text=EN["insecure_notice_continue"]), "Continue on the notice",
                          done=lambda s: not is_notice(s))
        s = look("2-welcome")
    job.require(is_welcome(s), "the Welcome page")
    with Paused():
        s, box = ui.scroll_to(regex="^" + re.escape(EN["welcome_confirm"][:30]), pkg=p)
        s, cont = ui.scroll_to(text=EN["continue_button"], pkg=p)
    s = look("2-confirm")
    box = s.first(regex="^" + re.escape(EN["welcome_confirm"][:30]), pkg=p)
    cont = node_of(s, text=EN["continue_button"])
    job.require(box is not None and cont is not None, "the statement's row and Continue on one screen")
    row = g3.holder(s, box, checkable=True) or box
    text = touch(job, row, "the statement's row")
    first = text.split(" | ")[0]
    job.ok(has(first, EN["welcome_confirm"][:40], "check box") and not re.search(r"(?i)(?<!not )\bchecked\b", first),
           "76: the checkbox row is one element, the statement and 'Check box', not ticked (TalkBack 17 names only "
           "the ticked state)", seen=first[-80:])
    text = touch(job, cont, "Continue (disabled)")
    job.ok(has(text, EN["continue_button"], "disabled"), "76: a disabled Continue is announced as disabled",
           seen=text)
    activate(job, row, "the statement's row",
             done=lambda s: (lambda r: r is not None and (g3.holder(s, r, checkable=True) or r).checked)(
                 s.first(regex="^" + re.escape(EN["welcome_confirm"][:30]), pkg=p)))
    s = look("2-ticked")
    box = s.first(regex="^" + re.escape(EN["welcome_confirm"][:30]), pkg=p)
    cont = node_of(s, text=EN["continue_button"])
    job.require(box is not None and cont is not None, "the Welcome page with the ticked row and Continue",
                seen=s.texts()[:4])
    row = g3.holder(s, box, checkable=True) or box
    text = touch(job, row, "the ticked row")
    first = text.split(" | ")[0]
    job.ok(re.match(r"(?i)checked\b", first) is not None and has(first, EN["welcome_confirm"][:40], "check box"),
           "76: ticked, the same element reads 'checked' first", seen=first[:80])
    text = touch(job, cont, "Continue (enabled)")
    job.ok(has(text, EN["continue_button"]) and not has(text, "disabled"), "76: then Continue is not disabled",
           seen=text)
    tap_past_talkback(job, cont, "Continue on the Welcome page", done=lambda s: not is_welcome(s))
    # The setup step and the notifications step lead to the start view (state building).
    kk.enable_provider(job, p)
    s = to_main_paused(job, "2-main")
    job.require(kk.main_shown(s, p), "the start view after the Welcome page")
    STATE["ready"] = True
    # The (i) button is in the start view's top bar (the Welcome page has none since setup-settings-info-tabs).
    s = look("2-start-view")
    info = node_of(s, desc=EN["info_title"])
    if job.ok(info is not None, "the (i) button of the start view"):
        text = touch(job, info, "(i)")
        job.ok(has(text, EN["info_title"]) and "button" in text.lower(), f"76: (i) reads {EN['info_title']!r}",
               seen=text)


def step3(job):
    """202 (part), 191, 199: the status row reads only its text; the Settings item, the Info tabs, headings,
    section headers, switches and segmented buttons (the Start view's, and the typing form's algorithm options after
    their label)."""
    ready(job, "3-ready")
    p = pi()
    with Paused():
        start_view("3-main")
        g3.nav("nav_settings")
        time.sleep(1.5)
    s = look("3-settings")
    status = node_of(s, text=T("status_enabled"))
    job.require(status is not None, f"the status row {T('status_enabled')!r}")
    text = touch(job, status, "the status row")
    job.ok(norm(text.split(" | ")[0]) == T("status_enabled"), "202: the status row reads only its text", seen=text)
    _, h = ui.size()
    item = [n for n in s.find(text=EN["nav_settings"], pkg=p) if n.cy > h * 0.8]
    if job.ok(bool(item), "the Settings item"):
        text = touch(job, item[0], "the Settings item")
        job.ok(has(text, EN["nav_settings"]), "191: the Settings item reads 'Settings' (with its state)", seen=text)
    # Section headers of the Settings tab: heading, state and show/hide.
    for heading in ("settings_provider_heading", "attestation_heading"):
        n = node_of(s, text=EN[heading])
        if not job.ok(n is not None, f"the section {EN[heading]!r}"):
            continue
        text = touch(job, n, EN[heading])
        job.ok(has(text, EN[heading], "heading") and (has(text, EN["section_collapsed"]) or
                                                      has(text, EN["section_expanded"])),
               f"191: {EN[heading]!r} reads as a heading with its state", seen=text)
    # A switch row reads its state.
    with Paused():
        g3.section(job, "attestation_heading", True, "3-attestation")
        s, t, row = g3.switch(EN["attestation_toggle"])
    s = look("3-switch")
    t = node_of(s, text=EN["attestation_toggle"])
    if job.ok(t is not None, "the attestation switch row"):
        row = g3.holder(s, t, checkable=True) or t
        text = touch(job, row, "the attestation switch")
        job.ok(has(text, EN["attestation_toggle"]) and re.search(r"(?i)\b(off|on|not checked|checked)\b", text),
               "191: the switch row reads its state", seen=text)
    # The Start view's segmented buttons read their label and their state.
    _, h = ui.size()
    with Paused():
        s, sv = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p)
        if sv is None:
            s, sv = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p, up=False)
        if sv is not None and sv.cy > h * 0.5:
            ui.swipe_up(0.25)
    s = look("3-start-view")
    sv = node_of(s, text=EN["settings_start_view_heading"])
    selected = []
    for name in ("nav_passkeys", "nav_codes"):
        n = [x for x in s.find(text=EN[name], pkg=p) if sv is not None and sv.cy < x.cy < h * 0.8]
        if not job.ok(bool(n), f"the Start view's segmented button {EN[name]!r}"):
            continue
        b = g3.holder(s, n[0], checkable=True) or g3.holder(s, n[0]) or n[0]
        first = touch(job, b, f"the segmented button {EN[name]}").split(" | ")[0]
        on = says_selected(first)
        selected.append(on)
        if b.checked or b.selected:
            job.ok(has(first, EN[name]) and on,
                   f"191: the selected segmented button {EN[name]!r} reads its label and 'selected'", seen=first)
        else:
            job.ok(has(first, EN[name]) and not on,
                   f"191: the unselected segmented button {EN[name]!r} reads its label, not 'selected'"
                   f"{' (TalkBack says not selected)' if has(first, 'not selected') else ''}", seen=first)
    job.ok(selected.count(True) == 1, "191: exactly one Start view button reads 'selected'", seen=selected)
    # The typing form: the algorithm label comes before its options, which read their state.
    with Paused():
        g5.to_text_screen(job, "3-text")
        s, lab = ui.scroll_to(text=EN["algorithm_label"], pkg=p)
        if lab is not None and lab.cy > h * 0.6:
            ui.swipe_up(0.25)
    s = look("3-algorithm")
    lab = node_of(s, text=EN["algorithm_label"])
    if job.ok(lab is not None, "the typing form's algorithm label"):
        text = touch(job, lab, "the algorithm label")
        job.ok(has(text.split(" | ")[0], EN["algorithm_label"]), f"191: the label reads {EN['algorithm_label']!r}",
               seen=text)
        # The next three elements (TalkBack's swipe right) are the three options, each with its state.
        options = [EN[f"algorithm_{a}"] for a in ("sha1", "sha256", "sha512")]
        heard = []
        for k in range(3):
            mark = job.log.mark(f"G9 3 next {k + 1} after the algorithm label")
            swipe_next()
            time.sleep(3)
            heard.append(said(job, mark).split(" | ")[0])
        named = [next((o for o in options if re.search(rf"(?<![\w-]){re.escape(o)}(?![\w-])", h)), None)
                 for h in heard]
        job.info(f"191: after the algorithm label TalkBack reads {heard}")
        job.ok(sorted(filter(None, named)) == sorted(options),
               "191: the algorithm label comes before its options: the next three elements are the three options",
               seen=heard)
        for o, h in zip(named, heard):
            if o is None:
                continue
            want = o == EN["algorithm_sha1"]            # SHA-1 is the typing form's default
            job.ok(says_selected(h) == want, f"191: the option {o!r} reads {'selected' if want else 'not selected'}",
                   seen=h)
        if named != options and sorted(filter(None, named)) == sorted(options):
            job.info(f"191: TalkBack reads the options in the order {named}, not in their screen order {options}")
    # The Info page's tabs and the KeltKey tab's headings; the Passkeys tab's two how-to headings (199).
    s = info_page(job, "3")
    for name in ("product_name", "nav_passkeys", "nav_codes"):
        n = g6.tab_node(s, name)
        if not job.ok(n is not None, f"the Info tab {EN[name]!r}"):
            continue
        text = touch(job, n, f"the tab {EN[name]}")
        job.ok(has(text, EN[name], "tab"), f"191: the tab {EN[name]!r} reads as a tab", seen=text)
    w = node_of(s, text=EN["warning_heading"])
    if job.ok(w is not None, "the Warning header"):
        text = touch(job, w, "the Warning header")
        job.ok(has(text, EN["warning_heading"], "heading") and not has(text, EN["warning_accepted"]),
               "191: the Warning header reads its heading with its state, without 'Accepted'", seen=text)
    s = info_page(job, "3-passkeys", tab="nav_passkeys")
    for heading in ("onboarding_create_heading", "info_computer_heading"):
        with Paused():
            s, n = ui.scroll_to(text=EN[heading], pkg=p)
        s = look(f"3-{heading}")
        n = node_of(s, text=EN[heading])
        if not job.ok(n is not None, f"199: the heading {EN[heading]!r}"):
            continue
        text = touch(job, n, EN[heading])
        job.ok(has(text, EN[heading], "heading") and not has(text, EN["section_collapsed"])
               and not has(text, EN["section_expanded"]), f"199: {EN[heading]!r} reads as a heading without a state",
               seen=text)
    key(4)


def step4(job):
    """127: TalkBack reads the date line and the statement as one element, "Confirmed on …: Accepted, …"."""
    ready(job, "4-ready")
    p = pi()
    s = info_page(job, "4")
    with Paused():
        s, head = ui.scroll_to(text=EN["warning_heading"], pkg=p)
        if head is not None:
            tap(head)
            time.sleep(1)
        s, n = ui.scroll_to(regex="^" + re.escape(T("welcome_confirmed_on", "")[:10]), pkg=p)
    s = look("4-statement")
    n = s.first(regex="^" + re.escape(T("welcome_confirmed_on", "")[:10]), pkg=p)
    job.require(n is not None, "the accepted statement")
    text = touch(job, n, "the accepted statement")
    first = text.split(" | ")[0]
    job.ok(first.startswith(T("welcome_confirmed_on", "")[:10]) and has(first, EN["warning_accepted"],
                                                                         EN["welcome_confirm"][:40]),
           "127: one element, 'Confirmed on …: Accepted, …'", seen=first[:200])
    key(4)


def step5(job):
    """212 (part), 205 (part): Retest's label; the Settings link in the Codes intro is announced as a link."""
    ready(job, "5-ready")
    p = pi()
    with Paused():
        start_view("5-main")
        g3.nav("nav_settings")
        time.sleep(1)
        g3.section(job, "settings_hardware_heading", True, "5-hardware")
        s, b = ui.scroll_to(text=EN["hardware_retest"], pkg=p)
    s = look("5-retest")
    b = node_of(s, text=EN["hardware_retest"]) or node_of(s, desc=EN["hardware_retest_a11y"])
    if job.ok(b is not None, "the Retest button"):
        text = touch(job, g3.holder(s, b) or b, "Retest")
        job.ok(has(text, EN["hardware_retest_a11y"]), f"212: Retest reads {EN['hardware_retest_a11y']!r}", seen=text)
    s = info_page(job, "5-codes", tab="nav_codes")
    intro = g6.prefix("info_codes_intro", 30, EN, EN["product_name"], EN["info_codes_settings_link"])
    with Paused():
        s, n = ui.scroll_to(regex=intro, pkg=p)
        _, h = ui.size()
        for _ in range(3):
            if n is None or n.y2 < h * 0.8:
                break
            ui.swipe_up(0.25)               # the whole text above the bottom edge, so its link is drawn
            s = dump()
            n = s.first(regex=intro, pkg=p)
        pt = g6.link_point(s, n) if n is not None else None
        capture("5-link")
    wait_bound()
    if job.ok(pt is not None, "the Settings link in the Codes intro"):
        # The intro is long: TalkBack logs each part of it as it starts speaking it, the link's part a few seconds on.
        mark = job.log.mark("G9 5 link")
        text = touch(job, pt, "the Settings link", settle=20)
        link, evidence = link_announced(job, mark, EN["info_codes_settings_link"])
        job.info(f"the link: {evidence}")
        job.ok(link, "205: TalkBack announces the Settings link as a link: its own part, with TalkBack's link earcon "
                     "and pitch (TalkBack 17 says no word 'link')", seen=evidence)
    key(4)


def register_passkeys(job, n):
    """n passkeys for example.com through I (design M28: on its robots.txt with the harness's own create call), with
    TalkBack paused (state building); their account names."""
    names = []
    with Paused():
        for k in range(n):
            try:
                names.append(setup.isolated(job, setup.LOCAL, f"kk-g9{k}-{kk.JOB}", f"6-create-{k}"))
            except setup.SetupFailed as e:
                if str(e).startswith("site unavailable"):
                    STATE["site"] = str(e)
                    raise SiteUnavailable(str(e)) from None
                job.require(False, f"a passkey for {setup.LOCAL}", seen=str(e))
    STATE["passkeys"] = names
    return names


def step6(job):
    """35, 51, 63: a passkey row is one element (site and account, nothing for the icon); the chip is the button
    Refresh site icon; the trash header reads its state and a ghost row adds its mark."""
    ready(job, "6-ready")
    names = register_passkeys(job, 2)
    with Paused():
        g3.to_list("6-list")
        g3.to_trash(job, names[1], "6-trashed")
    s = look("6-list")
    r = g3.row(s, names[0])
    job.require(r is not None, f"the row of {names[0]}")
    text = touch(job, r, "a passkey row")
    first = text.split(" | ")[0]
    job.ok(has(first, names[0]) and has(first, setup.LOCAL), "35: the row is one element with its site and account",
           seen=first)
    job.ok(not re.search(r"(?i)\b(image|icon|unlabeled|unlabelled)\b", first), "35: nothing is said for the icon",
           seen=first)
    hd = g3.trash_header(s)
    if job.ok(hd is not None, "the trash header"):
        text = touch(job, g3.holder(s, hd) or hd, "the trash header")
        job.ok(has(text, "heading", EN["section_collapsed"]), "63: the header is one heading reading 'collapsed'",
               seen=text)
        _, how = activate(job, g3.holder(s, hd) or hd, "the trash header",
                          done=lambda s: g3.row(s, names[1]) is not None)
        s = look("6-expanded")
        hd = g3.trash_header(s)
        text = touch(job, g3.holder(s, hd) or hd, "the trash header (expanded)") if hd else ""
        job.ok(how == "double tap" and has(text, EN["section_expanded"]), "63: a double tap toggles it: 'expanded'",
               seen=f"activated by {how}; {text}")
        gr = g3.row(s, names[1])
        if job.ok(gr is not None, "the ghost row"):
            text = touch(job, gr, "the ghost row")
            job.ok(has(text, names[1], "moved to trash, will be removed"),
                   "63: the ghost row is one element and adds 'moved to trash, will be removed …'", seen=text)
            job.info("63: the rows' swipe actions are TalkBack custom actions; their list opens only through "
                     "TalkBack's actions menu, which adb cannot open")
    # 51: the chip on the detail screen.
    with Paused():
        s = g3.open_detail(names[0], "6-detail", fresh=False)
    s = look("6-detail")
    chip = g3.header_chip(s)
    if job.ok(chip is not None, "the detail screen's chip"):
        text = touch(job, chip, "the chip")
        job.ok(has(text, EN["refresh_icon"], "button"), f"51: the chip is one button, {EN['refresh_icon']!r}",
               seen=text)
    key(4)


def add_code(job, issuer, account, tag):
    with Paused():
        job.used(issuer, account, SECRET)
        ok = kk.add_code(job, pi(), SECRET, issuer, account, tag)
    job.require(ok, f"the code {issuer} saved")


def open_code(job, r, tag):
    """Opens code row r as a TalkBack user does (a double tap and the fingerprint); the screen after it. The touch,
    the double tap and TalkBack's quiet waits take about 15 s, so it starts with at least 26 s of the code left, and
    the fingerprint follows the prompt without waiting for TalkBack to be quiet."""
    g5.wait_period(26)
    activate(job, r, "the code row", done=lambda s: kk.prompt_title(s) is not None, timeout=8, settle=False)
    finger()
    time.sleep(4)
    return look(tag)


def step7(job):
    """149, 161 (part): a code row reads name, origin and username; the open row; what closes it."""
    ready(job, "7-ready")
    issuer, account = ensure_code(job)
    with Paused():
        g5.codes_view("7-list")
    s = look("7-list")
    r = g5.row(s, issuer)
    job.require(r is not None, f"the row of {issuer}")
    text = touch(job, r, "a closed code row")
    first = text.split(" | ")[0]
    job.ok(has(first, issuer, EN["origin_typed"], account), "161: the row reads name, origin and username",
           seen=first)
    s = open_code(job, r, "7-open")
    job.ok(bool(g5.shown_codes(s)), "149: the row opens with its code", seen=s.texts()[:6])
    # 149: focusing the search field closes the open row; activating + leaves the list, so no row is open after it.
    f = s.first(cls="EditText", pkg=pi())
    if job.ok(f is not None, "the search field"):
        activate(job, f, "the search field", done=lambda s: not g5.shown_codes(s))
        s = look("7-after-search")
        job.ok(not g5.shown_codes(s), "149: focusing the search field closes the open row")
        with Paused():
            kk.hide_ime()
            g5.clear_search()
    with Paused():
        g5.wait_period(22)
    s = look("7-list-again")
    r = g5.row(s, issuer)
    job.require(r is not None, f"the row of {issuer}")
    s = open_code(job, r, "7-open-again")
    plus = node_of(s, desc=EN["add_code"])
    if job.ok(bool(g5.shown_codes(s)) and plus is not None, "the row open again, and +"):
        # The camera granted, so + opens the camera screen rather than Android's permission dialog.
        sh(f"pm grant {pi()} android.permission.CAMERA")
        activate(job, plus, "+", done=lambda s: not s.has(desc=EN["add_code"], pkg=pi()))
        with Paused():
            for _ in range(4):
                d = dump()
                if d.has(desc=EN["add_code"], pkg=pi()):
                    break
                key(4)
                time.sleep(1.5)
            s = capture("7-after-plus")
        job.ok(s.has(desc=EN["add_code"], pkg=pi()) and not g5.shown_codes(s),
               "149: after +, back on the list no row is open")
    job.info("149: another row, the bar and (i) are not tapped here; G5 step 3 checks another row and a tap "
             "elsewhere without TalkBack")


def step8(job):
    """222, 223, 224: after the prompt TalkBack's focus moves to the code and reads only the code, digit by digit;
    a closed row is read once; the check screen the same."""
    ready(job, "8-ready")
    p = pi()
    issuer, account = ensure_code(job)
    with Paused():
        g5.codes_view("8-list")
    s = look("8-list")
    r = g5.row(s, issuer)
    job.require(r is not None, f"the row of {issuer}")
    # 223: a closed row read once, without the time left.
    text = touch(job, r, "the closed row")
    job.ok(not re.search(r"(?i)\bseconds?\b|left", text), "223: the closed row reads no time left", seen=text)
    mark = job.log.mark("G9 8 rest")
    time.sleep(8)
    again = said(job, mark)
    job.ok(not has(again, issuer), "223: it is not read again while it stays focused", seen=again[:120])
    # 222: the prompt, then the code.
    g5.wait_period(22)
    activate(job, r, "the code row", done=None)
    end = time.time() + 8
    while time.time() < end and "prompt" not in sh("dumpsys window | grep mCurrentFocus").lower() \
            and "biometric" not in sh("dumpsys window | grep mCurrentFocus").lower():
        time.sleep(0.5)
    mark = job.log.mark("G9 8 prompt answered")
    finger()
    time.sleep(6)
    text = said(job, mark)
    want = kk.totp(SECRET)
    digits = " ".join(want)
    job.ok(digits in re.sub(r"[^0-9 ]", " ", text).replace("  ", " ") or has(text, want[:3], want[3:]),
           f"222: after the prompt TalkBack reads the code {want} digit by digit", seen=text[:200])
    job.ok(not has(text, issuer) and not re.search(r"(?i)seconds? left|trash", text),
           "222: with no name, no time left and no trash warning", seen=text[:200])
    # 224: the check screen of a link code.
    with Paused():
        g5.close_open_row()
    link = f"otpauth://totp/G9Link:g9l-{kk.JOB}?secret={setup.SECRETS[1]}&issuer=G9Link"
    job.used("G9Link", f"g9l-{kk.JOB}", setup.SECRETS[1], link)
    g5.wait_period(22)
    mark = job.log.mark("G9 8 link")
    sh(f"am start -a android.intent.action.VIEW -d '{link}' -p {p}")
    end = time.time() + 15
    while time.time() < end and "biometric" not in sh("dumpsys window | grep -i -E 'mCurrentFocus'").lower():
        time.sleep(0.5)
    time.sleep(1.5)
    mark2 = job.log.mark("G9 8 check prompt")
    finger()
    time.sleep(6)
    text = said(job, mark2)
    want = kk.totp(setup.SECRETS[1])
    job.ok(" ".join(want) in re.sub(r"[^0-9 ]", " ", text).replace("  ", " ") or has(text, want[:3], want[3:]),
           f"224: on the check screen TalkBack reads the code {want}", seen=text[:200])
    s = look("8-check")
    job.ok(not s.has(regex=r"(?i)^copy code$", pkg=p), "224: no Copy code button")
    key(4)


def tone_lines(job, mark):
    return [ln for ln in kk.tagged(kk.app_lines(job.log, kk.uid_names(pi()), mark)) if "Tones:" in ln]


SECOND = re.compile(r"^\S+\s+\d+:\d+:(\d+(?:\.\d+)?)\s")


def tone_for(left):
    """ToneSchedule.toneFor: HIGH from 20 s left, MEDIUM from 10 s, else LOW."""
    return "HIGH" if left >= 20 else "MEDIUM" if left >= 10 else "LOW"


def code_tone(t, period):
    """The tone of a code of period seconds (expiring at every multiple of period) at its mark nearest epoch t."""
    return tone_for((period - round(t % period / 10) * 10) % period)


def grid_tone(t):
    """The list's grid at its mark nearest epoch t (ToneSchedule.nextGridEvent): LOW at :00 and :30, HIGH at :10
    and :40, MEDIUM at :20 and :50."""
    return ("LOW", "HIGH", "MEDIUM")[round(t % 30 / 10) % 3]


def code_tones(job, period, what, grid):
    """Listens from now to the shown code's expiry. The 'Tones: played' lines, placed by their logcat time stamps,
    must be the code's marks after now (ToneSchedule.nextCodeEvent), each with the code's tone, ending with LOW at
    expiry; with grid (the list), at least one of them where the grid plays another tone, so the code's tones are
    told apart from the grid's. Returns (holds, evidence). The window is shorter than a minute."""
    start = g5.device_time()
    mark = job.log.mark(f"G9 9 {what}")
    expiry = start - start % period + period
    want = [tone_for(left) for left in range(period - 10, -1, -10) if expiry - left > start + 1.5]
    time.sleep(max(0, expiry - g5.device_time()) + 2.5)
    lines = tone_lines(job, mark)
    got = []
    for ln in lines:
        m, t = SECOND.match(ln), re.search(r"Tones: played (\w+)", ln)
        if m and t:
            at = start + (float(m.group(1)) - start % 60) % 60
            if start + 1.5 < at <= expiry + 2:
                got.append((at, t.group(1)))
    tones = [t for _, t in got]
    at_marks = all(t == code_tone(at, period) for at, t in got)
    apart = [f"{at % 60:.0f}s" for at, t in got if t != grid_tone(at)]
    skipped = [ln.split("Tones: ", 1)[1] for ln in lines if "Tones: skipped" in ln]
    holds = bool(want) and tones == want and at_marks and (not grid or bool(apart))
    played = [(f"{at % 60:.1f}s", t) for at, t in got]
    return holds, (f"{period} s code, expiry at {expiry % 60}s: want {want}, played {played}"
                   + (f", where the grid differs {apart}" if grid else "")
                   + (f", skipped {skipped}" if skipped else ""))


def link_check(job, link, tag):
    """Opens link's check screen as another app would and answers the prompt with the fingerprint; the screen once
    it shows the code, or None."""
    sh(f"am start -a android.intent.action.VIEW -d '{link}' -p {pi()}")
    wait(lambda s: kk.prompt_title(s) is not None, 15)
    finger()
    s = wait(lambda s: g5.is_check(s) and bool(g5.shown_codes(s)), 10, tag=tag)
    wait_bound(settle=False)
    return s


def step9(job):
    """232, 233, 234, 235: the tones by their Tones: log lines: on the list, for a shown code, while navigating,
    none on the other tabs and none without TalkBack."""
    ready(job, "9-ready")
    ensure_code(job)
    with Paused():
        g5.codes_view("9-list")
    wait_bound()
    mark = job.log.mark("G9 9 list")
    time.sleep(32)
    lines = tone_lines(job, mark)
    played = [ln.split("Tones: ", 1)[1] for ln in lines if "Tones: played" in ln]
    job.ok(len(played) >= 2, "232: on the Codes list tones play every 10 s ('Tones: played')", seen=played)
    # 234: while navigating (swipes between elements).
    mark = job.log.mark("G9 9 navigating")
    for _ in range(8):
        swipe_next()
        time.sleep(1.5)
    lines = tone_lines(job, mark)
    job.ok(any("Tones: played" in ln for ln in lines), "234: tones play while navigating too (#49)",
           seen=[ln.split('Tones: ', 1)[1] for ln in lines])
    # 233: a shown code's tones. On the list an open 30 s code has its marks at the grid's instants with the grid's
    # tones, so the 30 s code is heard on the check screen, where the grid is off, and the open row on the list
    # with a 60 s code, whose HIGH at 40 and 30 s left falls on the grid's MEDIUM and LOW.
    p = pi()
    acc = f"g9t-{kk.JOB}"
    link = g5.otpauth("G9Thirty", acc, setup.SECRETS[2])
    job.used("G9Thirty", acc, setup.SECRETS[2], link)
    time.sleep(30 - g5.device_time() % 30 + 0.5)    # from a period's start, so its HIGH at 20 s left is heard
    s = link_check(job, link, "9-check-30")
    if job.ok(s is not None, "233: the check screen of a 30 s link code shows its code after the fingerprint"):
        holds, evidence = code_tones(job, 30, "check screen 30 s", grid=False)
        job.info(f"233, check screen: {evidence}")
        job.ok(holds, "233: the check screen's 30 s code plays its tones up to LOW at expiry, each at its mark",
               seen=evidence)
    with Paused():
        key(4)
        time.sleep(1)
    job.info("233: an open 30 s row on the list sounds like the grid alone (the same tones at the same instants); "
             "the open row is checked with a 60 s code")
    acc6 = f"g9s-{kk.JOB}"
    link6 = g5.otpauth("G9Sixty", acc6, setup.SECRETS[2], period=60)
    job.used("G9Sixty", acc6, setup.SECRETS[2], link6)
    with Paused():
        sh(f"am start -a android.intent.action.VIEW -d '{link6}' -p {p}")
        ui.answer_prompt("9-check-60-prompt", timeout=20)
        s = wait(lambda s: g5.is_check(s) and s.has(text=EN["code_confirm"], pkg=p), 15, tag="9-check-60")
        job.require(s is not None, "the check screen of the 60 s link code")
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        g5.after_save(job, "9-60")
        g5.codes_view("9-list-60", fresh=False)
    s = look("9-list-60")
    r = g5.row(s, "G9Sixty")
    if job.ok(r is not None, "the row of the saved 60 s code G9Sixty"):
        touch(job, r, "the 60 s code row")
        left = 60 - g5.device_time() % 60
        if left < 57:
            time.sleep(left + 0.5)          # the row opens early in the minute, before the marks at :20 and :30
        double_tap(*centre(r))
        time.sleep(1.5)
        prompt = wait(lambda s: kk.prompt_title(s) is not None, 8)
        if job.ok(prompt is not None, "233: a double tap on the focused 60 s row asks for the fingerprint"):
            finger()
            s = wait(lambda s: bool(g5.shown_codes(s)), 10, tag="9-open-60")
            wait_bound(settle=False)
            shown = g5.shown_codes(s) if s is not None else []
            if job.ok(any(g5.matches(c, setup.SECRETS[2], period=60)[0] for c, _ in shown),
                      "233: the open row shows the 60 s code", seen=[c for c, _ in shown]):
                holds, evidence = code_tones(job, 60, "open 60 s row", grid=True)
                job.info(f"233, open row: {evidence}")
                job.ok(holds, "233: an open 60 s code plays its marks from then on, HIGH down to 20 s left, "
                              "MEDIUM at 10 s and LOW at expiry, apart from the grid", seen=evidence)
        with Paused():
            g5.close_open_row()
    # 235: none on the Passkeys and Settings tabs, none without TalkBack, none in the background.
    for tab in ("nav_passkeys", "nav_settings"):
        with Paused():
            start_view(f"9-{tab}")
            g3.nav(tab)
            time.sleep(1)
        wait_bound()
        mark = job.log.mark(f"G9 9 {tab}")
        time.sleep(22)
        job.ok(not tone_lines(job, mark), f"235: no tone on the {EN[tab]} tab", seen=tone_lines(job, mark))
    with Paused():
        g5.codes_view("9-codes-again")
    key(3)
    mark = job.log.mark("G9 9 background")
    time.sleep(22)
    job.ok(not tone_lines(job, mark), "235: no tone in the background", seen=tone_lines(job, mark))
    tb_off()
    try:
        g5.codes_view("9-no-talkback")
        mark = job.log.mark("G9 9 without TalkBack")
        time.sleep(22)
        job.ok(not tone_lines(job, mark), "235: no tone and no Tones: line without TalkBack",
               seen=tone_lines(job, mark))
    finally:
        tb_on()


def step10(job):
    """43 (part), 35 (part): after removing the screen lock, the pencil of a broken passkey reads Edit name and a
    broken row is read as broken."""
    ready(job, "10-ready")
    p = pi()
    names = STATE.get("passkeys") or []
    if not names and STATE.get("site"):
        raise SiteUnavailable(f"step 6 registered no passkey: {STATE['site']}")
    job.require(bool(names), "the passkeys of step 6")
    with Paused():
        kk.clear_lock(job)
        kk.start(p)
        time.sleep(3)
        kk.set_pin(job)
        g3.to_list("10-list")
    s = look("10-list")
    r = g3.row(s, names[0])
    job.require(r is not None, f"the row of {names[0]}")
    text = touch(job, r, "the broken row")
    job.ok(has(text, "broken"), "35: a broken row is read as broken in words", seen=text)
    with Paused():
        g3.open_detail(names[0], "10-detail", fresh=False)
    s = look("10-detail")
    pencil = node_of(s, desc=EN["edit_name"])
    if job.ok(pencil is not None, "the pencil of the broken passkey"):
        text = touch(job, pencil, "the pencil")
        job.ok(has(text, EN["edit_name"]), f"43: the pencil reads {EN['edit_name']!r}", seen=text)
    key(4)


def part_b(job):
    """G9b's start state (steps 6-10): I accepted and set up (ready), and F1 probed on its start view; when F1 fails,
    the steps that need it end as not feasible."""
    STATE["job"] = job
    ready(job, "setup-part")
    try:
        F1(job)
    except NotFeasible as e:
        job.info(f"setup: F1 fails: {e.evidence}")


def bind(fn):
    def run(job):
        STATE["job"] = job
        return fn(job)
    run.__doc__ = fn.__doc__
    return run


STEPS = [
    Step(1, ["405"], "The notice's heading is read as a heading (405, part)", feasibility="F1", fn=bind(step1)),
    Step(2, ["76"], "Welcome: (i) Info, the checkbox row with its state, the disabled Continue; accept",
         feasibility="F1", fn=bind(step2)),
    Step(3, ["202", "191", "199"],
         "The status row reads only its text (202, part); Settings, Info tabs, headings, switches and segmented "
        "buttons",
         feasibility="F1", fn=bind(step3)),
    Step(4, ["127"], "The date line and the statement as one element", feasibility="F1",
         fn=bind(step4)),
    Step(5, ["212", "205"], "Retest's label; the Settings link announced as a link (both part)",
         feasibility="F1", fn=bind(step5)),
    Step(6, ["35", "51", "63"], "A passkey row, the chip button, the trash header and its row actions",
         feasibility="F1", fn=bind(step6)),
    Step(7, ["149", "161"], "Code rows, what closes an open row, origins read with the name (161, part)",
         feasibility="F1", fn=bind(step7)),
    Step(8, ["222", "223", "224"], "Focus and reading after the prompt, on a closed row, on the check screen",
         feasibility="F1", fn=bind(step8)),
    Step(9, ["232", "233", "234", "235"],
         "Tones by their Tones: log lines: list, shown code, navigating, none without TalkBack",
         feasibility="F1", fn=bind(step9)),
    Step(10, ["43", "35"],
         "After removing the screen lock: Edit name on a broken passkey; a broken row read as broken (both part)",
         feasibility="F1", fn=bind(step10)),
]

# The setup of each part after the first (emulator-checks-split M6); run.py runs it after the shared setup.
PART_SETUP = {"b": part_b}
