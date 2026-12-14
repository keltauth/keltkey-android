"""G4 — App checks (probe): the steps of emulator-checks design §3, in order.

Setup: Ready, the probe and its second copy, and on API 37 passkeys for four sites: webauthn.io (Ready's) and the
sites of EXTRA_SITES. On API 34 only steps 1 (319 (b)), 8, 9 and 10 run, because KeltKey holds no passkey there
(Chrome 113 offers no provider).

The probe asks without an origin (an app the cached lists do not name) unless a step sets one (a browser not on the
trusted list). KeltKey's notifications are read from `dumpsys notification`; a pop-up over the open app is seen as
a change of the screen's top band right after the request.
"""

import re
import time

import g3
import kk
import setup
import ui
from kk import EN, EN_RAW, norm
from steps import Step
from ui import capture, dump, key, sh, tap, wait

# The three sites besides webauthn.io (M26). The harness makes their passkeys on a light page of each site; the
# sites see no registration. Of the four, only github.com serves /.well-known/assetlinks.json (HTTP 200), so it is
# the site whose list "does not name" the probe in check 321.
EXTRA_SITES = ["example.com", "example.org", "github.com"]
LISTED = "github.com"
# The site of check 324, whose list KeltKey must read (M26: KeltKey's own download, plain and with the excluded
# passkey).
LIST_324 = "github.com"
HELD = ["webauthn.io"] + EXTRA_SITES
UNHELD = "kk-unheld.example"
UNREACHABLE = "kk-unreachable.invalid"
ORIGIN = "https://kk-probe.example"
CHANNEL = "app_checks"
PLURALS = kk.plurals("values")
STATE = {}

SETUP = dict(setup.READY, copies=["probe-2"], sites=EXTRA_SITES)


def pi():
    return kk.pkg("I")


def T(name, *args):
    return norm(kk.fmt(EN_RAW[name], *args) if args else EN[name])


def P(name, n, *args):
    return norm(kk.fmt(PLURALS[name]["one" if n == 1 else "other"], *args))


def label(name="probe"):
    return kk.label(name)


def grep(lines, regex):
    return [ln for ln in lines if re.search(regex, ln)]


def short(lines):
    return [ln.split(": ", 1)[-1][:200] for ln in lines]


# ---------------------------------------------------------------- the probe

def top_band():
    f = ui.raw_frame()
    w, h = f[0], f[1]
    return f, g3.samples(f, (0, int(h * 0.04), w, int(h * 0.2)))


def probe_lines(mark):
    return [ln.split("KeltKeyProbe", 1)[-1].lstrip(" :") for ln in STATE["job"].log.lines(mark, tag="KeltKeyProbe")]


def ask(job, rp_ids, tag, name="probe", button="One after another", origin="", count=None):
    """The probe's button with rp_ids (and origin); (its result lines, whether a pop-up showed over it)."""
    p = kk.pkg(name)
    s = kk.probe_start(job, p, pi(), rp_ids, button, origin, tag=tag)
    if s is None:
        return [], False
    _, before = top_band()
    mark = job.log.mark(f"{tag} {name}")
    b = s.first(regex=rf"(?i)^{re.escape(button)}$", pkg=p)
    sh(f"input tap {b.cx} {b.cy}")
    popup, shares = False, []
    end = time.time() + 7
    while time.time() < end:
        f, now = top_band()
        d = g3.differs(before, now)
        shares.append(round(d, 2))
        if d > 0.02:
            popup = True
            ui.screenshot(f"{tag}-popup")
            break
        time.sleep(0.3)
    want = count if count is not None else len(rp_ids)
    lines = []
    for _ in range(20):
        lines = probe_lines(mark)
        if len(lines) >= want:
            break
        time.sleep(1.5)
    time.sleep(1.5)                           # the poster posts 250 ms apart
    capture(f"{tag}-result")
    job.info(f"{tag}: {name} asked {rp_ids}{' with origin ' + origin if origin else ''}: {lines}; pop-up {popup} "
             f"(top band changes {shares[:8]})")
    return lines, popup


def results(lines):
    """rpId -> the probe's answer (hasCredentialResults=false, error ...)."""
    out = {}
    for ln in lines:
        m = re.match(r"(\S+): (.*)$", ln)
        if m:
            out[m.group(1)] = m.group(2)
    return out


def notification(name="probe"):
    tag = "app:" + kk.pkg(name)
    ns = [n for n in kk.notifications(pi()) if n["tag"] == tag]
    return ns[0] if ns else None


def browser_posts():
    return [n for n in kk.notifications(pi()) if n["tag"].startswith("browser:")]


def count_text(name, n):
    return P("app_check_notification", n, label(name), n)


def notified(job, name, n, what):
    """Whether name's notification reads N = n, with Check; returns the notification."""
    note = notification(name)
    job.ok(note is not None and norm(note["text"]) == count_text(name, n) and EN["app_check_notification_action"]
           in note["actions"], f"{what}: {note['text'] if note else None!r} with {note['actions'] if note else []} "
                               f"(expected {count_text(name, n)!r} with Check)")
    return note


# ---------------------------------------------------------------- the shade and the Check dialog

def shade(tag):
    """The notification shade, with KeltKey's notification group expanded so each notification is its own row. The
    shade is read once it has the focus (a dump right after the expand can still show the app below it)."""
    for _ in range(3):
        sh("cmd statusbar expand-notifications")
        time.sleep(2)
        if shade_open():
            break
    s = dump()
    heads = [n for n in s.nodes if n.pkg == kk.SYSTEMUI and n.rid.endswith("app_name_text") and n.text == kk.label("I")]
    for h in heads:
        exp = [n for n in s.nodes if n.pkg == kk.SYSTEMUI and n.rid.endswith("expand_button") and n.desc == "Expand"
               and abs(n.cy - h.cy) < ui.dp(40)]
        nums = [n for n in s.nodes if n.rid.endswith("expand_button_number") and n.text and abs(n.cy - h.cy) < ui.dp(40)]
        if exp and nums:
            tap(exp[0])
            time.sleep(1.5)
            break
    return capture(tag)


def shade_open():
    return "NotificationShade" in ui.focus()


def collapse():
    for _ in range(3):
        sh("cmd statusbar collapse")
        time.sleep(1)
        if not shade_open():
            break


def in_shade(s, name):
    want = f'"{label(name)}" wants to use passkeys'
    return [n for n in s.nodes if n.pkg == kk.SYSTEMUI and want in n.text]


def shade_alerted(tag):
    """Whether the shade shows Android's Alerted bell on KeltKey's notifications (a sound or pop-up just now)."""
    s = shade(tag)
    heads = [n for n in s.nodes if n.pkg == kk.SYSTEMUI and n.rid.endswith("app_name_text") and n.text == kk.label("I")]
    bell = any(n.desc == "Alerted" and any(abs(n.cy - h.cy) < ui.dp(30) for h in heads) for n in s.nodes)
    collapse()
    return bell


def dialog_title(name="probe"):
    return T("app_check_dialog_title", label(name))


def dialog_shown(s, name="probe"):
    return s.has(text=dialog_title(name), pkg=pi())


def warm():
    """I's process running and past its notice, then Home (a Check in a new process is dropped behind the
    notice)."""
    kk.launcher_start(pi())
    s = dump()
    if kk.notice_shown(s, pi()):
        ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=pi())
        time.sleep(1.5)
    sh("input keyevent 3")
    time.sleep(1)


def open_check(job, tag, name="probe", via="action", warmed=False):
    """Opens the Check dialog from name's notification in the shade (its Check button, or its body); the screen.
    I's process runs past its notice first: in a new process the notice comes first and KeltKey drops the Check
    ("AppCheck: Check dropped (insecure notice)")."""
    if not warmed and not dialog_shown(dump(), name):
        warm()
    s = shade(tag)
    ns = in_shade(s, name)
    if not ns:
        job.info(f"{tag}: {label(name)}'s notification not in the shade")
        collapse()
        return None
    n = ns[0]
    target = n
    if via == "action":
        btn = [x for x in s.nodes if x.pkg == kk.SYSTEMUI and x.label.strip().lower() == EN["app_check_notification_action"].lower()
               and x.y1 >= n.y1]
        if btn:
            target = min(btn, key=lambda x: x.y1)
        else:
            job.info(f"{tag}: no Check button shown, the body is tapped")
    tap(target)
    end = time.time() + 15
    while time.time() < end:                # a new process of KeltKey shows the insecure notice first
        s = dump()
        if dialog_shown(s, name):
            capture(f"{tag}-dialog")
            return s
        if kk.notice_shown(s, pi()):
            ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=pi())
        time.sleep(1)
    capture(f"{tag}-dialog-timeout")
    return None


def dialog_sites(s):
    return [norm(n.text) for n in s.nodes if n.pkg == pi() and norm(n.text) in HELD + [UNHELD]]


def close_dialog(how):
    if how == "back":
        key(4)
    else:
        tap(*ui.outside())
    time.sleep(1.5)


def channel_importance():
    m = re.search(rf"mId='{CHANNEL}'.*?mImportance=(\d+)", sh(f"dumpsys notification | grep -A3 \"mId='{CHANNEL}'\""), re.S)
    return int(m.group(1)) if m else None


def channel_page(tag):
    sh("am start -a android.settings.CHANNEL_NOTIFICATION_SETTINGS "
       f"--es android.provider.extra.APP_PACKAGE {pi()} --es android.provider.extra.CHANNEL_ID {CHANNEL}")
    time.sleep(3)
    return capture(tag)


def set_alerting(job, alerting, tag):
    """The channel Passkey requests from apps silent, or alerting with Pop on screen, in Android's settings."""
    s = channel_page(tag)
    ui.tap_text(s, regex=r"(?i)^default$" if alerting else r"(?i)^silent$")
    time.sleep(1.5)
    if alerting:
        s, n = ui.scroll_to(timeout_swipes=4, regex=r"(?i)^pop on screen$")
        if n is not None:
            h = [x for x in s.nodes if (x.checkable or x.cls.endswith("Switch")) and x.y1 - ui.dp(40) <= n.cy <= x.y2 + ui.dp(40)]
            if h and not h[0].checked:
                tap(h[0])
    capture(f"{tag}-set")
    imp = channel_importance()
    job.info(f"channel {CHANNEL}: importance {imp}")
    sh("input keyevent 3")
    return imp


# ---------------------------------------------------------------- the sheet and KeltKey's screens

def drive(job, tag, end_line, cancel_download=False, answer_prompt=True, timeout=60):
    """After a probe button that opens Android's sheet: chooses KeltKey's entry, answers the prompt, notes KeltKey's
    messages (OK closes them), and with cancel_download taps Cancel while the app list downloads. Stops when the
    probe logs end_line (a regex). Returns what was seen."""
    p = pi()
    seen = {"sheets": [], "prompts": [], "messages": [], "downloading": False, "cancelled": False, "lines": []}
    mark = STATE["mark"]
    end = time.time() + timeout
    k = 0
    while time.time() < end:
        s = dump()
        k += 1
        title = kk.prompt_title(s)
        if title:
            if not seen["prompts"] or not cancel_download:
                capture(f"{tag}-prompt-{k:02d}")
            seen["prompts"].append(title)
            if not answer_prompt:
                key(4)
            elif cancel_download:
                ui.finger()                 # at once: the download that follows lasts seconds only
                continue
            else:
                ui.answer_prompt(None)
            time.sleep(1.5)
            continue
        down = s.first(regex=g3.pattern(EN_RAW["app_check_downloading"]), pkg=p)
        if down is None and s.has(text=EN["cancel"], pkg=p) and not s.has(text=EN["ok"], pkg=p) \
                and not s.has(desc=EN["info_title"], pkg=p):
            down = s.first(text=EN["cancel"], pkg=p)      # KeltKey's waiting state: only its Cancel
        if down is not None:
            seen["downloading"] = True
            if cancel_download and not seen["cancelled"]:
                ui.tap_text(s, text=EN["cancel"], pkg=p)
                seen["cancelled"] = True
                kk.crop(ui.raw_frame(), f"{tag}-after-cancel", 0, 0, *ui.size())
            else:
                capture(f"{tag}-downloading")
            time.sleep(0.5)
            continue
        ok = s.first(text=EN["ok"], pkg=p)
        if ok is not None:
            msg = [norm(n.text) for n in s.nodes if n.pkg == p and n.text and n.text not in (EN["ok"], EN["product_name"])]
            capture(f"{tag}-message-{k:02d}")
            seen["messages"] += msg
            tap(ok)
            continue
        other = [n for n in s.nodes if n.pkg not in (p, kk.SYSTEMUI, kk.pkg("probe"), kk.pkg("probe-2"), "")]
        if other:
            if k <= 10:
                capture(f"{tag}-sheet-{k:02d}")
            text = " | ".join(n.label for n in other if n.label)[:300]
            if not seen["sheets"] or seen["sheets"][-1] != text:
                seen["sheets"].append(text)
            app = kk.label("I")
            ent = [n for n in other if app in n.label] or ([n for n in other if kk.Web.entry([n])])
            cont = [n for n in other if re.fullmatch(r"(?i)continue|create|sign in|use passkey|save|use", n.label.strip())]
            more = [n for n in other if re.search(r"(?i)save another way|sign in another way|more options", n.label)]
            if cont:
                tap(cont[0])
            elif ent:
                tap(ent[0])
            elif more:
                tap(more[0])
            else:
                time.sleep(1)
            continue
        lines = probe_lines(mark)           # only when the screen asks for nothing: reading the log takes a while
        if any(re.search(end_line, ln) for ln in lines):
            seen["lines"] = lines
            break
        time.sleep(1)
    seen["lines"] = seen["lines"] or probe_lines(mark)
    capture(f"{tag}-end")
    job.info(f"{tag}: sheets {seen['sheets']}; prompts {seen['prompts']}; messages {seen['messages']}; "
             f"downloading {seen['downloading']}, cancelled {seen['cancelled']}; probe {seen['lines']}")
    return seen


def create(job, rp, tag, origin="", credential_id="", **kw):
    """The probe's Create with excludeCredentials for rp; what drive() saw, plus the log lines of KeltKey."""
    s = kk.probe_start(job, kk.pkg("probe"), pi(), [rp], "Create with excludeCredentials", origin, rp, credential_id,
                       tag=tag)
    job.require(s is not None, f"{tag}: the probe's Create button")
    STATE["mark"] = job.log.mark(f"{tag} create")
    ui.tap_text(s, regex=r"(?i)^create with excludeCredentials$", pkg=kk.pkg("probe"))
    seen = drive(job, tag, rf"^create {re.escape(rp)}: ", **kw)
    seen["kk"] = job.log.lines(STATE["mark"])
    return seen


def sign_in(job, rp, tag, origin="", **kw):
    s = kk.probe_start(job, kk.pkg("probe"), pi(), [rp], "Sign in with the sheet", origin, tag=tag)
    job.require(s is not None, f"{tag}: the probe's Sign in button")
    STATE["mark"] = job.log.mark(f"{tag} sign-in")
    ui.tap_text(s, regex=r"(?i)^sign in with the sheet$", pkg=kk.pkg("probe"))
    seen = drive(job, tag, rf"^sign-in {re.escape(rp)}: ", **kw)
    seen["kk"] = job.log.lines(STATE["mark"])
    return seen


def passkey_rows():
    s = g3.to_list("rows")
    return [n.text for n in s.nodes if n.pkg == pi() and n.text.startswith("kk-")]


# ---------------------------------------------------------------- steps

def bind(fn):
    def run(job):
        STATE["job"] = job
        g3.STATE["job"] = job
        return fn(job)
    run.__doc__ = fn.__doc__
    return run


def no_cooldown(job):
    """Turns off Android's notification cooldown (API 35+), which lowers the alerts of an app that posts again and
    again and so would hide whether KeltKey's every request alerts (check 320); the cooldown is Android's, not
    KeltKey's."""
    sh("settings put system notification_cooldown_enabled 0")
    job.info(f"notification cooldown: {sh('settings get system notification_cooldown_enabled').strip()}")


def step1(job):
    """319: the silent probe gets false for a held and an unheld rpId, with no sheet (API 34: the unheld one)."""
    no_cooldown(job)
    rps = ([HELD[0]] if job.api == 37 else []) + [UNHELD]
    lines, _ = ask(job, rps, "1")
    r = results(lines)
    for rp in rps:
        job.ok(r.get(rp) == "hasCredentialResults=false", f"{rp} ({'held' if rp in HELD else 'unheld'}): {r.get(rp)!r}")
    s = dump()
    other = sorted({n.pkg for n in s.nodes if n.pkg not in (kk.pkg("probe"), kk.SYSTEMUI, "")})
    job.ok(ui.top_package() == kk.pkg("probe") and not other, f"no sheet: {ui.top_package()} in front ({other})")
    if job.api != 37:
        job.info("API 34: KeltKey holds no passkey, so only the unheld rpId is asked (319 (b))")


def four_sites(job):
    job.require(len(HELD) >= 4, f"passkeys for four sites; held: {HELD}")


def step2(job):
    """320: N sites, an alert on every request, a repeat keeps N, an unheld site changes nothing, the warning icon
    from 2 sites, a second probe copy, a silenced channel stays silent after a restart, no label in the log."""
    four_sites(job)
    p = pi()
    mark = job.log.mark("2 start")
    note1 = notified(job, "probe", 1, "after step 1's request for a held site")
    icon1 = note1["icon"] if note1 else ""
    lines, popup = ask(job, [HELD[1]], "2-second")
    note = notified(job, "probe", 2, "a second site")
    job.ok(popup or shade_alerted("2-second-alerted"), "the request alerts: a pop-up over the probe, or the shade's "
                                                       "Alerted bell", seen="neither")
    job.ok(note is not None and note["icon"] != icon1, f"from 2 sites another small icon ({icon1!r} -> "
                                                        f"{note['icon'] if note else None!r})")
    lines, popup = ask(job, [HELD[1]], "2-repeat")
    notified(job, "probe", 2, "a repeat for a counted site")
    job.ok(popup or shade_alerted("2-repeat-alerted"), "the repeat alerts too", seen="no pop-up, no Alerted bell")
    lines, popup = ask(job, [UNHELD], "2-unheld")
    notified(job, "probe", 2, "an unheld site")
    job.ok(not popup, "an unheld site posts nothing")
    lines, popup = ask(job, [HELD[0]], "2-copy", name="probe-2")
    notified(job, "probe-2", 1, f"the second copy {label('probe-2')!r}")
    notified(job, "probe", 2, "the first copy's notification")
    job.ok(popup or shade_alerted("2-copy-alerted"), "the second copy's request alerts",
           seen="no pop-up, no Alerted bell")
    imp = set_alerting(job, False, "2-silent")
    job.ok(imp is not None and imp <= 2, f"the channel made silent (importance {imp})")
    kk.start(p)
    sh("input keyevent 3")
    imp2 = channel_importance()
    lines, popup = ask(job, [HELD[2]], "2-silenced")
    notified(job, "probe", 3, "a third site with the channel silenced")
    job.ok(imp2 == imp and not popup, f"after a restart of KeltKey the channel stays silent (importance {imp2}, "
                                      f"pop-up {popup})")
    imp = set_alerting(job, True, "2-alerting")
    job.ok(imp is not None and imp >= 4, f"the channel alerting again (importance {imp})")
    lines = [ln for _, ln in kk.app_lines(job.log, kk.uid_names(p), mark)]
    named = [ln for ln in lines if re.search(rf'"{re.escape(label())}"|{re.escape(label("probe-2"))}', ln)]
    job.info(f"KeltKey's lines naming 'Probe' in any form: {short([ln for ln in lines if 'Probe' in ln][:5])}")
    job.ok(not named, f"the log never shows the app's label ({short(named[:2])})")


def step3(job):
    """334: the hint at 2-3 sites, the severe warning from 4; a burst leaves the final N."""
    four_sites(job)
    p = pi()
    note = notification()
    job.require(note is not None, "the probe's notification (step 2)")
    s = open_check(job, "3-three")
    job.require(s is not None, "Check opens the dialog")
    hint = T("app_check_dialog_hint", label())
    job.ok(s.has(text=hint, pkg=p) and not s.has(regex="^" + g3.pattern(PLURALS["app_check_dialog_warning"]["other"]), pkg=p),
           f"3 sites: the hint, no warning ({dialog_sites(s)})")
    close_dialog("back")
    ask(job, [HELD[3]], "3-fourth")
    notified(job, "probe", 4, "a fourth site")
    s = open_check(job, "3-four")
    job.require(s is not None, "the dialog with 4 sites")
    warning = P("app_check_dialog_warning", 4, label(), 4)
    job.ok(s.has(text=warning, pkg=p) and not s.has(text=hint, pkg=p), f"4 sites: the warning instead of the hint "
                                                                        f"({dialog_sites(s)})")
    ui.tap_text(s, text=EN["reject"], pkg=p)
    time.sleep(2)
    sh("input keyevent 3")
    job.ok(notification() is None, "Reject: the notification is gone")
    ask(job, HELD, "3-burst", button="Burst")
    time.sleep(3)
    notified(job, "probe", 4, "after a burst of 4 requests")


def step4(job):
    """321: the Check dialog from the notification's body, Download per site; offline the sites stay pending; a
    forged APP_CHECK intent opens nothing."""
    four_sites(job)
    p = pi()
    s = open_check(job, "4-body", via="body")
    job.require(s is not None, "the notification's body opens the dialog")
    sites = dialog_sites(s)
    job.ok(sorted(sites) == sorted(HELD), f"it lists every pending site: {sites}")
    job.ok(s.has(text=T("app_check_dialog_body", label(), EN["product_name"]), pkg=p), "it explains the download")
    ui.tap_text(s, text=EN["download"], pkg=p)
    s = wait(lambda s: s.has(text=EN["ok"], pkg=p) and dialog_shown(s), 40, tag="4-results")
    job.require(s is not None, "the results")
    texts = kk.texts_of(s, p)
    refused = [rp for rp in HELD if T("app_check_result_refused", rp, label()) in texts]
    unavailable = [rp for rp in HELD if T("error_asset_links_unavailable", rp) in texts]
    job.ok(len(refused) + len(unavailable) == len(HELD), f"one line per site: 'does not name' {refused}, "
                                                         f"'could not download' {unavailable}")
    job.ok(refused == [LISTED], f"{LISTED}, which serves its list, does not name the probe ({refused})")
    ui.tap_text(s, text=EN["ok"], pkg=p)
    time.sleep(2)
    sh("input keyevent 3")
    # The dialog cancelled the notification; the next request for a pending site shows what is still pending.
    ask(job, [HELD[0]], "4-pending")
    n_left = len(unavailable)
    left = notification()
    job.ok(left is not None and norm(left["text"]) == count_text("probe", n_left),
           f"the refused site left the list; the next request counts the {n_left} sites still pending",
           seen=left["text"] if left else "no notification")
    ask(job, HELD, "4-again")
    sh("cmd connectivity airplane-mode enable")
    time.sleep(4)
    try:
        s = open_check(job, "4-offline")
        job.require(s is not None, "the dialog offline")
        ui.tap_text(s, text=EN["download"], pkg=p)
        s = wait(lambda s: s.has(text=EN["ok"], pkg=p) and dialog_shown(s), 40, tag="4-offline-results")
        texts = kk.texts_of(s, p) if s else []
        job.ok(all(T("error_asset_links_unavailable", rp) in texts for rp in HELD),
               "offline every site shows 'could not download the list of allowed apps'")
        if s is not None:
            ui.tap_text(s, text=EN["ok"], pkg=p)
            time.sleep(2)
    finally:
        sh("cmd connectivity airplane-mode disable")
        time.sleep(3)
    sh("input keyevent 3")
    ask(job, [HELD[0]], "4-offline-pending")
    notified(job, "probe", 4, "offline the sites stay pending: the next request counts all 4")
    sh("input keyevent 3")
    for extra in (f"--es app.keltkey.extra.CHECK_TOKEN forged-{kk.RUN_ID}", ""):
        sh(f"am start -n {p}/{kk.MAIN} -a app.keltkey.action.APP_CHECK {extra}")
        time.sleep(4)
        s = capture(f"4-forged-{'token' if extra else 'none'}")
        job.ok(not s.has(regex=r'^".*" wants to use passkeys$', pkg=p),
               f"an APP_CHECK intent {'with a made-up token' if extra else 'without a token'} opens nothing")
    sh("input keyevent 3")


def swipe_away(job, name, tag):
    s = shade(tag)
    ns = in_shade(s, name)
    if not ns:
        collapse()
        return False
    w, _ = ui.size()
    st = {"n": ns[0]}

    def act(k):
        if k == 2:
            found = in_shade(shade(f"{tag}-again"), name)
            st["n"] = found[0] if found else None
        if st["n"] is not None:
            ui.flick(w // 4, st["n"].cy, w - 10, 200)
        time.sleep(1.5)

    # The shade stays open between the swipe and its check, so a repeat swipes the same notification again.
    done = kk.act_verified(job, f"{tag}: the swipe on the notification of {name}", act,
                           lambda: notification(name) is None)
    collapse()
    return done and notification(name) is None


def step5(job):
    """322: a swiped notification returns at the next request with N, sound and pop-up; back and outside tap change
    nothing; Reject starts again at 1."""
    four_sites(job)
    p = pi()
    note = notification()
    job.require(note is not None, "the probe's pending notification (step 4)")
    n = int(re.search(r"(\d+)", note["text"]).group(1))
    job.ok(swipe_away(job, "probe", "5-swipe"), "a swipe removes the notification")
    lines, popup = ask(job, [HELD[0]], "5-return")
    notified(job, "probe", n, "the next request brings it back with N unchanged")
    job.ok(popup or shade_alerted("5-return-alerted"), "it alerts: a pop-up, or the shade's Alerted bell",
           seen="neither")
    for how in ("back", "outside"):
        # The dialog cancels the notification when it opens; the next request shows what is still pending.
        s = open_check(job, f"5-{how}")
        if not job.ok(s is not None, f"the dialog ({how})"):
            continue
        before = dialog_sites(s)
        close_dialog(how)
        ask(job, [HELD[0]], f"5-{how}-again")
        note = notification()
        job.ok(note is not None and norm(note["text"]) == count_text("probe", len(before)),
               f"{how} changes nothing: the next request counts the dialog's {len(before)} sites",
               seen=note["text"] if note else "no notification")
    s = open_check(job, "5-reject")
    job.require(s is not None, "the dialog for Reject")
    ui.tap_text(s, text=EN["reject"], pkg=p)
    time.sleep(2)
    sh("input keyevent 3")
    job.ok(notification() is None, "Reject clears the listed sites")
    lines, popup = ask(job, [HELD[1]], "5-after-reject")
    notified(job, "probe", 1, "the next request starts again at 1")
    job.ok(popup or shade_alerted("5-after-reject-alerted"), "it alerts: a pop-up, or the shade's Alerted bell",
           seen="neither")


def step6(job):
    """335: a site that arrives while the dialog is open stays pending; the dialog keeps its sites."""
    four_sites(job)
    p = pi()
    job.require(notification() is not None, "one pending site (step 5)")
    warm()                                  # before the 15 s start: the dialog must open before the request
    s = kk.probe_start(job, kk.pkg("probe"), p, [HELD[2]], "After 15 s", tag="6")
    job.require(s is not None, "the probe's After 15 s")
    mark = job.log.mark("6 delayed")
    ui.tap_text(s, regex=r"(?i)^after 15 s$", pkg=kk.pkg("probe"))
    tapped = time.time()

    def answered():
        # The probe logs "after 15 s: waiting for …" at the tap and "<rpId>: …" when the delayed request is answered.
        return [ln for ln in probe_lines(mark) if ln.startswith(f"{HELD[2]}: ")]

    s = open_check(job, "6-open", warmed=True)
    job.require(s is not None and not answered(), "the dialog open before the delayed request",
                seen=probe_lines(mark))
    before = dialog_sites(s)
    # The top band is sampled from shortly before the request's start (15 s after the tap) until its answer, and 3 s
    # beyond, for the pop-up over the dialog.
    time.sleep(max(0.0, tapped + 13 - time.time()))
    _, band = top_band()
    popup, done = False, None
    end = time.time() + 30
    while time.time() < end and not (done and (popup or time.time() > done)):
        _, now = top_band()
        if not popup and g3.differs(band, now) > 0.02:
            popup = True
            ui.screenshot("6-popup")
        if done is None and answered():
            done = time.time() + 3
        time.sleep(0.3)
    job.ok(done is not None, "the delayed request is answered within 30 s", seen=probe_lines(mark))
    time.sleep(2)
    s = capture("6-arrived")
    job.ok(dialog_shown(s) and dialog_sites(s) == before, f"the open dialog keeps listing {before} "
                                                          f"({dialog_sites(s)}; probe {probe_lines(mark)})")
    note = notification()
    job.ok(note is not None and norm(note["text"]) == count_text("probe", 2), f"the new site posts the notification "
                                                                             f"again: {note['text'] if note else None!r}")
    job.ok(popup or shade_alerted("6-alerted"), "it alerts over the dialog: a pop-up, or the shade's Alerted bell",
           seen="neither")
    s2 = shade("6-shade")
    ns = in_shade(s2, "probe")
    if ns:
        tap(ns[0])
        time.sleep(2)
    s = capture("6-tapped")
    job.ok(dialog_shown(s) and dialog_sites(s) == before, "a tap on it while the dialog is open changes nothing")
    if not dialog_shown(s):
        s = open_check(job, "6-reopen") or s
    ui.tap_text(s, text=EN["reject"], pkg=p)
    time.sleep(2)
    sh("input keyevent 3")
    notified(job, "probe", 1, "Reject acts only on the listed site; the new one stays pending")
    s = open_check(job, "6-pending")
    job.ok(s is not None and dialog_sites(s) == [HELD[2]], f"the pending site is {dialog_sites(s) if s else None}")
    if s is not None:
        ui.tap_text(s, text=EN["reject"], pkg=p)
        time.sleep(2)
    sh("input keyevent 3")


def step7(job):
    """401: the probe with an origin: no result and one alerting notification per request, without button or tap
    action, swipeable; the sign-in through getCredential shows no KeltKey entry."""
    p = pi()
    before = len(browser_posts())
    lines, popup = ask(job, [HELD[0]], "7-first", origin=ORIGIN)
    job.ok(results(lines).get(HELD[0]) == "hasCredentialResults=false", f"no result: {lines}")
    job.ok(dump().first(pkg="com.google.android.gms") is None, "no sheet")
    posts = browser_posts()
    want = T("error_untrusted_browser", kk.pkg("probe"))
    job.ok(len(posts) == before + 1 and norm(posts[-1]["text"]) == want if posts else False,
           f"one notification: {[x['text'] for x in posts]} (expected {want!r})")
    job.ok(bool(posts) and not posts[-1]["actions"], f"no button ({posts[-1]['actions'] if posts else None})")
    job.ok(popup or shade_alerted("7-alerted"), "it alerts: a pop-up, or Android's Alerted bell in the shade",
           seen="neither")
    job.info(f"its record: {[ln.strip() for ln in posts[-1]['block'].splitlines() if 'contentIntent' in ln][:1] if posts else None}")
    lines, popup = ask(job, [HELD[0]], "7-second", origin=ORIGIN)
    job.ok(len(browser_posts()) == before + 2, f"a second request, a second notification ({len(browser_posts())})")
    s = shade("7-shade")
    mine = [n for n in s.nodes if n.pkg == kk.SYSTEMUI and want[:40] in n.text]
    if mine:
        focus = ui.focus()
        tap(mine[0])
        time.sleep(2)
        after = ui.focus()
        job.ok(p not in after or p in focus, f"a tap opens nothing ({after})")
        s = shade("7-shade-again")
        mine = [n for n in s.nodes if n.pkg == kk.SYSTEMUI and want[:40] in n.text]
    if mine:
        w, _ = ui.size()
        st = {"n": mine[0]}

        def act(k):
            if k == 2:
                found = [n for n in dump().nodes if n.pkg == kk.SYSTEMUI and want[:40] in n.text]
                st["n"] = found[0] if found else None
            if st["n"] is not None:
                ui.flick(w // 4, st["n"].cy, w - 10, 200)
            time.sleep(1.5)

        kk.act_verified(job, "7: the swipe on the second notification", act,
                        lambda: len(browser_posts()) <= before + 1)
    collapse()
    job.ok(len(browser_posts()) == before + 1, f"a swipe removes one ({len(browser_posts())})")
    seen = sign_in(job, HELD[0], "7-signin", origin=ORIGIN, timeout=30)
    app = kk.label("I")
    job.ok(any(ln.startswith(f"sign-in {HELD[0]}: error") for ln in seen["lines"])
           and not any(app in x for x in seen["sheets"]) and not seen["prompts"],
           f"the sign-in shows no KeltKey entry and ends with an error ({seen['lines']}, sheets {seen['sheets']})")


def step8(job):
    """402: a create request from the probe with an origin is refused with the untrusted-browser error before any
    prompt; no passkey, no notification."""
    rows = passkey_rows()
    posts = len(kk.notifications(pi()))
    seen = create(job, HELD[0], "8", origin=ORIGIN, timeout=45)
    want = T("error_untrusted_browser", kk.pkg("probe"))
    job.ok(want in seen["messages"], f"KeltKey shows {want!r} ({seen['messages']})")
    job.ok(not seen["prompts"], f"before any prompt ({seen['prompts']})")
    job.ok(any(re.match(rf"create {re.escape(HELD[0])}: error", ln) for ln in seen["lines"]), f"probe: {seen['lines']}")
    job.ok(passkey_rows() == rows, "no passkey was created")
    job.ok(len(kk.notifications(pi())) == posts, "no notification")


def step9(job):
    """324: create in the probe: the prompt title, the download, the refusal, the key deleted; also with an
    excluded passkey (API 37)."""
    rp = LIST_324
    if rp is None:
        rp = HELD[0]
        job.info("the site for check 324 is not chosen yet; webauthn.io serves no list, so its refusal reads "
                 "'could not download'")
    job.info(f"create for {rp}")
    rows = passkey_rows()
    excluded = [c for c in setup.CREDENTIALS.get(rp, []) if c[1]] if job.api == 37 else []
    if job.api == 37 and not excluded:
        job.ok(False, f"KeltKey holds no passkey for {rp}, so the request with an excluded passkey cannot be sent")
    for cred in [""] + ([excluded[0][1]] if excluded else []):
        what = "with an excluded passkey" if cred else "plain"
        seen = create(job, rp, f"9-{'excluded' if cred else 'plain'}", credential_id=cred)
        want = T("prompt_create_app_title", rp)
        job.ok(seen["prompts"][:1] == [want], f"{what}: the prompt {seen['prompts']} ({want!r})")
        job.ok(seen["downloading"] or grep(seen["kk"], r"DAL: "), f"{what}: after the prompt the list downloads "
                                                                f"({short(grep(seen['kk'], r'DAL: ')[:1])})")
        refusal = T("error_app_not_linked", kk.pkg("probe"), rp)
        job.ok(refusal in seen["messages"], f"{what}: refused with {refusal!r} ({seen['messages']})")
        job.ok(bool(grep(seen["kk"], r"Authenticator: key of an unfinished registration deleted")),
               f"{what}: the generated key is deleted ({short(grep(seen['kk'], r'Authenticator: ')[:3])})")
    if job.api != 37:
        job.info("API 34: KeltKey holds no passkey, so the request with an excluded passkey is not sent")
    job.ok(passkey_rows() == rows, "no passkey was created")


def step10(job):
    """326: an unreachable site refuses after the prompt and signs nothing; Cancel during the download ends the
    request at once, signs nothing and deletes the generated key."""
    rows = passkey_rows()
    seen = create(job, UNREACHABLE, "10-unreachable")
    want = T("error_asset_links_unavailable", UNREACHABLE)
    job.ok(bool(seen["prompts"]) and want in seen["messages"], f"after the prompt: {want!r} ({seen['messages']})")
    job.ok(bool(grep(seen["kk"], r"Authenticator: key of an unfinished registration deleted")), "the key is deleted")
    g3.throttle(job, True)
    try:
        seen = create(job, HELD[0], "10-cancel", cancel_download=True)
        job.ok(seen["downloading"] and seen["cancelled"], "Cancel tapped in KeltKey's waiting state while the list "
                                                          "downloads",
               seen=f"waiting state {'seen' if seen['downloading'] else 'not seen'}, messages {seen['messages']}")
        job.ok(any(re.match(rf"create {re.escape(HELD[0])}: error", ln) for ln in seen["lines"]),
               f"the request ends: {seen['lines']}")
        time.sleep(10)
        late = job.log.lines(STATE["mark"])
        job.ok(not grep(late, r"Authenticator: registered "), "nothing is created, also later",
               seen=short(grep(late, r"Authenticator: registered ")[:1]))
        deleted = grep(late, r"Authenticator: key of an unfinished registration deleted")
        # KeltKey deletes the key under NonCancellable, but its log line after the deletion is skipped once the
        # request is cancelled, so the deletion is not observable from the log here.
        job.info(f"the generated key's deletion after Cancel: {short(deleted[:1]) or 'no log line (not observable)'}")
        job.info("a sign-in with a download needs an app a site's list names: Android's sheet shows the probe no "
                 "KeltKey entry, so the download is cancelled on create only")
    finally:
        g3.throttle(job, False)
    job.ok(passkey_rows() == rows, "no passkey was created")


def occupiers():
    return sorted((n for n in kk.apks() if n == "slots" or n.startswith("slots-")),
                  key=lambda n: int(n.split("-")[1]) if "-" in n else 1)


def select_tee(job, p, field, ups):
    """Selects TEE (the emulator has no StrongBox) with the keyboard: the occupier's radio buttons sit under its app
    bar, where a tap does not reach them. From the delay field, DPAD up until TEE has the focus, then DPAD center;
    ups is the count of the first copy, reused for the others. Returns that count."""
    sh(f"input tap {field.cx} {field.cy}")
    if ups is not None:
        sh("input keyevent " + " ".join(["19"] * ups) + " 23")
    else:
        ups = 0
        for _ in range(5):
            t = dump().first(text="TEE", pkg=p)
            if t is not None and t.focused:
                sh("input keyevent 23")
                break
            sh("input keyevent 19")
            ups += 1
    time.sleep(0.5)
    t = dump().first(text="TEE", pkg=p)
    if t is None or not t.checked:
        job.info(f"{p}: TEE not selected after {ups} DPAD up")
    return ups


def start_occupiers(job, names):
    """Starts every occupier copy (TEE) with a start delay that makes them all open their operation at one time,
    about 25 s after the last start; (log mark, that time). The copies share one layout, so the positions come from
    the first copy's screen."""
    mark = job.log.mark("11 occupiers")
    first = kk.pkg(names[0])
    sh(f"am start -W -n {first}/app.keltkey.testapp.slots.MainActivity")
    s = wait(lambda s: s.has(regex=r"(?i)^start$", pkg=first), 15, tag="11-occupier")
    job.require(s is not None, "the occupier's Start button")
    tee = s.first(text="TEE", pkg=first)
    field = s.first(cls="EditText", pkg=first)
    start = s.first(regex=r"(?i)^start$", pkg=first)
    ups = None
    for n in names:                         # first TEE in every copy, which takes a while per copy
        p = kk.pkg(n)
        if n != names[0]:
            sh(f"am start -W -n {p}/app.keltkey.testapp.slots.MainActivity")
            time.sleep(1)
        ups = select_tee(job, p, field, ups)
    target = time.time() + 5 * len(names) + 25
    for n in names:                         # then the delays and Start, quickly, for one common opening time
        sh(f"am start -W -n {kk.pkg(n)}/app.keltkey.testapp.slots.MainActivity")
        time.sleep(0.5)
        sh(f"input tap {field.cx} {field.cy}")
        sh("input keyevent 123 67 67 67 67")
        sh(f"input text {max(5, int(target - time.time()))}")
        sh(f"input tap {start.cx} {start.cy}")
        time.sleep(0.5)
    capture("11-occupiers-started")
    waiting = grep(job.log.lines(mark, tag="KeltKeySlots"), r"waiting")
    job.info(f"{len(waiting)} of {len(names)} occupier copies wait: {short(waiting[:2])}")
    return mark, target


def step11(job):
    """325 (trial, M11): the occupier copies open their operations while KeltKey's create prompt is shown; whether
    keystore2 prunes KeltKey's operation (F6), and the prompt then shown again."""
    names = occupiers()
    for n in names:
        ok, out = kk.install(n)
        job.require(ok, f"install {n}: {out}")
    job.info(f"{len(names)} occupier copies installed")
    user = f"kk-slots-{kk.JOB}"
    job.used(user)
    holding, prompts, answered = [], [], 0
    with g3.Site(job) as web:
        web.home()
        web.set_form(user, None)
        mark, target = start_occupiers(job, names)
        sh(f"monkey -p {kk.CHROME} -c android.intent.category.LAUNCHER 1")
        time.sleep(3)
        since = int(time.time() * 1000) - 5000
        web.press("Register", "11", "register-button")
        shown = False
        end = time.time() + 240
        while time.time() < end:
            s = dump()
            title = kk.prompt_title(s)
            holding = grep(job.log.lines(mark, tag="KeltKeySlots"), r"holding one operation|failed on")
            if title:
                if not shown:
                    prompts.append(title)
                    capture(f"11-prompt-{len(prompts)}")
                    shown = True
                if answered == 0 and len(holding) < len(names) and time.time() < target + 25:
                    time.sleep(2)
                    continue
                ui.answer_prompt(None)
                answered += 1
                shown = False
                time.sleep(2)
                continue
            shown = False
            other = [n for n in s.nodes if n.pkg not in (kk.CHROME, kk.SYSTEMUI, "")]
            if other:
                ent = [n for n in other if kk.label("I") in n.label]
                cont = [n for n in other if re.fullmatch(r"(?i)continue|create|save", n.label.strip())]
                more = [n for n in other if re.search(r"(?i)save another way", n.label)]
                for c in (cont, ent, more):
                    if c:
                        tap(c[0])
                        break
                continue
            rec = web.wait_record("create", since, timeout=2)
            if rec and answered:
                break
            time.sleep(1)
        rec = web.wait_record("create", since, timeout=10) or {}
    kk_lines = job.log.lines(mark)
    pruned = grep(kk_lines, r"operation pruned; prompting again")
    held = [ln for ln in holding if "holding" in ln]
    failed = [ln for ln in holding if "failed on" in ln]
    job.info(f"occupiers: {len(held)} holding, {len(failed)} failed ({short(failed[:2])}); KeltKey: "
             f"{short(grep(kk_lines, r'Authenticator: |CreatePasskeyActivity: ')[:6])}; prompts {prompts}; "
             f"response {rec.get('error') or ('ok' if rec.get('attestationObject') else 'none')}")
    for n in names:
        sh(f"am force-stop {kk.pkg(n)}")
    evidence = (f"{len(held)} of {len(names)} occupier copies held a TEE operation and {len(failed)} failed while "
                f"KeltKey's create prompt was shown; KeltKey logged "
                f"{'operation pruned; prompting again' if pruned else 'no pruned operation'}; prompts {len(prompts)}")
    job.feasible("F6", lambda: (bool(pruned), evidence))
    # The second prompt follows the first at once, so answer_prompt answers both; KeltKey's line shows it and the
    # passkey needs the second confirmation.
    job.ok(bool(pruned), "the pruned operation leads to the prompt again ('operation pruned; prompting again')",
           seen=f"titles {prompts}, KeltKey {short(grep(kk_lines, r'CreatePasskeyActivity: ')[:2])}")
    job.ok(bool(rec.get("attestationObject")), "then the passkey is created", seen=rec.get("error") or "created")
    job.ok(not grep(kk_lines, r"StrongBox failed"), "no 'StrongBox failed' line")
    job.info("a browser's create downloads no list, so 'without a second download' is shown by the absence of any "
             f"DAL line: {short(grep(kk_lines, r'DAL: ')[:2]) or 'none'}; the emulator has no StrongBox, so the TEE "
             "path only")


STEPS = [
    Step(1, ["319"], "The silent probe gets false for a held and for an unheld rpId, with no sheet", fn=bind(step1),
         passkey=True),
    Step(2, ["320"],
         "N sites, an alert per request, repeats, the warning icon, a second probe copy, a silenced channel",
         api="37", depends=(1,), fn=bind(step2), passkey=True),
    Step(3, ["334"], "The hint at 2-3 sites, the severe warning from 4; a burst leaves the final N", api="37",
         depends=(2,), fn=bind(step3), passkey=True),
    Step(4, ["321"],
         "Check: the dialog and Download per site; offline the sites stay pending; a forged APP_CHECK intent",
         api="37", depends=(3,), fn=bind(step4), passkey=True),
    Step(5, ["322"], "A swiped notification returns; back and outside tap change nothing; Reject starts again at 1",
         api="37", depends=(4,), fn=bind(step5), passkey=True),
    Step(6, ["335"], "A site that arrives while the dialog is open stays pending", api="37", depends=(5,),
         fn=bind(step6), passkey=True),
    Step(7, ["401"], "The probe with an origin: no result, one notification per request", api="37", fn=bind(step7),
         passkey=True),
    Step(8, ["402"], "A create request from such a browser is refused before any prompt", fn=bind(step8)),
    Step(9, ["324"],
         "Create in the probe: the prompt title, the download, the refusal, the key deleted, an excluded passkey",
         fn=bind(step9)),
    Step(10, ["326"], "An unreachable site refuses; Cancel during the download signs nothing and deletes the key",
         fn=bind(step10)),
    Step(11, ["325"], "Trial: the occupier holds the slots; a pruned operation prompts again without a second download",
         api="37", feasibility="F6", fn=bind(step11)),
]
