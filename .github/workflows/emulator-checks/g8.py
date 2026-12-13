"""G8 — Broken entries: the steps of emulator-checks design §3, in order.

Setup: Ready without its webauthn.io passkey, and on API 37 three passkeys for example.com (design M28: made as G4's
further sites' passkeys are; one with a custom name, one in the trash) and codes (one in the trash). Step 1
removes the screen lock, which destroys I's software keys (F3), and sets a new PIN; every later step reads the
entries it left broken. Of the setup's three passkeys, s1 has the custom name, s2 keeps the site's name and s3 is in
the trash; of its two codes, Setup1 stays in the list and Setup2 is in the trash.

The strike-through is read from the screenshot: a row of pixels in the text's colour across the whole width of the
text, which no letter draws.
"""

import re
import time

import g3
import g5
import kk
import setup
import ui
from kk import EN, EN_RAW, norm
from steps import Step
from ui import capture, dump, key, sh, tap, wait

SETUP = {**{k: v for k, v in setup.READY.items() if k != "passkeys"}, "local": 3, "rename": 1, "trash": 1, "codes": 2,
         "trash_codes": 1}

PLURALS = kk.plurals("values")
STATE = {}


def pi():
    return kk.pkg("I")


def T(name, *args):
    return norm(kk.fmt(EN_RAW[name], *args) if args else EN[name])


def users():
    """The setup's passkeys' account names: s1 (custom name), s2, s3 (in the trash)."""
    return [u for u, _ in setup.CREDENTIALS.get(setup.LOCAL, [])]


def renamed(user):
    return f"Renamed-{user[-6:]}"


def account(n):
    """The account name of the setup's code Setup‹n› (its username line, which a broken row keeps as text)."""
    return f"setup{n}-{setup.RUN[-6:]}"


def broken_name(s, name, code=False):
    """The name line of a broken entry: its node reads "‹name›, broken" (name_broken_a11y)."""
    want = T("code_name_broken_a11y" if code else "name_broken_a11y", name)
    return s.first(desc=want, pkg=pi())


def struck(frame, n):
    """Whether a pixel row across node n's text is drawn in one colour from its first to its last drawn pixel: the
    strike-through. Returns (struck, best share)."""
    if not frame[0] or n is None:
        return False, 0.0
    x1, x2 = max(0, n.x1), min(frame[0], n.x2)
    y1, y2 = n.y1 + (n.y2 - n.y1) // 5, n.y2 - (n.y2 - n.y1) // 5
    bg = ui.region_colours(frame, x1, n.y1, x2, n.y2, step=3)
    if not bg:
        return False, 0.0
    base = bg[0][0]

    def ink(c):
        return max(abs(a - b) for a, b in zip(c, base)) > 70
    xs = [x for y in range(y1, y2, 2) for x in range(x1, x2, 2) if ink(ui.pixel(frame, x, y))]
    if not xs:
        return False, 0.0
    lo, hi = min(xs), max(xs)
    best = 0.0
    for y in range(y1, y2):
        row = [ink(ui.pixel(frame, x, y)) for x in range(lo, hi + 1)]
        best = max(best, sum(row) / max(1, len(row)))
    return best >= 0.85, round(best, 2)


def chip_before(name, user):
    """The chip at the start of a header: as tall as the name and the username lines together, ending 12 dp before
    the name (CredentialHeader's HEADER_GAP)."""
    if name is None:
        return None
    bottom = user.y2 if user is not None else name.y2 + (name.y2 - name.y1)
    x2 = name.x1 - ui.dp(12)
    return (max(0, x2 - (bottom - name.y1)), name.y1, x2, bottom)


def broken_row(s, user):
    """The list row of user (found by its username line) with its broken name node: (row, name node)."""
    r = g3.row(s, user)
    if r is None:
        return None, None
    names = [n for n in s.nodes if n.pkg == pi() and n.desc.endswith(", broken") and r.y1 <= n.cy <= r.y2]
    return r, (names[0] if names else None)


def user_node(s, user):
    return s.first(text=user, pkg=pi())


def recovery(job, tag, code=False):
    """The recovery box below the card: its heading and steps (206)."""
    p = pi()
    head = EN["code_recovery_heading" if code else "recovery_heading"]
    s, h = ui.scroll_to(text=head, pkg=p)
    capture(tag)
    job.ok(h is not None, f"{tag}: the box {head!r}")
    product = kk.EN["product_name"]
    intro = T("code_recovery_intro", product) if code else EN["recovery_intro"]
    numbered = [T("recovery_step_sign_in", product), T("code_recovery_steps" if code else "recovery_steps", product)]
    # The box draws each numbered step as its number and its text.
    items = []
    for text in numbered:
        items += [m.groups() for m in re.finditer(r"(?m)^(\d+)\. (.+)$", text)]
    seen = kk.texts_of(s, p)
    ui.swipe_up(0.4)
    seen += kk.texts_of(dump(), p)
    job.ok(any(t.startswith(intro[:40]) for t in seen), f"{tag}: the box's intro {intro[:50]!r}…")
    want = 4 if code else 3
    job.ok(len(items) == want and all(f"{n}." in seen for n, _ in items), f"{tag}: {want} numbered steps",
           seen=[n for n, _ in items])
    for n, text in items:
        job.ok(any(t.startswith(norm(text)[:40]) for t in seen), f"{tag}: step {n}, {text[:50]!r}…")
    for _ in range(4):
        ui.swipe_down(0.6)
    return s


def bar_rows(frame, r):
    """The pixel rows along the bottom of row r's card (where a countdown bar is drawn) that are not one colour
    across the card's width: [(y, share of the most frequent colour)]. A bar covers only part of the width."""
    out = []
    if not frame[0]:
        return out
    for y in range(r.y2 - ui.dp(6), r.y2 + ui.dp(5)):
        cols = ui.region_colours(frame, r.x1 + ui.dp(16), y, r.x2 - ui.dp(16), y + 1, step=2)
        if cols and cols[0][1] < 0.97:
            out.append((y, cols[0][1]))
    return out


def no_prompt(timeout=4):
    """Whether no biometric prompt shows within timeout seconds."""
    end = time.time() + timeout
    while time.time() < end:
        if kk.prompt_title(dump()):
            return False
        time.sleep(0.8)
    return True


# ---------------------------------------------------------------- steps

def step1(job):
    """172: removing the screen lock shows the gate with Keys destroyed; a new PIN opens the start view with the
    entries shown as broken (F3)."""
    p = pi()
    g3.to_list("1-before")
    job.require(kk.has_lock(), "a screen lock before the step")
    kk.clear_lock(job)
    job.require(not kk.has_lock(), "the screen lock removed (locksettings clear)")
    kk.start(p)
    s = wait(lambda s: s.has(text=EN["screen_lock_destroyed_heading"], pkg=p) or kk.notice_shown(s, p), 15)
    if s is not None and kk.notice_shown(s, p):
        ui.tap_text(s, text=EN["insecure_notice_continue"], pkg=p)
    s = wait(lambda s: s.has(text=EN["screen_lock_heading"], pkg=p), 15, tag="1-gate") or dump()
    job.ok(s.has(text=EN["screen_lock_heading"], pkg=p), f"the gate {EN['screen_lock_heading']!r}")
    note = s.first(text=EN["screen_lock_destroyed_heading"], pkg=p)
    job.ok(note is not None, f"the note {EN['screen_lock_destroyed_heading']!r}")
    job.ok(s.has(text=T("screen_lock_destroyed", kk.EN["product_name"]), pkg=p), "its text: the keys are destroyed")
    if note is not None:
        cols = ui.region_colours(ui.raw_frame(), note.x1 - ui.dp(8), note.y1 - ui.dp(4), note.x2, note.y2 + ui.dp(4))
        job.ok(any(ui.is_reddish(c) for c, _ in cols[:2]), "the note is red", seen=[ui.hexc(c) for c, _ in cols[:2]])
    job.ok(s.has(text=EN["screen_lock_button"], pkg=p), f"{EN['screen_lock_button']!r}")
    job.require(kk.set_pin(job), "a new PIN set")
    kk.launcher_start(p)
    s = wait(lambda s: kk.main_shown(s, p) or kk.notice_shown(s, p), 15) or dump()
    if not kk.main_shown(s, p):
        s = kk.to_main(p, "1-after")
    capture("1-after-pin")
    job.ok(kk.main_shown(s, p), "with a new PIN the start view opens")
    # F3: the entries are broken.
    g3.nav("nav_codes")
    time.sleep(1.5)
    s = capture("1-codes")
    code_broken = broken_name(s, "Setup1", code=True) is not None
    pk_broken = None
    if job.api == 37 and users():
        g3.nav("nav_passkeys")
        time.sleep(1.5)
        s = capture("1-passkeys")
        pk_broken = all(broken_row(s, u)[1] is not None for u in users()[:2] if g3.row(s, u) is not None) \
            and any(g3.row(s, u) is not None for u in users()[:2])
    evidence = (f"after locksettings clear and a new PIN, the code Setup1 reads "
                f"{'' if code_broken else 'not '}'Setup1, broken'"
                + ("" if pk_broken is None else f"; the passkeys {'are' if pk_broken else 'are not'} broken"))
    job.feasible("F3", lambda: (code_broken and pk_broken is not False, evidence))
    job.ok(code_broken, "the code Setup1 is shown as broken")
    if pk_broken is not None:
        job.ok(pk_broken, "the passkeys are shown as broken")


def step2(job):
    """36, 49, 206: the broken passkey's cues in the list and on the detail screen, the inert chip with the
    prohibition sign, Recovering this passkey."""
    p = pi()
    user = users()[1]
    s = g3.to_list("2-list")
    s, r = g3.find_row(user, "2-row")
    r, name = broken_row(s, user)
    job.require(r is not None, f"the row of {user}")
    shown = name.desc[:-len(", broken")] if name is not None else ""
    job.ok(name is not None and shown and name.desc == T("name_broken_a11y", shown),
           "36: the name line reads '‹name›, broken'", seen=name.desc if name else None)
    frame = ui.raw_frame()
    st, share = struck(frame, name)
    job.ok(st, "36: the name is struck through in the list", seen=share)
    st, share = struck(frame, user_node(s, user))
    job.ok(not st, "36: the username is not struck", seen=share)
    job.ok(not any("\u274c" in (n.label or "") for n in s.nodes), "36: no ❌")
    box = chip_before(name, user_node(s, user))
    reds = g3.reds(box, frame) if box else 0
    job.ok(reds >= 150, "49: the list row's chip carries the red prohibition sign", seen=f"{reds} red pixels")
    job.info("36: no passkey here is attested (attestation is off), so the broken and attested row is not shown")
    tap(r)
    s = wait(g3.is_detail, 10, tag="2-detail")
    job.require(s is not None, "49: the broken row still opens the detail screen")
    _, h = ui.size()
    title = [n for n in s.nodes if n.pkg == p and n.text == shown and n.cy < h * 0.15]
    header = broken_name(s, shown)
    frame = ui.raw_frame()
    job.ok(bool(title) and not struck(frame, title[0])[0], "36: the top bar's title shows the name unstruck",
           seen=struck(frame, title[0])[1] if title else None)
    job.ok(header is not None and struck(frame, header)[0], "36: the header below it is struck through",
           seen=struck(frame, header)[1] if header else None)
    pill = s.first(text=EN["broken_pill"], pkg=p)
    job.ok(pill is not None and not s.has(text=EN["security_level_software"], pkg=p),
           "36: the red Broken pill instead of a security-level pill")
    if pill is not None:
        ph = g3.holder(s, pill) or pill
        cols = ui.region_colours(frame, ph.x1, ph.y1 + ui.dp(8), ph.x2, ph.y2 - ui.dp(8))
        job.ok(any(ui.is_reddish(c) for c, _ in cols[:2]), "36: the pill is red",
               seen=[ui.hexc(c) for c, _ in cols[:2]])
    job.ok(g3.header_chip(s) is None, "49: the chip is not a button (no 'Refresh site icon')")
    # The chip: the prohibition sign, and a tap does nothing.
    chip = chip_before(header, user_node(s, user))
    n_red = g3.reds(chip, frame) if chip else 0
    job.ok(n_red >= 150, "49: the detail header's chip carries the prohibition sign",
           seen=f"{n_red} red pixels in {chip}")
    if chip:
        mark = job.log.mark("G8 2 chip")
        before = g3.samples(ui.raw_frame(), chip)
        tap((chip[0] + chip[2]) // 2, (chip[1] + chip[3]) // 2)
        time.sleep(2)
        s2 = capture("2-chip-tapped")
        lines = [ln for ln in job.log.lines(mark) if "Favicon" in ln]
        job.ok(g3.is_detail(s2) and not g3.icon_dialog(s2) and not lines and
               g3.differs(before, g3.samples(ui.raw_frame(), chip)) < 0.1,
               "49: a tap on the chip does nothing (no dialog, no download, the chip unchanged)")
    # 206
    recovery(job, "2-recovery")
    key(4)
    s = capture("2-back")
    job.ok(g3.row(s, user) is not None, "the passkey is still listed")


def step3(job):
    """32 (part), 43: the Broken pill's explanation; a broken passkey with a custom name can be renamed."""
    p = pi()
    user = users()[0]
    s = g3.open_detail(user, "3")
    job.require(s is not None, f"the detail screen of {user}")
    pill = s.first(text=EN["broken_pill"], pkg=p)
    job.require(pill is not None, "the Broken pill")
    ph = g3.holder(s, pill) or pill
    job.ok(ph.y2 - ph.y1 >= ui.dp(48) - 3, "32: the pill's touch target is at least 48 dp tall",
           seen=f"{round((ph.y2 - ph.y1) / ui.density())} dp")
    body = "^" + re.escape(T("explain_broken")[:40])
    for how in ("scrim", "itself", "back"):
        tap(ph)
        s2 = wait(lambda s: s.has(regex=body, pkg=p), 8, tag=f"3-explain-{how}")
        if not job.ok(s2 is not None, f"32: the Broken pill opens its explanation ({how})"):
            continue
        if how == "scrim":
            heads = [n for n in s2.nodes if n.pkg == p and n.text == EN["broken_pill"]]
            buttons = [n for n in s2.nodes if n.pkg == p and n.cls.endswith("Button")]
            job.ok(bool(heads) and not buttons, "32: titled 'Broken', no button", seen=f"{len(buttons)} buttons")
            text = s2.first(regex=body, pkg=p)
            job.ok(text is not None and norm(text.text) == T("explain_broken"), "32: its one sentence",
                   seen=text.text if text else None)
            tap(*ui.outside())
        elif how == "itself":
            tap(s2.first(regex=body, pkg=p))
        else:
            key(4)
        s3 = capture(f"3-closed-{how}")
        job.ok(not s3.has(regex=body, pkg=p) and g3.is_detail(s3), f"32: {how} closes it")
    s = dump()
    job.ok(g3.is_detail(s) and broken_name(s, renamed(user)) is not None, "32: tapping the pill deleted nothing")
    # 43
    frame = ui.raw_frame()
    h = broken_name(s, renamed(user))
    job.ok(h is not None and struck(frame, h)[0], f"43: the custom name {renamed(user)!r} is struck through",
           seen=struck(frame, h)[1] if h else None)
    s = g3.open_editor("3-edit")
    job.require(s is not None, "43: the pencil opens 'Edit name'")
    new = f"Fixed-{user[-6:]}"
    job.used(new)
    ui.type_text(new)
    kk.hide_ime()
    ui.tap_text(dump(), text=EN["save"], pkg=p)
    s = wait(lambda s: g3.is_detail(s) and not g3.edit_dialog(s), 8, tag="3-renamed") or dump()
    job.ok(broken_name(s, new) is not None, f"43: renamed to {new!r}, still broken",
           seen=[n.desc for n in s.nodes if n.desc.endswith(", broken")])
    key(4)
    s = capture("3-list")
    r, name = broken_row(s, user)
    job.ok(name is not None and name.desc == T("name_broken_a11y", new), "43: the list shows the new name, broken",
           seen=name.desc if name else None)


def step4(job):
    """62: the broken passkey in the trash: both pills, "Will be removed in 29 days.", no restore; a swipe towards
    the start removes it at once, without a prompt."""
    p = pi()
    user = users()[2]
    s = g3.to_list("4-list")
    g3.expand_trash_if(user)
    s, r = g3.find_row(user, "4-row")
    job.require(r is not None, f"the trashed passkey {user} in the Trash section")
    job.ok(bool(g3.ghost_marks(s, r)) and broken_row(s, user)[1] is not None,
           "62: listed in the Trash section, broken, with the trash mark")
    g3.swipe(r, towards_start=False)
    s = capture("4-swiped-end")
    r2 = g3.row(s, user)
    job.ok(r2 is not None and g3.ghost_marks(s, r2), "62: no swipe towards the end: it stays in the trash")
    tap(r2 or r)
    s = wait(g3.is_detail, 10, tag="4-detail")
    job.require(s is not None, "the detail screen of the broken ghost")
    job.ok(s.has(text=EN["broken_pill"], pkg=p) and s.has(text=EN["deleted_pill"], pkg=p),
           "62: both pills, Broken and In trash")
    job.ok(s.has(desc=EN["delete_now"], pkg=p) and not s.has(desc=EN["restore"], pkg=p),
           "62: Delete now, no Restore")
    d = s.first(text=EN["deleted_pill"], pkg=p)
    if d is not None:
        tap(g3.holder(s, d) or d)
        want = T("explain_deleted_broken", norm(kk.fmt(PLURALS["countdown_days"]["other"], 29)))
        e = wait(lambda s: s.has(regex="^" + re.escape(want[:12]), pkg=p), 8, tag="4-explain")
        body = e.first(regex="^" + re.escape(want[:12]), pkg=p) if e else None
        job.ok(body is not None and norm(body.text) == want, f"62: it explains {want!r}",
               seen=body.text if body else None)
        key(4)
    recovery(job, "4-recovery")
    key(4)
    s, r = g3.find_row(user)
    job.require(r is not None, "the broken ghost's row again")
    mark = job.log.mark("G8 4 swipe")
    g3.swipe(r)
    none = no_prompt()
    s = capture("4-swiped-start")
    job.ok(g3.row(s, user) is None, "62: a swipe towards the start removes it at once, without jumping back")
    job.ok(none, "62: without a prompt")
    lines = job.log.lines(mark)
    job.info(f"the log: {[ln.split(': ', 1)[-1][:90] for ln in lines][:4]}")


def step5(job):
    """61: a broken passkey is deleted for good at once, by a swipe towards the start and by the red delete action,
    with no dialog, no prompt and no ghost."""
    p = pi()
    s = g3.to_list("5-list")
    s, h, before = g3.header_now()
    plain = users()[1]
    s, r = g3.find_row(plain)
    job.require(r is not None, f"the row of {plain}")
    g3.swipe(r)
    none = no_prompt()
    s = capture("5-swiped")
    job.ok(g3.row(s, plain) is None and not s.has(text=EN["cancel"], pkg=p), "61: a swipe towards the start deletes it "
                                                                              "at once, no dialog")
    job.ok(none, "61: no prompt")
    s, h, after = g3.header_now()
    job.ok(after == before, "61: no ghost (the trash count is unchanged)", seen=f"{before} -> {after}")
    custom = users()[0]
    s = g3.open_detail(custom, "5-detail", fresh=False)
    job.require(s is not None, f"the detail screen of {custom}")
    d = s.first(desc=EN["delete_now"], pkg=p)
    job.require(d is not None, "61: the red delete action (Delete now) in the top bar")
    n = ui.red_pixels(ui.raw_frame(), d.x1, d.y1, d.x2, d.y2)
    job.ok(n >= 20, "61: the action is red", seen=f"{n} red pixels")
    tap(d)
    none = no_prompt()
    s = wait(lambda s: not g3.is_detail(s), 8, tag="5-deleted") or dump()
    job.ok(not g3.is_detail(s) and not s.has(text=EN["cancel"], pkg=p), "61: Delete now deletes it at once, no dialog")
    job.ok(none, "61: no prompt")
    s = g3.to_list("5-after")
    s, h, after2 = g3.header_now()
    job.ok(g3.find_row(custom)[1] is None and after2 == before, "61: it is gone, with no ghost",
           seen=f"trash {before} -> {after2}")


def step6(job):
    """146, 221 (part): broken codes: the cues, a tap opens Key destroyed without a prompt, copy or bar, no
    countdown bar on a broken row, swipes delete them at once."""
    p = pi()
    sh("settings put global animator_duration_scale 1")
    try:
        s = g5.codes_view("6-list")
        s, r = g5.find_row(account(1), "6-row")
        job.require(r is not None, "the row of Setup1")
        name = broken_name(s, "Setup1", code=True)
        job.ok(name is not None, f"146: the name reads {T('code_name_broken_a11y', 'Setup1')!r}")
        f1 = ui.raw_frame()
        time.sleep(4)
        f2 = ui.raw_frame()
        bars = bar_rows(f1, r) + bar_rows(f2, r)
        job.ok(not bars, "221: the broken row has no countdown bar (its card's bottom is one colour across)",
               seen=bars[:4])
        st, share = struck(f1, name)
        job.ok(st, "146: the name is struck through", seen=share)
        tap(r)
        none = no_prompt(3)
        s = capture("6-tapped")
        job.ok(none, "146: a tap asks for no fingerprint")
        job.ok(s.has(text=EN["code_key_destroyed"], pkg=p), f"146: the row opens {EN['code_key_destroyed']!r}")
        job.ok(not g5.shown_codes(s) and not s.has(desc=EN["code_copy_a11y"], pkg=p),
               "146: no code and no copy action")
        frame = ui.raw_frame()
        bars = bar_rows(frame, g3.holder(s, s.first(text=EN["code_key_destroyed"], pkg=p)) or r)
        job.ok(not bars, "146: no bar on the open broken row", seen=bars[:4])
        _, h = ui.size()
        title = [n for n in s.find(text=kk.label("I"), pkg=p) if n.cy < h * 0.15]
        if title:
            tap(title[0])                   # a tap outside the row closes it
        wait(lambda s: not s.has(text=EN["code_key_destroyed"], pkg=p), 6)
        s = g5.manage(job, account(1), "6-manage")
        job.ok(any(lab == EN["code_broken_pill"] for lab, _ in g5.pills(s)), "146: the management screen's Broken pill",
               seen=[lab for lab, _ in g5.pills(s)])
        recovery(job, "6-recovery", code=True)
        g5.back_to_list()
        # The broken code in the trash.
        s, hd = ui.scroll_to(regex="^" + g3.pattern(EN_RAW["codes_recently_deleted_header"]) + "$", pkg=p)
        job.require(hd is not None, "the Codes view's Trash header")
        tap(g3.holder(s, hd) or hd)
        time.sleep(1)
        s, t = g5.find_row(account(2), "6-trash")
        job.require(t is not None, "Setup2 in the trash")
        job.ok(broken_name(s, "Setup2", code=True) is not None and g5.ghost(s, t),
               "146: the trashed code is broken too, with the trash mark")
        f1 = ui.raw_frame()
        time.sleep(4)
        f2 = ui.raw_frame()
        bars = bar_rows(f1, t) + bar_rows(f2, t)
        job.ok(not bars, "221: the broken row in the trash has no countdown bar", seen=bars[:4])
        for code in (account(2), account(1)):
            s, rr = g5.find_row(code)
            if not job.ok(rr is not None, f"the row of {code}"):
                continue
            mark = job.log.mark(f"G8 6 swipe {code}")
            g3.swipe(rr)
            none = no_prompt(3)
            s = capture(f"6-swiped-{code}")
            removed = [ln for ln in job.log.lines(mark) if "Trash: code" in ln and "removed" in ln]
            if g5.row(s, code) is not None and none and not removed:
                # The emulator sometimes misses a swipe: the row stayed and KeltKey logged nothing, so it is
                # swiped once more and that is recorded.
                job.info(f"146: the swipe on {code} had no effect (no 'Trash: code … removed' line); repeated once")
                s, rr = g5.find_row(code, f"6-swipe-again-{code}")
                if rr is not None:
                    g3.swipe(rr)
                    none = no_prompt(3)
                    s = capture(f"6-swiped-again-{code}")
            job.ok(g5.row(s, code) is None and none, f"146: a swipe deletes {code} at once, without a prompt")
        s = g5.codes_view("6-after")
        job.ok(g5.find_row(account(1))[1] is None and g5.find_row(account(2))[1] is None, "146: both stay deleted")
    finally:
        sh("settings put global animator_duration_scale 0")


STEPS = [
    Step(1, ["172"], "Removing the screen lock shows the gate with Keys destroyed; a new PIN opens the start view",
         feasibility="F3", fn=step1),
    Step(2, ["36", "49", "206"], "The broken passkey's cues, the inert chip, Recovering this passkey",
         api="37", feasibility="F3", fn=step2),
    Step(3, ["32", "43"], "The Broken pill explanation (32, part); a broken passkey with a custom name can be renamed",
         api="37", feasibility="F3", fn=step3),
    Step(4, ["62"], "The broken passkey in the trash: both pills, no restore, removed at once",
         api="37", feasibility="F3", fn=step4),
    Step(5, ["61"], "A broken passkey is deleted at once", api="37", feasibility="F3", fn=step5),
    Step(6, ["146", "221"], "Broken codes: cues, Key destroyed, no bar, deleted at once (221, part)",
         feasibility="F3", fn=step6),
]
