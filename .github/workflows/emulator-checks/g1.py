"""G1 — Gate builds (D, N, R): the steps of emulator-checks design §3, in order.

Setup: None: the freshly booted emulator, no screen lock, none of KeltKey's builds installed. D and N are the same
app (one package), so installing one replaces the other; their log lines are told apart by the mark before each start.
"""

import re
import time

import kk
import ui
from kk import EN, norm
from steps import Step
from ui import capture, dump, key, sh

SETUP = {}

# The file of the former bypass (insecure-build M1; tee-hardware-gate's device-test.md), below D's external files.
BYPASS = "/sdcard/Android/data/{package}/files/bypass_tee_gate"
# Tags of the libraries KeltKey bundles (app/build.gradle.kts: CameraX, Room, OkHttp, ZXing, biometric, credentials,
# Compose, coroutines); Android's own tags such as CameraManagerGlobal are not among them (release-without-logging).
LIBRARY_TAGS = re.compile(r"^(CameraX|Camera2\w*|CameraStateRegistry|CameraRepository|UseCaseAttachState|"
                          r"ROOM|RoomDatabase|OkHttp\w*|okhttp\w*|ZXing\w*|BiometricFragment|BiometricManager|"
                          r"BiometricPrompt|CredentialManager\w*|CredManProv\w*|PlayServicesImpl|FragmentManager|"
                          r"ProfileInstaller|Recomposer|Compose\w*|Lifecycle\w*)$")
TEE_LINES = ("Probe: TEE PASSKEY FAILED_FINAL (software key, level=0)",
             "TeeGate: the TEE test failed for PASSKEY; the gate is closed until the next start")
STRONGBOX_LINE = "Capabilities: PASSKEY unknown -> not supported (probe)"
STATE = {}


def install(job, build):
    """Installs build over whatever holds its package; -d allows D after N of the same version."""
    out = kk.adb("install", "-r", "-d", kk.apk(build), check=False, timeout=300)
    job.require("Success" in out, f"adb install {build} ({kk.pkg(build)}): {out.strip()[-60:]!r}")
    kk.track(job)


def gate(job, build, tag):
    """Starts build and checks that the TEE gate is its first screen and that back leaves; returns (mark, names)
    for its log lines."""
    package, label = kk.pkg(build), kk.label(build)
    names = kk.uid_names(package)
    mark = job.log.mark(f"G1 {tag}")
    key(3)
    sh(f"am force-stop {package}")
    sh(f"am start -n {package}/{kk.MAIN}")
    gate_texts = {norm(EN["tee_gate_heading"]), norm(EN["tee_gate"]), norm(EN["tee_gate_hint"]),
                  norm(EN["tee_gate_testing"]), label}
    others, s = set(), None
    end = time.time() + 90
    while time.time() < end:
        s = dump()
        others |= {t for t in kk.texts_of(s, package) if t not in gate_texts}
        if s.has(text=EN["tee_gate_heading"], pkg=package):
            break
        s = None
        time.sleep(0.5)
    capture(f"{tag}-gate")
    job.require(s is not None, f"{build}: the TEE gate {EN['tee_gate_heading']!r} shows")
    job.ok(not others, f"{build}: no other screen before the gate (other texts seen: {sorted(others)})")
    texts = kk.texts_of(s, package)
    want = [label, norm(EN["tee_gate_heading"]), norm(EN["tee_gate"]), norm(EN["tee_gate_hint"])]
    job.ok(texts == want, f"{build}: the gate holds the app name, the heading and the two paragraphs: {texts}")
    active = [n for n in s.nodes if n.pkg == package and (n.clickable or n.long_clickable or n.checkable)]
    job.ok(not active and not s.has(desc=EN["info_title"], pkg=package),
           f"{build}: no button, no link, no Info button ({active})")
    frame = ui.raw_frame()
    head = s.first(text=EN["tee_gate_heading"], pkg=package)
    hint = s.first(text=EN["tee_gate_hint"], pkg=package) or head
    name = s.first(text=label, pkg=package)
    cols = ui.region_colours(frame, head.x1, head.y1, hint.x2, hint.y2, step=4)
    job.ok(cols and ui.is_reddish(cols[0][0]), f"{build}: the card is red: {ui.hexc(cols[0][0]) if cols else '?'}")
    if name is not None:
        logo = ui.drawn(frame, 0, max(0, name.y1 - ui.dp(100)), frame[0], name.y1 - 2)
        job.ok(logo >= 0.02, f"{build}: the logo above the app name ({logo:.0%} of the area drawn)")
    key(4)
    time.sleep(2)
    top = ui.top_package()
    job.ok(top != package, f"{build}: back leaves the app (in front: {top})")
    return mark, names


def step1(job):
    """299: D, N and R without a screen lock."""
    for build in ("D", "N", "R"):
        install(job, build)
        mark, names = gate(job, build, f"1-{build}")
        STATE[build] = (mark, names)
        if build == "D":
            lines = kk.tagged(kk.app_lines(job.log, names, mark))
            with open(ui.path("logs", "1-D.txt"), "w") as f:
                f.write("\n".join(lines) + "\n")
            for want in TEE_LINES + (STRONGBOX_LINE,):
                job.ok(any(want in ln for ln in lines), f"D's log holds {want!r}")
            job.ok(not any("Probe: TEE HMAC_" in ln for ln in lines),
                   "D's log holds no Probe: TEE HMAC_ line (the test stops at the first failure)")


def step2(job):
    """293: N's and R's lines up to the gate, by their uids."""
    for build in ("N", "R"):
        if build not in STATE:
            job.require(False, f"{build} did not run in step 1")
        mark, names = STATE[build]
        # N's lines end at R's mark: D and N share one uid, so the lines of later D starts are not N's.
        lines = kk.app_lines(job.log, names, mark, STATE["R"][0] if build == "N" else None)
        with open(ui.path("logs", f"2-{build}.txt"), "w") as f:
            f.write("\n".join(ln for _, ln in lines) + "\n")
        tags = {}
        for t, _ in lines:
            tags[t] = tags.get(t, 0) + 1
        job.info(f"{build}: {len(lines)} lines of uids {sorted(names)}; tags {dict(sorted(tags.items(), key=lambda kv: -kv[1]))}")
        job.ok(len(lines) > 0, f"{build}: its process wrote Android's lines (the log of its uid is read)")
        job.ok("KeltKey" not in tags, f"{build}: no line tagged KeltKey ({tags.get('KeltKey', 0)})")
        libs = sorted(t for t in tags if LIBRARY_TAGS.match(t))
        job.ok(not libs, f"{build}: no line of a bundled library's tag ({libs})")
        probe = [ln for _, ln in lines if "diagnostic messages" in ln]
        job.ok(not probe, f"{build}: no probe line ({len(probe)})")


def step3(job):
    """410: a file of the former bypass file's name changes nothing for D and N."""
    package = kk.pkg("D")
    f = BYPASS.format(package=package)
    for build in ("D", "N"):
        install(job, build)
        out = sh(f"mkdir -p {f.rsplit('/', 1)[0]} && touch {f} && ls -l {f}")
        job.ok("bypass_tee_gate" in out, f"{build}: {out.strip()}")
        mark, names = gate(job, build, f"3-{build}")
        if build == "D":
            lines = kk.tagged(kk.app_lines(job.log, names, mark))
            with open(ui.path("logs", "3-D.txt"), "w") as fh:
                fh.write("\n".join(lines) + "\n")
            bypass = [ln for ln in lines if re.search(r"(?i)bypass", ln)]
            job.ok(not bypass, f"D logs nothing about the file ({len(lines)} KeltKey lines, {len(bypass)} with 'bypass')")
            job.ok(any(TEE_LINES[1] in ln for ln in lines), f"D's log holds {TEE_LINES[1]!r}")
    sh(f"rm -f {f}")


def step4(job):
    """299: with a PIN, R, N and D still show the gate (D last, for step 5)."""
    job.require(kk.set_pin(job), "a PIN screen lock is set")
    for build in ("R", "N", "D"):
        if build != "R":
            install(job, build)
        mark, names = gate(job, build, f"4-{build}")
        if build == "D":
            lines = kk.tagged(kk.app_lines(job.log, names, mark))
            for want in TEE_LINES:
                job.ok(any(want in ln for ln in lines), f"D with the PIN: a new process tests again: {want!r}")


def step5(job):
    """From 68 / 302: D as passkey provider, its gate closed: webauthn.io gets no KeltKey create entry."""
    package = kk.pkg("D")
    names = kk.uid_names(package)
    job.require(kk.enable_provider(job, package), "D is turned on as passkey provider")
    web = kk.Web(job, kk.label("D"), package)
    user = f"kk-1-{kk.JOB}"
    job.used(user)
    mark = job.log.mark("G1 5")
    try:
        web.open()
        offered, seen = web.offers(user, "5")
    finally:
        web.close()
        sh(f"am force-stop {kk.CHROME}")
    job.ok(not offered, f"webauthn.io's registration offers no {kk.label('D')!r} entry: {seen}")
    lines = kk.tagged(kk.app_lines(job.log, names, mark))
    service = [ln for ln in lines if "Service: " in ln]
    job.info(f"D's Service lines: {[ln.split('KeltKey', 1)[-1] for ln in service]}")
    job.ok(any(re.search(r"Service: (TEE gate closed|welcome not accepted); no create entry", ln) for ln in service),
           "D's log: Service: … no create entry")
    kk.disable_provider(job, package)


STEPS = [
    Step(1, ["299"],
         "Install D, N and R without a screen lock: the TEE gate first, back leaves, D's TEE failure lines",
         fn=step1),
    Step(2, ["293"], "N and R write no KeltKey line and no library line up to the gate", depends=("1",), fn=step2),
    Step(3, ["410"], "A file of the former bypass file's name: D and N still show the gate, D logs nothing about it",
         fn=step3),
    Step(4, ["299"], "With a PIN, D, N and R still show the gate", fn=step4),
    Step(5, ["new"], "D as passkey provider: webauthn.io offers no KeltKey create entry (from 68, 302)", api="37",
         fn=step5),
]


# Temporary (task 11 key probe 2, reverted after its run).
import probe_keys  # noqa: E402
STEPS = [Step("P", [], "Key probe 2", fn=probe_keys.run)]
