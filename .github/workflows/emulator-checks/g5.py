"""G5 — TOTP codes: the steps of emulator-checks design §3, in order.

Setup: Ready. Pictures are generated here (qr.py), pushed to the emulator and indexed by the media store; the back
camera shows a picture file (boot.sh, F4); links and shares are sent with `am start`; codes are compared with
oathtool. The camera permission is granted at the start, so "+" opens the scanner without a dialog until step 6
asks for it afresh.

Parts (emulator-checks-split M5, M6; plan.PARTS): G5a runs steps 1-5 after the setup; G5b steps 6-12, G5c steps
13-16, G5d steps 17-20 and G5e steps 21-25, each after PART_SETUP made step 1's device state (the camera granted
and showing no code, no picture of the group). G5d also gets step 1's typed codes G5SHA1, G5SHA256 and G5SHA512 and one code of each
origin step 17 reads (camera, gallery, shared image, link, imported link), made as steps 6, 9, 10 and 11 make them;
the imported export holds further codes, so the list holds 20 codes, as by step 17 of a whole run.
"""

import hashlib
import os
import re
import struct
import subprocess
import threading
import time
import traceback
import urllib.parse

import g3
import kk
import qr
import setup
import ui
from kk import AR, EN, EN_RAW, norm
from steps import NotFeasible, SetupFailed, SiteUnavailable, Step
from ui import capture, dump, key, sh, tap, wait

SETUP = setup.READY

PLURALS = kk.plurals("values")
PERMS = re.compile(r"permissioncontroller")
PICKER = re.compile(r"photopicker|providers\.media|mediaprovider", re.I)
DOCUMENTS = re.compile(r"documentsui")
SETTINGS = "com.android.settings"
# The secrets of this group (base32, 32 characters, 20 bytes); none is typed by another group.
SECRET = {
    "SHA1": "OVZXK2LTMVRXEZLUONSWG4TFORZWK3TU",
    "SHA256": "MNXWIZLTNRXWG2LMMFWGC5LUNBSW4ZLD",
    "SHA512": "ONUGCNJRGJSGKZDJONRWC3DMMFWGOZLC",
    "typed": "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP",
}
STATE = {"codes": {}}
CODE_RE = re.compile("|".join("^" + re.escape(raw["code_a11y"]).replace(re.escape("%1$s"), "([0-9 ]+)") + "$"
                              for raw in (EN_RAW, kk.AR_RAW)))
# A duplicate's creation stamp: shown as 20261109T22:16:05, published to the tree as the date and time TalkBack reads.
STAMP = re.compile(r"\d{8}T\d\d:\d\d:\d\d|\b20\d\d\b.*\d{1,2}:\d\d")


def pi():
    return kk.pkg("I")


def app():
    return kk.label("I")


def T(name, *args, texts=EN):
    raw = (EN_RAW if texts is EN else kk.AR_RAW)[name]
    return norm(kk.fmt(raw, *args) if args else texts[name])


def P(name, n, *args):
    forms = PLURALS[name]
    return norm(kk.fmt(forms["one" if n == 1 and "one" in forms else "other"], *(args or (n,))))


def progress(s, name, *args):
    """Whether a text starts with the filled-in resource name (the result card adds a second line)."""
    return s.has(regex="^" + re.escape(T(name, *args)), pkg=pi())


def tap_import(s, n):
    """Taps Import n codes, scrolled into view."""
    label = P("import_confirm_button", n, n)
    s, b = ui.scroll_to(text=label, pkg=pi())
    if b is not None:
        tap(b)
    return b is not None


def pat(name):
    return "^" + g3.pattern(EN_RAW[name])


def lines_since(job, mark):
    return kk.tagged(kk.app_lines(job.log, kk.uid_names(pi()), mark))


def wait_lines(job, mark, regex, timeout=10):
    """KeltKey's log lines since mark, as soon as one matches regex (at most timeout seconds)."""
    end = time.time() + timeout
    lines = []
    while time.time() < end:
        lines = lines_since(job, mark)
        if grep(lines, regex):
            break
    return lines


def short(lines, n=4):
    return [ln.split("KeltKey", 1)[-1].lstrip(" :")[:150] for ln in lines][:n]


def grep(lines, regex):
    return [ln for ln in lines if re.search(regex, ln)]


def unique(base):
    """An issuer or account name unique to this job (webauthn.io never sees it; check 252 does)."""
    return f"{base}{kk.JOB[-6:]}"


# ---------------------------------------------------------------- codes

def device_time():
    return int(sh("date +%s").strip() or time.time())


def oathtool(secret, t, alg="SHA1", digits=6, period=30):
    r = subprocess.run(["oathtool", f"--totp={alg}", "-b", f"--now=@{int(t)}", "-d", str(digits), "-s", f"{period}s",
                        secret.upper().replace(" ", "").replace("-", "")], capture_output=True, text=True)
    return r.stdout.strip() or r.stderr.strip()


def wait_period(min_left=16):
    """Waits for the next 30 s time step when the current one has less than min_left seconds left, so a code shown
    after the next prompt (up to 6 s for the fingerprint, 2-3 s per screen dump) is read before it expires."""
    left = 30 - device_time() % 30
    if left < min_left:
        time.sleep(left + 0.5)


def matches(code, secret, alg="SHA1", digits=6, period=30, t=None):
    """Whether code is oathtool's at the time it was read or one step before (it was shown before the dump)."""
    t = t or device_time()
    want = [oathtool(secret, t - d, alg, digits, period) for d in (0, period)]
    return code in want, want


def shown_codes(s):
    """The codes shown on screen, from their TalkBack text code_a11y: [(digits, node)]."""
    out = []
    for n in s.nodes:
        m = CODE_RE.match(n.desc) if n.pkg == pi() else None
        if m:
            out.append((next(g for g in m.groups() if g).replace(" ", ""), n))
    return out


def codes_view(tag, fresh=True):
    g3.main(tag, fresh)
    g3.nav("nav_codes")
    time.sleep(1)
    return capture(tag)


def fab(s):
    return s.first(desc=EN["add_code"], pkg=pi())


def permission_dialog(s=None):
    s = s or dump()
    return [n for n in s.nodes if PERMS.search(n.pkg)]


def is_text_screen(s):
    return s.has(text=EN["text_title"], pkg=pi())


def is_camera_screen(s):
    return s.has(text=EN["camera_title"], pkg=pi())


def is_check(s):
    return s.has(text=EN["check_title"], pkg=pi())


def is_import(s):
    return s.has(text=EN["import_title"], pkg=pi())


def is_result(s):
    return s.has(text=EN["received_title"], pkg=pi())


def is_list(s):
    return kk.main_shown(s, pi()) and s.has(desc=EN["add_code"], pkg=pi())


def screen_name(s):
    for name, f in (("check screen", is_check), ("import screen", is_import), ("result screen", is_result),
                    ("text screen", is_text_screen), ("camera screen", is_camera_screen), ("Codes list", is_list)):
        if f(s):
            return name
    if permission_dialog(s):
        return "permission dialog"
    return f"other ({ui.top_package()}: {kk.texts_of(s, pi())[:4]})"


def grant_camera(job):
    out = sh(f"pm grant {pi()} android.permission.CAMERA").strip()
    job.info(f"pm grant CAMERA: {out or 'ok'}")


def fresh_camera_permission(job):
    """The camera permission as after installation: not granted and never answered."""
    p = pi()
    sh(f"pm revoke {p} android.permission.CAMERA")
    sh(f"pm clear-permission-flags {p} android.permission.CAMERA user-set user-fixed")
    state = sh(f"dumpsys package {p} | grep -E 'android.permission.CAMERA'").strip()
    job.info(f"camera permission reset: {state[:200]}")


def to_text_screen(job, tag):
    """The text screen from the Codes list's "+" (the camera screen, then Use text instead)."""
    s = codes_view(f"{tag}-codes")
    tap(fab(s))
    s = wait(lambda s: is_camera_screen(s) or is_text_screen(s) or bool(permission_dialog(s)), 10) or dump()
    if permission_dialog(s):
        job.info(f"{tag}: a permission dialog on the way to the text screen; dismissed with back")
        key(4)
        s = dump()
    if is_camera_screen(s):
        ui.tap_text(s, text=EN["use_text_instead"], pkg=pi())
        s = wait(is_text_screen, 10) or dump()
    job.require(is_text_screen(s), f"{tag}: the text screen", seen=screen_name(s))
    return s


def fields():
    """The text screen's fields: {"secret", "issuer", "user", "domain", "period"} -> node (scrolled as needed)."""
    p = pi()
    for _ in range(3):
        ui.swipe_down(0.6)
    s = dump()
    edits = sorted([n for n in s.nodes if n.pkg == p and n.cls.endswith("EditText")], key=lambda n: n.y1)
    out = dict(zip(("secret", "issuer", "user", "domain"), edits))
    return s, out


def period_field():
    p = pi()
    s, n = ui.scroll_to(text=EN["period_label"], pkg=p)
    edits = [x for x in s.nodes if x.pkg == p and x.cls.endswith("EditText")]
    if n is not None:
        near = [x for x in edits if x.y1 - ui.dp(16) <= n.cy <= x.y2 + ui.dp(4)]
        if near:
            return s, near[0]
    return s, (edits[-1] if edits else None)


def clear_field(node, n=48):
    tap(node)
    ui.press_keys(123)                                      # MOVE_END
    ui.press_keys(*([67] * n))                              # DEL
    time.sleep(0.5)


def type_field(node, value):
    clear_field(node)
    if value:
        ui.type_text(value)


def choose(label, below=None):
    """Taps a segmented button's text (the algorithm or the digit count)."""
    p = pi()
    s, n = ui.scroll_to(text=label, pkg=p)
    if below is not None:
        hits = [x for x in s.find(text=label, pkg=p) if x.cy > (s.first(text=below, pkg=p) or x).cy]
        n = hits[0] if hits else n
    if n is not None:
        tap(g3.holder(s, n) or n)
    return n is not None


def press_continue():
    s, n = ui.scroll_to(text=EN["continue_add"], pkg=pi())
    if n is not None:
        tap(g3.holder(s, n) or n)
    return n is not None


def fill(job, tag, secret, issuer, account, alg="SHA1", digits=6, period=None, domain=None):
    s, f = fields()
    job.require(len(f) == 4, f"{tag}: the four text fields", seen=len(f))
    for k, v in (("secret", secret), ("issuer", issuer), ("user", account), ("domain", domain)):
        if v is not None:
            s, f = fields()
            type_field(f[k], v)
    kk.hide_ime()
    if alg != "SHA1":
        choose(EN[f"algorithm_{alg.lower()}"])
    if digits != 6:
        choose(str(digits), below=EN["digits_label"])
    if period is not None:
        s, n = period_field()
        type_field(n, str(period))
        kk.hide_ime()


def check_screen(job, tag, timeout=30):
    """Waits for the check screen with its code (answering the prompt): (screen, code, device time) or (s, None, t)."""
    ui.answer_prompt(f"{tag}-prompt", timeout=20)
    s = wait(lambda s: is_check(s) and (bool(shown_codes(s)) or s.has(text=EN["show_new_code"], pkg=pi())), timeout,
             tag=f"{tag}-check")
    if s is not None and not shown_codes(s):
        # The code expired before the dump read it: Show new code and its prompt once more.
        job.info(f"{tag}: the code expired before it was read; Show new code")
        wait_period()
        ui.tap_text(s, text=EN["show_new_code"], pkg=pi())
        ui.answer_prompt(f"{tag}-prompt-2", timeout=20)
        s = wait(lambda s: is_check(s) and bool(shown_codes(s)), 15, tag=f"{tag}-check-2")
    t = device_time()
    if s is None:
        return dump(), None, t
    return s, shown_codes(s)[0][0], t


def after_save(job, tag, answer="skip"):
    """The Code saved dialog, if it shows: answered with Skip (or OK); returns the dialog's screen or None."""
    p = pi()
    s = wait(lambda s: s.has(text=EN["after_save_title"], pkg=p) or is_list(s), 15) or dump()
    if not s.has(text=EN["after_save_title"], pkg=p):
        return None
    d = capture(f"{tag}-saved")
    if answer == "skip":
        ui.tap_text(d, text=EN["after_save_skip"], pkg=p) or ui.tap_text(d, text=EN["picture_reminder_ok"], pkg=p)
    time.sleep(1.5)
    return d


def remember(issuer, secret, alg="SHA1", digits=6, period=30, account="", origin="typed"):
    STATE["codes"][issuer] = {"secret": secret, "alg": alg, "digits": digits, "period": period, "account": account,
                              "origin": origin}


def add_typed(job, tag, secret, issuer, account, alg="SHA1", digits=6, period=None, domain=None):
    """Types a code on the text screen and confirms it: {"code", "t", "lines", "saved", "dialog"}."""
    job.used(issuer, account, secret)
    to_text_screen(job, tag)
    fill(job, tag, secret, issuer, account, alg, digits, period, domain)
    mark = job.log.mark(f"G5 {tag}")
    wait_period()
    job.require(press_continue(), f"{tag}: Continue")
    s, code, t = check_screen(job, tag)
    out = {"code": code, "t": t, "check": s}
    if code is not None:
        ui.tap_text(s, text=EN["code_confirm"], pkg=pi())
        out["dialog"] = after_save(job, tag)
    out["lines"] = lines_since(job, mark)
    s = wait(is_list, 10) or dump()
    out["saved"] = any("TOTP: saved" in ln for ln in out["lines"])
    remember(issuer, secret, alg, digits, period or 30, account)
    return out


# ---------------------------------------------------------------- the list

def row(s, name):
    """The clickable row of name in the Codes list (not the search field holding the same text)."""
    t = [n for n in s.nodes if n.pkg == pi() and n.text == name and not n.cls.endswith("EditText")]
    if not t:
        return None
    return g3.holder(s, t[0]) or t[0]


def find_row(name, tag=None):
    """The list's row of name, scrolled into view: (screen, row or None); g3's search for passkeys, with g5.row so
    a search field holding the name is not taken for the row."""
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
                break
    # A row under the + button (or the navigation bar) is scrolled up, so taps reach the row and its "…" control.
    def plus(s):
        return s.first(desc=EN["add_code"], pkg=pi()) or s.first(desc=kk.AR["add_code"], pkg=pi())
    f = plus(s)
    for _ in range(2):
        if r is None or f is None or r.y2 < f.y1 - ui.dp(8):
            break
        ui.swipe_up(0.3)
        s = dump()
        r = row(s, name) or r
        f = plus(s)
    if tag:
        s = capture(tag)
        r = row(s, name)
    return s, r


def swipe_code(job, name, what, effect, towards_start=True, rtl=False, first=None):
    """g3.swipe_row for name's row in the Codes list (repeated once when the emulator missed the swipe)."""
    return g3.swipe_row(job, what, lambda: find_row(name), lambda s: row(s, name), effect, towards_start, rtl,
                        first=first)


def search(text):
    return g3.search(text)


def clear_search():
    return g3.clear_search()


def open_row(job, name, tag, pin=False):
    """Opens name's row (a tap and the prompt), tried twice; (screen, the shown code or None, the prompt's title)."""
    for attempt in (1, 2):
        s, code, title = open_row_once(job, name, tag if attempt == 1 else f"{tag}-again", pin)
        if code is not None or attempt == 2 or title is None and s is not None and row(s, name) is None:
            return s, code, title
        job.info(f"{tag}: no code shown after the prompt; the row tapped once more")


def open_row_once(job, name, tag, pin=False):
    s, r = find_row(name)
    if r is None:
        job.info(f"{tag}: the row of {name} not found")
        return s, None, None
    # The prompt, its answer and the dumps take up to about 20 s on the emulator; a code read later than that
    # expires (and its row closes) before the checks after it.
    wait_period(24)
    tap(r)
    title = None
    end = time.time() + 15
    while time.time() < end:
        d = dump()
        title = kk.prompt_title(d)
        if title:
            break
        time.sleep(0.5)
    ui.answer_prompt(f"{tag}-prompt", timeout=15, use_finger=not pin)
    s = wait(lambda s: bool(shown_codes(s)), 15) or capture(f"{tag}-no-code")
    codes = shown_codes(s)
    return s, (codes[0][0] if codes else None), title


def close_open_row():
    """Closes an open row with a tap on the top bar's title (a tap outside every row)."""
    s = dump()
    if not shown_codes(s):
        return
    t = [n for n in s.find(text=app(), pkg=pi()) if n.cy < ui.size()[1] * 0.15]
    if t:
        tap(t[0])
    wait(lambda s: not shown_codes(s), 6)


CODE_MARK = "^" + g3.pattern(EN_RAW["code_ghost_row_a11y"])


def ghost(s, r):
    """Whether row r carries the trash mark (code_ghost_row_a11y)."""
    return any(re.search(CODE_MARK, n.desc) for n in s.nodes if n.pkg == pi() and r.y1 <= n.cy <= r.y2)


def manage(job, name, tag):
    """The management screen of name from its row's "…" control."""
    s, r = find_row(name)
    job.require(r is not None, f"{tag}: the row of {name}")
    m = sorted([n for n in s.nodes if n.pkg == pi() and n.desc == EN["code_manage"] and
                (r.y1 - 2 <= n.cy <= r.y2 + 2 or abs(n.cy - r.cy) <= ui.dp(48))], key=lambda n: abs(n.cy - r.cy))
    if m:
        tap(m[0])
    else:
        capture(f"{tag}-no-manage")
        job.info(f"{tag}: no {EN['code_manage']!r} control in the row of {name}; a long press opens management")
        ui.long_press(r.cx, r.cy, 900)
    s = wait(lambda s: s.has(text=EN["label_origin"], pkg=pi()), 10, tag=f"{tag}-manage")
    job.require(s is not None, f"{tag}: the management screen of {name}")
    return s


def pills(s):
    """The pill labels of a management screen (their TalkBack text code_pill_a11y)."""
    rx = re.compile("^" + re.escape(EN_RAW["code_pill_a11y"]).replace(re.escape("%1$s"), "(.+)") + "$")
    return [(m.group(1), n) for n in s.nodes if n.pkg == pi() and (m := rx.match(n.desc))]


def table_value(s, label):
    lab = s.first(text=EN[label], pkg=pi())
    if lab is None:
        return None
    v = [n for n in s.nodes if n.pkg == pi() and n.text and n is not lab and abs(n.cy - lab.cy) <= ui.dp(10)
         and n.x1 >= lab.x2 - 2]
    return norm(v[0].text) if v else None


def back_to_list():
    for _ in range(4):
        s = dump()
        if is_list(s):
            return s
        key(4)
        time.sleep(1)
    return dump()


def secure_window():
    """Whether I's window has FLAG_SECURE (dumpsys window lists it among the flags)."""
    out = sh("dumpsys window windows")
    blocks = [b for b in out.split("Window #") if pi() in b.split("\n", 1)[0]]
    return any(re.search(r"\bSECURE\b", b) for b in blocks)


def black_frame():
    """Whether the screenshot is black (FLAG_SECURE blanks it)."""
    frame = ui.raw_frame()
    w, h, _ = frame
    if not w:
        return True                         # no frame at all: the secure window blocks the capture
    cols = ui.region_colours(frame, 0, h // 5, w, h * 4 // 5, step=24)
    return bool(cols) and cols[0][1] > 0.97 and max(cols[0][0]) < 16


# ---------------------------------------------------------------- pictures, links and shares

def clear_pictures(job):
    sh("rm -rf /sdcard/Pictures/kk5")
    sh("content delete --uri content://media/external/images/media --where \"_display_name LIKE 'kk5-%'\"")


def picture(job, name, data, folder="kk5"):
    """Pushes a picture into /sdcard/Pictures/‹folder›/ and indexes it; its content:// URI."""
    local = ui.path("pictures", name)
    with open(local, "wb") as f:
        f.write(data)
    sh(f"mkdir -p /sdcard/Pictures/{folder}")
    dest = f"/sdcard/Pictures/{folder}/{name}"
    ui.adb("push", local, dest, check=False)
    sh(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://{dest}")
    uri = None
    for _ in range(12):
        out = sh(f"content query --uri content://media/external/images/media --projection _id "
                 f"--where \"_display_name='{name}'\"")
        m = re.search(r"_id=(\d+)", out)
        if m:
            uri = f"content://media/external/images/media/{m.group(1)}"
            break
        time.sleep(1)
    job.info(f"picture {dest}: {uri or 'not indexed by the media store'}")
    return uri


def otpauth(issuer, account, secret, alg=None, digits=None, period=None, image=None, kind="totp"):
    label = urllib.parse.quote(f"{issuer}:{account}", safe="@:")
    q = [f"secret={secret}", f"issuer={urllib.parse.quote(issuer)}"]
    if alg:
        q.append(f"algorithm={alg}")
    if digits:
        q.append(f"digits={digits}")
    if period:
        q.append(f"period={period}")
    if image:
        q.append(f"image={urllib.parse.quote(image, safe='')}")
    if kind == "hotp":
        q.append("counter=0")
    return f"otpauth://{kind}/{label}?{'&'.join(q)}"


def send_link(job, link, tag):
    """Hands link to KeltKey as another app would (VIEW); the log mark."""
    job.used(link)
    mark = job.log.mark(f"G5 {tag}")
    wait_period()
    sh(f"am start -a android.intent.action.VIEW -d '{link}' -p {pi()}")
    time.sleep(2)
    return mark


def am_share(job, uri, tag, flags=None):
    """A SEND intent from adb's shell (which cannot grant KeltKey the picture's read permission); the log mark."""
    mark = job.log.mark(f"G5 {tag}")
    extra = f" -f {flags}" if flags else ""
    sh(f"am start -a android.intent.action.SEND -t image/png --eu android.intent.extra.STREAM '{uri}' "
       f"--grant-read-uri-permission -p {pi()}{extra}")
    time.sleep(2)
    return mark


def share(job, name, data, tag):
    """Shares one picture with KeltKey from the Files app (a share of another app, with its read permission): the
    picture alone in /sdcard/Pictures/kk5s; the log mark, or None."""
    sh("rm -rf /sdcard/Pictures/kk5s")
    sh("content delete --uri content://media/external/images/media --where \"relative_path LIKE 'Pictures/kk5s%'\"")
    picture(job, name, data, folder="kk5s")
    return files_share(job, "kk5s", tag)


def files_share(job, folder, tag):
    """Shares every picture of /sdcard/Pictures/‹folder› with KeltKey from the Files app: open the folder, select
    every file (a long press, then a tap on each further file, scrolling as needed), Share, the build's entry in
    Android's share sheet. The log mark, or None when a part was not found."""
    uri = f"content://com.android.externalstorage.documents/document/primary%3APictures%2F{folder}"
    sh(f"am start -a android.intent.action.VIEW -t vnd.android.document/directory -d '{uri}'")
    time.sleep(4)
    want = len([x for x in sh(f"ls /sdcard/Pictures/{folder}").split() if x.endswith(".png")])

    def files(s):
        return sorted([n for n in s.nodes if DOCUMENTS.search(n.pkg) and re.search(r"(?i)\.png$", n.label)],
                      key=lambda n: (n.y1, n.x1))
    s = capture(f"{tag}-files")
    items = files(s)
    if not items:
        job.info(f"{tag}: the Files app shows no picture of {folder}: {[n.label for n in s.nodes if n.label][:12]}")
        return None
    ui.long_press(items[0].cx, items[0].cy, 900)     # long press: select
    time.sleep(1.5)
    done = {items[0].label}
    _, h = ui.size()
    if want > 1:
        ui.key_combo(113, 29)               # Ctrl+A selects every file
        time.sleep(1.5)
        c = dump().first(regex=r"^\d+ selected$")
        if c is not None and c.text == f"{want} selected":
            done = {f"all {want}"}
            want = 0
    for _ in range(8 if want else 0):
        s = dump()
        for n in files(s):
            if n.label not in done and h * 0.15 < n.cy < h * 0.9:
                tap(n)
                done.add(n.label)
        if len(done) >= want:
            break
        ui.swipe_up(0.35)
    s = capture(f"{tag}-selected")
    count = s.first(regex=r"^\d+ selected$")
    job.info(f"{tag}: {count.text if count else '? selected'}; tapped {sorted(done)[:3]}…")
    share_btn = s.first(desc="Share") or s.first(regex=r"(?i)^share$")
    if share_btn is None:
        job.info(f"{tag}: no Share in the Files app: {[n.label for n in s.nodes if n.label][:12]}")
        return None
    mark = job.log.mark(f"G5 {tag}")
    tap(share_btn)
    time.sleep(3)
    for _ in range(6):
        s = capture(f"{tag}-sheet")
        target = s.first(text=app())
        if target is not None:
            wait_period()
            tap(target)
            break
        ui.swipe_up(0.4)
    else:
        job.info(f"{tag}: {app()!r} not in the share sheet")
        return None
    time.sleep(3)
    return mark


def pick(job, tag, count=1):
    """In Android's photo picker, picks the newest count pictures; True when the picker closed after Add."""
    s = wait(lambda s: any(PICKER.search(n.pkg) for n in s.nodes), 10, tag=f"{tag}-picker")
    if s is None:
        return False
    # A photo's description ("Photo taken on …"), not the picker's "Photos" tab.
    photos = [n for n in s.nodes if PICKER.search(n.pkg) and re.search(r"(?i)^(photo|image|picture)\s+\S", n.desc)]
    if not photos:
        photos = [n for n in s.nodes if PICKER.search(n.pkg) and n.y1 > ui.size()[1] * 0.2
                  and ui.dp(60) < (n.x2 - n.x1) < ui.size()[0] * 0.5 and abs((n.x2 - n.x1) - (n.y2 - n.y1)) < ui.dp(8)]
    job.info(f"{tag}: picker items {[n.desc or n.text for n in photos][:6]}")
    for n in photos[:count]:
        tap(n)
    s = capture(f"{tag}-picked")
    if any(PICKER.search(n.pkg) for n in s.nodes):
        add = [n for n in s.nodes if PICKER.search(n.pkg) and re.match(r"(?i)^(add|done|select|allow|continue)\b", n.label)]
        job.info(f"{tag}: picker buttons {[n.label for n in s.nodes if PICKER.search(n.pkg) and n.label][-8:]}")
        if add:
            wait_period()
            tap(add[-1])
    time.sleep(2)
    return not any(PICKER.search(n.pkg) for n in dump().nodes)


def camera_scan(job, data, tag):
    """Shows data's picture to the camera and makes the camera screen bind the camera anew (Home and back)."""
    kk.camera_shows(data)
    key(3)
    time.sleep(1.5)
    kk.launcher_start(pi())
    time.sleep(2)


# ---------------------------------------------------------------- steps

def step1(job):
    """408, 134: typed SHA-1, SHA-256 and SHA-512 codes are saved in software and match oathtool."""
    p = pi()
    grant_camera(job)
    kk.camera_shows(qr.scene(None))
    clear_pictures(job)
    for alg in ("SHA1", "SHA256", "SHA512"):
        issuer, account = f"G5{alg}", unique(f"g5-{alg.lower()}-")
        r = add_typed(job, f"1-{alg}", SECRET[alg], issuer, account, alg=alg)
        lines = r["lines"]
        job.ok(bool(grep(lines, r"TotpKeyStore: accepting a key outside secure hardware")),
               f"408 {alg}: TotpKeyStore: accepting a key outside secure hardware …", seen=short(lines))
        job.ok(bool(grep(lines, r"TOTP: imported \S+ into SOFTWARE")), f"408 {alg}: TOTP: imported … into SOFTWARE",
               seen=short(grep(lines, r"TOTP: imported")))
        job.info(f"134 {alg}: StrongBox lines {short(grep(lines, r'StrongBox'))}")
        ok, want = matches(r["code"] or "", SECRET[alg], alg, t=r["t"])
        job.ok(ok, f"408/134 {alg}: the check screen's code equals oathtool's", seen=f"{r['code']} vs {want}")
        job.ok(r["saved"], f"{alg}: saved", seen=short(grep(lines, r"TOTP: saved|discarded|failed")))
        s, code, _ = open_row(job, issuer, f"1-{alg}-open")
        ok, want = matches(code or "", SECRET[alg], alg)
        job.ok(ok, f"408/134 {alg}: the opened row's code equals oathtool's", seen=f"{code} vs {want}")
        close_open_row()
        s = manage(job, issuer, f"1-{alg}")
        labels = [lb for lb, _ in pills(s)]
        sw = [n for lb, n in pills(s) if lb == EN["security_level_software"]]
        job.ok(bool(sw) and EN["security_level_strongbox"] not in labels and EN["security_level_tee"] not in labels,
               f"408/134 {alg}: the level pill Software, not StrongBox or TEE", seen=labels)
        if sw:
            n = sw[0]
            red = ui.red_pixels(ui.raw_frame(), n.x1, n.y1, n.x1 + (n.y2 - n.y1), n.y2)
            job.ok(red >= 10, f"408 {alg}: the red padlock in the Software pill", seen=f"{red} red pixels")
        job.ok(EN[f"algorithm_{alg.lower()}"] in labels, f"{alg}: the algorithm pill", seen=labels)
        back_to_list()


def error_shown(s, name):
    return s.has(text=EN[name], pkg=pi())


def step2(job):
    """137, 274: the typing form's validation; lower case, spaces and hyphens; the secret masked after a rotation;
    a Typed entry whose domain downloads nothing."""
    p = pi()
    issuer, account = "G5Typed", unique("g5-typed-")
    job.used(issuer, account, SECRET["typed"])
    to_text_screen(job, "2")
    press_continue()
    s = capture("2-empty")
    job.ok(error_shown(s, "secret_error_empty"), "137: an empty secret: 'Enter the secret key.'")
    s, f = fields()
    type_field(f["domain"], "bad..domain")
    kk.hide_ime()
    s, n = period_field()
    type_field(n, "5")
    kk.hide_ime()
    press_continue()
    ui.swipe_down(0.8)
    s = capture("2-domain-period")
    s2, _ = ui.scroll_to(text=EN["period_error"], pkg=p)
    job.ok(error_shown(s, "domain_error_invalid") or error_shown(s2, "domain_error_invalid"),
           "137: an invalid domain: its error under the field")
    job.ok(error_shown(s2, "period_error"), "137: a period of 5: 'Enter a number from 10 to 300.'")
    s, n = period_field()
    type_field(n, "30")
    s, f = fields()
    type_field(f["domain"], "example.com")
    s, f = fields()
    type_field(f["secret"], "ABC1ABC1ABC1ABC1")
    kk.hide_ime()
    press_continue()
    s = capture("2-invalid")
    s, _ = ui.scroll_to(text=EN["secret_error_invalid"], pkg=p, up=False)
    job.ok(error_shown(s, "secret_error_invalid"), "137: a 1 in the secret: 'Use only the letters A–Z and the digits 2–7.'")
    s, f = fields()
    type_field(f["secret"], "ABCDEFGH")
    kk.hide_ime()
    press_continue()
    s, _ = ui.scroll_to(text=EN["secret_error_length"], pkg=p, up=False)
    capture("2-length")
    job.ok(error_shown(s, "secret_error_length"), "137: 8 characters: 'The secret key must be 13 to 103 characters long.'")
    typed = "jbsw y3dp-ehpk 3pxp jbsw y3dp-ehpk 3pxp"
    s, f = fields()
    type_field(f["secret"], typed)
    kk.hide_ime()
    s, f = fields()
    shown = s.first(text=EN["secret_show"], pkg=p)
    job.ok(f["secret"].password and f["secret"].text == "•" * len(typed),
           "137: the secret is masked", seen=repr(f["secret"].text[:12]))
    if shown is not None:
        tap(shown)
        time.sleep(1)
        s, f = fields()
        job.ok(f["secret"].text == typed, "137: Show reveals the secret as typed", seen=repr(f["secret"].text[:12]))
    kk.rotate(1)
    s, f = fields()
    capture("2-rotated")
    job.ok("secret" in f and f["secret"].password and f["secret"].text == "•" * len(typed),
           "137: after a rotation the secret is masked again", seen=repr(f["secret"].text[:12]) if "secret" in f else None)
    kk.rotate(0)
    s, f = fields()
    type_field(f["issuer"], issuer)
    s, f = fields()
    type_field(f["user"], account)
    kk.hide_ime()
    mark = job.log.mark("G5 2 continue")
    press_continue()
    s, code, t = check_screen(job, "2")
    ok, want = matches(code or "", SECRET["typed"], t=t)
    job.ok(ok, "137: lower case, spaces and hyphens are accepted; the code equals oathtool's", seen=f"{code} vs {want}")
    if code is not None:
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        d = after_save(job, "2")
        job.info(f"after the save: {kk.texts_of(d, p) if d else 'no dialog'}")
    time.sleep(3)
    lines = lines_since(job, mark)
    remember(issuer, SECRET["typed"], account=account)
    job.ok(any("TOTP: saved" in ln and "TYPED" in ln for ln in lines), "137: saved as a Typed entry",
           seen=short(grep(lines, "TOTP: saved")))
    job.ok(not grep(lines, r"Favicon code"), "274: a typed domain logs no 'Favicon code' line",
           seen=short(grep(lines, "Favicon")))
    s = codes_view("2-list", fresh=False)
    s = manage(job, issuer, "2")
    job.ok(table_value(s, "label_domain") == "example.com", "the domain example.com is stored",
           seen=table_value(s, "label_domain"))
    job.ok(EN["origin_typed"] in [lb for lb, _ in pills(s)], "the pill Typed", seen=[lb for lb, _ in pills(s)])
    back_to_list()


# ---------------------------------------------------------------- the secret field and the text screen (493, 494, 500)

TOOLBAR = ("Copy", "Cut", "Paste", "Select all")
SHOW_PASSWORD = "settings get system show_password"


def toolbar_labels(s):
    """The labels of the text toolbar on a dump of all windows: the entries of TOOLBAR (the system's English labels)
    among the texts and descriptions of the app's nodes, so that a keyboard's or System UI's chip does not count."""
    return sorted({n.label for n in s.nodes if n.label in TOOLBAR and n.pkg == pi()})


def select_all(job, node, tag):
    """Long-presses a field, taps *Select all* when the toolbar offers it, and returns the toolbar's labels."""
    ui.long_press(node.cx, node.cy, 900)
    time.sleep(1)
    s = dump(windows=True)
    sa = s.first(text="Select all", pkg=pi()) or s.first(desc="Select all", pkg=pi())
    if sa is not None:
        tap(sa)
        time.sleep(1)
    s = capture(tag, windows=True)
    return s, toolbar_labels(s)


def tap_toolbar(s, label):
    """Taps the toolbar entry label on the dump s of all windows; whether it was there."""
    n = s.first(text=label, pkg=pi()) or s.first(desc=label, pkg=pi())
    if n is None:
        return False
    tap(n)
    time.sleep(1)
    return True


def secret_node(s):
    """The secret field on a dump: the topmost edit field of the app."""
    edits = sorted([n for n in s.nodes if n.pkg == pi() and n.cls.endswith("EditText")], key=lambda n: n.y1)
    return edits[0] if edits else None


MARKER = "MARKER"


def chord(code):
    """Ctrl plus the key code (Ctrl+A 29, Ctrl+C 31, Ctrl+X 52, Ctrl+V 50) in the focused field."""
    ui.key_combo(113, code)
    time.sleep(1)


def clipboard(tag):
    """The clipboard's text, read by pasting it with Ctrl+V into the cleared Username field."""
    s, f = fields()
    clear_field(f["user"])
    chord(50)
    kk.hide_ime()
    s, f = fields()
    capture(tag)
    return f["user"].text


def copy_from(name, value):
    """Types value into the field name and copies it with Ctrl+A and Ctrl+C."""
    s, f = fields()
    type_field(f[name], value)
    chord(29)
    chord(31)
    kk.hide_ime()


def step21_toolbar(job, typed):
    """493 on API 34: Copy and Cut read and tapped in the text toolbar, from dumps of all windows."""
    p = pi()
    s, f = fields()
    type_field(f["issuer"], typed)
    kk.hide_ime()
    s, f = fields()
    s, labels = select_all(job, f["issuer"], "21-issuer-selected")
    job.require("Copy" in labels and "Cut" in labels,
                "493: a plain field's toolbar offers Copy and Cut (control)", seen=labels)
    job.require(tap_toolbar(s, "Copy"), "493: Copy taps in the Issuer field's toolbar")
    s, f = fields()
    type_field(f["secret"], typed)
    kk.hide_ime()
    s, f = fields()
    s, labels = select_all(job, f["secret"], "21-masked-selected")
    job.ok("Copy" not in labels and "Cut" not in labels,
           "493: the masked secret field's toolbar offers no Copy and no Cut", seen=labels)
    s, f = fields()
    clear_field(f["secret"])
    kk.hide_ime()
    s, f = fields()
    ui.long_press(f["secret"].cx, f["secret"].cy, 900)
    time.sleep(1)
    s = capture("21-masked-paste", windows=True)
    pasted = tap_toolbar(s, "Paste")
    s, f = fields()
    job.ok(pasted and f["secret"].password and f["secret"].text == "•" * len(typed),
           "493: pasted into the cleared masked secret field", seen=repr(f["secret"].text[:20]))
    shown = s.first(text=EN["secret_show"], pkg=p)
    job.require(shown is not None, "493: the Show button")
    tap(shown)
    time.sleep(1)
    s, f = fields()
    clear_field(f["secret"])
    kk.hide_ime()
    s, f = fields()
    ui.long_press(f["secret"].cx, f["secret"].cy, 900)
    time.sleep(1)
    s = capture("21-shown-paste", windows=True)
    pasted = tap_toolbar(s, "Paste")
    s, f = fields()
    job.ok(pasted and f["secret"].text == typed, "493: pasted into the cleared shown secret field",
           seen=repr(f["secret"].text[:20]))
    s, labels = select_all(job, f["secret"], "21-shown-selected")
    job.info(f"493: the shown secret field's toolbar offers {labels} (M3 permits either)")


def step21_keys(job, typed):
    """493 on API 37, where System UI draws the text toolbar and no dump shows its entries (M20): copy, cut and paste
    through Ctrl+A, Ctrl+C, Ctrl+X and Ctrl+V, checked by the clipboard (pasted into the Username field) and the
    field contents."""
    p = pi()
    copy_from("issuer", typed)
    copied = clipboard("21-issuer-copied")
    s, f = fields()
    tap(f["issuer"])
    chord(29)
    chord(52)
    kk.hide_ime()
    s, f = fields()
    capture("21-issuer-cut")
    job.require(copied == typed and f["issuer"].text == "",
                "493: Ctrl+C copies and Ctrl+X cuts in a plain field (control)",
                seen=f"pasted {copied[:20]!r}, Issuer {f['issuer'].text[:20]!r}")
    copy_from("user", MARKER)
    s, f = fields()
    type_field(f["secret"], typed)
    chord(29)
    chord(31)
    kk.hide_ime()
    pasted = clipboard("21-masked-copied")
    job.ok(pasted == MARKER, "493: Ctrl+C in the masked secret field copies nothing", seen=repr(pasted[:20]))
    s, f = fields()
    tap(f["secret"])
    chord(29)
    chord(52)
    kk.hide_ime()
    s, f = fields()
    kept = f["secret"].text
    pasted = clipboard("21-masked-cut")
    job.ok(kept == "•" * len(typed) and pasted == MARKER, "493: Ctrl+X in the masked secret field cuts nothing",
           seen=f"field {kept[:20]!r}, pasted {pasted[:20]!r}")
    copy_from("issuer", typed)
    s, f = fields()
    clear_field(f["secret"])
    chord(50)
    kk.hide_ime()
    s, f = fields()
    capture("21-masked-paste")
    job.ok(f["secret"].password and f["secret"].text == "•" * len(typed),
           "493: pasted into the cleared masked secret field", seen=repr(f["secret"].text[:20]))
    shown = s.first(text=EN["secret_show"], pkg=p)
    job.require(shown is not None, "493: the Show button")
    tap(shown)
    time.sleep(1)
    s, f = fields()
    clear_field(f["secret"])
    chord(50)
    kk.hide_ime()
    s, f = fields()
    capture("21-shown-paste")
    job.ok(f["secret"].text == typed, "493: pasted into the cleared shown secret field",
           seen=repr(f["secret"].text[:20]))
    copy_from("user", MARKER)
    s, f = fields()
    tap(f["secret"])
    chord(29)
    chord(31)
    kk.hide_ime()
    pasted = clipboard("21-shown-copied")
    job.info(f"493: Ctrl+C in the shown secret field {'copies' if pasted == typed else 'copies nothing'} "
             f"(M3 permits either)")


def step21(job):
    """493: the secret field offers no Copy and no Cut while masked, and takes a paste in both states; Ctrl+Z undoes
    a typed character, and a reopened text screen has nothing to restore (M3, R2.2, R2.4). API 34 reads the text
    toolbar; API 37 uses the keyboard (M20)."""
    typed = "JBSWY3DPEHPK3PXP"
    job.used(typed)
    to_text_screen(job, "21")
    if job.api == 37:
        step21_keys(job, typed)
    else:
        step21_toolbar(job, typed)
    s, f = fields()
    tap(f["secret"])
    ui.press_keys(123)                                      # MOVE_END
    ui.type_text("A")
    s, f = fields()
    before = f["secret"].text
    ui.key_combo(113, 54)                                   # Ctrl+Z
    time.sleep(1)
    s, f = fields()
    job.require(before == typed + "A" and f["secret"].text != before,
                "493: Ctrl+Z undoes a typed character in the secret field (control)", seen=repr(f["secret"].text[:20]))
    kk.hide_ime()
    back_to_list()
    to_text_screen(job, "21b")
    s, f = fields()
    job.ok(f["secret"].text == "", "493: a reopened text screen has an empty secret field",
           seen=repr(f["secret"].text[:20]))
    tap(f["secret"])
    ui.key_combo(113, 54)
    time.sleep(1)
    s, f = fields()
    job.ok(f["secret"].text == "", "493: Ctrl+Z on a reopened text screen restores nothing",
           seen=repr(f["secret"].text[:20]))
    kk.hide_ime()
    back_to_list()


def step22(job):
    """494: no typed character is revealed in the masked secret field, with Android's Show passwords on or off; a
    dump after each typed character shows one mask character each (M4, M19; API 34, the setting's key is
    documented there)."""
    p = pi()
    job.used("JB")
    earlier = sh(SHOW_PASSWORD).strip()
    seen = []

    def type_one(ch):
        sh(f"input text {ch}")                              # no pause: a reveal lasts about a second
        s = ui.capture(f"22-{ch}-{len(seen)}")
        n = secret_node(s)
        seen.append(n)
        return n

    try:
        to_text_screen(job, "22")
        s, f = fields()
        job.require(s.first(text=EN["secret_show"], pkg=p) is not None, "494: the Show button")
        tap(s.first(text=EN["secret_show"], pkg=p))
        time.sleep(1)
        s, f = fields()
        type_field(f["secret"], "")
        a = type_one("J")
        b = type_one("B")
        job.require(a is not None and b is not None and a.text == "J" and b.text == "JB",
                    "494: shown, a dump shows the typed letters (control)",
                    seen=[x.text if x else None for x in seen[-2:]])
        s, f = fields()
        tap(s.first(text=EN["secret_hide"], pkg=p))
        time.sleep(1)
        for setting in ("1", "0"):
            sh(f"settings put system show_password {setting}")
            s, f = fields()
            clear_field(f["secret"])
            first, second = type_one("J"), type_one("B")
            for n, count in ((first, 1), (second, 2)):
                job.ok(n is not None and n.password and n.text == "•" * count,
                       f"494: Show passwords {setting}: after {count} typed character(s) the dump shows only mask characters",
                       seen=repr(n.text) if n is not None else None)
            if setting == "0":
                job.ok(all(n is not None and "J" not in n.text and "B" not in n.text for n in (first, second)),
                       "494: Show passwords 0: no typed letter in any dump (M4)")
        kk.hide_ime()
    finally:
        if earlier in ("0", "1"):
            sh(f"settings put system show_password {earlier}")
        else:
            sh("settings delete system show_password")
    back_to_list()


def step23(job):
    """500: FLAG_SECURE and a black screenshot exactly while the text screen is open, masked or shown, also after a
    rotation; off on the Codes list and on the camera screen (M17, T8)."""
    p = pi()
    typed = "JBSWY3DPEHPK3PXP"
    job.used(typed)

    def reading(label, secure, tag):
        black = black_frame()
        on = secure_window()
        capture(tag)
        job.ok(on == secure and black == secure,
               f"500: {label}: FLAG_SECURE {'on' if secure else 'off'} and the screenshot {'black' if secure else 'the screen'}",
               seen=f"FLAG_SECURE {on}, black {black}")

    try:
        codes_view("23-list")
        reading("the Codes list without a shown code", False, "23-list-reading")
        tap(fab(dump()))
        s = wait(lambda s: is_camera_screen(s) or is_text_screen(s), 10) or dump()
        if is_camera_screen(s):
            reading("the camera screen", False, "23-camera")
            ui.tap_text(s, text=EN["use_text_instead"], pkg=p)
            s = wait(is_text_screen, 10) or dump()
        job.require(is_text_screen(s), "500: the text screen", seen=screen_name(s))
        kk.hide_ime()
        reading("the text screen, empty", True, "23-text-empty")
        s, f = fields()
        type_field(f["secret"], typed)
        kk.hide_ime()
        reading("the text screen, masked", True, "23-text-masked")
        s, f = fields()
        shown = s.first(text=EN["secret_show"], pkg=p)
        job.require(shown is not None, "500: the Show button")
        tap(shown)
        time.sleep(1)
        kk.hide_ime()
        reading("the text screen, shown", True, "23-text-shown")
        for q in (1, 0):
            kk.rotate(q)
            reading(f"the text screen right after a rotation to {q * 90} degrees", True, f"23-rotated-{q}")
        s, b = ui.scroll_to(text=EN["use_camera_instead"], pkg=p)
        job.require(b is not None, "500: Use camera instead")
        tap(b)
        s = wait(is_camera_screen, 10) or dump()
        job.require(is_camera_screen(s), "500: the camera screen", seen=screen_name(s))
        reading("the camera screen after the text screen", False, "23-camera-after")
        ui.tap_text(s, text=EN["use_text_instead"], pkg=p)
        s = wait(is_text_screen, 10) or dump()
        job.require(is_text_screen(s), "500: the text screen again", seen=screen_name(s))
        kk.hide_ime()
        reading("the text screen again", True, "23-text-again")
        back_to_list()
        reading("the Codes list after the text screen", False, "23-list-after")
    finally:
        kk.rotate(0)


def burst(action, n=3):
    """Runs a shell action and n raw screencaps in one command: the frames (no frame counts as black)."""
    files = [f"/data/local/tmp/kk-frame-{i}.raw" for i in range(n)]
    sh(f"rm -f {' '.join(files)}; {action}; " + "; ".join(f"screencap {f}" for f in files))
    frames = []
    for f in files:
        data = ui.adb("exec-out", "cat", f, binary=True, check=False)
        if len(data) < 12:
            frames.append((0, 0, b""))
            continue
        w, h, _ = struct.unpack_from("<III", data, 0)
        frames.append((w, h, data[len(data) - w * h * 4:]))
    return frames


def middle(frame):
    """The pixels of the screen's middle, status bar excluded, on a grid; None for no frame or a black one."""
    w, h, _ = frame
    if not w:
        return None
    px = [ui.pixel(frame, x, y) for y in range(h // 5, h * 4 // 5, 40) for x in range(0, w, 40)]
    return None if max(max(c) for c in px) < 16 else px


def frames_ok(frames, settled_frame, keep=()):
    """Every frame is black or equals the settled one (or a screen of keep)."""
    good = [middle(settled_frame)] + [middle(k) for k in keep]
    return all(middle(f) is None or middle(f) in good for f in frames)


def saved_code(job, tag):
    """Saves a typed code and returns its issuer."""
    issuer = unique("G5Secure")
    add_typed(job, tag, SECRET["SHA1"], issuer, unique("g5-secure-"), "SHA1")
    return issuer


def leave_case(job, label, action, secure_before=True):
    """Runs a shell action that leaves a secret screen: raw frames in the same command, the log's clear line, a
    settled frame 2 s later. 511 passes on the flag and log order; the frames are extra evidence."""
    job.ok(secure_window() == secure_before, f"511 {label}: FLAG_SECURE before leaving")
    mark = job.log.mark(f"G5 24 {label}")
    frames = burst(action)
    lines = wait_lines(job, mark, r"Secure: off after a committed frame", 10)
    job.ok(bool(grep(lines, r"Secure: off after a committed frame")), f"511 {label}: the flag is cleared after a committed frame",
           seen=short(grep(lines, "Secure")))
    time.sleep(2)
    settled_frame = ui.raw_frame()
    job.ok(not secure_window(), f"511 {label}: FLAG_SECURE off once the screen is left to")
    job.info(f"511 {label}: frames black or the settled screen: {frames_ok(frames, settled_frame)}")


def step24(job):
    """511: a secret screen left (text screen with a shown secret, open row, check screen with its code): the flag
    stays until the log reports a committed frame without it (M1, M2, T2)."""
    p = pi()
    typed = "JBSWY3DPEHPK3PXP"
    job.used(typed)
    # (a) the text screen, secret shown, Back.
    to_text_screen(job, "24a")
    kk.hide_ime()
    s, f = fields()
    type_field(f["secret"], typed)
    kk.hide_ime()
    s, f = fields()
    shown = s.first(text=EN["secret_show"], pkg=p)
    job.require(shown is not None, "511 (a): the Show button")
    tap(shown)
    time.sleep(1)
    kk.hide_ime()
    leave_case(job, "(a) text screen", "input keyevent 4")
    back_to_list()
    # (b) an open row, a tap elsewhere.
    issuer = saved_code(job, "24b")
    s, code, _ = open_row(job, issuer, "24b-open")
    job.require(code is not None, "511 (b): the open row shows its code")
    title = [n for n in dump().find(text=app(), pkg=p) if n.cy < ui.size()[1] * 0.15]
    job.require(bool(title), "511 (b): a place to tap outside every row")
    leave_case(job, "(b) open row", f"input tap {title[0].cx} {title[0].cy}")
    back_to_list()
    # (c) the check screen with its code, Back.
    to_text_screen(job, "24c")
    issuer, account = unique("G5Check"), unique("g5-check-")
    job.used(issuer, account, SECRET["SHA1"])
    fill(job, "24c", SECRET["SHA1"], issuer, account)
    wait_period()
    job.require(press_continue(), "511 (c): Continue")
    s, code, _ = check_screen(job, "24c")
    job.require(code is not None, "511 (c): the check screen with its code")
    leave_case(job, "(c) check screen", "input keyevent 4")
    back_to_list()


def step25(job):
    """512: the flag while the fingerprint prompt is open, and before the text screen is drawn (M4, M5, T3, T4)."""
    p = pi()
    issuer = saved_code(job, "25")
    # (a) the prompt open: the flag is on; cancelled: cleared after a committed frame.
    s, r = find_row(issuer)
    job.require(r is not None, "512 (a): the row")
    wait_period(24)
    mark = job.log.mark("G5 25a")
    tap(r)
    s = wait(lambda s: bool(kk.prompt_title(s)), 15) or dump()
    job.require(bool(kk.prompt_title(s)), "512 (a): the prompt", seen=screen_name(s))
    job.ok(secure_window(), "512 (a): FLAG_SECURE while the prompt is open")
    cancel_prompt(s)
    lines = wait_lines(job, mark, r"Secure: off after a committed frame", 10)
    job.ok(bool(grep(lines, r"Secure: on")) and bool(grep(lines, r"Secure: off after a committed frame")),
           "512 (a): the flag is cleared after a committed frame after Cancel", seen=short(grep(lines, "Secure")))
    job.ok(not secure_window(), "512 (a): FLAG_SECURE off after Cancel")
    # (b) the touch: every frame after it is black until the row closes.
    s, r = find_row(issuer)
    wait_period(24)
    tap(r)
    wait(lambda s: bool(kk.prompt_title(s)), 15)
    ui.finger()
    frames = [ui.raw_frame() for _ in range(3)]
    job.ok(secure_window(), "512 (b): FLAG_SECURE while the row shows its code")
    job.info(f"512 (b): frames after the touch all black: {all(middle(f) is None for f in frames)}")
    close_open_row()
    # (c) "+" > Use text instead: the text screen is drawn with the flag on.
    s = codes_view("25c-codes")
    tap(fab(s))
    s = wait(lambda s: is_camera_screen(s) or is_text_screen(s), 10) or dump()
    if is_camera_screen(s):
        use = s.first(text=EN["use_text_instead"], pkg=p)
        job.require(use is not None, "512 (c): Use text instead")
        camera = ui.raw_frame()
        frames = burst(f"input tap {use.cx} {use.cy}")
        job.info(f"512 (c): frames after the tap black or the camera screen: {frames_ok(frames, camera)}")
        s = wait(is_text_screen, 10) or dump()
    job.require(is_text_screen(s), "512 (c): the text screen", seen=screen_name(s))
    job.ok(secure_window(), "512 (c): FLAG_SECURE on the text screen")
    back_to_list()


def bar_extent(frame, r):
    """The countdown bar of a closed row: the x extent of the pixels along its bottom edge that differ from the
    row's own background."""
    # The 3 dp bar is drawn right below the row's clickable part, from the card's start edge; the card's rounded
    # corners are left out, and the card's own colour is read just above the bar.
    if not frame[0]:
        return 0
    base = ui.pixel(frame, r.x1 + ui.dp(24), r.y2 - ui.dp(3))
    y = r.y2 + ui.dp(1)
    xs = [x for x in range(r.x1 + ui.dp(14), r.x2 - ui.dp(14), 2)
          if max(abs(a - b) for a, b in zip(ui.pixel(frame, x, y), base)) > 10]
    return (max(xs) - r.x1) if xs else 0


def rows_of(s, names):
    return {nm: row(s, nm) for nm in names if row(s, nm) is not None}


def step3(job):
    """141, 221: a confirmed tap opens a row with the code; at most one row open; a tap elsewhere and expiry close it;
    Last used; a moving countdown bar on every row, also in the trash, rows of a period together."""
    p = pi()
    names = [n for n in ("G5SHA1", "G5SHA256", "G5SHA512", "G5Typed") if n in STATE["codes"]]
    job.require(len(names) >= 2, "two codes from steps 1 and 2", seen=names)
    # prepare() turns animations off, which ends every countdown bar's animation at once (an empty bar); this
    # step turns them on for a fresh start of I and off again at its end.
    sh("settings put global animator_duration_scale 1")
    try:
        step3_bars(job, names)
    finally:
        sh("settings put global animator_duration_scale 0")


def step3_bars(job, names):
    p = pi()
    s = codes_view("3-list")
    # 221: the bars.
    rows = rows_of(s, names)
    f1 = ui.raw_frame()
    time.sleep(5)
    f2 = ui.raw_frame()
    ext = {nm: (bar_extent(f1, r), bar_extent(f2, r)) for nm, r in rows.items()}
    job.ok(len(rows) >= 2 and all(a > ui.dp(4) or b > ui.dp(4) for a, b in ext.values()),
           "221: every row has a countdown bar along its bottom", seen=ext)
    job.ok(all(a != b for a, b in ext.values()), "221: the bars move", seen=ext)
    firsts = [a for a, _ in ext.values()]
    job.ok(max(firsts) - min(firsts) <= ui.dp(8), "221: rows of the same period move together", seen=firsts)
    # 141: opening.
    a, b = names[0], names[1]
    s, code, title = open_row(job, a, "3-a")
    info = STATE["codes"][a]
    ok, want = matches(code or "", info["secret"], info["alg"])
    job.ok(ok, f"141: a confirmed tap opens {a} with its code", seen=f"{code} vs {want}; prompt {title!r}")
    job.ok(title == T("code_prompt_title", a), f"141: the prompt 'Show code for {a}'", seen=title)
    black, secure = black_frame(), secure_window()
    if not (black and secure):
        # The prompt and the dumps can take most of the code's time step, so the row may have closed by expiry
        # before the screenshot; then the row is opened again and both are read once more while it shows.
        still = bool(shown_codes(dump()))
        job.info(f"the shown code's screenshot: black {black}, FLAG_SECURE {secure}, row still open {still}; "
                 f"read again with the row open")
        if not still:
            open_row(job, a, "3-a-again")
        black, secure = black_frame(), secure_window()
    job.ok(black and secure, "the shown code blacks the screenshot (FLAG_SECURE)",
           seen=f"black {black}, FLAG_SECURE {secure}")
    s, code_b, _ = open_row(job, b, "3-b")
    # Judged on the screen that showed b's code: a later dump can come after b's code expired and closed its row.
    job.ok(code_b is not None and len(shown_codes(s)) == 1, f"141: opening {b} closes {a}: one open row",
           seen=len(shown_codes(s)))
    # A tap elsewhere: the top bar's title.
    s = dump()
    title_node = [n for n in s.find(text=app(), pkg=p) if n.cy < ui.size()[1] * 0.15]
    if title_node:
        tap(title_node[0])
    s = wait(lambda s: not shown_codes(s), 6) or dump()
    job.ok(not shown_codes(s), "141: a tap elsewhere closes it")
    # Expiry.
    s, code, _ = open_row(job, a, "3-expiry")
    left = 30 - device_time() % 30
    job.info(f"{a} open, {left} s left")
    s = wait(lambda s: not shown_codes(s), left + 8, interval=2) or dump()
    job.ok(not shown_codes(s), "141: expiry closes the open row", seen=f"waited {left + 8} s")
    s = manage(job, a, "3-last-used")
    used = table_value(s, "code_label_last_used")
    y, m, d = kk.device_date()
    job.ok(used not in (None, EN["code_never"]) and str(d) in (used or "") and str(y) in (used or ""),
           "141: Last used records today", seen=used)
    back_to_list()
    # 221 in the trash: one row trashed and its bar read there, then restored.
    t = names[-1]
    s, r = find_row(t)
    job.require(r is not None, f"the row of {t}")
    swipe_code(job, t, f"221: the swipe of {t} into the trash", lambda s, lines: g3.moved(lines), first=(s, r))
    s, h = ui.scroll_to(regex=pat("codes_recently_deleted_header"), pkg=p)
    if h is not None:
        tap(g3.holder(s, h) or h)
        time.sleep(1)
    s, r = find_row(t, "3-trash")
    if job.ok(r is not None, f"221: {t} in the trash"):
        f1 = ui.raw_frame()
        time.sleep(4)
        f2 = ui.raw_frame()
        e = (bar_extent(f1, r), bar_extent(f2, r))
        job.ok(max(e) > ui.dp(4) and e[0] != e[1], "221: the trashed row has a moving bar too", seen=e)
        swipe_code(job, t, f"221: the swipe of {t} out of the trash", lambda s, lines: g3.restored(lines),
                   towards_start=False, first=(s, r))
    s = capture("3-restored")
    s, r = find_row(t)
    job.ok(r is not None and not ghost(s, r), f"{t} restored")
    job.info("221: the open row's bar colour cannot be read: FLAG_SECURE blacks the screenshots while a code shows")


def chrome_clipboard(job, tag, write=None):
    """The clipboard read (or, with write, set) by Chrome, another app, through its DevTools socket over adb (F5),
    tried twice."""
    for attempt in (1, 2):
        v, note = chrome_clipboard_once(job, f"{tag}-{attempt}", write)
        if v is not None:
            return v, note
        time.sleep(3)
    return v, note


CLIP_PAGES = [0]


def chrome_clipboard_once(job, tag, write=None):
    """Chrome in front on a page of example.com of its own (a plain anonymous load, M26; a restored tab of the same
    site may be frozen in the background), navigator.clipboard with Chrome's permission prompt answered.
    (text or None, note)."""
    web = kk.Web(job, app(), pi(), wrap=False)
    out, note = {}, ""
    CLIP_PAGES[0] += 1
    marker = f"kk5clip={CLIP_PAGES[0]}"
    try:
        web.open(f"https://example.com/?{marker}", ready=None, match=marker)
        try:
            web.cdp.call("Browser.grantPermissions", origin="https://example.com",
                         permissions=["clipboardReadWrite", "clipboardSanitizedWrite"])
        except Exception as e:
            note = f"grantPermissions: {e}"[:120]
        expr = (f"navigator.clipboard.writeText({write!r}).then(() => 'written')" if write is not None
                else "navigator.clipboard.readText()")
        second = ui.Cdp(web.ws)
        second.sock.settimeout(25)

        def run():
            try:
                out["v"] = second.eval(expr)
            except Exception as e:
                out["e"] = str(e)[:200]
        th = threading.Thread(target=run, daemon=True)
        th.start()
        end = time.time() + 22
        k = 0
        while th.is_alive() and time.time() < end:
            k += 1
            s = capture(f"{tag}-chrome-{k}") if k <= 2 else dump()
            allow = [n for n in s.nodes if n.pkg == kk.CHROME and re.fullmatch(
                r"(?i)allow|allow this time|allow on every visit|allow while visiting the site|paste", n.label.strip())]
            if allow:
                capture(f"{tag}-chrome-prompt")
                tap(allow[0])
            time.sleep(1.5)
        th.join(5)
        second.close()
    except Exception as e:
        where = [ln.strip() for ln in traceback.format_exc().splitlines() if ln.strip().startswith("File")][-2:]
        out["e"] = f"{type(e).__name__}: {e} at {where}"[:300]
    finally:
        web.close()
        sh(f"am force-stop {kk.CHROME}")
    note = "; ".join(x for x in (note, out.get("e", "")) if x)
    job.info(f"{tag}: Chrome's clipboard {'write' if write is not None else 'read'}: {out.get('v')!r} {note}")
    return out.get("v"), note


def clipboard_probe(job):
    """F5: whether adb reads the clipboard: a shell command, else Chrome's navigator.clipboard through DevTools.
    Returns (holds, evidence, how): how "shell ‹command›", "chrome" or None."""
    tries = []
    for cmd in ("cmd clipboard get-primary-clip", "cmd clipboard get-text", "cmd clipboard get"):
        out = sh(cmd + " 2>&1").strip()
        tries.append(f"{cmd!r}: {out[:100]!r}")
        if out and not re.search(r"(?i)unknown|no shell command|not found|error|usage|can't find service|exception", out):
            return True, "; ".join(tries), f"shell {cmd}"
    return False, "no shell command reads the clipboard: " + "; ".join(tries), None


def copy_open(job, name, tag):
    """Opens name's row and copies its code with a tap on it; the code, or None."""
    s, code, _ = open_row(job, name, tag)
    codes = shown_codes(dump())
    if codes:
        tap(codes[0][1])
        time.sleep(1)
    return code


def clear_wait():
    """Seconds until one period after the current code's expiry (30 s codes), plus a margin."""
    return 30 - device_time() % 30 + 30 + 6


def step4(job):
    """142, 143, 144: rotations keep an open row; Home, Info and the view switch close it; FLAG_SECURE exactly
    while a code shows; KeltKey clears its own clip (F5)."""
    p = pi()
    a = "G5SHA1" if "G5SHA1" in STATE["codes"] else next(iter(STATE["codes"]), None)
    job.require(a is not None, "a code from step 1")
    codes_view("4-list")
    job.ok(not secure_window() and not black_frame(), "143: no code shown: no FLAG_SECURE, the screenshot shows the list")
    wait_period(28)                         # the prompt and a rotation before the code expires
    s, code, _ = open_row(job, a, "4-open")
    job.require(code is not None, f"{a} open")
    job.ok(secure_window() and black_frame(), "143: a code shown: FLAG_SECURE, the screenshot is black")
    for q in (1, 0):
        if q == 0:
            # Two rotations after one prompt take the whole 30 s step (run 48921982453: the code expired during
            # the second), so the row is opened again for the rotation back.
            close_open_row()
            wait_period(28)
            s, code, _ = open_row(job, a, "4-open-90")
            job.require(code is not None, f"{a} open at 90°")
        kk.rotate(q)
        s = capture(f"4-rotated-{q}")
        job.ok(len(shown_codes(s)) == 1, f"142: rotated to {q * 90}°: the row stays open",
               seen=kk.texts_of(s, p)[:6])
    for what in ("Home", "Info", "view switch"):
        s, code, _ = open_row(job, a, f"4-{what.split()[0].lower()}")
        if what == "Home":
            key(3)
            time.sleep(2)
            kk.launcher_start(p)
        elif what == "Info":
            ui.tap_text(dump(), desc=EN["info_title"], pkg=p)
            time.sleep(2)
            key(4)
        else:
            g3.nav("nav_passkeys")
            time.sleep(1)
            g3.nav("nav_codes")
        time.sleep(1.5)
        s = capture(f"4-after-{what.split()[0].lower()}")
        job.ok(code is not None and not shown_codes(s), f"142: {what} closes the open row")
        job.ok(not secure_window(), f"143: after {what}, FLAG_SECURE is off again")
    job.info("143: the recents thumbnail follows FLAG_SECURE; the suite reads only the window flag and the screenshots")
    # 144: the clipboard, read by a shell command or by Chrome (F5).
    holds, evidence, how = clipboard_probe(job)
    if not holds:
        code = copy_open(job, a, "4-probe")
        v, note = chrome_clipboard(job, "4-probe")
        holds = code is not None and v == code
        how = "chrome" if holds else None
        evidence += (f"; Chrome's navigator.clipboard.readText() through DevTools over adb read "
                     f"{'the copied code' if holds else repr(v)} {note}")
        kk.launcher_start(p)
        time.sleep(3)
        g3.nav("nav_codes")
    job.feasibility["F5"] = {"holds": holds, "evidence": evidence}
    job.write()

    def read(tag):
        if how and how.startswith("shell"):
            return sh(how[6:] + " 2>&1").strip()
        if how == "chrome":
            v, _ = chrome_clipboard(job, tag)
            kk.launcher_start(p)
            time.sleep(3)
            return v
        return None
    # In front: cleared one period after expiry.
    mark = job.log.mark("G5 4 copy")
    code = copy_open(job, a, "4-copy")
    time.sleep(clear_wait())
    lines = lines_since(job, mark)
    job.ok(code is not None and bool(grep(lines, r"Clipboard: cleared")),
           "144: in front, KeltKey clears its clip one period after expiry", seen=short(grep(lines, "Clipboard")))
    if holds:
        v = read("4-after-front")
        job.ok(v is not None and code not in v, "144: the clip no longer holds the code", seen=repr(v))
    # In the background nothing is cleared; on return KeltKey clears it.
    mark = job.log.mark("G5 4 background")
    code = copy_open(job, a, "4-copy-bg")
    key(3)
    time.sleep(clear_wait())
    if holds:
        v = read("4-in-background")
        job.ok(v == code, "144: while KeltKey is in the background its clip stays", seen=repr(v))
    kk.launcher_start(p)
    time.sleep(4)
    lines = lines_since(job, mark)
    job.ok(bool(grep(lines, r"Clipboard: cleared")), "144: on return from the background KeltKey clears its clip",
           seen=short(grep(lines, "Clipboard")))
    # When a new code is shown.
    others = [n for n in STATE["codes"] if n != a]
    if others:
        g3.nav("nav_codes")
        time.sleep(1)
        mark = job.log.mark("G5 4 new code")
        copy_open(job, a, "4-copy-new")
        close_open_row()
        open_row(job, others[0], "4-new")
        lines = wait_lines(job, mark, r"Clipboard: cleared", 15)
        job.ok(bool(grep(lines, r"Clipboard: cleared")), "144: showing a new code clears KeltKey's clip",
               seen=short(grep(lines, "Clipboard")))
        close_open_row()
    # Another app's clip is left alone.
    if how == "chrome":
        mark = job.log.mark("G5 4 other")
        copy_open(job, a, "4-copy-other")
        other = f"kk5-other-{kk.JOB[-6:]}"
        chrome_clipboard(job, "4-other-write", write=other)
        time.sleep(clear_wait())
        kk.launcher_start(p)
        time.sleep(4)
        lines = lines_since(job, mark)
        job.ok(bool(grep(lines, r"Clipboard: not ours; left alone")), "144: another app's clip is left alone",
               seen=short(grep(lines, "Clipboard")))
        v = read("4-other-read")
        job.ok(v == other, "144: Chrome's clip is still there", seen=repr(v))
    else:
        job.info("144: another app's clip needs an app that writes one; without F5 it is not set")
    if not holds:
        raise NotFeasible("F5", evidence)


def step5(job):
    """130: each view keeps its own search text through view switches, rotation, Info and management, filters only
    its own list, and is empty after a force-stop."""
    p = pi()
    s = codes_view("5-list")
    s = search("SHA2")
    job.require(s.has(text="G5SHA256", pkg=p), "the Codes search 'SHA2' shows G5SHA256")
    job.ok(not s.has(text="G5SHA1", pkg=p), "the search filters the Codes list")
    # The Passkeys view has a search field only with a passkey: the setup's (API 37), unless it ran without it (M27).
    has_passkeys = job.api == 37 and not job.without
    if job.api == 37 and not has_passkeys:
        job.info("130: the Passkeys view's own search text is not checked: " + job.without)
    if job.api != 37:
        job.info("130: the Passkeys view's own search text is not checked: it needs a passkey, which API 34 cannot hold")
    if has_passkeys:
        g3.nav("nav_passkeys")
        time.sleep(1)
        s = search("kk-s1")
        job.ok(s.first(cls="EditText", pkg=p) is not None and s.first(cls="EditText", pkg=p).text == "kk-s1",
               "the Passkeys view takes its own search text")

    def check(what):
        g3.nav("nav_codes")
        time.sleep(1)
        s = dump()
        f = s.first(cls="EditText", pkg=p)
        job.ok(f is not None and f.text == "SHA2" and s.has(text="G5SHA256", pkg=p) and not s.has(text="G5SHA1", pkg=p),
               f"130: after {what} the Codes view keeps 'SHA2' and its filter", seen=f.text if f else None)
        if has_passkeys:
            g3.nav("nav_passkeys")
            time.sleep(1)
            f = dump().first(cls="EditText", pkg=p)
            job.ok(f is not None and f.text == "kk-s1", f"130: after {what} the Passkeys view keeps its own text",
                   seen=f.text if f else None)
    g3.nav("nav_settings")
    time.sleep(1)
    check("a view switch")
    kk.rotate(1)
    check("a rotation")
    kk.rotate(0)
    ui.tap_text(dump(), desc=EN["info_title"], pkg=p)
    time.sleep(2)
    key(4)
    time.sleep(1)
    check("the Info page")
    g3.nav("nav_codes")
    time.sleep(1)
    manage(job, "G5SHA256", "5")
    key(4)
    time.sleep(1)
    check("the management screen")
    kk.start(p)
    s = kk.to_main(p, "5-fresh")
    g3.nav("nav_codes")
    time.sleep(1)
    f = dump().first(cls="EditText", pkg=p)
    job.ok(f is None or f.text in ("", EN["codes_search_hint"]), "130: after a force-stop the search is empty",
           seen=f.text if f else None)
    # The rest ran; the Passkeys view's part needs the setup's passkey (M27, R3.4).
    if job.api == 37 and job.without and not any(o["ok"] is False for o in job.current["observations"]):
        raise SiteUnavailable(job.without)


def f4_probe(job, scanned_ok, evidence):
    if "F4" not in job.feasibility:
        job.feasibility["F4"] = {"holds": bool(scanned_ok), "evidence": evidence}
        job.write()


def step6(job):
    """132 (part), 133, 215: "+" opens the camera screen and asks at once, a rotation keeps the one dialog; a
    scanned SHA-256 code reaches the check screen after one prompt and equals oathtool's; Confirm saves it with
    Camera (F4)."""
    p = pi()
    issuer, account = "G5Camera", unique("g5-cam-")
    link = otpauth(issuer, account, SECRET["SHA256"], alg="SHA256")
    job.used(issuer, account, link)
    kk.camera_shows(qr.scene(None))
    fresh_camera_permission(job)
    s = codes_view("6-list")
    tap(fab(s))
    s = wait(lambda s: bool(permission_dialog(s)), 8, tag="6-dialog") or dump()
    job.ok(bool(permission_dialog(s)) and ui.top_package() != SETTINGS,
           "132: '+' opens the camera screen and asks for the camera at once", seen=screen_name(s))
    kk.rotate(1)
    s = capture("6-dialog-rotated")
    allow = [n for n in s.nodes if PERMS.search(n.pkg) and re.search(r"(?i)while using|only this time|^allow$", n.label)]
    job.ok(len([n for n in allow if re.search(r"(?i)while using", n.label)]) == 1,
           "132: after a rotation one dialog", seen=[n.label for n in allow])
    kk.rotate(0)
    kk.camera_shows(qr.scene(link))
    s = dump()
    allow = [n for n in s.nodes if PERMS.search(n.pkg) and re.search(r"(?i)while using", n.label)]
    job.require(bool(allow), "the dialog's 'While using the app'")
    mark = job.log.mark("G5 6 scan")
    wait_period(24)
    tap(allow[0])
    prompts = []
    for attempt in (1, 2):
        end = time.time() + 40
        while time.time() < end:
            d = dump()
            t = kk.prompt_title(d)
            if t:
                prompts.append(t)
                capture("6-prompt")
                ui.answer_prompt(None, timeout=10)
                continue
            if is_check(d) and (shown_codes(d) or d.has(text=EN["show_new_code"], pkg=p)):
                break
            time.sleep(1)
        if prompts or attempt == 2:
            break
        capture("6-camera")
        job.info("6: nothing scanned in 40 s; the camera screen opened anew (Home and back)")
        wait_period()
        camera_scan(job, qr.scene(link), "6-rescan")
    s = capture("6-check")
    first_prompts = list(prompts)
    if is_check(s) and not shown_codes(s) and s.has(text=EN["show_new_code"], pkg=p):
        # The camera's scan came late in the time step and the code expired before the dump read it.
        job.info("6: the code expired before it was read; Show new code")
        wait_period()
        ui.tap_text(s, text=EN["show_new_code"], pkg=p)
        ui.answer_prompt("6-prompt-2", timeout=20)
        s = wait(lambda s: bool(shown_codes(s)), 15, tag="6-check-2") or dump()
    prompts = first_prompts
    t = device_time()
    codes = shown_codes(s)
    lines = lines_since(job, mark)
    scanned = bool(grep(lines, r"TOTP: scanned Totp"))
    f4_probe(job, scanned and is_check(s), f"the camera (imagefile) showed a QR code; KeltKey "
                                           f"{'scanned it' if scanned else 'scanned nothing'} "
                                           f"({short(grep(lines, 'Camera|scanned'))}); screen {screen_name(s)}")
    if not scanned:
        raise NotFeasible("F4", job.feasibility["F4"]["evidence"])
    job.ok(is_check(s) and bool(codes), "133: the scanned code reaches the check screen", seen=screen_name(s))
    job.ok(len(prompts) == 1, "215: one prompt", seen=prompts)
    ok, want = matches(codes[0][0] if codes else "", SECRET["SHA256"], "SHA256", t=t)
    job.ok(ok, "133/215: the check code equals oathtool's", seen=f"{codes[0][0] if codes else None} vs {want}")
    job.ok(not s.has(text=EN["prompt_strongbox_failed"], pkg=p), "215: no StrongBox line")
    buttons = [n.text for n in s.nodes if n.pkg == p and n.text in (EN["code_confirm"], EN["cancel"], EN["show_code"],
                                                                     EN["show_new_code"])]
    job.ok(sorted(set(buttons)) == sorted({EN["code_confirm"], EN["cancel"]}), "215: only Confirm and Cancel",
           seen=buttons)
    kk.camera_shows(qr.scene(None))
    ui.tap_text(s, text=EN["code_confirm"], pkg=p)
    after_save(job, "6")
    remember(issuer, SECRET["SHA256"], "SHA256", account=account, origin="camera")
    s = codes_view("6-saved", fresh=False)
    s, r = find_row(issuer, "6-row")
    texts = g3.row_texts(s, r) if r else []
    job.ok(r is not None and EN["origin_camera"] in texts, "133: saved with the camera icon after its name",
           seen=texts)
    s = manage(job, issuer, "6")
    labels = [lb for lb, _ in pills(s)]
    job.ok(EN["origin_camera"] in labels and EN["security_level_software"] in labels,
           "133/215: the pills Software (for StrongBox, §3) and Camera", seen=labels)
    back_to_list()


def step7(job):
    """247: a two-part export from the camera, in any order; a repeated part is reported; leaving discards it; one
    prompt imports both accounts once (F4)."""
    p = pi()
    if not job.feasibility.get("F4", {}).get("holds", False):
        raise NotFeasible("F4", job.feasibility.get("F4", {}).get("evidence", "not probed"))
    acc = [{"secret": SECRET["SHA1"][:26] + "AAAAAA", "name": unique("g5-ex1-"), "issuer": "G5Export1"},
           {"secret": SECRET["SHA256"][:26] + "AAAAAA", "name": unique("g5-ex2-"), "issuer": "G5Export2"}]
    parts = [qr.migration([acc[0]], 2, 0, 4711), qr.migration([acc[1]], 2, 1, 4711)]
    for a in acc:
        job.used(a["name"], a["issuer"], a["secret"])
    job.used(*parts)

    def scan(i, tag):
        kk.camera_shows(qr.scene(parts[i]))
        s = dump()
        nxt = s.first(text=EN["scan_next"], pkg=p) or s.first(text=EN["scan_again"], pkg=p)
        if nxt is not None:
            tap(nxt)
        else:
            camera_scan(job, qr.scene(parts[i]), tag)
        return wait(lambda s: s.has(regex=pat("import_batch_progress"), pkg=p) or
                    s.has(regex="^" + re.escape(EN["import_batch_duplicate"]), pkg=p) or is_import(s), 20,
                    tag=tag) or dump()

    for round_ in ("leave", "import"):
        mark = job.log.mark(f"G5 7 {round_}")
        kk.camera_shows(qr.scene(None))
        s = codes_view(f"7-{round_}")
        kk.camera_shows(qr.scene(parts[1]))
        tap(fab(s))
        s = wait(lambda s: s.has(regex=pat("import_batch_progress"), pkg=p), 20, tag=f"7-{round_}-part2") or dump()
        job.ok(progress(s, "import_batch_progress", 1, 2), f"247 ({round_}): part 2 first: 'Code 1 of 2 "
                                                                    f"scanned.'", seen=kk.texts_of(s, p)[:6])
        if round_ == "leave":
            s = scan(1, "7-repeat")
            job.ok(s.has(regex="^" + re.escape(EN["import_batch_duplicate"]), pkg=p),
                   "247: a repeated QR code: 'You already scanned this QR code.'", seen=kk.texts_of(s, p)[:6])
        s = scan(0, f"7-{round_}-part1")
        job.ok(is_import(s), f"247 ({round_}): both parts: the import screen", seen=screen_name(s))
        kk.camera_shows(qr.scene(None))
        if round_ == "leave":
            key(4)
            time.sleep(2)
            lines = lines_since(job, mark)
            job.ok(bool(grep(lines, r"TOTP: export discarded")) and not grep(lines, "TOTP: saved"),
                   "247: leaving discards the export", seen=short(grep(lines, "export")))
            continue
        s = dump()
        b = s.first(text=P("import_confirm_button", 2, 2), pkg=p)
        job.require(b is not None, f"the button {P('import_confirm_button', 2, 2)!r}")
        tap(b)
        how = ui.answer_prompt("7-prompt", timeout=20)
        s = wait(lambda s: s.has(text=P("import_done", 2, 2), pkg=p), 20, tag="7-done") or dump()
        job.ok(how is not None and s.has(text=P("import_done", 2, 2), pkg=p), "247: one prompt imports both: "
                                                                              "'2 codes imported.'",
               seen=kk.texts_of(s, p)[:6])
        ui.tap_text(s, text=EN["done"], pkg=p)
        lines = lines_since(job, mark)
        job.ok(len(grep(lines, r"TOTP: saved .*IMPORTED")) == 2, "247: each account imported once",
               seen=short(grep(lines, "TOTP: saved")))
        for a in acc:
            remember(a["issuer"], a["secret"], account=a["name"], origin="imported-camera")


def step8(job):
    """132 (rest): denied for good, "+" opens the text screen and the camera screen offers Open camera settings;
    then granted again."""
    p = pi()
    kk.camera_shows(qr.scene(None))
    fresh_camera_permission(job)
    for k in (1, 2):
        s = codes_view(f"8-deny-{k}") if k == 1 else dump()
        if k == 1:
            # KeltKey remembers that it asked before (step 6), so "+" takes the revoked permission as denied for
            # good and opens the text screen; its Use camera instead opens the camera screen, which asks (T21).
            tap(fab(s))
            s = wait(lambda s: is_text_screen(s) or is_camera_screen(s) or bool(permission_dialog(s)), 8) or dump()
            if is_text_screen(s):
                s, b = ui.scroll_to(text=EN["use_camera_instead"], pkg=p)
                tap(b)
        else:
            b = s.first(text=EN["camera_allow"], pkg=p)
            job.ok(b is not None and s.has(text=EN["camera_permission_needed"], pkg=p),
                   "132: after the first denial: 'KeltKey needs the camera …' and Allow camera")
            if b is not None:
                tap(b)
        s = wait(lambda s: bool(permission_dialog(s)), 8, tag=f"8-dialog-{k}") or dump()
        deny = [n for n in s.nodes if PERMS.search(n.pkg) and re.fullmatch(r"(?i)don.t allow|deny", n.label.strip())]
        job.require(bool(deny), f"denial {k}: the dialog's Don't allow")
        tap(deny[0])
        time.sleep(1.5)
    back_to_list()
    s = codes_view("8-plus")
    tap(fab(s))
    s = wait(lambda s: is_text_screen(s) or is_camera_screen(s) or bool(permission_dialog(s)), 8, tag="8-plus-target")
    s = s or dump()
    job.ok(is_text_screen(s), "132: denied for good, '+' opens the text screen", seen=screen_name(s))
    if is_text_screen(s):
        s, b = ui.scroll_to(text=EN["use_camera_instead"], pkg=p)
        tap(b)
        s = wait(is_camera_screen, 8, tag="8-camera") or dump()
    job.ok(is_camera_screen(s) and s.has(text=EN["camera_permission_denied"], pkg=p)
           and s.has(text=EN["open_camera_settings"], pkg=p),
           "132: the camera screen: 'Camera access is turned off' and Open camera settings")
    job.ok(not permission_dialog(s), "132: no dialog on the camera screen once denied for good")
    if ui.tap_text(s, text=EN["open_camera_settings"], pkg=p):
        time.sleep(3)
        capture("8-settings")
        job.ok(ui.top_package() != p, "132: Open camera settings opens Android's settings", seen=ui.top_package())
        for _ in range(3):
            if ui.top_package() == p:
                break
            key(4)
            time.sleep(1)
    grant_camera(job)
    back_to_list()
    s = codes_view("8-granted")
    tap(fab(s))
    s = wait(lambda s: is_camera_screen(s) or is_text_screen(s), 8, tag="8-granted-plus") or dump()
    job.ok(is_camera_screen(s) and not s.has(text=EN["camera_permission_denied"], pkg=p),
           "132: granted again, '+' opens the camera screen with the scanner", seen=screen_name(s))
    back_to_list()


def message_screen(job, mark, want, tag, button):
    s = wait(lambda s: s.has(text=want, pkg=pi()), 20, tag=tag) or dump()
    job.ok(s.has(text=want, pkg=pi()) and s.has(text=button, pkg=pi()), f"{tag}: {want!r} with {button!r}",
           seen=kk.texts_of(s, pi())[:6])
    return s


# Two static sub-checks (maintainer decision 2026-12-15), each a committed picture with a valid QR code that ZXing
# core 3.5.4's QRCodeReader with HybridBinarizer and TRY_HARDER, KeltKey's first try, misses, while ZXing's Decoder on
# the same matrix and ZXing with PURE_BARCODE (and zxing-cpp for the first) read them. KeltKey's second try with
# QRCodeMultiReader reads both (spec picture-reader-second-try).
# 156: the refused code that failed in run 49421034010 (G5 API 34): QRCodeReader throws FormatException; KeltKey must
#      answer qr_invalid_code ("cannot use"), not picture_no_qr.
# 154: a valid TOTP code (the QR of ZXING_MISS_154's link, qr.png size 480): QRCodeReader throws NotFoundException;
#      KeltKey must open the check screen with oathtool's code, not answer picture_no_qr.
HERE = os.path.dirname(os.path.abspath(__file__))
ZXING_MISS_156 = (os.path.join(HERE, "qr-zxing-miss-156.png"),
                  "7dac50cf2dc95f293d632ab6e9b4dfd5db03ccd3f4036290e0a9e9f4676dfc1c",
                  "otpauth://totp/G5Bad:g5-b-2957a0?secret=1")
ZXING_MISS_154_SECRET = "4QPQ7O7QCMD4LUJB734QBEHLPJDT3CUQ"
ZXING_MISS_154 = (os.path.join(HERE, "qr-zxing-miss-154.png"),
                  "5d4d0d8756f761e86f40cd7c03e4de1b25ffbb687f5ef27bd40979cb5ac744b3",
                  f"otpauth://totp/G5Miss:g5-miss-0036?secret={ZXING_MISS_154_SECRET}&issuer=G5Miss")


def static_picture(job, check, spec):
    """The committed picture of a static sub-check, with its SHA-256 checked and recorded."""
    path, sha, text = spec
    with open(path, "rb") as f:
        data = f.read()
    got = hashlib.sha256(data).hexdigest()
    job.used(text)
    job.info(f"{check} static {os.path.basename(path)}: SHA-256 {got}; ZXing 3.5.4's QRCodeReader misses this valid "
             f"code; KeltKey's second try must read it")
    job.require(got == sha, f"{check} static {os.path.basename(path)}: the committed picture", seen=got)
    return data


def step9(job):
    """154, 156, 140: a code from the gallery; pictures KeltKey refuses; QR codes KeltKey refuses (camera, F4)."""
    p = pi()
    clear_pictures(job)
    issuer, account = "G5Gallery", unique("g5-gal-")
    link = otpauth(issuer, account, SECRET["SHA512"][:26] + "BBBBBB")
    job.used(issuer, account, link)
    picture(job, "kk5-gallery.png", qr.png(link, size=480))
    time.sleep(1)
    for where in ("camera", "text"):
        if where == "camera":
            s = codes_view("9-camera")
            tap(fab(s))
            s = wait(is_camera_screen, 8) or dump()
        else:
            s = to_text_screen(job, "9-text")
        mark = job.log.mark(f"G5 9 picker {where}")
        s, b = ui.scroll_to(text=EN["use_picture_instead"], pkg=p)
        tap(b)
        s = wait(lambda s: any(PICKER.search(n.pkg) for n in s.nodes), 10, tag=f"9-picker-{where}") or dump()
        job.ok(any(PICKER.search(n.pkg) for n in s.nodes) and not permission_dialog(s),
               f"154: Use a picture instead on the {where} screen opens the photo picker without a permission request",
               seen=ui.top_package())
        key(4)
        time.sleep(1.5)
        s = dump()
        job.ok((is_camera_screen(s) if where == "camera" else is_text_screen(s)),
               f"154: a cancelled picker leaves the {where} screen as it was", seen=screen_name(s))
    mark = job.log.mark("G5 9 pick")
    s, b = ui.scroll_to(text=EN["use_picture_instead"], pkg=p)
    tap(b)
    picked = pick(job, "9-pick")
    s, code, t = check_screen(job, "9-pick")
    job.ok(picked and code is not None, "154: a picked code reaches the check screen", seen=screen_name(s))
    if code is not None:
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        d = after_save(job, "9")
        job.ok(d is not None and d.has(text=EN["picture_delete_code"], pkg=p),
               "154: the card to delete the picture (in Code saved, totp-codes M42)",
               seen=kk.texts_of(d, p)[:5] if d else None)
        remember(issuer, SECRET["SHA512"][:26] + "BBBBBB", account=account, origin="gallery")
        s = codes_view("9-saved", fresh=False)
        s = manage(job, issuer, "9")
        job.ok(EN["origin_gallery"] in [lb for lb, _ in pills(s)], "154: saved with the pill Gallery",
               seen=[lb for lb, _ in pills(s)])
        back_to_list()
    # 154, static sub-check: a valid TOTP code that ZXing 3.5.4's QRCodeReader misses (see ZXING_MISS_154).
    data = static_picture(job, "154", ZXING_MISS_154)
    clear_pictures(job)
    picture(job, "kk5-zxing-miss-154.png", data)
    to_text_screen(job, "9-zxing-miss-154")
    s, b = ui.scroll_to(text=EN["use_picture_instead"], pkg=p)
    tap(b)
    picked = pick(job, "9-zxing-miss-154")
    s, code, t = check_screen(job, "9-zxing-miss-154", timeout=15)
    ok, want = matches(code or "", ZXING_MISS_154_SECRET, "SHA1", t=t)
    job.ok(picked and code is not None and ok, "154 static kk5-zxing-miss-154.png: the picked valid code reaches the "
                                               "check screen with oathtool's code",
           seen=f"{code} vs {want}; {kk.texts_of(s, p)[:4]}")
    if code is not None:
        key(4)                              # not saved: the later steps count the saved codes
        time.sleep(1)
    else:
        ui.tap_text(s, text=EN["done"], pkg=p)
    # 156: refused pictures, through the picker.
    hotp = otpauth("G5Hotp", unique("g5-h-"), SECRET["SHA1"], kind="hotp")
    bad = f"otpauth://totp/G5Bad:{unique('g5-b-')}?secret=1"
    job.used(hotp, bad)
    miss = static_picture(job, "156", ZXING_MISS_156)
    for name, data, want in (("kk5-noqr.png", qr.blank(480), EN["picture_no_qr"]),
                             ("kk5-hotp.png", qr.png(hotp, size=480), EN["hotp_unsupported"]),
                             ("kk5-bad.png", qr.png(bad, size=480), EN["qr_invalid_code"]),
                             ("kk5-zxing-miss-156.png", miss, EN["qr_invalid_code"])):
        clear_pictures(job)
        picture(job, name, data)
        to_text_screen(job, f"9-{name}")
        mark = job.log.mark(f"G5 9 {name}")
        s, b = ui.scroll_to(text=EN["use_picture_instead"], pkg=p)
        tap(b)
        pick(job, f"9-{name}")
        s = message_screen(job, mark, want, f"156 {name}", EN["done"])
        job.ok(not s.has(text=EN["picture_delete_code"], pkg=p), f"156 {name}: no reminder card")
        lines = lines_since(job, mark)
        job.ok(not grep(lines, "TOTP: saved"), f"156 {name}: nothing saved", seen=short(grep(lines, "saved")))
        ui.tap_text(s, text=EN["done"], pkg=p)
    # 140: refused QR codes through the camera.
    if not job.feasibility.get("F4", {}).get("holds", False):
        raise NotFeasible("F4", "140 needs the camera: " + job.feasibility.get("F4", {}).get("evidence", "not probed"))
    url = "https://example.com/kk5"
    for data_text, want in ((hotp, EN["hotp_unsupported"]), (bad, EN["qr_invalid_code"]), (url, EN["qr_not_totp"])):
        kk.camera_shows(qr.scene(data_text))
        mark = job.log.mark("G5 9 camera")
        s = codes_view("9-cam")
        tap(fab(s))
        s = message_screen(job, mark, want, f"140 {data_text[:18]}", EN["scan_again"])
        lines = lines_since(job, mark)
        mine = [ln for _, ln in kk.app_lines(job.log, kk.uid_names(p), mark)]
        job.ok(not grep(lines, "TOTP: saved") and not any(data_text in ln for ln in mine),
               f"140 {data_text[:18]}: nothing saved, the scanned text not logged")
        kk.camera_shows(qr.scene(None))
        back_to_list()


def step10(job):
    """157, 158: one shared image opens KeltKey's check screen from any screen; reopening from the recents does not
    read it again; several shared images import as an export; 21 are refused; a rotation keeps the result."""
    p = pi()
    clear_pictures(job)
    issuer, account = "G5Shared", unique("g5-sh-")
    secret = SECRET["SHA256"][:26] + "CCCCCC"
    link = otpauth(issuer, account, secret)
    job.used(issuer, account, link)
    g3.main("10-start")
    g3.nav("nav_settings")
    time.sleep(1)
    key(3)
    mark = share(job, "kk5-shared.png", qr.png(link, size=480), "10-share")
    job.require(mark is not None, "the Files app shares the picture with KeltKey")
    s, code, t = check_screen(job, "10-share")
    if code is None and s.has(text=EN["picture_no_qr"], pkg=p):
        job.info("10: KeltKey found no QR code in the first share (run 48783540222 once); shared again")
        ui.tap_text(s, text=EN["done"], pkg=p)
        key(3)
        mark = share(job, "kk5-shared2.png", qr.png(link, size=480), "10-share-2")
        s, code, t = check_screen(job, "10-share-2")
    lines = lines_since(job, mark)
    job.ok(code is not None, "157: a shared image opens the check screen from the Settings tab",
           seen=f"{screen_name(s)}; {short(grep(lines, 'Receive|scanned'))}")
    job.ok(ui.top_package() == p, "157: in KeltKey's own window", seen=ui.top_package())
    if code is not None:
        ok, want = matches(code, secret, t=t)
        job.ok(ok, "157: the code equals oathtool's", seen=f"{code} vs {want}")
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        d = after_save(job, "10")
        job.ok(d is not None and d.has(text=EN["picture_delete_code"], pkg=p),
               "157: the card to delete the picture (in Code saved, totp-codes M42)",
               seen=kk.texts_of(d, p)[:5] if d else None)
        remember(issuer, secret, account=account, origin="shared")
        s = codes_view("10-saved", fresh=False)
        s, r = find_row(issuer)
        job.ok(r is not None and EN["origin_shared"] in g3.row_texts(s, r), "157: saved with the share icon",
               seen=g3.row_texts(s, r) if r else None)
        s = manage(job, issuer, "10")
        job.ok(EN["origin_shared"] in [lb for lb, _ in pills(s)], "157: the pill Shared",
               seen=[lb for lb, _ in pills(s)])
        back_to_list()
    # Reopening from the recents delivers the share again with FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY.
    back_to_list()
    uri = picture(job, "kk5-recents.png", qr.png(link, size=480))
    mark = am_share(job, uri, "10-recents", flags="0x00100000")
    time.sleep(2)
    lines = lines_since(job, mark)
    s = dump()
    job.ok(not grep(lines, r"Receive:") and not is_check(s), "157: a share delivered from the recents is not read "
                                                              "again", seen=short(grep(lines, "Receive")))
    # 158: an export shared from the Files app.
    clear_pictures(job)
    acc = [{"secret": SECRET["SHA512"][:26] + "DDDDDD", "name": unique("g5-fx1-"), "issuer": "G5Files1"},
           {"secret": SECRET["typed"][:26] + "DDDDDD", "name": unique("g5-fx2-"), "issuer": "G5Files2"}]
    for a in acc:
        job.used(a["name"], a["issuer"], a["secret"])
    for i, a in enumerate(acc):
        part = qr.migration([a], 2, i, 4812)
        job.used(part)
        picture(job, f"kk5-part{i + 1}.png", qr.png(part, size=480))
    mark = files_share(job, "kk5", "10-files")
    s = wait(is_import, 25, tag="10-files-import") or dump()
    job.ok(mark is not None and is_import(s), "158: an export shared from the Files app opens the import screen",
           seen=screen_name(s))
    if is_import(s):
        kk.rotate(1)
        s2 = capture("10-import-rotated")
        job.ok(is_import(s2), "158: a rotation keeps the result")
        kk.rotate(0)
        b = dump().first(text=P("import_confirm_button", 2, 2), pkg=p)
        if b is not None:
            tap(b)
            ui.answer_prompt("10-import-prompt", timeout=20)
            s = wait(lambda s: s.has(text=P("import_done", 2, 2), pkg=p), 20, tag="10-imported") or dump()
            job.ok(s.has(text=P("import_done", 2, 2), pkg=p), "158: imported as from the gallery: '2 codes imported.'")
            ui.tap_text(s, text=EN["done"], pkg=p)
            for a in acc:
                remember(a["issuer"], a["secret"], account=a["name"], origin="imported-shared")
    # 21 pictures.
    clear_pictures(job)
    for i in range(21):
        picture(job, f"kk5-many{i:02d}.png", qr.blank(32))
    mark = files_share(job, "kk5", "10-many")
    want = P("received_too_many", 20, 20)
    s = wait(lambda s: s.has(text=want, pkg=p), 25, tag="10-too-many") or dump()
    lines = lines_since(job, mark) if mark else []
    job.ok(s.has(text=want, pkg=p), f"158: 21 pictures: {want!r}", seen=kk.texts_of(s, p)[:5])
    job.ok(bool(grep(lines, r"Receive: 21 pictures")) and not grep(lines, r"picture unreadable|scanned"),
           "158: none is read", seen=short(grep(lines, "Receive|scanned")))
    kk.rotate(1)
    job.ok(dump().has(text=want, pkg=p), "158: a rotation keeps the result")
    kk.rotate(0)
    ui.tap_text(dump(), text=EN["done"], pkg=p)
    clear_pictures(job)


def recents_tasks():
    out = sh("dumpsys activity recents")
    return len(re.findall(rf"Recent #\d+: Task\{{[^}}]*A=\d+:{re.escape(pi())}", out)) or \
        len(re.findall(rf"realActivity=\{{?{re.escape(pi())}/", out))


def step11(job):
    """159, 219: links: a code reaches the check screen like a scanned one, an export is imported, HOTP and an
    invalid link are refused; nothing of a link is logged; no extra recents entry; Cancel saves nothing."""
    p = pi()
    issuer, account = "G5Link", unique("g5-ln-")
    secret = SECRET["SHA1"][:26] + "EEEEEE"
    link = otpauth(issuer, account, secret)
    job.used(issuer, account, secret, link)
    tasks_before = recents_tasks()
    # Cancel first: nothing saved.
    mark = send_link(job, link, "11-cancel")
    s, code, t = check_screen(job, "11-cancel")
    job.ok(code is not None, "219: the link opens the check screen with the code", seen=screen_name(s))
    if code is not None:
        ui.tap_text(s, text=EN["cancel"], pkg=p)
        time.sleep(2)
        lines = lines_since(job, mark)
        job.ok(not grep(lines, "TOTP: saved") and bool(grep(lines, "TOTP: discarded")), "219: Cancel saves nothing",
               seen=short(grep(lines, "TOTP:")))
    mark = send_link(job, link, "11-link")
    prompts = []
    end = time.time() + 30
    s = None
    while time.time() < end:
        d = dump()
        tt = kk.prompt_title(d)
        if tt:
            prompts.append(tt)
            ui.answer_prompt(None, timeout=10)
            continue
        if is_check(d) and shown_codes(d):
            s = capture("11-check")
            break
        time.sleep(1)
    s = s or dump()
    t = device_time()
    codes = shown_codes(s)
    job.ok(len(prompts) == 1 and bool(codes), "219: one prompt, then the code", seen=prompts)
    ok, want = matches(codes[0][0] if codes else "", secret, t=t)
    job.ok(ok, "219: the code equals oathtool's", seen=f"{codes[0][0] if codes else None} vs {want}")
    rem = s.first(regex="^" + re.escape(norm(EN["code_backup_reminder"])[:30]), pkg=p)
    conf = s.first(text=EN["code_confirm"], pkg=p)
    job.ok(rem is not None and conf is not None and rem.y2 <= conf.y1, "219: the backup reminder above Confirm")
    job.ok(s.has(text=EN["cancel"], pkg=p) and conf is not None, "219: Confirm and Cancel")
    if conf is not None:
        tap(conf)
        d = after_save(job, "11")
        job.ok(d is None, "219: no after-save dialog without a site icon offer",
               seen=kk.texts_of(d, p)[:5] if d else None)
        remember(issuer, secret, account=account, origin="link")
    s = codes_view("11-saved", fresh=False)
    s, r = find_row(issuer)
    job.ok(r is not None and EN["origin_shared"] in g3.row_texts(s, r) and not shown_codes(s),
           "219: saved with the origin Shared, its row closed", seen=g3.row_texts(s, r) if r else None)
    # An export link, HOTP and an invalid link.
    acc = {"secret": SECRET["SHA256"][:26] + "EEEEEE", "name": unique("g5-lx-"), "issuer": "G5LinkExport"}
    job.used(acc["name"], acc["issuer"], acc["secret"])
    export = qr.migration([acc])
    mark = send_link(job, export, "11-export")
    s = wait(is_import, 15, tag="11-import") or dump()
    job.ok(is_import(s), "159: an export link opens the import screen", seen=screen_name(s))
    b = s.first(text=P("import_confirm_button", 1, 1), pkg=p)
    if b is not None:
        tap(b)
        ui.answer_prompt("11-import-prompt", timeout=20)
        s = wait(lambda s: s.has(text=P("import_done", 1, 1), pkg=p), 20, tag="11-imported") or dump()
        job.ok(s.has(text=P("import_done", 1, 1), pkg=p), "159: the export is imported")
        ui.tap_text(s, text=EN["done"], pkg=p)
        remember(acc["issuer"], acc["secret"], account=acc["name"], origin="imported-link")
    hotp = otpauth("G5LinkHotp", unique("g5-lh-"), SECRET["SHA1"], kind="hotp")
    bad = f"otpauth://totp/G5LinkBad:{unique('g5-lb-')}?secret=1"
    for l, want in ((hotp, EN["hotp_unsupported"]), (bad, EN["link_invalid_code"])):
        mark = send_link(job, l, "11-refused")
        s = message_screen(job, mark, want, f"159 {l[:22]}", EN["done"])
        ui.tap_text(s, text=EN["done"], pkg=p)
    everything = "\n".join(ln for _, ln in kk.app_lines(job.log, kk.uid_names(p)))
    leaked = [x for x in (link, export, hotp, bad, secret) if x in everything]
    job.ok(not leaked, "159: KeltKey's log lines never show a link or its secret", seen=[x[:30] for x in leaked])
    tasks_after = recents_tasks()
    job.ok(tasks_after <= max(1, tasks_before), "159: the recents screen shows no extra KeltKey entry",
           seen=f"{tasks_before} -> {tasks_after}")
    job.info("219: a link from a code scanned with a camera app is the same VIEW intent; the emulator has no such app")


def check_by_link(job, tag, secret, issuer, answer=True, pin=False):
    """A link code on the check screen: (screen, code, prompt answered)."""
    account = unique(f"g5-{tag}-")
    link = otpauth(issuer, account, secret)
    job.used(issuer, account, link)
    if pin:
        wait_period(26)                     # the PIN takes longer than a fingerprint
    mark = send_link(job, link, tag)
    if not answer:
        return wait(lambda s: kk.prompt_title(s) is not None, 15) or dump(), None, mark
    ui.answer_prompt(f"{tag}-prompt", timeout=20, use_finger=not pin)
    s = wait(lambda s: is_check(s) and (bool(shown_codes(s)) or s.has(text=EN["show_new_code"], pkg=pi())), 15,
             tag=f"{tag}-check") or dump()
    if is_check(s) and not shown_codes(s) and s.has(text=EN["show_new_code"], pkg=pi()):
        job.info(f"{tag}: the code expired before it was read; Show new code")
        wait_period(26 if pin else 16)
        ui.tap_text(s, text=EN["show_new_code"], pkg=pi())
        ui.answer_prompt(f"{tag}-prompt-2", timeout=20, use_finger=not pin)
        s = wait(lambda s: is_check(s) and bool(shown_codes(s)), 15, tag=f"{tag}-check-2") or dump()
    codes = shown_codes(s)
    return s, (codes[0][0] if codes else None), mark


def cancel_prompt(s):
    """Cancels the biometric prompt with its close button (the scrim behind it also reads "Cancel")."""
    close = [n for n in s.nodes if n.pkg == kk.SYSTEMUI and n.rid.endswith("close_button")]
    tap(close[0]) if close else key(4)
    time.sleep(2)


def step12(job):
    """136, 218: expiry offers Show new code; a cancelled prompt Show code; Cancel, back, Home and a force-stop save
    nothing and discard the keys; the PIN works like a fingerprint; a shown code survives a switch to the browser."""
    p = pi()
    secret = SECRET["SHA512"][:26] + "FFFFFF"
    # Expiry.
    s, code, mark = check_by_link(job, "12-expiry", secret, "G5Expiry")
    job.require(code is not None, "the check screen with its code")
    left = 30 - device_time() % 30
    s = wait(lambda s: s.has(text=EN["show_new_code"], pkg=p), left + 8, interval=2, tag="12-expired") or dump()
    job.ok(s.has(text=EN["show_new_code"], pkg=p) and not shown_codes(s), "136: expiry offers Show new code")
    ui.tap_text(s, text=EN["cancel"], pkg=p)
    time.sleep(2)
    # A cancelled prompt.
    s, _, mark = check_by_link(job, "12-cancelled", secret, "G5Cancelled", answer=False)
    cancel_prompt(s)
    s = wait(lambda s: s.has(text=EN["show_code"], pkg=p), 10, tag="12-show-code") or dump()
    job.ok(s.has(text=EN["show_code"], pkg=p), "136/218: a cancelled prompt offers Show code")
    # Home after a cancelled prompt removes the check screen.
    key(3)
    time.sleep(2)
    kk.launcher_start(p)
    time.sleep(2)
    s = capture("12-home-after-cancel")
    lines = lines_since(job, mark)
    job.ok(not is_check(s) and bool(grep(lines, r"background with the secret .* discarding")),
           "218: Home after a cancelled prompt removes the check screen and discards the secret",
           seen=f"{screen_name(s)}; {short(grep(lines, 'TOTP:'))}")
    # Cancel, back and a force-stop with a code shown save nothing (Home keeps a shown code, R8.4, see below).
    for how in ("Cancel", "back", "force-stop"):
        s, code, mark = check_by_link(job, f"12-{how}", secret, f"G5Leave{how.replace('-', '')}")
        job.ok(code is not None, f"136: {how}: the check screen with its code")
        if how == "Cancel":
            ui.tap_text(s, text=EN["cancel"], pkg=p)
        elif how == "back":
            key(4)
        else:
            sh(f"am force-stop {p}")
        time.sleep(3)
        kk.launcher_start(p)
        time.sleep(3)
        s = dump()
        if kk.notice_shown(s, p):
            kk.to_main(p, f"12-{how}-main")
        lines = lines_since(job, mark)
        job.ok(not grep(lines, "TOTP: saved"), f"136: {how} saves nothing", seen=short(grep(lines, "TOTP:")))
        job.ok(bool(grep(lines, r"TOTP: discarded|discarding|cleanup removed [1-9]")),
               f"136: {how} discards the key" + (" (the next start removes its alias)" if how == "force-stop" else ""),
               seen=short(grep(lines, "TOTP:")))
        job.ok(not is_check(dump()), f"136: after {how} no check screen")
    # The PIN instead of the fingerprint.
    s, code, mark = check_by_link(job, "12-pin", secret, "G5Pin", pin=True)
    job.ok(code is not None, "218: the screen-lock PIN works like a fingerprint")
    # A shown code survives a switch to the browser.
    if code is not None:
        sh(f"am start -a android.intent.action.VIEW -d https://webauthn.io/ -p {kk.CHROME}")
        time.sleep(4)
        capture("12-browser")
        kk.launcher_start(p)
        time.sleep(2)
        s = capture("12-back-from-browser")
        job.ok(is_check(s) and (bool(shown_codes(s)) or s.has(text=EN["show_new_code"], pkg=p)),
               "218: a shown code survives a switch to the browser", seen=screen_name(s))
        ui.tap_text(s, text=EN["cancel"], pkg=p)
        sh(f"am force-stop {kk.CHROME}")


def import_entries(s):
    return kk.texts_of(s, pi())


def step13(job):
    """245, 246, 138: the import screen from a link: its codes and ignored entries with reasons, no prompt by
    itself; Cancel, a cancelled prompt and leaving import nothing; a confirmed prompt imports; an export with nothing
    to import shows only Done; a Google Authenticator export with duplicates."""
    p = pi()
    acc = [{"secret": SECRET["SHA1"][:26] + "GGGGGG", "name": unique("g5-ga1-"), "issuer": "G5Ga1"},
           {"secret": SECRET["SHA256"][:26] + "GGGGGG", "name": unique("g5-ga2-"), "issuer": "G5Ga2",
            "algorithm": "SHA256"},
           {"secret": SECRET["SHA512"][:26] + "GGGGGG", "name": unique("g5-gah-"), "issuer": "G5GaHotp",
            "type": "HOTP"}]
    for a in acc:
        job.used(a["name"], a["issuer"], a["secret"])
    export = qr.migration(acc)
    job.used(export)
    for how in ("Cancel", "cancelled prompt", "back"):
        mark = send_link(job, export, f"13-{how}")
        s = wait(is_import, 15, tag=f"13-{how.split()[0]}") or dump()
        if how == "Cancel":
            texts = import_entries(s)
            job.ok(is_import(s) and P("import_list_heading", 2, 2) in texts and P("import_ignored_heading", 1, 1) in texts,
                   "245: the import screen: 2 codes to import, 1 entry not imported", seen=texts[:10])
            job.ok(EN["import_ignored_hotp"] in texts, "245: the HOTP entry with its reason", seen=texts[:12])
            job.ok(kk.prompt_title(dump()) is None, "245: no prompt by itself")
            ui.tap_text(s, text=EN["cancel"], pkg=p)
        elif how == "cancelled prompt":
            tap_import(s, 2)
            d = wait(lambda s: kk.prompt_title(s) is not None, 10) or dump()
            cancel_prompt(d)
            s = capture("13-after-cancelled-prompt")
            job.info(f"after the cancelled prompt: {kk.texts_of(s, p)[:6]}")
            key(4)
        else:
            key(4)
        time.sleep(2)
        lines = lines_since(job, mark)
        job.ok(not grep(lines, "TOTP: saved"), f"245: {how} imports nothing", seen=short(grep(lines, "TOTP:")))
    for k in (1, 2):
        mark = send_link(job, export, f"13-import-{k}")
        s = wait(is_import, 15) or dump()
        tap_import(s, 2)
        ui.answer_prompt(f"13-prompt-{k}", timeout=20)
        s = wait(lambda s: s.has(text=P("import_done", 2, 2), pkg=p), 20, tag=f"13-done-{k}") or dump()
        job.ok(s.has(text=P("import_done", 2, 2), pkg=p), f"245/138: a confirmed prompt imports the listed codes "
                                                         f"({k})", seen=kk.texts_of(s, p)[:6])
        lines = lines_since(job, mark)
        job.ok(len(grep(lines, r"TOTP: saved .*IMPORTED")) == 2, f"138: two imported, the HOTP account skipped ({k})",
               seen=short(grep(lines, "TOTP: saved")))
        ui.tap_text(s, text=EN["done"], pkg=p)
    remember("G5Ga1", acc[0]["secret"], account=acc[0]["name"], origin="imported-link")
    s = codes_view("13-list", fresh=False)
    s = search("G5Ga1")
    rows = [n for n in s.find(text="G5Ga1", pkg=p) if not n.cls.endswith("EditText")]
    job.ok(len(rows) == 2, "138: duplicates are added: G5Ga1 twice", seen=len(rows))
    stamps = [n.label for n in s.nodes if n.pkg == p and STAMP.search(n.label) and not n.cls.endswith("EditText")]
    job.ok(len(stamps) == 2, "148: both duplicates show their creation stamp",
           seen=[g3.row_texts(s, g3.holder(s, n) or n) for n in rows])
    clear_search()
    # 246: nothing to import.
    only = qr.migration([acc[2]])
    job.used(only)
    mark = send_link(job, only, "13-nothing")
    s = wait(is_import, 15, tag="13-nothing") or dump()
    texts = import_entries(s)
    job.ok(s.has(text=EN["import_nothing"], pkg=p) and EN["import_ignored_hotp"] in texts,
           "246: 'This export holds no code …' with the entry and its reason", seen=texts[:8])
    job.ok(s.has(text=EN["done"], pkg=p) and not s.has(text=EN["cancel"], pkg=p) and kk.prompt_title(s) is None,
           "246: only Done, no prompt")
    ui.tap_text(s, text=EN["done"], pkg=p)


def step14(job):
    """248, 250, 251: shared parts and the camera into one import; rotation keeps the import screen and the prompt;
    Home during the prompt discards the export; another export, a single code or a HOTP link end an incomplete
    export."""
    p = pi()
    clear_pictures(job)
    acc = [{"secret": SECRET["typed"][:26] + f"HHHHH{c}", "name": unique(f"g5-m{c}-"), "issuer": f"G5Mix{c}"}
           for c in "ABC"]
    for a in acc:
        job.used(a["name"], a["issuer"], a["secret"])
    parts = [qr.migration([a], 3, i, 5150) for i, a in enumerate(acc)]
    job.used(*parts)
    pngs = [qr.png(pt, size=480) for pt in parts]
    mark = share(job, "kk5-mix0.png", pngs[0], "14-share1")
    s = wait(lambda s: progress(s, "received_batch_progress", 1, 3), 15, tag="14-1of3") or dump()
    job.ok(progress(s, "received_batch_progress", 1, 3), "248: one shared part: '1 of 3 QR codes …'",
           seen=kk.texts_of(s, p)[:5])
    mark2 = share(job, "kk5-mix1.png", pngs[1], "14-share2")
    s = wait(lambda s: progress(s, "received_batch_progress", 2, 3), 15, tag="14-2of3") or dump()
    job.ok(progress(s, "received_batch_progress", 2, 3), "248: shared one by one: '2 of 3 …'",
           seen=kk.texts_of(s, p)[:5])
    if job.feasibility.get("F4", {}).get("holds"):
        kk.camera_shows(qr.scene(parts[2]))
        ui.tap_text(s, text=EN["scan_next"], pkg=p)
        s = wait(is_import, 20, tag="14-camera-part") or dump()
        kk.camera_shows(qr.scene(None))
        job.ok(is_import(s), "248: the last part from the camera: one import screen", seen=screen_name(s))
    else:
        share(job, "kk5-mix2.png", pngs[2], "14-share3")
        s = wait(is_import, 20, tag="14-share3") or dump()
        job.ok(is_import(s), "248: the last part shared: one import screen (the camera is not feasible, F4)",
               seen=screen_name(s))
    # 250: Home during the prompt discards the export.
    if is_import(s):
        tap_import(s, 3)
        wait(lambda s: kk.prompt_title(s) is not None, 10, tag="14-prompt-home")
        mark = job.log.mark("G5 14 home")
        key(3)
        time.sleep(2)
        kk.launcher_start(p)
        time.sleep(2)
        s = capture("14-after-home")
        lines = lines_since(job, mark)
        job.ok(not is_import(s) and bool(grep(lines, r"TOTP: export discarded")) and not grep(lines, "TOTP: saved"),
               "250: Home during the prompt discards the export", seen=f"{screen_name(s)}; {short(grep(lines, 'TOTP'))}")
    # 250: a rotation keeps the import screen and the prompt; 248: several pictures at once.
    clear_pictures(job)
    for i, pt in enumerate(parts):
        picture(job, f"kk5-all{i}.png", qr.png(pt, size=480))
    mark = files_share(job, "kk5", "14-files")
    s = wait(is_import, 25, tag="14-files-import") or dump()
    job.ok(is_import(s), "248: the parts shared together: the import screen", seen=screen_name(s))
    if is_import(s):
        kk.rotate(1)
        job.ok(is_import(dump()), "250: a rotation keeps the import screen")
        kk.rotate(0)
        tap_import(dump(), 3)
        d = wait(lambda s: kk.prompt_title(s) is not None, 10) or dump()
        mark = job.log.mark("G5 14 rotate")
        kk.rotate(1)
        s = capture("14-prompt-rotated")
        lines = lines_since(job, mark)
        # A rotation ends the prompt's coroutine and keeps the import screen (import-confirmation T10).
        job.ok(is_import(s) and not grep(lines, r"TOTP: export discarded|TOTP: saved"),
               "250: a rotation during the prompt keeps the import screen and the export",
               seen=f"{screen_name(s)}; prompt {kk.prompt_title(s)!r}; {short(grep(lines, 'TOTP|prompt'))}")
        kk.rotate(0)
        if kk.prompt_title(dump()) is None:
            tap_import(dump(), 3)
        ui.answer_prompt("14-prompt", timeout=20)
        s = wait(lambda s: s.has(text=P("import_done", 3, 3), pkg=p), 20, tag="14-imported") or dump()
        job.ok(s.has(text=P("import_done", 3, 3), pkg=p), "248: '3 codes imported.'", seen=kk.texts_of(s, p)[:5])
        ui.tap_text(s, text=EN["done"], pkg=p)
    # 251: a single code and a HOTP link end an incomplete export; the next part starts a new one.
    clear_pictures(job)
    other = [qr.migration([a], 2, i, 6262) for i, a in enumerate(acc[:2])]
    job.used(*other)
    for ender in ("single code", "HOTP link", "another export"):
        mark = share(job, "kk5-r0.png", qr.png(other[0], size=480), f"14-{ender.split()[0]}")
        wait(lambda s: progress(s, "received_batch_progress", 1, 2), 15)
        if ender == "single code":
            s, code, _ = check_by_link(job, "14-single", SECRET["SHA1"][:26] + "IIIIII", "G5Single")
            ui.tap_text(dump(), text=EN["cancel"], pkg=p)
        elif ender == "HOTP link":
            send_link(job, otpauth("G5EndHotp", unique("g5-eh-"), SECRET["SHA1"], kind="hotp"), "14-hotp")
            s = wait(lambda s: s.has(text=EN["hotp_unsupported"], pkg=p), 15) or dump()
            # The message's Done ends the collection (import-confirmation R3.6, design §8).
            ui.tap_text(s, text=EN["done"], pkg=p)
        else:
            send_link(job, qr.migration([acc[2]], 2, 0, 7373), "14-another")
            s = wait(lambda s: progress(s, "received_batch_progress", 1, 2), 15) or dump()
        time.sleep(1)
        lines = lines_since(job, mark)
        job.ok(bool(grep(lines, r"TOTP: export (discarded|replaced)")), f"251: {ender} ends the incomplete export",
               seen=short(grep(lines, "export")))
        share(job, f"kk5-r1-{ender.split()[0]}.png", qr.png(other[1], size=480), f"14-next-{ender.split()[0]}")
        s = wait(lambda s: progress(s, "received_batch_progress", 1, 2) or is_import(s), 15,
                 tag=f"14-next-{ender.split()[0]}") or dump()
        job.ok(progress(s, "received_batch_progress", 1, 2), f"251: after {ender}, the next part starts a "
                                                                       f"new export: '1 of 2 …'",
               seen=kk.texts_of(s, p)[:4])
        back_to_list()


def step15(job):
    """278, 275, 147: Code saved with an image parameter; the Edit domain checkbox; the management screen."""
    p = pi()
    clear_pictures(job)
    issuer, account = "webauthn.io", unique("g5-img-")
    secret = SECRET["SHA1"][:26] + "JJJJJJ"
    link = otpauth(issuer, account, secret, image="https://webauthn.io/static/images/favicon.png")
    job.used(account, secret, link)
    mark = share(job, "kk5-image.png", qr.png(link, size=480), "15-share")
    s, code, t = check_screen(job, "15")
    job.require(code is not None, "the check screen of the picture's code")
    ui.tap_text(s, text=EN["code_confirm"], pkg=p)
    d = wait(lambda s: s.has(text=EN["after_save_title"], pkg=p), 15, tag="15-saved") or dump()
    texts = kk.texts_of(d, p)
    job.ok(d.has(text=EN["after_save_title"], pkg=p) and d.has(text=EN["picture_delete_code"], pkg=p)
           and d.has(text=EN["after_save_also"], pkg=p), "278: Code saved with the reminder and 'Also from this code:'",
           seen=texts[:8])
    dom = d.first(text=T("icon_offer_set_domain", "webauthn.io"), pkg=p)
    icon = d.first(regex="^" + re.escape(T("icon_offer_download_of", "webauthn.io")), pkg=p)
    job.ok(dom is not None and icon is not None and dom.cy < icon.cy, "278: the domain box before the icon box",
           seen=texts[:8])
    apply_ = d.first(text=EN["after_save_apply"], pkg=p)
    job.ok(apply_ is not None and not (g3.holder(d, apply_) or apply_).enabled and d.has(text=EN["after_save_skip"], pkg=p),
           "278: Skip and a disabled Apply")
    if dom is not None:
        tap(g3.holder(d, dom, checkable=True) or dom)
        d = dump()
        job.ok(d.has(text=EN["after_save_apply"], pkg=p) and (g3.holder(d, d.first(text=EN["after_save_apply"], pkg=p))
                                                               or d.first(text=EN["after_save_apply"], pkg=p)).enabled,
               "278: the domain alone gives Apply")
        tap(g3.holder(d, d.first(text=T("icon_offer_set_domain", "webauthn.io"), pkg=p), checkable=True))
    if icon is not None:
        tap(g3.holder(d, icon, checkable=True) or icon)
        d = dump()
        job.ok(d.has(text=EN["download"], pkg=p), "278: the icon box gives Download")
        tap(g3.holder(d, d.first(regex="^" + re.escape(T("icon_offer_download_of", "webauthn.io")), pkg=p),
                      checkable=True))
    mark = job.log.mark("G5 15 skip")
    ui.tap_text(dump(), text=EN["after_save_skip"], pkg=p)
    time.sleep(3)
    lines = lines_since(job, mark)
    job.ok(not grep(lines, r"Icon offer|Favicon"), "278: Skip applies nothing", seen=short(grep(lines, "Icon|Favicon")))
    remember(issuer, secret, account=account, origin="shared")
    # A picture without an icon offer: only the title, the reminder and OK.
    plain = otpauth("G5Plain", unique("g5-pl-"), SECRET["SHA1"][:26] + "KKKKKK")
    job.used(plain)
    share(job, "kk5-plain.png", qr.png(plain, size=480), "15-plain")
    s, code, t = check_screen(job, "15-plain")
    if code is not None:
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        d = wait(lambda s: s.has(text=EN["after_save_title"], pkg=p), 15, tag="15-plain-saved") or dump()
        texts = kk.texts_of(d, p)
        job.ok(d.has(text=EN["picture_delete_code"], pkg=p) and d.has(text=EN["picture_reminder_ok"], pkg=p)
               and not d.has(text=EN["after_save_skip"], pkg=p) and not d.has(text=EN["after_save_also"], pkg=p),
               "278: without an icon offer only the title, the reminder and OK", seen=texts[:6])
        key(4)
        time.sleep(1)
        job.ok(dump().has(text=EN["after_save_title"], pkg=p), "278: back does not close it; only OK does")
        ui.tap_text(dump(), text=EN["picture_reminder_ok"], pkg=p)
        remember("G5Plain", SECRET["SHA1"][:26] + "KKKKKK", origin="shared")
    # 275 and 147 on the management screen of webauthn.io's code.
    s = codes_view("15-list", fresh=False)
    s = manage(job, issuer, "15")
    labels = [lb for lb, _ in pills(s)]
    job.ok(EN["security_level_software"] in labels and EN["algorithm_sha1"] in labels and EN["origin_shared"] in labels,
           "147: the pills: Software, SHA-1, Shared", seen=labels)
    for lab in ("label_origin", "label_algorithm", "label_digits", "label_period", "code_label_created",
                "code_label_last_used", "label_domain", "code_label_scheduled_deletion"):
        job.ok(table_value(s, lab) is not None, f"147: the property {EN[lab]!r}", seen=table_value(s, lab))
    # Rename and Default.
    s, e = ui.scroll_to(desc=EN["code_edit_name"], pkg=p, up=False)
    if e is None:
        s, e = ui.scroll_to(text=EN["code_edit_name"], pkg=p, up=False)
    if job.ok(e is not None, "147: Edit name"):
        tap(e)
        d = wait(lambda s: s.has(text=EN["code_edit_name_title"], pkg=p) and s.first(cls="EditText", pkg=p), 8) or dump()
        f = d.first(cls="EditText", pkg=p)
        if f is not None:
            type_field(f, "G5Renamed")
            kk.hide_ime()
            ui.tap_text(dump(), text=EN["save"], pkg=p)
            time.sleep(1.5)
            job.ok(dump().has(text="G5Renamed", pkg=p), "147: rename")
            # An empty name: the button reads Default, which restores the name from the issuer.
            s, e = ui.scroll_to(desc=EN["code_edit_name"], pkg=p, up=False)
            tap(e)
            d = wait(lambda s: s.first(cls="EditText", pkg=p) is not None, 8) or dump()
            f = d.first(cls="EditText", pkg=p)
            if f is not None:
                clear_field(f)
                kk.hide_ime()
            d = capture("15-default")
            ok = ui.tap_text(d, text=EN["code_name_default"], pkg=p)
            time.sleep(1.5)
            s = capture("15-defaulted")
            job.ok(ok and not s.has(text="G5Renamed", pkg=p) and s.has(text=issuer, pkg=p),
                   "147: Default restores the name", seen=kk.texts_of(s, p)[:4])
    # 275: Edit domain.
    for attempt in range(2):
        s, ed = ui.scroll_to(text=EN["edit_domain"], pkg=p)
        if ed is None:
            s, ed = ui.scroll_to(desc=EN["edit_domain"], pkg=p)
        job.require(ed is not None, "Edit domain")
        tap(ed)
        d = wait(lambda s: s.has(text=EN["edit_domain_title"], pkg=p), 8, tag=f"15-domain-{attempt}") or dump()
        box = d.first(regex="^" + re.escape(T("icon_offer_download_of", "webauthn.io")), pkg=p) or \
            d.first(text=EN["icon_offer_download"], pkg=p)
        h = g3.holder(d, box, checkable=True) if box else None
        job.ok(h is not None and not h.checked, f"275: the box unticked at opening {attempt + 1}",
               seen=box.text if box else None)
        if attempt == 0:
            f = d.first(cls="EditText", pkg=p)
            type_field(f, "not a domain")
            d = dump()
            box = d.first(text=EN["icon_offer_download"], pkg=p)
            h = g3.holder(d, box, checkable=True) if box else None
            job.ok(box is not None and (h is None or not h.enabled), "275: disabled without a valid domain")
            ui.tap_text(d, text=EN["save"], pkg=p)
            d = dump()
            job.ok(d.has(text=EN["domain_error_invalid"], pkg=p), "147: an invalid domain is refused")
            f = d.first(cls="EditText", pkg=p)
            type_field(f, "webauthn.io")
            d = dump()
            job.ok(d.has(text=EN["save"], pkg=p) and not d.has(text=EN["download"], pkg=p), "275: Save without the tick")
            box = d.first(regex="^" + re.escape(T("icon_offer_download_of", "webauthn.io")), pkg=p)
            if box is not None:
                tap(g3.holder(d, box, checkable=True) or box)
            d = dump()
            job.ok(d.has(text=EN["download"], pkg=p), "275: Download with the tick")
            tap(g3.holder(d, box, checkable=True) or box)     # untick again
            mark = job.log.mark("G5 15 save")
            ui.tap_text(dump(), text=EN["save"], pkg=p)
            time.sleep(3)
            lines = lines_since(job, mark)
            job.ok(not grep(lines, r"Favicon|Icon offer"), "275: an unchanged domain without the tick downloads nothing",
                   seen=short(grep(lines, "Favicon|Icon")))
        else:
            box = d.first(regex="^" + re.escape(T("icon_offer_download_of", "webauthn.io")), pkg=p)
            if box is not None:
                tap(g3.holder(d, box, checkable=True) or box)
            mark = job.log.mark("G5 15 download")
            ui.tap_text(dump(), text=EN["download"], pkg=p)
            lines = wait_lines(job, mark, r"Favicon code", 12)
            job.ok(bool(grep(lines, r"Favicon code.*webauthn\.io")), "275/147: only a tick downloads: the domain "
                                                                      "fetches its icon",
                   seen=short(grep(lines, "Favicon|Icon")))
    # Clearing the domain restores the KeltKey icon.
    s, ed = ui.scroll_to(text=EN["edit_domain"], pkg=p)
    if ed is not None:
        tap(ed)
        d = wait(lambda s: s.has(text=EN["edit_domain_title"], pkg=p), 8) or dump()
        f = d.first(cls="EditText", pkg=p)
        type_field(f, "")
        ui.tap_text(dump(), text=EN["save"], pkg=p)
        time.sleep(2)
        s = capture("15-cleared")
        job.ok(table_value(s, "label_domain") == EN["domain_none"], "147: clearing the domain",
               seen=table_value(s, "label_domain"))
    job.info("147: an IDN cannot be typed: adb's input text takes no letters outside ASCII")
    back_to_list()


def domain_code(job, tag, domain):
    """A typed code with domain; True when saved."""
    issuer = f"G5Dom{tag}"
    r = add_typed(job, f"16-{tag}", SECRET["SHA256"][:24] + "LLLLLLLL", issuer, unique(f"g5-d{tag}-"), domain=domain)
    return issuer if r["saved"] else None


def step16(job):
    """306, 307, 308, 400: private hosts, a port other than 443, a private image host, hosts that are not globally
    reachable (IPv4)."""
    p = pi()
    for host in ("192-168-1-1.nip.io", "10-0-0-1.nip.io", "127-0-0-1.nip.io"):
        issuer = domain_code(job, host.split("-")[0], host)
        if not job.ok(issuer is not None, f"306: a code with the domain {host}"):
            continue
        s = codes_view(f"16-{host}", fresh=False)
        s = manage(job, issuer, f"16-{host}")
        mark = job.log.mark(f"G5 16 {host}")
        r = s.first(desc=EN["code_refresh_icon"], pkg=p)
        job.require(r is not None, "the icon's refresh")
        tap(r)
        d = dump()
        if d.has(text=EN["icon_tap_title"], pkg=p):
            ui.tap_text(d, text=EN["download"], pkg=p)
        s = wait(lambda s: s.has(desc=EN["code_refresh_icon"], pkg=p), 20, tag=f"16-{host}-done") or dump()
        time.sleep(2)
        lines = lines_since(job, mark)
        job.ok(bool(grep(lines, rf"none for {re.escape(host)}: .*PrivateAddress")),
               f"306: {host}: 'none for {host}: … PrivateAddress'", seen=short(grep(lines, "Favicon")))
        job.ok(not s.has(text=EN["passkey_icons_snackbar"], pkg=p) and s.has(desc=EN["code_refresh_icon"], pkg=p),
               f"306: {host}: the spinner ends with no message")
        back_to_list()
    # 307 and 308: links with an image parameter.
    for name, image, host, private in (("G5Port", "https://www.example.com:8443/logo.png", "example.com", False),
                                       ("G5PrivImg", "https://192-168-1-1.nip.io/logo.png", "192-168-1-1.nip.io", True)):
        link = otpauth("example.com", unique("g5-im-"),
                       SECRET["SHA512"][:24] + "MMMMMMMM", image=image)
        mark = send_link(job, link, f"16-{name}")
        s, code, t = check_screen(job, f"16-{name}")
        if not job.ok(code is not None, f"{name}: the check screen"):
            continue
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        d = wait(lambda s: s.has(text=EN["after_save_title"], pkg=p), 15, tag=f"16-{name}-saved") or dump()
        texts = kk.texts_of(d, p)
        if not private:
            job.ok(not any("8443" in x or re.search(r"www\.example\.com", x) for x in texts)
                   and any(T("icon_offer_download_of", "example.com") in x for x in texts),
                   "307: no picture download from port 8443; only the domain and icon of example.com", seen=texts)
            ui.tap_text(d, text=EN["after_save_skip"], pkg=p)
        else:
            box = d.first(regex="^" + re.escape(T("icon_offer_download_of", host)), pkg=p)
            job.ok(box is not None, f"308: the offer names {host}", seen=texts)
            if box is not None:
                tap(g3.holder(d, box, checkable=True) or box)
            mark = job.log.mark("G5 16 308")
            b = dump().first(text=EN["download"], pkg=p)
            if b is not None:
                tap(b)
            lines = wait_lines(job, mark, r"Icon offer|Favicon", 12)
            job.ok(bool(grep(lines, rf"no image from {re.escape(host)}: PrivateAddress")),
                   f"308: 'no image from {host}: PrivateAddress'", seen=short(grep(lines, "Icon offer|Favicon")))
        back_to_list()
    # 400: IPv4 hosts that are not globally reachable, as the code's image picture.
    for addr in ("198-18-0-1", "240-0-0-1", "192-0-2-1"):
        host = f"{addr}.nip.io"
        link = otpauth("example.org", unique("g5-g-"), SECRET["SHA1"][:24] + "NNNNNNNN",
                       image=f"https://{host}/logo.png")
        send_link(job, link, f"16-{addr}")
        s, code, t = check_screen(job, f"16-{addr}")
        if not job.ok(code is not None, f"400 {host}: the check screen"):
            continue
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        d = wait(lambda s: s.has(text=EN["after_save_title"], pkg=p), 15) or dump()
        box = d.first(regex="^" + re.escape(T("icon_offer_download_of", host)), pkg=p)
        if box is not None:
            tap(g3.holder(d, box, checkable=True) or box)
        mark = job.log.mark(f"G5 16 400 {addr}")
        b = dump().first(text=EN["download"], pkg=p)
        if b is not None:
            tap(b)
        lines = wait_lines(job, mark, r"Icon offer|Favicon", 12)
        job.ok(bool(grep(lines, rf"no image from {re.escape(host)}: PrivateAddress")),
               f"400: {host} ({addr.replace('-', '.')}) is not downloaded: PrivateAddress",
               seen=short(grep(lines, "Icon offer|Favicon")))
        back_to_list()
    job.info("400: the IPv6 hosts (64:ff9b::a00:1, 64:ff9b:1::808:808, 64:ff9b::808:808) are not run: the emulator's "
             "network has no IPv6, and nip.io names no IPv6 address")


def step17(job):
    """161, 166, 148, 244: origins and pills, the copies box, sorting and duplicates, the saved code in view."""
    p = pi()
    origins = {"typed": ("origin_typed", "origin_detail_typed", "copies_typed"),
               "camera": ("origin_camera", None, "copies_camera"),
               "gallery": ("origin_gallery", "origin_detail_gallery", "copies_gallery"),
               "shared": ("origin_shared", "origin_detail_shared_image", "copies_shared_image"),
               "link": ("origin_shared", "origin_detail_shared_link", "copies_shared_link"),
               "imported-link": ("origin_imported", "origin_detail_imported", "copies_imported_shared_link")}
    seen = set()
    for issuer, info in list(STATE["codes"].items()):
        o = info["origin"]
        if o not in origins or o in seen or issuer == "webauthn.io":
            continue
        seen.add(o)
        word, detail, copies = origins[o]
        s = codes_view(f"17-{o}", fresh=False)
        s, r = find_row(issuer)
        if not job.ok(r is not None, f"161 {o}: the row of {issuer}"):
            continue
        texts = g3.row_texts(s, r)
        if EN[word] not in texts:
            time.sleep(1)                   # the row's icon may join the tree a frame later
            s, r = find_row(issuer)
            texts = g3.row_texts(s, r) if r is not None else texts
        job.ok(EN[word] in texts, f"161 {o}: the origin icon after the name ({EN[word]})", seen=texts)
        s = manage(job, issuer, f"17-{o}")
        pl = dict(pills(s))
        job.ok(EN[word] in pl, f"161 {o}: the pill {EN[word]}", seen=list(pl))
        if EN[word] in pl:
            n = pl[EN[word]]
            frame = ui.raw_frame()
            label_x = n.x1 + ui.dp(8) + ui.dp(18)
            job.ok(ui.drawn(frame, n.x1 + ui.dp(6), n.y1 + ui.dp(8), label_x, n.y2 - ui.dp(8)) > 0.05,
                   f"166 {o}: the pill's icon before its word")
        if detail:
            job.ok(table_value(s, "label_origin") == norm(EN[detail]), f"166 {o}: Origin: {EN[detail]!r}",
                   seen=table_value(s, "label_origin"))
        s, c = ui.scroll_to(text=EN["copies_title"], pkg=p)
        job.ok(c is not None and not s.has(regex="^" + re.escape(norm(EN[copies])[:30]), pkg=p),
               f"166 {o}: the copies box, collapsed")
        if c is not None:
            tap(g3.holder(s, c) or c)
            time.sleep(1)
            s, x = ui.scroll_to(regex="^" + re.escape(norm(EN[copies])[:30]), pkg=p)
            job.ok(x is not None, f"166 {o}: expanded, it lists the copies of its origin ({EN[copies][:40]!r})")
        back_to_list()
    job.info(f"161: origins seen {sorted(seen)}")
    # 148: case- and accent-insensitive order.
    names = ["srtzeta", "SrtÄrger", "srtalpha", "SrtBeta"]
    for n in names:
        l = otpauth(n, unique("g5-o-"), SECRET["SHA1"][:24] + "OOOOOOOO")
        send_link(job, l, f"17-sort-{n[-4:]}")
        s, code, t = check_screen(job, f"17-sort-{n[-4:]}")
        if code is not None:
            ui.tap_text(s, text=EN["code_confirm"], pkg=p)
            after_save(job, "17-sort")
    s = codes_view("17-sort", fresh=False)
    s = search("srt")
    order = [n.text for n in sorted(s.nodes, key=lambda n: n.y1) if n.pkg == p and n.text in names]
    for _ in range(4):
        ui.swipe_up(0.4)
        s2 = dump()
        order += [n.text for n in sorted(s2.nodes, key=lambda n: n.y1) if n.pkg == p and n.text in names
                  and n.text not in order]
    job.ok(order == ["srtalpha", "SrtÄrger", "SrtBeta", "srtzeta"], "148: sorted case- and accent-insensitively",
           seen=order)
    clear_search()
    # 244: a search that hides the saved row is cleared; an off-screen row is jumped to; a visible one is not.
    s = codes_view("17-244", fresh=False)
    search("G5SHA512")
    mark = send_link(job, otpauth("G5InView", unique("g5-v-"), SECRET["SHA256"][:24] + "PPPPPPPP"), "17-hidden")
    s, code, t = check_screen(job, "17-hidden")
    if code is not None:
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        after_save(job, "17-hidden")
        time.sleep(2)
        lines = kk.app_lines(job.log, kk.uid_names(p), mark)
        dbg = [ln for _, ln in lines if "Codes:" in ln]
        s = dump()
        f = s.first(cls="EditText", pkg=p)
        job.ok(any("search cleared" in ln for ln in dbg) and (f is None or f.text in ("", EN["codes_search_hint"])),
               "244: a search that hides the new row is cleared without a message", seen=short(dbg))
        job.ok(s.has(text="G5InView", pkg=p), "244: the new row in view")
    mark = send_link(job, otpauth("G5ZZZLast", unique("g5-z-"), SECRET["SHA512"][:24] + "PPPPPPPP"), "17-offscreen")
    s, code, t = check_screen(job, "17-offscreen")
    if code is not None:
        ui.tap_text(s, text=EN["code_confirm"], pkg=p)
        after_save(job, "17-offscreen")
        time.sleep(2)
        dbg = [ln for _, ln in kk.app_lines(job.log, kk.uid_names(p), mark) if "Codes:" in ln]
        s = capture("17-offscreen-saved")
        job.ok(any("jump to saved row" in ln or "saved row in view" in ln for ln in dbg) and s.has(text="G5ZZZLast", pkg=p),
               "244: the saved row is brought into view (jumped to when off-screen)", seen=short(dbg))


def step18(job):
    """145: swipes and the delete icon trash codes into the Codes view's Trash; an open ghost row shows the red
    warning; restore and Delete now with its prompt."""
    p = pi()
    a, b = "G5SHA512", "G5SHA256"
    s = codes_view("18-list")
    s = search(a)                           # the row at the top, away from the + button
    r = row(s, a)
    job.require(r is not None, f"the row of {a}")
    mark = job.log.mark("G5 18 swipe")
    swipe_code(job, a, f"145: the swipe of {a} into the trash", lambda s, lines: g3.moved(lines), first=(s, r))
    clear_search()
    s = manage(job, b, "18-b")
    ui.tap_text(s, desc=EN["code_delete"], pkg=p) or ui.tap_text(s, text=EN["code_delete"], pkg=p)
    time.sleep(2)
    lines = lines_since(job, mark)
    job.ok(len(grep(lines, r"Trash: code \S+ moved to the trash")) == 2, "145: a swipe and the delete icon trash two "
                                                                          "codes", seen=short(grep(lines, "Trash")))
    s = back_to_list()
    s, h = ui.scroll_to(regex=pat("codes_recently_deleted_header"), pkg=p)
    job.ok(h is not None and h.text == T("codes_recently_deleted_header", 2), "145: the Codes view's own Trash (2)",
           seen=h.text if h else None)
    if h is not None and not row(dump(), a):
        tap(g3.holder(s, h) or h)
        time.sleep(1)
    s, code, _ = open_row(job, a, "18-ghost")
    s = dump()
    job.ok(code is not None, "145: a trashed code can be opened")
    job.info("145: the open ghost row's red warning is drawn under FLAG_SECURE; its text is not in the tree "
             "(clearAndSetSemantics), so only the shown code is read")
    tap_title = [n for n in s.find(text=app(), pkg=p) if n.cy < ui.size()[1] * 0.15]
    if tap_title:
        tap(tap_title[0])
    # Restore one.
    s = search(a)
    r = row(s, a)
    if r is not None:
        mark = job.log.mark("G5 18 restore")
        swipe_code(job, a, f"145: the swipe of {a} out of the trash", lambda s, lines: g3.restored(lines),
                   towards_start=False, first=(s, r))
        lines = lines_since(job, mark)
        job.ok(bool(grep(lines, r"Trash: code \S+ restored")), "145: a swipe restores", seen=short(grep(lines, "Trash")))
    clear_search()
    # Delete now with its prompt.
    s, r = find_row(b)
    if job.ok(r is not None, f"145: {b} in the trash"):
        s = manage(job, b, "18-delete-now")
        mark = job.log.mark("G5 18 delete now")
        ok = ui.tap_text(s, desc=EN["code_delete_now"], pkg=p) or ui.tap_text(s, text=EN["code_delete_now"], pkg=p)
        title = None
        if ok:
            d = wait(lambda s: kk.prompt_title(s) is not None, 10, tag="18-prompt") or dump()
            title = kk.prompt_title(d)
            ui.answer_prompt(None, timeout=15)
            time.sleep(2)
        lines = lines_since(job, mark)
        job.ok(title == T("prompt_delete_code_title", b), f"145: Delete now's prompt {T('prompt_delete_code_title', b)!r}",
               seen=title)
        job.ok(bool(grep(lines, r"Trash: code \S+ deleted for good")), "145: Delete now deletes it for good",
               seen=short(grep(lines, "Trash")))
        STATE["codes"].pop(b, None)
    back_to_list()


def nav_row(s):
    """The navigation bar's labels, left to right (the lowest row of Passkeys, Codes and Settings texts)."""
    names = (EN["nav_passkeys"], EN["nav_codes"], EN["nav_settings"])
    cand = [n for n in s.nodes if n.pkg == pi() and n.text in names]
    if not cand:
        return []
    low = max(n.cy for n in cand)
    return [n.text for n in sorted(cand, key=lambda n: n.cx) if abs(n.cy - low) <= ui.dp(8)]


def segments():
    """The Start view control's buttons, scrolled into view above the navigation bar: (screen, [(label, node,
    the button's node)])."""
    p = pi()
    s, hd = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p)
    for _ in range(3):
        s = dump()
        names = (EN["nav_passkeys"], EN["nav_codes"])
        texts = [n for n in s.nodes if n.pkg == p and n.text in names]
        low = max((n.cy for n in texts), default=0)
        head = s.first(text=EN["settings_start_view_heading"], pkg=p)
        nxt = s.first(text=EN["settings_hardware_heading"], pkg=p)
        segs = [n for n in texts if n.cy < low - ui.dp(24) and (head is None or n.cy > head.cy)
                and (nxt is None or n.cy < nxt.cy)]
        if len(segs) == 2:
            return s, [(n.text, n, g3.holder(s, n, checkable=True) or g3.holder(s, n) or n) for n in segs]
        ui.swipe_up(0.25)
    return s, []


def step19(job):
    """182, 183, 184: TOTP codes off and on; shares and links while off; Start view."""
    p = pi()
    label = T("settings_totp_toggle", EN["product_name"])
    s = codes_view("19-before")
    before = sorted({n.text for n in s.nodes if n.pkg == p and n.text.startswith("G5")})
    # 184 first: the default and Codes as start view.
    g3.settings("19-settings")
    s, hd = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p)
    if hd is not None:
        tap(g3.holder(s, hd) or hd)
        time.sleep(1)
    s = capture("19-start-view")
    job.ok(s.has(regex="^" + re.escape(T("settings_start_view", EN["product_name"])[:30]), pkg=p),
           "184: the Start view section's explanation")
    s, segs = segments()
    capture("19-segments")
    selected = [lb for lb, n, b in segs if b.checked or b.selected]
    job.ok([lb for lb, _, _ in sorted(segs, key=lambda x: x[1].cx)] == [EN["nav_passkeys"], EN["nav_codes"]]
           and selected == [EN["nav_passkeys"]], "184: Passkeys | Codes with Passkeys selected after installation",
           seen=(selected, [lb for lb, _, _ in segs]))
    codes_btn = [b for lb, n, b in segs if lb == EN["nav_codes"]]
    if codes_btn:
        tap(codes_btn[0])
        time.sleep(1)
    kk.start(p)
    s = kk.to_main(p, "19-fresh-codes")
    job.ok(s.has(desc=EN["add_code"], pkg=p), "184: with Codes, a fresh start opens Codes")
    # 182: off.
    g3.settings("19-off")
    g3.set_switch(job, label, False, "19-off-switch")
    s = dump()
    items = nav_row(s)
    job.ok(items == [EN["nav_passkeys"], EN["nav_settings"]], "182: off, the bar reads Passkeys, Settings", seen=items)
    s, segs = segments()
    capture("19-segments-off")
    job.ok(len(segs) == 2 and all(not b.enabled for _, _, b in segs), "182: the Start view control disabled",
           seen=[(lb, b.enabled) for lb, _, b in segs])
    s, hw = ui.scroll_to(text=EN["settings_hardware_heading"], pkg=p)
    r = s.first(text=EN["hardware_retest"], pkg=p)
    job.ok(r is None or (g3.holder(s, r) or r).enabled, "182: Hardware capabilities stays enabled")
    s, hd = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p, up=False)
    explained = "^" + re.escape(T("settings_start_view", EN["product_name"])[:30])
    if hd is not None:
        was = s.has(regex=explained, pkg=p)
        tap(g3.holder(s, hd) or hd)
        time.sleep(1)
        s, _ = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p)
        ui.swipe_up(0.2)
        now = dump().has(regex=explained, pkg=p)
        job.ok(was != now, "182: its header still expands and collapses", seen=(was, now))
    kk.start(p)
    s = kk.to_main(p, "19-fresh-off")
    sel = [n.text for n in s.nodes if n.pkg == p and n.selected and n.text in (EN["nav_passkeys"], EN["nav_codes"])]
    job.ok(not s.has(desc=EN["add_code"], pkg=p), "184: with TOTP codes off, a fresh start opens Passkeys", seen=sel)
    s = dump()
    ui.tap_text(s, desc=EN["info_title"], pkg=p)
    time.sleep(2)
    s = capture("19-info")
    tabs = [n.text for n in s.nodes if n.pkg == p and n.text in (EN["product_name"], EN["nav_passkeys"], EN["nav_codes"])
            and n.cy < ui.size()[1] * 0.3]
    job.ok(len(set(tabs)) == 3, "182: the Info page keeps its three tabs", seen=tabs)
    key(4)
    # 183: shares and links while off.
    clear_pictures(job)
    link = otpauth("G5Off", unique("g5-off-"), SECRET["SHA1"][:24] + "QQQQQQQQ")
    for what in ("a shared picture", "an otpauth link", "an otpauth-migration link"):
        if what == "a shared picture":
            mark = share(job, "kk5-off.png", qr.png(link, size=480), "19-share") or job.log.mark("G5 19 no share")
        elif what == "an otpauth link":
            mark = send_link(job, link, "19-link")
        else:
            mark = send_link(job, qr.migration([{"secret": SECRET["SHA1"], "name": unique("g5-om-"),
                                                 "issuer": "G5OffExport"}]), "19-migration")
        time.sleep(2)
        s = capture(f"19-{what.split()[-1]}")
        lines = lines_since(job, mark)
        job.ok(kk.main_shown(s, p) and bool(grep(lines, r"Receive: dropped \(TOTP codes turned off\)")),
               f"183: {what} opens the start view and adds nothing", seen=short(grep(lines, "Receive")))
    # On again: every code back unchanged.
    g3.settings("19-on")
    g3.set_switch(job, label, True, "19-on-switch")
    s = codes_view("19-after")
    after = sorted({n.text for n in s.nodes if n.pkg == p and n.text.startswith("G5")})
    job.ok(after == before, "182: on again, every code is back unchanged", seen=(before, after))
    # The start view back to Passkeys.
    g3.settings("19-reset")
    s, hd = ui.scroll_to(text=EN["settings_start_view_heading"], pkg=p)
    s, segs = segments()
    pk = [b for lb, _, b in segs if lb == EN["nav_passkeys"]]
    if pk:
        tap(pk[0])


def step20(job):
    """150: RTL pass of the Codes view, an open row, the check screen."""
    p = pi()
    w, _ = ui.size()
    name = "G5SHA1" if "G5SHA1" in STATE["codes"] else next(iter(STATE["codes"]), None)
    job.require(name is not None, "a code")

    def layout(texts, tag):
        out = {}
        g3.main(f"{tag}-main")
        kk.nav(p, "^" + re.escape(texts["nav_codes"]) + "$")
        time.sleep(1)
        capture(f"{tag}-codes")
        search(name)                        # the row at the top, clear of the + button
        s, r = find_row(name, f"{tag}-row")
        f = s.first(desc=texts["add_code"], pkg=p)
        out["fab"] = (f.x1, f.y1, f.x2, f.y2) if f else None
        out["row"] = (r.x1, r.y1, r.x2, r.y2) if r else None
        m = [n for n in s.nodes if n.pkg == p and n.desc == texts["code_manage"] and r and r.y1 <= n.cy <= r.y2]
        out["manage"] = (m[0].x1, m[0].y1, m[0].x2, m[0].y2) if m else None
        t = next((n for n in s.find(text=name, pkg=p) if not n.cls.endswith("EditText")), None)
        out["name"] = (t.x1, t.y1, t.x2, t.y2) if t else None
        if r is not None:
            s, _, _ = open_row(job, name, f"{tag}-open")
            c = shown_codes(s)
            out["code"] = (c[0][1].x1, c[0][1].y1, c[0][1].x2, c[0][1].y2) if c else None
            tt = [n for n in s.find(text=app(), pkg=p) if n.cy < ui.size()[1] * 0.15]
            if tt:
                tap(tt[0])
        clear_search()
        link = otpauth("G5Rtl", unique(f"g5-{tag}-"), SECRET["SHA256"][:24] + "RRRRRRRR")
        send_link(job, link, f"20-{tag}")
        ui.answer_prompt(None, timeout=20)
        s = wait(lambda s: s.has(text=texts["check_title"], pkg=p), 15, tag=f"{tag}-check") or dump()
        b = s.first(desc=texts["back"], pkg=p)
        out["back"] = (b.x1, b.y1, b.x2, b.y2) if b else None
        c = s.first(text=texts["code_confirm"], pkg=p)
        out["confirm"] = (c.x1, c.y1, c.x2, c.y2) if c else None
        ui.tap_text(s, text=texts["cancel"], pkg=p)
        return out

    def mirrored(what, en, ar, start_only=False):
        tol = ui.dp(16)
        if en is None or ar is None:
            return job.ok(False, f"150: {what} found in both languages", seen=(en, ar))
        d1 = abs(en[0] - (w - ar[2]))
        d2 = 0 if start_only else abs(en[2] - (w - ar[0]))
        return job.ok(d1 <= tol and d2 <= tol, f"150: {what} mirrored", seen=f"en {en[0]}–{en[2]}, ar {ar[0]}–{ar[2]}")

    en = layout(EN, "20-en")
    kk.app_locale(p, "ar")
    try:
        ar = layout(AR, "20-ar")
        # A swipe towards the start (to the right in RTL) trashes; the restore swipe goes back.
        g3.main("20-ar-swipe")
        kk.nav(p, "^" + re.escape(AR["nav_codes"]) + "$")
        time.sleep(1)
        s, r = find_row(name)
        mark = job.log.mark("G5 20 rtl swipe")
        if r is not None:
            swipe_code(job, name, f"150: the RTL swipe of {name} into the trash", lambda s, lines: g3.moved(lines),
                       rtl=True, first=(s, r))
            lines = lines_since(job, mark)
            job.ok(bool(grep(lines, r"Trash: code \S+ moved to the trash")), "150: in RTL a swipe to the right trashes",
                   seen=short(grep(lines, "Trash")))
            s, h = ui.scroll_to(regex="^" + g3.pattern(kk.AR_RAW["codes_recently_deleted_header"]), pkg=p)
            if h is not None:
                tap(g3.holder(s, h) or h)
                time.sleep(1)
            s, r = find_row(name)
            if r is not None:
                swipe_code(job, name, f"150: the RTL swipe of {name} out of the trash",
                           lambda s, lines: g3.restored(lines), towards_start=False, rtl=True, first=(s, r))
                job.ok(bool(grep(lines_since(job, mark), r"Trash: code \S+ restored")),
                       "150: in RTL the swipe to the left restores")
    finally:
        kk.app_locale(p, "")
    job.info(f"bounds en {en}; ar {ar}")
    mirrored("the + button", en.get("fab"), ar.get("fab"))
    mirrored("the row's … control", en.get("manage"), ar.get("manage"))
    mirrored("the row's name (its start)", en.get("name"), ar.get("name"), start_only=True)
    mirrored("the open row's code (its start)", en.get("code"), ar.get("code"), start_only=True)
    mirrored("the check screen's back arrow", en.get("back"), ar.get("back"))
    job.info("150: the countdown bar's direction cannot be read: FLAG_SECURE blacks the screenshots while a code shows")


# ---------------------------------------------------------------- parts (emulator-checks-split M6)

def setup_device(job):
    """Step 1's device state: the camera granted and showing no code, no picture of the group."""
    grant_camera(job)
    kk.camera_shows(qr.scene(None))
    clear_pictures(job)


def setup_typed(job):
    """Step 1's typed codes G5SHA1, G5SHA256 and G5SHA512, each remembered."""
    for alg in ("SHA1", "SHA256", "SHA512"):
        issuer, account = f"G5{alg}", unique(f"g5-{alg.lower()}-")
        r = add_typed(job, f"setup-{alg}", SECRET[alg], issuer, account, alg=alg)
        if not r["saved"]:
            raise SetupFailed(f"the typed code {issuer} was not saved: {short(grep(r['lines'], 'TOTP:'))}")
    back_to_list()
    job.info("setup: the typed codes G5SHA1, G5SHA256 and G5SHA512")


def setup_confirm(job, tag, origin, mark, s, code):
    """Confirms the code of the check screen s; SetupFailed naming its origin when none is shown or it is not
    saved."""
    if code is None:
        raise SetupFailed(f"the {origin} code: no code on the check screen ({screen_name(s)})")
    ui.tap_text(s, text=EN["code_confirm"], pkg=pi())
    after_save(job, tag)
    lines = wait_lines(job, mark, r"TOTP: saved", 10)
    if not grep(lines, r"TOTP: saved"):
        raise SetupFailed(f"the {origin} code was not saved: {short(grep(lines, 'TOTP:'))}")
    back_to_list()


def setup_scanned(job, tag, timeout=40):
    """The camera screen after "+", until the check screen shows its code, answering each prompt; (screen, code)."""
    end = time.time() + timeout
    while time.time() < end:
        d = dump()
        if kk.prompt_title(d):
            ui.answer_prompt(None, timeout=10)
            continue
        if is_check(d) and (shown_codes(d) or d.has(text=EN["show_new_code"], pkg=pi())):
            break
        time.sleep(1)
    s = capture(f"{tag}-check")
    if is_check(s) and not shown_codes(s) and s.has(text=EN["show_new_code"], pkg=pi()):
        wait_period()
        ui.tap_text(s, text=EN["show_new_code"], pkg=pi())
        ui.answer_prompt(f"{tag}-prompt-2", timeout=20)
        s = wait(lambda s: bool(shown_codes(s)), 15, tag=f"{tag}-check-2") or dump()
    codes = shown_codes(s) if is_check(s) else []
    return s, (codes[0][0] if codes else None)


def setup_origins(job, fill):
    """One code of each origin step 17 reads, made as its step makes it and remembered with its origin: camera (step
    6), gallery (step 9's valid picture), shared image (step 10), link and imported link (step 11, an export link that
    also holds fill further codes)."""
    p = pi()
    # Camera, as step 6 (the permission granted, so "+" opens the scanner at once).
    issuer, account = "G5Camera", unique("g5-cam-")
    link = otpauth(issuer, account, SECRET["SHA256"], alg="SHA256")
    job.used(issuer, account, link)
    kk.camera_shows(qr.scene(link))
    s = codes_view("setup-camera-list")
    mark = job.log.mark("G5 setup camera")
    wait_period(24)
    tap(fab(s))
    s, code = setup_scanned(job, "setup-camera")
    if code is None:
        job.info("setup: nothing scanned in 40 s; the camera screen opened anew (Home and back)")
        wait_period()
        camera_scan(job, qr.scene(link), "setup-camera-rescan")
        s, code = setup_scanned(job, "setup-camera-2")
    kk.camera_shows(qr.scene(None))
    setup_confirm(job, "setup-camera", "camera", mark, s, code)
    remember(issuer, SECRET["SHA256"], "SHA256", account=account, origin="camera")
    # Gallery, as step 9's valid picture; shared image, as step 10. KeltKey's picture reader misses some valid
    # codes (step 9's static pictures), so a picture it reads no code from is made again with another account name.
    for origin in ("gallery", "shared"):
        for attempt in (1, 2, 3):
            tag = f"setup-{origin}-{attempt}"
            if origin == "gallery":
                issuer, account, secret = "G5Gallery", unique(f"g5-gal{attempt}-"), SECRET["SHA512"][:26] + "BBBBBB"
            else:
                issuer, account, secret = "G5Shared", unique(f"g5-sh{attempt}-"), SECRET["SHA256"][:26] + "CCCCCC"
            link = otpauth(issuer, account, secret)
            job.used(issuer, account, link)
            data = qr.png(link, size=480)
            clear_pictures(job)
            if origin == "gallery":
                picture(job, "kk5-gallery.png", data)
                time.sleep(1)
                to_text_screen(job, tag)
                s, b = ui.scroll_to(text=EN["use_picture_instead"], pkg=p)
                if b is None:
                    raise SetupFailed(f"the gallery code: no {EN['use_picture_instead']!r} on the text screen")
                mark = job.log.mark(f"G5 {tag}")
                tap(b)
                pick(job, tag)
            else:
                key(3)
                mark = share(job, "kk5-shared.png", data, tag)
                if mark is None:
                    raise SetupFailed("the shared code: the Files app did not share the picture with KeltKey")
            s, code, _ = check_screen(job, tag)
            if code is not None or attempt == 3 or not s.has(text=EN["picture_no_qr"], pkg=p):
                break
            job.info(f"setup: KeltKey found no QR code in the {origin} picture of {account}; made again")
            ui.tap_text(s, text=EN["done"], pkg=p)
            back_to_list()
        setup_confirm(job, tag, origin, mark, s, code)
        remember(issuer, secret, account=account, origin=origin)
        clear_pictures(job)
    # Link, as step 11.
    issuer, account = "G5Link", unique("g5-ln-")
    secret = SECRET["SHA1"][:26] + "EEEEEE"
    link = otpauth(issuer, account, secret)
    job.used(issuer, account, secret, link)
    mark = send_link(job, link, "setup-link")
    s, code, _ = check_screen(job, "setup-link")
    setup_confirm(job, "setup-link", "link", mark, s, code)
    remember(issuer, secret, account=account, origin="link")
    # Imported link, as step 11's export; the export also holds the further codes that make the Codes list as long
    # as by step 17 of a whole run (codes the earlier steps import), so that 244's last row is off screen.
    acc = [{"secret": SECRET["SHA256"][:26] + "EEEEEE", "name": unique("g5-lx-"), "issuer": "G5LinkExport"}]
    acc += [{"secret": SECRET["typed"][:24] + "FFFFFF" + chr(ord("A") + k) + "A", "name": unique(f"g5-fill{k:02d}-"),
             "issuer": f"G5Fill{k:02d}"} for k in range(1, fill + 1)]
    for a in acc:
        job.used(a["name"], a["issuer"], a["secret"])
    export = qr.migration(acc)
    job.used(export)
    mark = send_link(job, export, "setup-export")
    s = wait(is_import, 15, tag="setup-import") or dump()
    if not is_import(s) or not tap_import(s, len(acc)):
        raise SetupFailed(f"the imported-link codes: no import screen with {len(acc)} codes ({screen_name(s)})")
    ui.answer_prompt("setup-import-prompt", timeout=20)
    done = P("import_done", len(acc), len(acc))
    s = wait(lambda s: s.has(text=done, pkg=p), 20, tag="setup-imported")
    saved = grep(lines_since(job, mark), r"TOTP: saved")
    if s is None or len(saved) != len(acc):
        raise SetupFailed(f"the imported-link codes: {len(saved)} of {len(acc)} imported")
    ui.tap_text(s, text=EN["done"], pkg=p)
    for a in acc:
        remember(a["issuer"], a["secret"], account=a["name"], origin="imported-link")
    back_to_list()
    job.info(f"setup: one code each from the camera, the gallery, a shared image and a link, and an export link with "
             f"{len(acc)} codes")


def part_b(job):
    """G5b's start state (steps 6-12): step 1's device state; steps 6-12 read no earlier code."""
    setup_device(job)


def part_c(job):
    """G5c's start state (steps 13-16): step 1's device state; steps 13-16 read no earlier code."""
    setup_device(job)


# The Codes list's length by step 17 of a whole run: 244's last row is then off screen.
CODES_BY_STEP_17 = 20


def part_d(job):
    """G5d's start state (steps 17-20): step 1's device state and typed codes, a code of each origin step 17 reads,
    CODES_BY_STEP_17 codes in all."""
    setup_device(job)
    setup_typed(job)
    setup_origins(job, CODES_BY_STEP_17 - 3 - 5)


def part_e(job):
    """G5e's start state (steps 21-25): step 1's device state; steps 21-25 read no earlier code."""
    setup_device(job)


def settled(fn):
    """The step after leftovers of the one before are gone: a biometric prompt still shown, the camera's picture."""
    def run(job):
        for _ in range(3):
            s = dump()
            if not any(n.pkg == kk.SYSTEMUI and (kk.prompt_title(s) or n.text == "Enter" or n.desc == "Enter")
                       for n in s.nodes):
                break
            key(4)
            time.sleep(1.5)
        kk.camera_shows(qr.scene(None))
        kk.rotate(0)
        return fn(job)
    run.__doc__ = fn.__doc__
    return run


STEPS = [
    Step(1, ["408", "134"], "Typed codes for SHA-1, SHA-256 and SHA-512 are saved in software and match oathtool",
         fn=settled(step1)),
    Step(2, ["137", "274"], "The typing form's validation; a typed domain downloads nothing", fn=settled(step2)),
    Step(3, ["141", "221"], "Showing a code: open and close rules, Last used, a bar on every row", depends=("1",),
         fn=settled(step3)),
    Step(4, ["142", "143", "144"], "Rotation and Home with an open row; FLAG_SECURE; the clipboard cleared",
         depends=("1",), feasibility="F5", fn=settled(step4)),
    Step(5, ["130"], "Each view keeps its own search text; empty after a force-stop", depends=("1",), fn=settled(step5)),
    Step(6, ["132", "133", "215"],
         "The camera permission at once; a scanned code reaches the check screen; Confirm saves it",
         feasibility="F4", fn=settled(step6)),
    Step(7, ["247"], "Camera, multi-part export", feasibility="F4", fn=settled(step7)),
    Step(8, ["132"], "Permission denied for good: + opens the text screen, Open camera settings; then granted again",
         feasibility="F4", fn=settled(step8)),
    Step(9, ["154", "156", "140"], "From the gallery; refused pictures; refused QR codes", fn=settled(step9)),
    Step(10, ["157", "158"], "One shared image; several; 21 refused", fn=settled(step10)),
    Step(11, ["159", "219"], "Links; a link code through the check screen", fn=settled(step11)),
    Step(12, ["136", "218"],
         "Expiry, cancelled prompt, cancel, back, Home, force-stop; the PIN; a switch to the browser", fn=settled(step12)),
    Step(13, ["245", "246", "138"], "The import screen from a link; nothing to import; a Google Authenticator export",
         fn=settled(step13)),
    Step(14, ["248", "250", "251"],
         "Pictures and shares into one import; rotation and Home during the prompt; replaced exports", fn=settled(step14)),
    Step(15, ["278", "275", "147"], "Code saved with an image parameter; Edit domain; the management screen",
         fn=settled(step15)),
    Step(16, ["306", "307", "308", "400"],
         "Private hosts, a port other than 443, a private image host, hosts not globally reachable", fn=settled(step16)),
    Step(17, ["161", "166", "148", "244"],
         "Origins and pills, the copies box, sorting and duplicates, the saved code in view", fn=settled(step17)),
    Step(18, ["145"], "The codes trash", depends=("1",), fn=settled(step18)),
    Step(19, ["182", "183", "184"], "TOTP codes off and on; shares and links while off; Start view", fn=settled(step19)),
    Step(20, ["150"], "RTL pass of the Codes view, open rows, the check screen", depends=("1",), fn=settled(step20)),
    Step(21, ["493"], "Copy and cut in the secret field", fn=settled(step21)),
    Step(22, ["494"], "No typed character is revealed", api="34", fn=settled(step22)),
    Step(23, ["500"], "The text screen's secure window", fn=settled(step23)),
    Step(24, ["511"], "Leaving a secret screen", fn=settled(step24)),
    Step(25, ["512"], "Opening a secret screen", fn=settled(step25)),
]

# The setup of each part after the first (emulator-checks-split M6); run.py runs it after the shared setup.
PART_SETUP = {"b": part_b, "c": part_c, "d": part_d, "e": part_e}
