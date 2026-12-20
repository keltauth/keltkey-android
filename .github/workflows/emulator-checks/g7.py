"""G7 — Clock: the steps of emulator-checks design §3, in order.

Setup: Ready without its webauthn.io passkey, and on API 37 a passkey for example.com in the trash (design M28: made
as G4's further sites' passkeys are, on example.com/robots.txt with the harness's own create call). The clock is set
through the Settings app's Date & time page with automatic time off (F2): its Date dialog (the calendar) and its Time
dialog (in text input mode, 24-hour format).

Step 1 moves the clock towards the end of the setup's ghost's 30 days. Step 2 sets the clock back to the real time,
makes two more example.com passkeys the same way, moves them to the trash one and two days later, and then lets each
of the three ghosts expire at one of the purge's three moments: the return to the app, the minute tick in the
foreground and a sign-in request (the probe's, which needs no site). Step 3 restarts the app on a later day.
"""

import calendar
import re
import time

import g3
import g6
import kk
import ui
from kk import EN, EN_RAW, norm
from steps import SiteUnavailable, Step
from ui import capture, dump, key, sh, tap, wait

import setup

SETUP = {**{k: v for k, v in setup.READY.items() if k != "passkeys"}, "local": 1, "trash": 1}

SETTINGS = "com.android.settings"
DAY = 86400
GRACE = 30 * DAY
PLURALS = kk.plurals("values")
MONTHS = list(calendar.month_name)
STATE = {}


def pi():
    return kk.pkg("I")


def T(name, *args):
    return norm(kk.fmt(EN_RAW[name], *args) if args else EN[name])


def hours(n):
    return norm(kk.fmt(PLURALS["countdown_hours"]["one" if n == 1 else "other"], n))


def days(n):
    return norm(kk.fmt(PLURALS["countdown_days"]["one" if n == 1 else "other"], n))


# ---------------------------------------------------------------- the device clock

def device_now():
    return int(sh("date +%s").strip() or "0")


def tz_offset():
    """The device's offset from UTC in seconds (date +%z)."""
    m = re.match(r"([+-])(\d\d)(\d\d)", sh("date +%z").strip())
    if not m:
        return 0
    s = int(m.group(2)) * 3600 + int(m.group(3)) * 60
    return -s if m.group(1) == "-" else s


def stamp(t):
    return time.strftime("%Y-%m-%d %H:%M:%S", time.gmtime(t + tz_offset()))


LOGTIME = re.compile(r"^(\d\d)-(\d\d) (\d\d):(\d\d):(\d\d)\.(\d{3})")


def log_epoch(line, ref):
    """The epoch of a logcat line (device local time without a year), the one closest to ref."""
    m = LOGTIME.match(line)
    if not m:
        return None
    mo, d, hh, mm, ss, ms = (int(x) for x in m.groups())
    off = tz_offset()
    year = time.gmtime(ref + off).tm_year
    best = None
    for y in (year - 1, year, year + 1):
        try:
            t = calendar.timegm((y, mo, d, hh, mm, ss, 0, 0, 0)) - off + ms / 1000
        except ValueError:
            continue
        if best is None or abs(t - ref) < abs(best - ref):
            best = t
    return best


def i_lines(job, since=None):
    return [ln for _, ln in kk.app_lines(job.log, kk.uid_names(pi()), since)]


def trash_moves(job, since=None):
    """[(id8, epoch)] of I's lines "Trash: ‹id8› moved to the trash", in order."""
    out = []
    for ln in i_lines(job, since):
        m = re.search(r"Trash: (\S{8}) moved to the trash", ln)
        if m:
            out.append((m.group(1), log_epoch(ln, time.time())))
    return out


def purged(job, since):
    """The id8s of I's lines "Trash: purged ‹id8›, …" since the mark, with each line's epoch."""
    out = []
    for ln in i_lines(job, since):
        m = re.search(r"Trash: purged (.*)$", ln)
        if m:
            out += [(i.strip(), log_epoch(ln, device_now())) for i in m.group(1).split(",")]
    return out


def labelled(s, regex):
    return [n for n in s.nodes if re.search(regex, n.label or "")]


def date_item(s):
    """The Date & time page's Date preference (its title), not the switch of automatic time."""
    c = [n for n in s.nodes if n.pkg == SETTINGS and re.fullmatch(r"(?i)(set )?date", n.text.strip())]
    return c[0] if c else None


def time_item(s):
    c = [n for n in s.nodes if n.pkg == SETTINGS and re.fullmatch(r"(?i)(set )?time", n.text.strip())]
    return c[0] if c else None


def enabled_row(s, n):
    """Whether the preference row around title n is enabled."""
    rows = [x for x in s.nodes if x.pkg == SETTINGS and x.clickable and x.x1 <= n.cx <= x.x2 and x.y1 <= n.cy <= x.y2]
    return (min(rows, key=g3.area) if rows else n).enabled


def shown_month(s):
    """(year, month) of the calendar the date dialog shows, from its day cells' descriptions ("12 December 2026")."""
    w, _ = ui.size()
    found = {}
    for n in s.nodes:
        m = re.fullmatch(r"0?(\d{1,2}) ([A-Z][a-z]+) (\d{4})", n.desc.strip())
        if m and m.group(2) in MONTHS and 0 <= n.cx <= w:
            k = (int(m.group(3)), MONTHS.index(m.group(2)))
            found[k] = found.get(k, 0) + 1
    return max(found, key=found.get) if found else None


def day_cell(s, y, mo, d):
    w, _ = ui.size()
    want = re.compile(rf"^0?{d} {MONTHS[mo]} {y}$")
    c = [n for n in s.nodes if want.match(n.desc.strip()) and 0 <= n.cx <= w]
    if c:
        return c[0]
    c = [n for n in s.nodes if n.text.strip() == str(d) and 0 <= n.cx <= w and n.pkg in ("android", SETTINGS)]
    return c[0] if c else None


def ok_button(s):
    return s.first(rid="android:id/button1") or s.first(regex=r"(?i)^ok$")


def set_field(n, value):
    tap(n)
    key(123)                                # to the end of the field
    for _ in range(4):
        key(67)
    ui.type_text(value)


def set_clock_once(job, t, tag):
    """Sets the device's clock to epoch t (to the minute) through the Settings app: automatic time off, the Date
    dialog's calendar, the Time dialog in text input mode. Returns (ok, evidence)."""
    sh("settings put global auto_time 0")
    sh("settings put system time_12_24 24")
    lt = time.gmtime(t + tz_offset())
    want = f"{lt.tm_year}-{lt.tm_mon:02d}-{lt.tm_mday:02d} {lt.tm_hour:02d}:{lt.tm_min:02d}"
    sh("am start -W -a android.settings.DATE_SETTINGS")
    s = wait(lambda s: date_item(s) is not None, 15, tag=f"{tag}-date-time")
    if s is None:
        return False, f"the Date & time page shows no Date item ({dump().texts()[:10]})"
    item = date_item(s)
    if not enabled_row(s, item):
        auto = [n for n in s.nodes if n.pkg == SETTINGS and re.search(r"(?i)automatic", n.text)]
        if auto:
            tap(auto[0])
            time.sleep(1)
        s = dump()
        item = date_item(s)
        if item is None or not enabled_row(s, item):
            return False, "the Date item stays disabled with automatic time off"
    # The date.
    tap(item)
    s = wait(lambda s: shown_month(s) is not None or s.first(rid="android:id/next") is not None, 10,
             tag=f"{tag}-date-dialog")
    if s is None:
        return False, "the Date dialog did not open"
    cur = shown_month(s) or kk.device_date()[:2]
    steps = (lt.tm_year - cur[0]) * 12 + (lt.tm_mon - cur[1])
    for _ in range(abs(steps)):
        b = s.first(rid="android:id/next" if steps > 0 else "android:id/prev") or \
            s.first(desc="Next month" if steps > 0 else "Previous month")
        if b is None:
            return False, f"no {'next' if steps > 0 else 'previous'} month button in the Date dialog"
        tap(b)
        time.sleep(0.8)
        s = dump()
    cell = day_cell(s, lt.tm_year, lt.tm_mon, lt.tm_mday)
    if cell is None:
        capture(f"{tag}-no-day")
        return False, f"no cell for {want[:10]} in the Date dialog (shows {shown_month(s)})"
    tap(cell)
    capture(f"{tag}-date-chosen")
    b = ok_button(dump())
    if b is None:
        return False, "no OK in the Date dialog"
    tap(b)
    time.sleep(1.5)
    # The time.
    s = dump()
    item = time_item(s)
    if item is None:
        return False, "no Time item on the Date & time page"
    tap(item)
    s = wait(lambda s: ok_button(s) is not None, 10, tag=f"{tag}-time-dialog")
    if s is None:
        return False, "the Time dialog did not open"
    if s.first(rid="android:id/input_hour") is None:
        toggle = s.first(rid="android:id/toggle_mode") or (labelled(s, r"(?i)text input") or [None])[0]
        if toggle is None:
            return False, "no text input mode in the Time dialog"
        tap(toggle)
        s = wait(lambda s: s.first(rid="android:id/input_hour") is not None, 6) or dump()
    hour, minute = s.first(rid="android:id/input_hour"), s.first(rid="android:id/input_minute")
    if hour is None or minute is None:
        return False, "no hour and minute fields in the Time dialog"
    set_field(hour, f"{lt.tm_hour:02d}")
    s = dump()
    set_field(s.first(rid="android:id/input_minute") or minute, f"{lt.tm_min:02d}")
    kk.hide_ime() if not ok_button(dump()) else None
    capture(f"{tag}-time-chosen")
    b = ok_button(dump())
    if b is None:
        return False, "no OK in the Time dialog"
    tap(b)
    time.sleep(2)
    capture(f"{tag}-set")
    now = device_now()
    key(3)
    seen = stamp(now)
    ok = abs(now - t) <= 120
    return ok, f"set to {want} through the Settings app; the device's clock reads {seen}"


def set_clock(job, t, tag):
    """set_clock_once, tried twice; its first result is feasibility point F2 (design §5). A later failure fails the
    step."""
    for attempt in (1, 2):
        ok, evidence = set_clock_once(job, t, f"{tag}-{attempt}")
        job.info(f"clock: {evidence}")
        if ok:
            break
        key(4)
        key(3)
    if "F2" not in job.feasibility:
        job.feasible("F2", lambda: (ok, evidence))
    job.require(ok, f"the clock set to {stamp(t)} through the Settings app", seen=evidence)
    return device_now()


# ---------------------------------------------------------------- the app

def back_to_app(tag):
    """Brings I back to the front without a new start (a return to the app); the start view or the detail screen it
    left."""
    kk.launcher_start(pi())
    s = dump()
    if kk.notice_shown(s, pi()):
        s = kk.to_main(pi(), tag)
    return capture(tag)


def ghost_user(job):
    """The account name of the setup's passkey, which the setup moved to the trash."""
    names = [u for u, _ in setup.CREDENTIALS.get(setup.LOCAL, [])]
    job.require(bool(names), "the setup's passkey")
    return names[-1]


def card(job, name, tag, fresh=True):
    """The ghost's card (detail screen): (screen, Scheduled deletion's value)."""
    s = g3.open_detail(name, tag, fresh)
    job.require(s is not None, f"{tag}: the card of {name}")
    return s, g3.value(s, "label_scheduled_deletion")


def mark_of(s, name):
    """The ghost row's mark (ghost_row_a11y) of name in the list, or None."""
    r = g3.row(s, name)
    m = g3.ghost_marks(s, r) if r is not None else []
    return norm(m[0].desc) if m else None


# ---------------------------------------------------------------- steps

def step1(job):
    """60: near the end of the 30 days the card reads in 4 hours, then in less than an hour, updated by the minute
    tick in the foreground."""
    STATE["job"] = job
    name = ghost_user(job)
    moves = trash_moves(job)
    job.require(bool(moves), "the setup's 'Trash: … moved to the trash' line")
    a8, deleted = moves[0]
    STATE["a"] = (name, a8, deleted)
    job.info(f"the setup's ghost {name} ({a8}) moved to the trash at {stamp(deleted)}")
    set_clock(job, deleted + GRACE - 4 * 3600 - 30 * 60, "1-4h")
    s, v = card(job, name, "1-4h")
    job.ok(v == hours(4), f"4.5 hours before the end the card reads Scheduled deletion {hours(4)!r}", seen=v)
    key(4)
    s = capture("1-4h-list")
    m = mark_of(s, name)
    job.ok(m is not None and hours(4) in m, f"the ghost row reads {T('ghost_row_a11y', hours(4))!r}", seen=m)
    # Just over an hour before the end: in 1 hour, then the foreground tick shows in less than an hour.
    set_clock(job, deleted + GRACE - 3600 - 90, "1-1h")
    s, v = card(job, name, "1-1h")
    job.ok(v == hours(1), f"just over an hour before the end the card reads {hours(1)!r}", seen=v)
    cross = deleted + GRACE - 3600
    seen, at = [], None
    end = time.time() + max(60, cross - device_now()) + 150
    while time.time() < end:
        s = dump()
        v = g3.value(s, "label_scheduled_deletion")
        now = device_now()
        if not seen or seen[-1][1] != v:
            seen.append((stamp(now), v))
        if v == EN["countdown_under_an_hour"]:
            at = now
            capture("1-under-an-hour")
            break
        time.sleep(4)
    job.info(f"the card's value over time: {seen}")
    job.ok(at is not None, f"in the foreground the card turns to {EN['countdown_under_an_hour']!r}", seen=seen)
    if at is not None:
        job.ok(at - cross <= 75, f"within about a minute of the hour's end ({at - cross:.0f} s after it)")
    key(4)


def ghost_gone(job, name, tag):
    """Whether name has no row in the list, the trash expanded: (gone, screen, trash count)."""
    g3.expand_trash_if(name)
    s, r = g3.find_row(name)
    s, h, n = g3.header_now()
    capture(tag)
    return r is None, s, n


def step2(job):
    """59: 31 days forward, a ghost is deleted for good at the return to the app, within about a minute in the
    foreground, and on a sign-in request, with no prompt."""
    STATE["job"] = job
    p = pi()
    a_name, a8, a_at = STATE.get("a") or (ghost_user(job), *trash_moves(job)[0])
    # The real time back, so Chrome's certificate checks hold for example.com.
    set_clock(job, time.time() + 30, "2-real")
    names = {}
    for k in ("b", "c"):
        try:
            names[k] = setup.isolated(job, setup.LOCAL, f"kk-g7{k}-{kk.JOB}", f"2-create-{k}")
        except setup.SetupFailed as e:
            if str(e).startswith("site unavailable"):
                raise SiteUnavailable(str(e)) from None
            job.require(False, f"the passkey {k} for {setup.LOCAL}", seen=str(e))
    moved = {}
    for k, offset in (("b", DAY), ("c", 2 * DAY)):
        set_clock(job, time.time() + offset, f"2-trash-{k}")
        mark = job.log.mark(f"G7 2 trash {k}")
        g3.to_list(f"2-trash-{k}")
        g3.to_trash(job, names[k], f"2-trash-{k}-swiped")
        mv = trash_moves(job, mark)
        job.require(bool(mv), f"{k} moved to the trash ('Trash: … moved to the trash')")
        moved[k] = mv[-1]
        job.info(f"{k} = {names[k]} ({mv[-1][0]}) moved to the trash at {stamp(mv[-1][1])}")
        key(3)
    b8, b_at = moved["b"]
    c8, c_at = moved["c"]
    # (1) At the return to the app: a expired, b and c not yet.
    set_clock(job, a_at + GRACE + 10 * 60, "2-return")
    mark = job.log.mark("G7 2 return")
    back_to_app("2-return")
    kk.to_main(p, "2-return-main")
    g3.nav("nav_passkeys")
    time.sleep(2)
    gone, s, n = ghost_gone(job, a_name, "2-return-list")
    lines = purged(job, mark)
    job.ok(gone and n == 2, f"at the return to the app the expired ghost {a8} is gone; the trash holds b and c",
           seen=f"gone {gone}, trash {n}")
    job.ok(any(i == a8 for i, _ in lines), f"I logs 'Trash: purged {a8}'", seen=lines)
    job.ok(not any(i in (b8, c8) for i, _ in lines), "b and c are kept", seen=lines)
    key(3)
    # (2) In the foreground: b expires while the list is shown; the minute tick purges it.
    set_clock(job, b_at + GRACE - 90, "2-foreground")
    mark = job.log.mark("G7 2 foreground")
    back_to_app("2-foreground")
    kk.to_main(p, "2-foreground-main")
    g3.nav("nav_passkeys")
    time.sleep(1)
    g3.expand_trash_if(names["b"])
    s, r = g3.find_row(names["b"], "2-foreground-before")
    expiry = b_at + GRACE
    job.ok(r is not None or device_now() >= expiry, "before its end b is still listed in the trash")
    at = None
    end = time.time() + max(30, expiry - device_now()) + 150
    while time.time() < end:
        s = dump()
        if g3.row(s, names["b"]) is None and kk.main_shown(s, p):
            at = device_now()
            capture("2-foreground-gone")
            break
        time.sleep(4)
    lines = purged(job, mark)
    job.ok(at is not None, "in the foreground b disappears from the list", seen=f"waited until {stamp(device_now())}")
    if at is not None:
        job.ok(at - expiry <= 75, f"within about a minute of its end ({at - expiry:.0f} s after it)")
    job.ok(any(i == b8 for i, _ in lines), f"I logs 'Trash: purged {b8}'", seen=lines)
    # (3) On a sign-in request: c expired while I is stopped; the probe's request purges it, with no prompt.
    key(3)
    sh(f"am force-stop {p}")
    set_clock(job, c_at + GRACE + 10 * 60, "2-sign-in")
    sh(f"am force-stop {p}")
    mark = job.log.mark("G7 2 sign-in")
    kk.probe_ask(job, kk.pkg("probe-1"), p, [setup.LOCAL], tag="2-sign-in")
    prompt = kk.prompt_title(dump())
    time.sleep(3)
    lines = purged(job, mark)
    job.ok(any(i == c8 for i, _ in lines), f"a sign-in request (the probe's) purges {c8}: 'Trash: purged {c8}'",
           seen=lines)
    job.ok(prompt is None, "no prompt", seen=prompt)
    key(3)
    sh(f"am force-stop {kk.pkg('probe-1')}")
    g3.to_list("2-sign-in-list")
    s, h, n = g3.header_now()
    job.ok(h is None and g3.find_row(names["c"])[1] is None, "the app then shows no trash", seen=h.text if h else None)


def step3(job):
    """81: the confirmation date stays the acceptance day after a restart on a later day."""
    p = pi()
    acc = [ln for ln in i_lines(job) if "MainActivity: welcome accepted" in ln]
    job.require(bool(acc), "the setup's 'MainActivity: welcome accepted' line")
    at = log_epoch(acc[0], time.time())
    lt = time.gmtime(at + tz_offset())
    accepted = (lt.tm_year, lt.tm_mon, lt.tm_mday)
    job.info(f"accepted at {stamp(at)}")
    if kk.device_date() == accepted:
        set_clock(job, time.time() + 2 * DAY, "3-later")
    today = kk.device_date()
    job.ok(today != accepted, f"the device's date {today} is a later day than the acceptance {accepted}")
    kk.start(p)
    s = kk.to_main(p, "3-start")
    job.require(kk.main_shown(s, p), "I's start view after the restart")
    s = g6.open_info(job, "3")
    s, head = ui.scroll_to(text=EN["warning_heading"], pkg=p)
    job.require(head is not None, "the Warning section")
    tap(head)
    time.sleep(1)
    s, n = ui.scroll_to(regex="^" + re.escape(T("welcome_confirmed_on", "")[:10]), pkg=p)
    capture("3-warning")
    y, m, d = accepted
    date = f"{calendar.month_abbr[m]} {d}, {y}"
    want = kk.fmt(EN_RAW["welcome_confirmed_on"], date)
    job.ok(n is not None and norm(n.label).startswith(norm(want)), f"the Info page reads {want!r}",
           seen=n.label[:80] if n else None)


STEPS = [
    Step(1, ["60"], "Near the end of the 30 days the card reads in 4 hours, then in less than an hour",
         api="37", feasibility="F2", fn=step1),
    Step(2, ["59"], "31 days forward, the passkey in the trash is purged: at return, in the foreground, on a sign-in",
         api="37", feasibility="F2", fn=step2),
    Step(3, ["81"], "The confirmation date stays the acceptance day after a restart on a later day", feasibility="F2",
         fn=step3),
]
