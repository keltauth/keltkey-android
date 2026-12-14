"""KeltKey helpers of emulator-checks (emulator-checks M17, M18), standard library only: the app's texts by resource
name, the packages of the builds under test, starting and navigating the app, the device state (screen lock,
fingerprint, provider, app language), TOTP codes and webauthn.io in Chrome.

Texts come from the checked-out commit's strings.xml (values/ for English, values-ar/ for the RTL pass, M8, T7), so a
changed text needs no change here. Package names come from $APKS/apks.json, which the job apks writes.
"""

import base64
import hmac
import json
import os
import re
import secrets
import struct
import subprocess
import threading
import time
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
import zlib

import ui
from steps import SiteUnavailable
from ui import adb, sh, dump, capture, wait, tap, key, type_text

MAIN = "app.keltkey.ui.MainActivity"
SERVICE = "app.keltkey.provider.KeltKeyCredentialProviderService"
CHROME = "com.android.chrome"
SYSTEMUI = "com.android.systemui"
WEBAUTHN_IO = "https://webauthn.io/"
RUN_ID = os.environ.get("GITHUB_RUN_ID", "local")
# This job's mark in every account name sent to a site: group, API level and a random part drawn once per job, so
# names never collide between the jobs of a run, re-runs, local runs or other users of webauthn.io, which keeps a
# registration's options under the user name alone (two jobs registering one name at the same time overwrite each
# other's challenge).
JOB = f"{os.environ.get('GROUP', 'gx').lower()}a{os.environ.get('API', '0')}-{secrets.token_hex(3)}"
APKS = os.environ.get("APKS", "apks")
RES = os.path.join(os.environ.get("GITHUB_WORKSPACE", "."), "app", "src", "main", "res")
# The picture the emulator's back camera shows in G5 (boot.sh starts it with -camera-back imagefile:‹this›, F4).
CAMERA = os.path.join(os.environ.get("GITHUB_WORKSPACE", "."), "_camera", "scene.png")


# ---------------------------------------------------------------- texts and packages

def strings(folder, product="KeltKey"):
    """name -> text of app/src/main/res/‹folder›/strings.xml, with Android's escapes resolved and %1$s and %2$s as
    the product name (plurals are left out). With product None the placeholders stay, for fmt()."""
    root = ET.parse(os.path.join(RES, folder, "strings.xml")).getroot()
    out = {}
    for el in root.findall("string"):
        t = unescape("".join(el.itertext()))
        if product is not None:
            t = t.replace("%1$s", product).replace("%2$s", product)
        out[el.get("name")] = t
    return out


def unescape(t):
    t = t.replace("\\'", "'").replace('\\"', '"').replace("\\n", "\n")
    return re.sub(r"\\u([0-9a-fA-F]{4})", lambda m: chr(int(m.group(1), 16)), t)


def plurals(folder):
    """name -> {quantity: text} of the plurals of ‹folder›/strings.xml, placeholders kept (for fmt())."""
    root = ET.parse(os.path.join(RES, folder, "strings.xml")).getroot()
    return {el.get("name"): {i.get("quantity"): unescape("".join(i.itertext())) for i in el.findall("item")}
            for el in root.findall("plurals")}


def fmt(text, *args):
    """Fills a resource's placeholders (%1$s, %2$d, %s, %d) in order with args."""
    for k, a in enumerate(args, 1):
        text = re.sub(rf"%{k}\$[sd]", lambda m: str(a), text)
    for a in args:
        text = re.sub(r"%[sd]", lambda m: str(a), text, count=1)
    return text


EN = strings("values")
AR = strings("values-ar")
# With placeholders, for the texts that name the build's app_name (for example status_disabled) or take a number.
EN_RAW = strings("values", None)
AR_RAW = strings("values-ar", None)


def norm(t):
    return t.replace("\u2060", "").strip()


def apks():
    """name -> {file, package, label, sha256} of apks.json: D, N, R, I, probe, probe-2, slots, slots-2, ..."""
    with open(os.path.join(APKS, "apks.json"), encoding="utf-8") as f:
        return json.load(f)


def pkg(name):
    return apks()[name]["package"]


def label(name):
    """The build's app_name (its launcher label), from aapt2 badging in apks.json."""
    return apks()[name]["label"]


def apk(name):
    return os.path.join(APKS, apks()[name]["file"])


def install(name):
    """adb install -r of one APK of apks.json; True on success."""
    out = adb("install", "-r", apk(name), check=False, timeout=300)
    return "Success" in out, out.strip()[-200:]


# ---------------------------------------------------------------- the device

def prepare(job):
    """Before the setup: animations off, the screen on and unlocked, rotation fixed, light mode; the device's build
    and Chrome's version into device.txt."""
    for k in ("window_animation_scale", "transition_animation_scale", "animator_duration_scale"):
        sh(f"settings put global {k} 0")
    sh("svc power stayon true")
    sh("settings put system screen_off_timeout 1800000")
    key(224)
    sh("wm dismiss-keyguard")
    sh("settings put system accelerometer_rotation 0")
    sh("settings put system user_rotation 0")
    night(False)
    if sh("getprop ro.build.version.sdk").strip() == "34":
        # With API 34's image's entry of Google Play services' credential service, Android 14's
        # isEnabledCredentialProviderService throws a NullPointerException, so KeltKey reads its status as unknown.
        # Without that entry a provider that is turned off reads as off (turned on, it still throws; G2 names that).
        # Chrome 113 offers no provider on API 34 anyway.
        cur = sh("settings get secure credential_service").strip()
        rest = [c for c in cur.split(":") if c and c != "null" and not c.startswith("com.google.android.gms/")]
        if rest:
            sh(f"settings put secure credential_service '{':'.join(rest)}'")
        else:
            sh("settings delete secure credential_service")
        job.info(f"API 34: credential_service {cur!r} -> {sh('settings get secure credential_service').strip()!r}")
    with open(ui.path("device.txt"), "w") as f:
        for p in ("ro.build.fingerprint", "ro.build.version.release", "ro.build.version.sdk", "ro.build.id",
                  "ro.product.model", "ro.build.type"):
            f.write(f"{p}={sh('getprop ' + p).strip()}\n")
        f.write(sh(f"dumpsys package {CHROME} | grep -m1 versionName"))
        f.write(sh("pm list packages | grep -i -E 'talkback|accessibility'"))
    job.info("device: " + open(ui.path("device.txt")).read().replace("\n", "; "))


def set_pin(job):
    out = sh(f"locksettings set-pin {ui.PIN}").strip()
    job.info(f"locksettings set-pin: {out}")
    return "set" in out.lower()


def has_lock():
    """Whether a screen lock is set: without one, `locksettings verify` succeeds with no old credential."""
    return "verified successfully" not in sh("locksettings verify").lower()


def clear_lock(job):
    out = sh(f"locksettings clear --old {ui.PIN}").strip()
    job.info(f"locksettings clear: {out}")
    return out


def enroll_fingerprint(job):
    """Enrols one fingerprint through Android's settings with the emulator's finger; True when Android counts one."""
    sh("am start -a android.settings.FINGERPRINT_ENROLL")
    time.sleep(3)
    done = False
    n = 0
    end = time.time() + 150
    while time.time() < end:
        s = dump()
        n += 1
        if n % 5 == 1:
            capture(f"setup-fingerprint-{n:02d}")
        labels = [x.label for x in s.nodes]
        if any(re.search(r"(?i)keeps stopping|isn.t responding", t) for t in labels):
            # Another app's crash dialog (for example Digital Wellbeing's on a fresh image) over the enrolment.
            capture(f"setup-fingerprint-crash-{n:02d}")
            ui.tap_text(s, regex=r"(?i)^(close app|wait)$")
            sh("am start -a android.settings.FINGERPRINT_ENROLL")
            time.sleep(3)
            continue
        pw = [x for x in s.nodes if x.password or (x.cls.endswith("EditText") and x.pkg == "com.android.settings")]
        if pw and not done:
            tap(pw[0])
            type_text(ui.PIN)
            key(66)
            time.sleep(2)
            continue
        if any(re.search(r"(?i)fingerprint added|^all set", t) for t in labels) or s.has(regex=r"(?i)^done$"):
            done = True
            capture("setup-fingerprint-added")
            ui.tap_text(s, regex=r"(?i)^done$")
            break
        b = [x for x in s.nodes if re.fullmatch(r"(?i)more|i agree|agree|next|start|continue|ok|got it|agree and continue",
                                                 x.label.strip()) and (x.clickable or x.cls.endswith("Button"))]
        if b:
            tap(b[0])
            continue
        ui.finger()
    out = sh("dumpsys fingerprint")
    with open(ui.path("fingerprint-dumpsys.txt"), "w") as f:
        f.write(out)
    m = re.search(r'"count"\s*:\s*(\d+)', out)
    count = int(m.group(1)) if m else 0
    job.info(f"fingerprint enrolment {'finished' if done else 'not confirmed'}; dumpsys fingerprint count={count}")
    key(3)
    return count >= 1


def enable_provider(job, package):
    """Turns package on as passkey provider (Additional services) through the secure setting."""
    cur = sh("settings get secure credential_service").strip()
    comp = f"{package}/{SERVICE}"
    if comp not in cur:
        new = comp if cur in ("", "null") else f"{cur}:{comp}"
        sh(f"settings put secure credential_service '{new}'")
    now = sh("settings get secure credential_service").strip()
    job.info(f"credential_service: {cur!r} -> {now!r}")
    return comp in now


def disable_provider(job, package):
    """Removes package from the passkey providers (Additional services)."""
    cur = sh("settings get secure credential_service").strip()
    comp = f"{package}/{SERVICE}"
    rest = [c for c in cur.split(":") if c and c != "null" and c != comp]
    if rest:
        sh(f"settings put secure credential_service '{':'.join(rest)}'")
    else:
        sh("settings delete secure credential_service")
    now = sh("settings get secure credential_service").strip()
    job.info(f"credential_service: {cur!r} -> {now!r}")
    return comp not in now


def provider_on(package):
    return f"{package}/{SERVICE}" in sh("settings get secure credential_service")


def grant_notifications(job, package):
    out = sh(f"pm grant {package} android.permission.POST_NOTIFICATIONS").strip()
    granted = "granted=true" in sh(f"dumpsys package {package} | grep POST_NOTIFICATIONS")
    job.info(f"pm grant {package} POST_NOTIFICATIONS: {out or 'ok'}; granted={granted}")
    return granted


def app_locale(package, tag):
    """The app language of package (T7), for example "ar"; "" for the system language."""
    sh(f"cmd locale set-app-locales {package} --locales '{tag}'")
    time.sleep(1)


def keyguard_unlock():
    if "isStatusBarKeyguard=true" in sh("dumpsys window | grep isStatusBarKeyguard") or \
            "mDreamingLockscreen=true" in sh("dumpsys window | grep mDreamingLockscreen"):
        key(224)
        key(82)
        ui.swipe_up(0.4)
        type_text(ui.PIN)
        key(66)


def night(on):
    sh(f"cmd uimode night {'yes' if on else 'no'}")
    time.sleep(3)


def rotate(quarter):
    sh("settings put system accelerometer_rotation 0")
    sh(f"settings put system user_rotation {quarter}")
    ui.ROTATION[0] = quarter
    time.sleep(3)


def uid(package):
    """The app's uid, from pm list packages -U; None when it is not installed."""
    m = re.search(rf"package:{re.escape(package)} uid:(\d+)", sh(f"pm list packages -U {package}"))
    return int(m.group(1)) if m else None


def pid(package):
    return sh(f"pidof {package}").strip()


def uid_names(package):
    """The package's uid as logcat's -v uid prints it: the number and the name u0_a‹n›; empty when not installed."""
    u = uid(package)
    if u is None:
        return set()
    return {str(u), f"u0_a{u - 10000}"} if 10000 <= u < 20000 else {str(u)}


KELTKEY = ("D", "N", "R", "I")


def keltkey_uids():
    """The uids of KeltKey's builds that are installed now (check 252)."""
    out = set()
    for name in KELTKEY:
        out |= uid_names(pkg(name))
    return out


def track(job):
    """Adds the uids of KeltKey's builds installed now to the job's (check 252 reads them at the end)."""
    job.uids |= keltkey_uids()


UID_LINE = re.compile(r"^\S+\s+\S+\s+(\S+)\s+\d+\s+\d+\s+[VDIWEF]\s+(.*?)\s*: ")


def app_lines(log, names, since=None, until=None):
    """The log lines between the marks whose uid is one of names: [(tag, line)]."""
    out = []
    for ln in log.lines(since, until, tag=None):
        m = UID_LINE.match(ln)
        if m and m.group(1) in names:
            out.append((m.group(2).strip(), ln))
    return out


def tagged(lines, tag="KeltKey"):
    return [ln for t, ln in lines if t == tag]


def texts_of(s, package):
    """The labels of the package's nodes, in tree order, without the invisible word joiner."""
    return [norm(n.label) for n in s.nodes if n.pkg == package and n.label]


def collect(package, swipes=10):
    """Scrolls the screen down to its end and back to the top; the package's labels seen, in order of appearance."""
    seen = []
    s = dump()
    for _ in range(swipes):
        new = [t for t in texts_of(s, package) if t not in seen]
        seen += new
        ui.swipe_up(0.5)
        s2 = dump()
        if texts_of(s2, package) == texts_of(s, package):
            break
        s = s2
    for _ in range(swipes):
        ui.swipe_down(0.6)
    return seen


def device_date():
    """The emulator's date (year, month, day) in its own time zone."""
    y, m, d = sh("date +%Y-%m-%d").strip().split("-")
    return int(y), int(m), int(d)


def camera_shows(data):
    """Replaces the picture of the emulator's back camera (G5, F4); it shows from the camera's next opening."""
    os.makedirs(os.path.dirname(CAMERA), exist_ok=True)
    tmp = CAMERA + ".tmp"
    with open(tmp, "wb") as f:
        f.write(data)
    os.replace(tmp, CAMERA)


def ime_shown():
    return "mInputShown=true" in sh("dumpsys input_method | grep mInputShown")


def hide_ime():
    if ime_shown():
        key(4)


# ---------------------------------------------------------------- pictures

def png(w, h, rows):
    """A PNG of RGB rows (bytes of 3*w each)."""
    raw = b"".join(b"\x00" + r for r in rows)

    def chunk(t, d):
        c = struct.pack(">I", len(d)) + t + d
        return c + struct.pack(">I", zlib.crc32(t + d) & 0xFFFFFFFF)
    return (b"\x89PNG\r\n\x1a\n" + chunk(b"IHDR", struct.pack(">IIBBBBB", w, h, 8, 2, 0, 0, 0))
            + chunk(b"IDAT", zlib.compress(raw, 6)) + chunk(b"IEND", b""))


def crop(frame, tag, x1, y1, x2, y2):
    """Writes the region of a raw frame as screens/‹tag›.png."""
    w, h, px = frame
    x1, y1, x2, y2 = max(0, x1), max(0, y1), min(w, x2), min(h, y2)
    rows = []
    for y in range(y1, y2):
        row = bytearray()
        for x in range(x1, x2):
            i = (y * w + x) * 4
            row += px[i:i + 3]
        rows.append(bytes(row))
    with open(ui.path("screens", f"{tag}.png"), "wb") as f:
        f.write(png(x2 - x1, y2 - y1, rows))


# ---------------------------------------------------------------- the app

def start(package, wait_launch=True):
    sh(f"am force-stop {package}")
    time.sleep(1)
    sh(f"am start {'-W ' if wait_launch else ''}-n {package}/{MAIN}")
    time.sleep(2)


def launcher_start(package):
    sh(f"monkey -p {package} -c android.intent.category.LAUNCHER 1")
    time.sleep(3)


def notice_shown(s, package, texts=EN):
    return s.has(text=texts["insecure_notice_heading"], pkg=package)


def main_shown(s, package):
    return s.has(desc=EN["info_title"], pkg=package) and s.has(text=EN["nav_passkeys"], pkg=package)


def to_main(package, tag, accept=True):
    """From a start of the app to its start view: past the insecure build's notice, the Welcome page (accepted when
    accept), the setup step and the notifications step. Returns the last screen; main_shown() tells whether it is
    the start view."""
    confirm = "^" + re.escape(EN["welcome_confirm"][:30])
    welcome = "|".join("^" + re.escape(EN[name][:30]) for name in ("welcome_confirm", "warning_heading", "info_tagline"))
    for _ in range(14):
        s = dump()
        if notice_shown(s, package) or notice_shown(s, package, AR):
            for label in (EN["insecure_notice_continue"], AR["insecure_notice_continue"]):
                if ui.tap_text(s, text=label, pkg=package):
                    break
            continue
        if accept and s.has(regex=welcome, pkg=package) and not main_shown(s, package):
            capture(f"{tag}-welcome")
            s, box = ui.scroll_to(regex=confirm, pkg=package)
            if box is None:
                continue
            holder = [n for n in s.nodes if n.pkg == package and n.checkable and n.y1 <= box.cy <= n.y2]
            if not (holder and holder[0].checked):
                tap(holder[0] if holder else box)
            s, b = ui.scroll_to(text=EN["continue_button"], pkg=package)
            capture(f"{tag}-welcome-confirmed")
            if b is not None:
                tap(b)
            time.sleep(2)
            continue
        if s.has(text=EN["notifications_step_heading"], pkg=package) and s.has(text=EN["not_now"], pkg=package):
            capture(f"{tag}-notifications-step")
            ui.tap_text(s, text=EN["not_now"], pkg=package)
            continue
        if s.has(text=EN["onboarding_setup_heading"], pkg=package) and s.has(text=EN["continue_button"], pkg=package):
            capture(f"{tag}-setup-step-continue")
            ui.tap_text(s, text=EN["continue_button"], pkg=package)
            continue
        if s.has(text=EN["onboarding_setup_heading"], pkg=package) and s.has(text=EN["open_passkey_settings"], pkg=package):
            # Continue shows only after the passkey settings were opened while the status is unknown.
            capture(f"{tag}-setup-step")
            ui.tap_text(s, text=EN["open_passkey_settings"], pkg=package)
            time.sleep(3)
            capture(f"{tag}-passkey-settings")
            key(4)
            time.sleep(2)
            if ui.top_package() != package:
                launcher_start(package)
            continue
        if main_shown(s, package):
            return s
        if not s.find(pkg=package):
            launcher_start(package)
        time.sleep(1.5)
    return dump()


def nav(package, label_regex):
    """Taps the bottom navigation item whose label matches."""
    s = dump()
    w, h = ui.size()
    low = [n for n in s.find(regex=label_regex, pkg=package) if n.cy > h * 0.8]
    if low:
        tap(max(low, key=lambda n: n.cy))   # the bar's item, not a control of the same name above it
        return True
    return False


def open_passkey(package, tag, username):
    """The detail screen of the passkey of username, from a fresh start; the screen, or None."""
    start(package)
    to_main(package, tag)
    nav(package, "^" + re.escape(EN["nav_passkeys"]) + "$")
    s = capture(f"{tag}-list")
    row = s.first(contains=username, pkg=package)
    if row is None:
        return None
    holder = [n for n in s.nodes if n.pkg == package and n.clickable and n.y1 <= row.cy <= n.y2]
    tap(holder[0] if holder else row)
    return wait(lambda s: s.has(text=EN["delete"], pkg=package) or s.has(text=EN["edit_name"], pkg=package)
                or s.has(text=EN["security_level_software"], pkg=package), 15, tag=f"{tag}-detail")


# ---------------------------------------------------------------- notifications, pictures and the probe

def notifications(package):
    """The package's posted notifications from `dumpsys notification --noredact`: [{title, text, channel, tag,
    icon, actions, block}], block being the record's whole dump."""
    out = []
    for block in sh("dumpsys notification --noredact").split("NotificationRecord(")[1:]:
        head = block.split("\n", 1)[0]
        if f"pkg={package} " not in head:
            continue
        title = re.search(r"android\.title=\S+ \((.*)\)\s*$", block, re.M)
        text = re.search(r"android\.text=\S+ \((.*)\)\s*$", block, re.M)
        channel = re.search(r"channel=(\S+)", block)
        tag = re.search(r" tag=(\S+)", head)
        icon = re.search(r"icon=Icon\(([^)]*)\)", block)
        actions = re.findall(r'^\s*\[\d+\] "([^"]*)"', block, re.M)
        out.append({"title": title.group(1) if title else "", "text": text.group(1) if text else "",
                    "channel": channel.group(1) if channel else "", "tag": tag.group(1) if tag else "",
                    "icon": icon.group(1) if icon else "", "actions": actions, "block": block[:4000]})
    return out


def push_picture(job, name, data):
    """Pushes a picture to /sdcard/Pictures and indexes it; returns its content:// URI (a file:// URI when the media
    store did not index it)."""
    local = ui.path("pictures", name)
    with open(local, "wb") as f:
        f.write(data)
    dest = f"/sdcard/Pictures/{name}"
    adb("push", local, dest, check=False)
    sh(f"am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file://{dest}")
    uri = None
    for _ in range(10):
        out = sh(f"content query --uri content://media/external/images/media --projection _id "
                 f"--where \"_display_name='{name}'\"")
        m = re.search(r"_id=(\d+)", out)
        if m:
            uri = f"content://media/external/images/media/{m.group(1)}"
            break
        time.sleep(1)
    job.info(f"picture {dest}: {uri or 'not indexed by the media store; file:// URI used'}")
    return uri or f"file://{dest}"


PROBE_ACTIVITY = "app.keltkey.testapp.probe.MainActivity"


def probe_start(job, probe, keltkey, rp_ids, button, origin="", create_rp_id="", credential_id="", tag="probe"):
    """Fills the probe's fields through its preferences (KeltKey's package, the rpIds, the origin, the create fields)
    and starts it; the screen with button on it, or None."""
    prefs = ("<?xml version='1.0' encoding='utf-8' standalone='yes' ?>\n<map>\n"
             f'    <string name="keltkey">{keltkey}</string>\n'
             f'    <string name="rp_ids">{chr(10).join(rp_ids)}</string>\n'
             f'    <string name="origin">{origin}</string>\n'
             f'    <string name="create_rp_id">{create_rp_id}</string>\n'
             f'    <string name="credential_id">{credential_id}</string>\n</map>\n')
    b64 = base64.b64encode(prefs.encode()).decode()
    sh(f"am force-stop {probe}")
    sh(f"echo {b64} | base64 -d | run-as {probe} sh -c 'mkdir -p shared_prefs && cat > shared_prefs/probe.xml'")
    sh(f"am start -W -n {probe}/{PROBE_ACTIVITY}")
    s = wait(lambda s: s.has(regex=rf"(?i)^{re.escape(button)}$", pkg=probe), 20, tag=f"{tag}-probe")
    if s is None:
        s, _ = ui.scroll_to(regex=rf"(?i)^{re.escape(button)}$", pkg=probe)
        if not s.has(regex=rf"(?i)^{re.escape(button)}$", pkg=probe):
            job.info(f"{tag}: the probe's button {button!r} not found")
            return None
    return s


def probe_ask(job, probe, keltkey, rp_ids, button="One after another", origin="", tag="probe"):
    """Fills the probe's fields through its preferences (KeltKey's package, the rpIds, the origin), starts it and taps
    button; returns the probe's result lines (tag KeltKeyProbe) of this request."""
    s = probe_start(job, probe, keltkey, rp_ids, button, origin, tag=tag)
    if s is None:
        return []
    fields = [n.text for n in s.nodes if n.pkg == probe and n.cls.endswith("EditText")]
    job.info(f"{tag}: probe fields {fields[:3]}")
    mark = job.log.mark(f"{tag} probe")
    ui.tap_text(s, regex=rf"(?i)^{re.escape(button)}$", pkg=probe)
    lines = []
    end = time.time() + 30
    while time.time() < end:
        lines = [ln for ln in job.log.lines(mark, tag="KeltKeyProbe")]
        if len(lines) >= len(rp_ids):
            break
        time.sleep(2)
    capture(f"{tag}-probe-result")
    job.info(f"{tag}: probe lines {[ln.split(': ', 1)[-1] for ln in lines]}")
    return lines


# ---------------------------------------------------------------- TOTP codes

def totp(secret_b32, t=None, step=30, digits=6, digest="sha1"):
    k = base64.b32decode(secret_b32)
    c = int((t if t is not None else time.time()) // step)
    d = hmac.new(k, struct.pack(">Q", c), digest).digest()
    o = d[-1] & 0x0F
    v = (struct.unpack(">I", d[o:o + 4])[0] & 0x7FFFFFFF) % (10 ** digits)
    return f"{v:0{digits}d}"


def oathtool(secret_b32, t, *options):
    """oathtool --totp -b at time t, with further options such as --totp=sha256 or -d 8."""
    r = subprocess.run(["oathtool", "--totp", "-b", f"--now=@{int(t)}", *options, secret_b32],
                       capture_output=True, text=True)
    return r.stdout.strip() or r.stderr.strip()


def add_code(job, package, secret, issuer, account, tag):
    """Adds a typed SHA-1 code through + and *Use text instead*, past the check screen; True when it is listed."""
    start(package)
    to_main(package, tag)
    nav(package, "^" + re.escape(EN["nav_codes"]) + "$")
    s = capture(f"{tag}-codes")
    tap(s.first(desc=EN["add_code"], pkg=package))
    time.sleep(2)
    for _ in range(3):
        s = dump()
        deny = s.first(regex=r"(?i)^don.t allow$")
        if deny is None:
            break
        tap(deny)
    s = dump()
    ui.tap_text(s, text=EN["use_text_instead"], pkg=package)
    s = capture(f"{tag}-text")
    fields = [n for n in s.nodes if n.pkg == package and n.cls.endswith("EditText")]
    if len(fields) < 3:
        job.info(f"{tag}: {len(fields)} text fields on the text screen")
        return False
    for field, value in zip(fields, (secret, issuer, account)):
        tap(field)
        type_text(value)
    hide_ime()
    s, n = ui.scroll_to(text=EN["continue_button"], pkg=package)
    tap(n)
    ui.answer_prompt(f"{tag}-prompt", timeout=20)
    s = wait(lambda s: s.has(text=EN["code_confirm"], pkg=package), 30, tag=f"{tag}-check")
    if s is None:
        return False
    ui.tap_text(s, text=EN["code_confirm"], pkg=package)
    s = wait(lambda s: s.has(text=EN["after_save_skip"], pkg=package) or s.has(desc=EN["add_code"], pkg=package), 15)
    if s is not None and s.has(text=EN["after_save_skip"], pkg=package):
        ui.tap_text(s, text=EN["after_save_skip"], pkg=package)
    s = capture(f"{tag}-listed")
    return s.has(contains=issuer, pkg=package)


# ---------------------------------------------------------------- webauthn.io in Chrome

WRAP = r"""
(() => {
  if (window.__kkWrapped) return 'already';
  window.__kkWrapped = true;
  // Kept in sessionStorage too, so a record survives webauthn.io's navigation after a sign-in.
  try { window.__kk = JSON.parse(sessionStorage.getItem('__kk') || '[]'); } catch (e) { window.__kk = []; }
  const save = () => { try { sessionStorage.setItem('__kk', JSON.stringify(window.__kk)); } catch (e) {} };
  const b64 = (buf) => { const u = new Uint8Array(buf); let s = ''; for (const x of u) s += String.fromCharCode(x); return btoa(s); };
  const cc = navigator.credentials;
  const oc = cc.create.bind(cc), og = cc.get.bind(cc);
  cc.create = async (o) => {
    const rec = { op: 'create', t: Date.now(), attestation: o && o.publicKey && o.publicKey.attestation,
                  user: o && o.publicKey && o.publicKey.user && o.publicKey.user.name,
                  rp: o && o.publicKey && o.publicKey.rp && o.publicKey.rp.id };
    window.__kk.push(rec); save();
    try {
      const c = await oc(o);
      rec.id = c.id; rec.type = c.type; rec.attachment = c.authenticatorAttachment;
      rec.attestationObject = b64(c.response.attestationObject);
      rec.clientDataJSON = b64(c.response.clientDataJSON);
      try { rec.ext = c.getClientExtensionResults(); } catch (e) {}
      rec.done = true; save();
      return c;
    } catch (e) { rec.error = String(e); rec.done = true; save(); throw e; }
  };
  cc.get = async (o) => {
    if (window.__kkNoConditional && o && o.mediation === 'conditional') {
      // The page's own autofill request is held here, so a create call of the harness is not "already pending".
      return new Promise((res, rej) => { if (o.signal) o.signal.addEventListener('abort', () => rej(new DOMException('aborted', 'AbortError'))); });
    }
    const rec = { op: 'get', t: Date.now(), mediation: o && o.mediation };
    window.__kk.push(rec); save();
    try {
      const c = await og(o);
      if (c && c.response) {
        rec.id = c.id; rec.authenticatorData = b64(c.response.authenticatorData);
        rec.userHandle = c.response.userHandle ? b64(c.response.userHandle) : null;
      }
      rec.done = true; save();
      return c;
    } catch (e) { rec.error = String(e); rec.done = true; save(); throw e; }
  };
  return 'wrapped';
})()
"""


SITE_ERROR = [""]


def site_answers(url=WEBAUTHN_IO):
    """Whether the test site answers from the runner (M7, R3.4): a HEAD request, then a GET as a browser sends it;
    SITE_ERROR[0] then names what each attempt saw (with the address the host resolves to)."""
    import socket
    host = re.sub(r"^https?://([^/:]+).*", r"\1", url)
    try:
        addr = socket.getaddrinfo(host, 443)[0][4][0]
    except Exception as e:
        addr = f"no address ({type(e).__name__})"
    seen = []
    for method, headers in (("HEAD", {}), ("GET", {"User-Agent": "Mozilla/5.0 (Linux; Android 17) Chrome/145.0"})):
        try:
            with urllib.request.urlopen(urllib.request.Request(url, method=method, headers=headers), timeout=30) as r:
                SITE_ERROR[0] = f"{method} HTTP {r.status}"
                return r.status < 500
        except urllib.error.HTTPError as e:
            SITE_ERROR[0] = f"{method} HTTP {e.code}"
            if e.code < 500:
                return True                 # a 404 or 403 page still answers
            seen.append(SITE_ERROR[0])
        except Exception as e:
            seen.append(f"{method} {type(e).__name__}: {e}"[:120])
    SITE_ERROR[0] = f"{host} = {addr}; " + "; ".join(seen)
    return False


def act_verified(job, what, act, effect, untouched=None):
    """An input the emulator may miss (a swipe or a tap): act(1), then effect() tells whether the expected effect
    came. When it did not and nothing at all happened (untouched(); without it, any missing effect counts as
    nothing), the input is repeated once with act(2) and that is recorded. Returns whether the effect came; a
    repeat without effect, or a different effect, returns False, so the step fails."""
    act(1)
    if effect():
        return True
    if untouched is not None and not untouched():
        job.info(f"{what}: the input did not have the expected effect; not repeated (something else happened)")
        return False
    job.info(f"{what}: the input had no effect (the emulator missed it); repeated once")
    act(2)
    if effect():
        return True
    job.info(f"{what}: no effect after the repeat either")
    return False


def touched_window(package):
    """While a finger is down: whether Android's input dispatcher routes the touch to a window of package
    (`dumpsys input`, its TouchStatesByDisplay section); (bool, the excerpt read)."""
    out = sh("dumpsys input")
    i = out.find("TouchStates")
    part = out[i:i + 4000] if i >= 0 else ""
    names = re.findall(r"name='([^']*)'", part)
    return any(package in n for n in names), ("; ".join(names[:4]) or (part[:200] if part else "no TouchStates"))


def swipe_without_effect(job, what, x1, y, x2, package, steps=8):
    """A swipe whose expected result is that nothing changes: the finger goes down at (x1, y), moves to (x2, y)
    and, while still down, Android's input dispatcher must show the touch on a window of package, which proves
    that the swipe reached KeltKey. Without that proof the swipe is repeated once (recorded); if the proof is
    still missing, the step fails as input not delivered. The caller checks that nothing changed."""
    seen = ""
    for attempt in (1, 2):
        sh(f"input motionevent DOWN {x1} {y}")
        for k in range(1, steps + 1):
            sh(f"input motionevent MOVE {x1 + (x2 - x1) * k // steps} {y}")
        ok, seen = touched_window(package)
        sh(f"input motionevent UP {x2} {y}")
        time.sleep(1.5)
        if ok:
            if attempt == 2:
                job.info(f"{what}: delivered on the repeat")
            break
        job.info(f"{what}: no proof that the swipe reached {package}'s window ({seen})"
                 + ("; repeated once" if attempt == 1 else ""))
    return job.ok(ok, f"{what}: the swipe reached {package}'s window (dumpsys input)",
                  seen=f"input not delivered: {seen}")


def chrome_pid():
    """The pid of Chrome's main process, or "" when it does not run."""
    return sh(f"pidof {CHROME}").strip().split(" ")[0]


class Web:
    """webauthn.io in Chrome, read and driven through the DevTools socket. provider is the label of the KeltKey build
    whose entry is chosen in Android's sheet, package its package name."""

    def __init__(self, job, provider, package, wrap=True):
        self.job = job
        self.provider = provider
        self.package = package
        self.wrap = wrap                    # False: nothing is added to the page (emulator-checks M26)
        self.cdp = None
        self.ws = None

    OPEN_TRIES = 3

    def open(self, url=WEBAUTHN_IO, ready=r"^Register$", match=None):
        """Chrome on url, past its first-run screens until a node matching ready shows (webauthn.io's Register by
        default; for another page, a text of it), connected through DevTools to the page whose address holds match
        (by default the host). On a Play image an update of a Google package can kill Chrome (replacing Google Play
        services kills every process that loaded its code), so when Chrome dies or no DevTools page shows, Chrome is
        stopped and opened again after 20 s, up to OPEN_TRIES tries in total; each try is logged."""
        host = re.sub(r"^https://([^/]+).*", r"\1", url)
        if not site_answers(url):
            raise SiteUnavailable(f"{host} does not answer ({SITE_ERROR[0]})")
        for attempt in range(1, self.OPEN_TRIES + 1):
            try:
                self.open_once(url, host, ready, match, attempt)
                if attempt > 1:
                    self.job.info(f"Chrome on {host}: open on try {attempt} of {self.OPEN_TRIES}")
                return
            except RuntimeError as e:
                self.job.info(f"Chrome on {host}, try {attempt} of {self.OPEN_TRIES}: {e}")
                self.close()
                sh(f"am force-stop {CHROME}")
                if attempt == self.OPEN_TRIES:
                    raise RuntimeError(f"{e} (after {self.OPEN_TRIES} tries)") from None
                time.sleep(20)

    def open_once(self, url, host, ready, match, attempt):
        sh(f"am set-debug-app --persistent {CHROME}")
        sh("echo '_ --disable-fre --no-default-browser-check --no-first-run --disable-signin-promo' > /data/local/tmp/chrome-command-line")
        sh(f"am force-stop {CHROME}")
        sh(f"am start -a android.intent.action.VIEW -d {url} -p {CHROME}")
        time.sleep(5)
        pid = chrome_pid()
        n = 0
        end = time.time() + 120
        while time.time() < end:
            now = chrome_pid()
            if pid and now != pid:
                raise RuntimeError(f"Chrome died while opening {host} (pid {pid} -> {now or 'none'})")
            pid = pid or now
            s = dump()
            n += 1
            if ready is not None and s.has(regex=ready, pkg=CHROME):
                break
            fre = [x for x in s.nodes if x.pkg == CHROME and re.fullmatch(
                r"(?i)use without an account|accept & continue|accept and continue|no thanks|no, thanks|not now|skip|got it|continue|done|ok|dismiss|close|no thanks, use chrome",
                x.label.strip()) and (x.clickable or x.cls.endswith("Button"))]
            if fre:
                capture(f"chrome-fre-{n:02d}")
                tap(fre[0])
                continue
            if ready is None and s.has(cls="EditText", pkg=CHROME) and self.page_loaded(host):
                break
            if n % 6 == 0:
                capture(f"chrome-wait-{n:02d}")
                sh(f"am start -a android.intent.action.VIEW -d {url} -p {CHROME}")
            time.sleep(2)
        capture("chrome-" + host.replace(".", "-") + (f"-try{attempt}" if attempt > 1 else ""))
        self.host = match or host
        self.connect()

    @staticmethod
    def page_loaded(host):
        """Whether Chrome's DevTools lists a page of host."""
        try:
            cdp, _ = ui.chrome_page(host)
        except Exception:
            return False
        if cdp is None:
            return False
        cdp.close()
        return True

    def connect(self):
        host = getattr(self, "host", "webauthn.io")
        for _ in range(10):
            try:
                cdp, page = ui.chrome_page(host)
                if cdp is not None:
                    self.cdp = cdp
                    self.ws = page["webSocketDebuggerUrl"].replace("localhost", "127.0.0.1")
                    break
                self.job.info(f"DevTools pages: {[p.get('url') for p in page] if isinstance(page, list) else page}")
            except Exception as e:
                self.job.info(f"DevTools connect: {e}")
            time.sleep(3)
        if self.cdp is None:
            raise RuntimeError(f"no DevTools page for {host}")
        self.cdp.call("Page.enable")
        if self.wrap:
            self.cdp.call("Page.addScriptToEvaluateOnNewDocument", source=WRAP)
            self.job.info(f"wrapper: {self.cdp.eval(WRAP)}; user agent: {self.cdp.eval('navigator.userAgent')}")

    @staticmethod
    def entry(nodes):
        """Whether Android's sheet shows KeltKey's create entry, which it may show with KeltKey's description
        instead of the provider's name when KeltKey is the only provider offering one."""
        return any(norm(n.label).startswith(norm(EN["create_entry_description"])[:40]) for n in nodes)

    def close(self):
        if self.cdp is not None:
            self.cdp.close()
            self.cdp = None

    def js(self, expr):
        try:
            return self.cdp.eval(expr)
        except Exception:
            self.cdp.close()
            self.cdp = None
            self.connect()
            return self.cdp.eval(expr)

    def set_form(self, username, attestation):
        js = r"""
        ((name, att) => {
          const out = {};
          const inp = document.querySelector('#input-email') || document.querySelector('input[type=text]') || document.querySelector('input');
          const setter = Object.getOwnPropertyDescriptor(HTMLInputElement.prototype, 'value').set;
          setter.call(inp, name);
          inp.dispatchEvent(new Event('input', { bubbles: true }));
          inp.dispatchEvent(new Event('change', { bubbles: true }));
          out.input = inp.id + '=' + inp.value;
          if (att) {
            for (const sel of document.querySelectorAll('select')) {
              const opts = [...sel.options].map(o => o.value);
              const hit = [...sel.options].find(o => o.value.toLowerCase() === att || o.text.toLowerCase() === att);
              if (hit && opts.some(v => v.toLowerCase() === 'direct')) {
                sel.value = hit.value;
                sel.dispatchEvent(new Event('input', { bubbles: true }));
                sel.dispatchEvent(new Event('change', { bubbles: true }));
                out.select = (sel.id || sel.name) + '=' + sel.value + ' of ' + opts.join('/');
              }
            }
          }
          return JSON.stringify(out);
        })(%s, %s)
        """ % (json.dumps(username), json.dumps(attestation))
        return self.js(js)

    def records(self):
        if not self.wrap:
            return []
        return json.loads(self.js("JSON.stringify(window.__kk || [])") or "[]")

    def press(self, label, tag, element_id):
        """Taps the page's button; when Chrome has not exposed the page to accessibility yet, at the button's
        position from getBoundingClientRect below the toolbar."""
        b = []
        for _ in range(6):
            s = dump()
            b = [n for n in s.nodes if n.pkg == CHROME and n.label.strip() == label and n.cls.endswith("Button")]
            if b:
                break
            time.sleep(1.5)
        capture(f"{tag}-before-{label.lower()}")
        if b:
            tap(b[0])
            return "accessibility node"
        r = json.loads(self.js(f"JSON.stringify((() => {{ const e = document.getElementById({json.dumps(element_id)}); e.scrollIntoView({{block: 'center'}}); const r = e.getBoundingClientRect(); return {{x: r.left + r.width / 2, y: r.top + r.height / 2, dpr: window.devicePixelRatio, text: e.innerText}}; }})())"))
        time.sleep(1)
        s = dump()
        bar = s.first(cls="EditText", pkg=CHROME)
        top = bar.y2 if bar else 275
        x, y = int(r["x"] * r["dpr"]), int(top + r["y"] * r["dpr"])
        tap(x, y)
        return f"position ({x}, {y}) of #{element_id} {r['text']!r}"

    def through_sheet(self, tag, username=None, done=None):
        """Android's sheet, KeltKey's activity and the prompt; returns what was seen and done, and whether the
        provider was offered: its entry in Android's sheet, or its own sheet. done() tells when the call ended where
        the page keeps no record (create_isolated)."""
        steps = []
        offered = False
        end = time.time() + 60
        k = 0
        prompted = False
        while time.time() < end:
            s = dump()
            k += 1
            if any(n.pkg == SYSTEMUI and re.search(r"(?i)fingerprint|sensor|use pin|screen lock", n.label) for n in s.nodes):
                capture(f"{tag}-prompt")
                title = prompt_title(s)
                how = ui.answer_prompt(None)
                steps.append(f"prompt {title!r} answered by {how}")
                prompted = True
                time.sleep(2)
                continue
            other = [n for n in s.nodes if n.pkg not in (CHROME, SYSTEMUI, "")]
            front = {n.pkg for n in other}
            if any(main_shown(s, p) for p in front):
                # Chrome left the front, for example because it died; no sheet will come.
                capture(f"{tag}-chrome-gone-{k:02d}")
                steps.append("Chrome left; the provider's start view is in front")
                break
            if other:
                capture(f"{tag}-sheet-{k:02d}")
                steps.append("sheet " + " | ".join(n.label for n in other if n.label)[:400])
                ent = [n for n in other if self.provider in n.label]
                offered = offered or bool(ent) or self.package in front or self.entry(other)
                if username:
                    ent = [n for n in other if username in n.label] or ent
                cont = [n for n in other if re.fullmatch(r"(?i)continue|create|sign in|use passkey|save|use", n.label.strip())]
                if cont:
                    tap(cont[0])
                    continue
                if ent:
                    tap(ent[0])
                    continue
                more = [n for n in other if re.search(r"(?i)save another way|sign in another way|more options|use a different", n.label)]
                if more:
                    tap(more[0])
                    continue
            else:
                if done is not None and done() and prompted:
                    break
                recs = [r for r in self.records() if r.get("mediation") != "conditional"]
                if recs and recs[-1].get("done") and prompted:
                    break
            time.sleep(1.5)
        return steps, offered

    def wait_record(self, op, since_ms, timeout=40):
        """The first modal call of op made after since_ms (conditional-mediation calls of the page are skipped)."""
        end = time.time() + timeout
        while time.time() < end:
            recs = [r for r in self.records() if r["op"] == op and r.get("t", 0) >= since_ms and r.get("mediation") != "conditional"]
            if recs and recs[0].get("done"):
                return recs[0]
            time.sleep(2)
        return None

    def home(self):
        """Back to webauthn.io's start page when the page has no login button (after a sign-in)."""
        if not self.js("!!document.getElementById('login-button')"):
            self.cdp.call("Page.navigate", url=WEBAUTHN_IO)
            time.sleep(5)
            if not self.js("!!window.__kkWrapped"):
                self.js(WRAP)

    def _finish(self, tag):
        time.sleep(3)
        capture(f"{tag}-result")
        page = self.js("document.body.innerText")
        with open(ui.path(f"{tag}-page.txt"), "w") as f:
            f.write(page or "")
        return page

    def register(self, username, attestation, tag):
        """(record of the create call, the page's text, the sheet's steps, whether the provider was offered)."""
        self.js("window.__kk = window.__kk || []")
        if not self.js("!!window.__kkWrapped"):
            self.js(WRAP)
        self.home()
        self.job.info(f"webauthn.io form: {self.set_form(username, attestation)}")
        since = int(time.time() * 1000) - 5000
        self.job.info(f"Register tapped by {self.press('Register', tag, 'register-button')}")
        steps, offered = self.through_sheet(tag)
        rec = self.wait_record("create", since)
        return rec, self._finish(tag), steps, offered

    def offers(self, username, tag, timeout=30):
        """Starts a registration for username and only looks at Android's sheet: whether it offers the provider
        (an entry with its label, also behind "Save another way", or its own sheet), choosing no entry; then
        cancels with back. Returns (offered, [what each sheet showed])."""
        self.js("window.__kk = window.__kk || []")
        if not self.js("!!window.__kkWrapped"):
            self.js(WRAP)
        self.home()
        self.job.info(f"webauthn.io form: {self.set_form(username, None)}")
        since = int(time.time() * 1000) - 5000
        self.job.info(f"Register tapped by {self.press('Register', tag, 'register-button')}")
        seen, offered, expanded, k = [], False, 0, 0
        end = time.time() + timeout
        while time.time() < end:
            s = dump()
            k += 1
            other = [n for n in s.nodes if n.pkg not in (CHROME, SYSTEMUI, "")]
            if other:
                if k <= 10:
                    capture(f"{tag}-sheet-{k:02d}")
                text = " | ".join(n.label for n in other if n.label)[:400]
                if not seen or seen[-1] != text:
                    seen.append(text)
                if any(self.provider in n.label for n in other) or self.package in {n.pkg for n in other} \
                        or self.entry(other):
                    offered = True
                    break
                more = [n for n in other if re.search(
                    r"(?i)save another way|sign in another way|more options|use a different|other ways", n.label)]
                if more and expanded < 2:
                    tap(more[0])
                    expanded += 1
                    continue
            else:
                recs = [r for r in self.records() if r["op"] == "create" and r.get("t", 0) >= since]
                if recs and recs[-1].get("done"):
                    break
            time.sleep(1.5)
        for _ in range(4):
            recs = [r for r in self.records() if r["op"] == "create" and r.get("t", 0) >= since]
            if recs and recs[-1].get("done"):
                break
            key(4)
            time.sleep(1.5)
        capture(f"{tag}-after")
        self.job.info(f"{tag}: sheets {seen}; {self.provider!r} {'offered' if offered else 'not offered'}")
        return offered, seen

    def hold_autofill(self):
        """Reloads the page with its own autofill request held by the wrapper, since Chrome allows one pending
        request and webauthn.io starts one on every load."""
        self.cdp.call("Page.addScriptToEvaluateOnNewDocument", source="window.__kkNoConditional = true;")
        self.cdp.call("Page.reload")
        time.sleep(5)

    def create(self, rp_id, username, tag, path=None):
        """A create call made by the open page itself through DevTools, with rp.id rp_id (the page's domain), so no
        site server takes part; drives Android's sheet and the prompt. path first loads another page of the site,
        for example one that does not start a sign-in of its own (Chrome allows one pending request). Returns
        (record, the sheet's steps, whether the provider was offered)."""
        if path:
            self.cdp.call("Page.navigate", url=f"https://{self.host}{path}")
            time.sleep(4)
        if not self.js("!!window.__kkWrapped"):
            self.js(WRAP)
        call = r"""
        ((rp, name) => {
          const r = (n) => crypto.getRandomValues(new Uint8Array(n));
          navigator.credentials.create({ publicKey: {
            rp: { id: rp, name: rp }, user: { id: r(16), name: name, displayName: name }, challenge: r(32),
            pubKeyCredParams: [{ type: 'public-key', alg: -7 }], timeout: 120000,
            authenticatorSelection: { residentKey: 'required', userVerification: 'required' },
            extensions: { credProps: true } } }).catch(() => {});
          return 'started';
        })(%s, %s)
        """ % (json.dumps(rp_id), json.dumps(username))
        since = int(time.time() * 1000) - 5000
        self.job.info(f"create call for {rp_id} on the page: {self.js(call)}")
        steps, offered = self.through_sheet(tag)
        return self.wait_record("create", since), steps, offered

    def create_isolated(self, rp_id, username, tag):
        """A create call on the open page with rp.id rp_id whose result stays in the harness (emulator-checks M26):
        it runs on a second DevTools connection that awaits it and gets back only whether it succeeded and the
        credential id; nothing is stored in the page or sent anywhere. Returns ({id} or {error}, the sheet's steps,
        whether the provider was offered)."""
        call = r"""
        (async (rp, name) => {
          if (!window.PublicKeyCredential || !navigator.credentials || !navigator.credentials.create)
            return JSON.stringify({ error: 'no navigator.credentials.create on this page' });
          const r = (n) => crypto.getRandomValues(new Uint8Array(n));
          try {
            const c = await navigator.credentials.create({ publicKey: {
              rp: { id: rp, name: rp }, user: { id: r(16), name: name, displayName: name }, challenge: r(32),
              pubKeyCredParams: [{ type: 'public-key', alg: -7 }], timeout: 120000,
              authenticatorSelection: { residentKey: 'required', userVerification: 'required' } } });
            return JSON.stringify({ id: c.id });
          } catch (e) { return JSON.stringify({ error: String(e) }); }
        })(%s, %s)
        """ % (json.dumps(rp_id), json.dumps(username))
        probe = self.cdp.eval("!!(window.PublicKeyCredential && navigator.credentials && navigator.credentials.create)")
        if not probe:
            return {"error": "no navigator.credentials.create on this page"}, [], False
        second = ui.Cdp(self.ws)
        second.sock.settimeout(180)
        out = {}

        def run():
            try:
                out["r"] = json.loads(second.eval(call) or "{}")
            except Exception as e:
                out["r"] = {"error": f"{type(e).__name__}: {e}"}
        t = threading.Thread(target=run, daemon=True)
        t.start()
        time.sleep(1)
        steps, offered = self.through_sheet(tag, done=lambda: "r" in out)
        t.join(30)
        second.close()
        return out.get("r", {"error": "no answer"}), steps, offered

    def sign_in(self, username, tag):
        self.home()
        self.set_form(username, None)
        since = int(time.time() * 1000) - 5000
        self.job.info(f"Authenticate tapped by {self.press('Authenticate', tag, 'login-button')}")
        steps, offered = self.through_sheet(tag, username)
        rec = self.wait_record("get", since)
        return rec, self._finish(tag), steps, offered


def prompt_title(s):
    """The title of System UI's biometric prompt on screen s, or None."""
    t = [n.text for n in s.nodes if n.pkg == SYSTEMUI and n.rid.endswith(":id/title") and n.text]
    return t[0] if t else None


def page_line(page, pattern):
    return [ln.strip() for ln in (page or "").splitlines() if re.search(pattern, ln)][:3]
