"""The shared setup of emulator-checks (emulator-checks M13, M16, R2.2, R2.3): brings a freshly booted emulator into
a group's start state, without assertions. Each group passes its options (design §3, the "Setup" lines); an option
that fails raises SetupFailed with its reason, and the job then ends as setup failed with no step results.

Options, applied in this order:
- install: builds of apks.json to install ("D", "N", "R", "I"), I last;
- lock: a PIN screen lock (ui.PIN); fingerprint: one fingerprint enrolled (needs lock);
- notifications: POST_NOTIFICATIONS granted to I; provider: I turned on as passkey provider (Additional services);
- accept: I started and taken past its notice, the Welcome page and the setup step to its start view;
- probe: the probe installed as apks.json name "probe-1" (copies: further names such as "probe-2");
- passkeys: on API 37, that many passkeys registered on webauthn.io through I in Chrome (fact F9); while webauthn.io
  does not answer, the setup goes on without them (design M27): job.without names why, the report says so, and the
  steps marked passkey=True are site unavailable;
- sites: on API 37, one passkey through I for each of these further rpIds (M26): Chrome loads the site's robots.txt
  (else its start page) and the harness makes the create call through DevTools on a connection of its own, so the
  credential stays in the harness and the site sees no registration;
- local: on API 37, that many passkeys through I for LOCAL (example.com) made as the sites' passkeys are (design
  M28; G7, G8 and G9 use no webauthn.io passkey);
- rename: how many of the passkeys (of passkeys, else of local) get a custom name; trash: how many go to the trash
  (the last ones);
- codes: that many typed TOTP codes; trash_codes: how many of those go to the trash;
- talkback: TalkBack turned on with verbose logging (F1).
"""

import os
import re
import time

import kk
import ui
from steps import SetupFailed, SiteUnavailable
from ui import capture, dump, sh, tap, wait

# The site of the passkeys of G7, G8 and G9 (design M28).
LOCAL = "example.com"
# "Ready" (design §3).
READY = {"install": ["I"], "lock": True, "fingerprint": True, "notifications": True, "provider": True, "accept": True,
         "probe": True, "passkeys": 1}
RUN = os.environ.get("GITHUB_RUN_ID", "local")
TALKBACK = "com.google.android.marvin.talkback/com.google.android.marvin.talkback.TalkBackService"
# Typed codes of the setup: base32 secrets that no check types itself.
SECRETS = ("GEZDGNBVGY3TQOJQGEZDGNBVGY3TQOJQ", "MFRGGZDFMZTWQ2LKNNWG23TPOBYXE43U", "KRSXG5CTMVRXEZLUKN2XAZLSONSWG4TF")


def need(cond, reason):
    if not cond:
        raise SetupFailed(reason)


def run(job, options):
    """Applies options (a dict as READY) to the emulator; SetupFailed names the part that failed."""
    unknown = set(options) - {"install", "lock", "fingerprint", "notifications", "provider", "accept", "probe", "copies",
                              "passkeys", "sites", "local", "rename", "trash", "codes", "trash_codes", "talkback"}
    need(not unknown, f"unknown setup options {sorted(unknown)}")
    kk.prepare(job)
    i = kk.pkg("I")
    builds = sorted(options.get("install", []), key=lambda b: b == "I")
    for build in builds:
        ok, out = kk.install(build)
        need(ok, f"install {build}: {out}")
        job.info(f"installed {build} ({kk.pkg(build)})")
    if options.get("lock"):
        need(kk.set_pin(job), "the PIN screen lock was not set")
    if options.get("fingerprint"):
        need(kk.enroll_fingerprint(job), "no fingerprint enrolled")
    if options.get("notifications"):
        need(kk.grant_notifications(job, i), "POST_NOTIFICATIONS not granted")
    if options.get("provider"):
        need(kk.enable_provider(job, i), "I not turned on as passkey provider")
    if options.get("accept"):
        kk.start(i)
        s = kk.to_main(i, "setup")
        capture("setup-start-view")
        need(kk.main_shown(s, i), f"I's start view not reached; the screen shows {s.texts()[:8]}")
        job.info("I accepted and set up: the start view shows")
    if options.get("probe"):
        for name in ["probe-1", *options.get("copies", [])]:
            ok, out = kk.install(name)
            need(ok, f"install {name}: {out}")
            job.info(f"installed {name} ({kk.pkg(name)})")
    users = []
    if options.get("passkeys") and job.api == 37:
        users = passkeys(job, options["passkeys"])
    if options.get("sites") and job.api == 37:
        sites(job, options["sites"])
    if options.get("local") and job.api == 37:
        users = [isolated(job, LOCAL, f"kk-l{n + 1}-{kk.JOB}", f"setup-local-{n + 1}")
                 for n in range(options["local"])]
    for user in users[:options.get("rename", 0)]:
        rename(job, i, user)
    for user in users[len(users) - options.get("trash", 0):] if options.get("trash") else []:
        to_trash(job, i, user, "passkey")
    issuers = []
    for n in range(options.get("codes", 0)):
        issuer, account = f"Setup{n + 1}", f"setup{n + 1}-{RUN[-6:]}"
        job.used(issuer, account, SECRETS[n])
        need(kk.add_code(job, i, SECRETS[n], issuer, account, f"setup-code-{n + 1}"), f"code {issuer} not saved")
        issuers.append(issuer)
    for issuer in issuers[len(issuers) - options.get("trash_codes", 0):] if options.get("trash_codes") else []:
        to_trash(job, i, issuer, "code")
    if options.get("talkback"):
        talkback(job)
    ui.press_keys(3)


ATTEMPTS = 3
# rpId -> [(account name, credential id)] of the passkeys the setup registered.
CREDENTIALS = {}


def passkeys(job, count):
    """Registers count passkeys on webauthn.io through I; records F9 (design §5) from the first one. Chrome is
    opened by Web.open, which starts it again when it dies; a registration that did not finish (for example
    because Chrome died during it) is tried again in a newly opened Chrome, with a new account name."""
    label = kk.apks()["I"]["label"]
    web = kk.Web(job, label, kk.pkg("I"))
    users = []
    if not kk.site_answers():
        return without(job, f"webauthn.io does not answer ({kk.SITE_ERROR[0]})")
    for n in range(count):
        offered, done, answer, error = False, False, [], ""
        for attempt in range(1, ATTEMPTS + 1):
            user = f"kk-s{n + 1}-{kk.JOB}" + (f"-{attempt}" if attempt > 1 else "")
            job.used(user)
            try:
                if web.cdp is None:
                    web.open()
            except SiteUnavailable as e:
                web.close()
                return without(job, str(e), users)
            except RuntimeError as e:
                raise SetupFailed(f"Chrome on webauthn.io: {e}") from None
            try:
                rec, page, steps, seen = web.register(user, None, f"setup-passkey-{n + 1}-{attempt}")
            except SiteUnavailable as e:
                web.close()
                return without(job, str(e), users)
            except RuntimeError as e:
                job.info(f"passkey {user}, attempt {attempt}: {e}")
                web.close()
                time.sleep(20)
                continue
            offered = offered or seen
            answer = kk.page_line(page, r"(?i)success|error|fail")
            error = (rec or {}).get("error") or ""
            done = bool(rec and rec.get("attestationObject")) and any(re.search(r"(?i)success", ln) for ln in answer)
            job.info(f"passkey {user}, attempt {attempt}: offered={seen}, response "
                     f"{'yes' if rec and rec.get('attestationObject') else error or 'none'}, webauthn.io: {answer}; "
                     f"sheet: {steps}")
            if done:
                CREDENTIALS.setdefault("webauthn.io", []).append((user, rec.get("id")))
                break
            web.close()
            time.sleep(20)
        if n == 0:
            evidence = (f"Chrome {'offered' if offered else 'did not offer'} {label!r} for webauthn.io; webauthn.io "
                        f"answered {answer or 'nothing'}")
            job.feasibility["F9"] = {"holds": bool(offered and done), "evidence": evidence}
            job.write()
        need(done, f"passkey {user} not registered on webauthn.io after {ATTEMPTS} attempts: {answer or error}")
        users.append(user)
    web.close()
    sh(f"am force-stop {kk.CHROME}")
    return users


def without(job, reason, users=()):
    """The setup goes on without (the rest of) its webauthn.io passkeys (design M27); the job's report says so."""
    job.without = f"the setup ran without the webauthn.io passkey: {reason}"
    job.info(job.without)
    sh(f"am force-stop {kk.CHROME}")
    return list(users)


def sites(job, rp_ids):
    """One passkey through I for each rpId (M26), made by isolated()."""
    for rp in rp_ids:
        isolated(job, rp, f"kk-x{rp_ids.index(rp) + 1}-{kk.JOB}", f"setup-site-{rp}")


def isolated(job, rp, name, tag):
    """A passkey through I for rp and the account name (M26, M28): on a light page of the site in Chrome (its
    robots.txt, else its start page), the harness's own create call through DevTools, whose result stays in the
    harness; nothing is signed in, submitted or sent to the site. A site that does not answer fails the setup as
    site unavailable; a call that does not end with a credential is tried again with a new account name, up to
    ATTEMPTS times. Returns the account name of the passkey made, recorded in CREDENTIALS."""
    label = kk.apks()["I"]["label"]
    error = ""
    for attempt in range(1, ATTEMPTS + 1):
        user = name + (f"-{attempt}" if attempt > 1 else "")
        job.used(user)
        web = kk.Web(job, label, kk.pkg("I"), wrap=False)
        try:
            rec, steps = {"error": "no page"}, []
            for path in ("/robots.txt", "/"):        # a light page first (M26)
                try:
                    web.open(f"https://{rp}{path}", ready=None)     # starts Chrome again when it dies
                except RuntimeError as e:
                    raise SetupFailed(f"Chrome on {rp}{path}: {e}") from None
                rec, steps, offered = web.create_isolated(rp, user, f"{tag}-{attempt}")
                if "no navigator.credentials.create" not in rec.get("error", ""):
                    break
                job.info(f"{rp}{path}: {rec['error']}")
                web.close()
        except SiteUnavailable as e:
            raise SetupFailed(f"site unavailable: {e}") from None
        except RuntimeError as e:
            job.info(f"passkey for {rp}, attempt {attempt}: {e}")
            rec, steps = None, []
        finally:
            web.close()
            sh(f"am force-stop {kk.CHROME}")
        error = (rec or {}).get("error") or ""
        done = bool(rec and rec.get("id"))
        job.info(f"passkey {user} for {rp}, attempt {attempt}: {'created' if done else error or 'no response'}; "
                 f"sheet {steps}")
        if done:
            CREDENTIALS.setdefault(rp, []).append((user, rec.get("id")))
            return user
        time.sleep(15)
    raise SetupFailed(f"no passkey for {rp} after {ATTEMPTS} attempts: {error}")


def rename(job, package, user):
    s = kk.open_passkey(package, f"setup-rename-{user}", user)
    # The pencil is an icon button: its label is its description.
    need(s is not None and (ui.tap_text(s, desc=kk.EN["edit_name"], pkg=package)
                            or ui.tap_text(s, text=kk.EN["edit_name"], pkg=package)), f"Edit name of {user} not found")
    s = wait(lambda s: s.first(cls="EditText", pkg=package) is not None, 10, tag=f"setup-rename-{user}")
    need(s is not None, f"no name field for {user}")
    # The dialog opens with the whole name selected (check 41), so typing replaces it; a tap would deselect it.
    ui.type_text(f"Renamed-{user[-6:]}")
    kk.hide_ime()
    need(ui.tap_text(dump(), text=kk.EN["save"], pkg=package), f"Save for the name of {user} not found")
    job.info(f"passkey {user} renamed")


def to_trash(job, package, name, kind):
    """Moves the passkey of account name, or the code of issuer name, to the trash from its detail screen."""
    tag = f"setup-trash-{kind}-{name}"
    if kind == "passkey":
        s = kk.open_passkey(package, tag, name)
        label = kk.EN["delete"]
    else:
        kk.start(package)
        kk.to_main(package, tag)
        kk.nav(package, "^" + re.escape(kk.EN["nav_codes"]) + "$")
        s = dump()
        row = s.first(contains=name, pkg=package)
        manage = [n for n in s.nodes if n.pkg == package and row and n.y1 <= row.cy <= n.y2
                  and re.search(r"(?i)manage", n.desc)]
        need(bool(manage), f"the code {name}'s manage button not found")
        tap(manage[0])
        s = wait(lambda s: s.has(text=kk.EN["code_delete"], pkg=package) or s.has(desc=kk.EN["code_delete"], pkg=package),
                 10, tag=f"{tag}-detail")
        label = kk.EN["code_delete"]
    need(s is not None, f"the {kind} {name}'s detail screen not found")
    # The top bar's action is an icon with the label as its description; elsewhere it is a text.
    b = s.first(desc=label, pkg=package)
    if b is None:
        s, b = ui.scroll_to(text=label, pkg=package)
    need(b is not None, f"{label} not found for {name}")
    tap(b)
    time.sleep(1)
    s = dump()
    again = [n for n in s.nodes if n.pkg == package and n.label == label and n.clickable]
    if again:
        tap(again[0])                       # the confirmation dialog
    ui.answer_prompt(None, timeout=10)
    capture(f"{tag}-done")
    job.info(f"{kind} {name} moved to the trash")


# What the setup's TalkBack part found, for feasibility point F1 (G9 records it): installed, log level, on.
TALKBACK_STATE = {}


def talkback(job):
    """TalkBack on with verbose logging; its spoken text then goes to logcat (F1, checked by G9). TalkBack's own log
    level (its developer setting "Log output level", default ERROR) is set to VERBOSE in its settings while it is
    still off. A part that fails is recorded for F1, which G9 checks; the setup goes on."""
    installed = "talkback" in sh("pm list packages com.google.android.marvin.talkback")
    TALKBACK_STATE["installed"] = installed
    if not installed:
        job.info("TalkBack is not installed on this image")
        return
    # TalkBack (Android Accessibility Suite) asks for notifications when it starts; granted here so its dialog does
    # not cover the app.
    sh("pm grant com.google.android.marvin.talkback android.permission.POST_NOTIFICATIONS")
    TALKBACK_STATE["log level"] = talkback_log_level(job)
    job.info(f"TalkBack's log level: {TALKBACK_STATE['log level']}")
    sh(f"settings put secure enabled_accessibility_services {TALKBACK}")
    sh("settings put secure accessibility_enabled 1")
    time.sleep(6)
    on = TALKBACK in sh("settings get secure enabled_accessibility_services")
    TALKBACK_STATE["on"] = on
    ui.TALKBACK_ON[0] = on
    job.info(f"TalkBack {'turned on' if on else 'could not be turned on'} with adb")


def talkback_log_level(job):
    """TalkBack's settings > Advanced settings > Developer settings > Log output level > VERBOSE, confirmed in its
    dialog and read back from the setting's summary; tried three times. Returns what was found."""
    out = ""
    for attempt in range(1, 4):
        out = talkback_log_level_once(attempt)
        if out == "VERBOSE":
            break
        job.info(f"TalkBack's log level, attempt {attempt}: {out}")
    return out


def developer_settings(tag):
    """TalkBack's Developer settings page, opened from its settings; the screen, or (None, reason)."""
    sh("am force-stop com.google.android.marvin.talkback")
    sh("am start -W -n com.google.android.marvin.talkback/com.android.talkback.TalkBackPreferencesActivity")
    time.sleep(3)
    for label, rx in (("Advanced settings", r"(?i)^advanced settings$"),
                      ("Developer settings", r"(?i)^developer settings$")):
        s, n = ui.scroll_to(timeout_swipes=14, regex=rx)
        if n is None:
            capture(f"{tag}-no-{label.split()[0].lower()}")
            return None, f"{label!r} not found in TalkBack's settings"
        tap(n)
        time.sleep(2)
    s, n = ui.scroll_to(timeout_swipes=14, regex=r"(?i)^log output level$")
    capture(f"{tag}-developer")
    if n is None:
        return None, "'Log output level' not found in TalkBack's developer settings"
    return s, n


def level_shown(s, n):
    """The summary below 'Log output level'."""
    below = [x for x in s.nodes if x.text and x.y1 >= n.y2 - 2 and x.y1 <= n.y2 + ui.dp(40)
             and abs(x.x1 - n.x1) <= ui.dp(8)]
    return below[0].text if below else ""


def talkback_log_level_once(attempt):
    tag = f"setup-talkback-{attempt}"
    s, n = developer_settings(tag)
    if s is None:
        ui.press_keys(3)
        return n
    if level_shown(s, n) != "VERBOSE":
        tap(n)
        s = wait(lambda s: s.has(regex=r"^VERBOSE$") and s.has(regex=r"^ERROR$"), 8, tag=f"{tag}-levels")
        if s is None:
            ui.press_keys(3)
            return "the log levels' list did not open"
        ui.tap_text(s, regex=r"^VERBOSE$")
        end = time.time() + 10
        while time.time() < end:            # "Enable verbose logging?"
            s = dump()
            yes = s.first(regex=r"(?i)^yes")
            if yes is not None:
                capture(f"{tag}-confirm")
                tap(yes)
                break
            time.sleep(1)
    s, n = developer_settings(f"{tag}-check")
    shown = level_shown(s, n) if s is not None else n
    ui.press_keys(3)
    return "VERBOSE" if shown == "VERBOSE" else f"the setting reads {shown!r} after choosing VERBOSE"
