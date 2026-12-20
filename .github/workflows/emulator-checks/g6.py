"""G6 — Settings and Info: the steps of emulator-checks design §3, in order.

Setup: Ready.

Parts (emulator-checks-split M5, M6; plan.PARTS): G6a runs steps 1-2 and G6b steps 3-5, each after the setup alone:
no step of the group reads another's state, so G6 has no PART_SETUP.
"""

import re
import time

import g3
import kk
import setup
import ui
from kk import AR, EN, norm
from steps import SiteUnavailable, Step
from ui import capture, dump, key, sh, tap, wait

SETUP = setup.READY

SECTIONS = ("settings_provider_heading", "attestation_heading", "settings_icons_heading", "settings_totp_heading",
            "settings_start_view_heading", "settings_hardware_heading")
# A text of each section's explanation, shown only while it is expanded.
EXPLAINED = {"settings_provider_heading": "settings_provider_intro", "attestation_heading": "attestation_explanation",
             "settings_icons_heading": "settings_icon_taps_explanation", "settings_totp_heading": "settings_totp_explanation",
             "settings_start_view_heading": "settings_start_view",
             "settings_hardware_heading": "settings_hardware_explanation"}
KINDS = (("PASSKEY", "nav_passkeys", None), ("HMAC_SHA1", "hardware_kind_codes", "algorithm_sha1"),
         ("HMAC_SHA256", "hardware_kind_codes", "algorithm_sha256"),
         ("HMAC_SHA512", "hardware_kind_codes", "algorithm_sha512"))
STATE = {}


def pi():
    return kk.pkg("I")


def app():
    return kk.label("I")


def T(name, *args, texts=EN):
    raw = (kk.EN_RAW if texts is EN else kk.AR_RAW).get(name, kk.EN_RAW[name])
    return norm(kk.fmt(raw, *args) if args else txt(texts, name))


def txt(texts, name):
    """A text of texts; the product name and other untranslated strings come from English."""
    return texts.get(name, EN[name])


def prefix(name, n=30, texts=EN, *args):
    return "^" + re.escape(T(name, *args, texts=texts)[:n])


# ---------------------------------------------------------------- screens

def nav_items(s, texts=EN):
    """The navigation bar's items, left to right: [(label, node)]."""
    _, h = ui.size()
    out = []
    for name in ("nav_passkeys", "nav_codes", "nav_settings"):
        for n in s.nodes:
            if n.pkg == pi() and n.cy > h * 0.8 and (n.text == texts[name] or n.desc.startswith(texts[name])):
                out.append((texts[name], n))
                break
    return sorted(out, key=lambda x: x[1].cx)


def selected_nav(s, texts=EN):
    """The label of the navigation bar's selected item."""
    _, h = ui.size()
    for name in ("nav_passkeys", "nav_codes", "nav_settings"):
        n = s.first(text=texts[name], pkg=pi())
        if n is None:
            continue
        holders = [x for x in s.nodes if x.pkg == pi() and x.cy > h * 0.8 and x.x1 <= n.cx <= x.x2
                   and x.y1 <= n.cy <= x.y2 and x.selected]
        if holders or n.selected:
            return texts[name]
    return None


def is_info(s, texts=EN):
    """The Info page: the back arrow and its three tabs at the top (its content may show the headings Passkeys and
    Codes low on the screen, where the navigation bar would be)."""
    p = pi()
    return s.has(desc=texts["back"], pkg=p) and all(tab_node(s, t, texts) is not None
                                                     for t in ("product_name", "nav_passkeys", "nav_codes"))


def info_tab(s, texts=EN):
    """The selected Info tab's label."""
    p = pi()
    _, h = ui.size()
    for name in ("product_name", "nav_passkeys", "nav_codes"):
        for n in s.find(text=txt(texts, name), pkg=p):
            if n.cy > h * 0.3:
                continue                    # a heading in the content, not the tab
            holders = [x for x in s.nodes if x.pkg == p and x.x1 <= n.cx <= x.x2 and x.y1 <= n.cy <= x.y2 and x.selected]
            if holders or n.selected:
                return txt(texts, name)
    return None


def tab_node(s, name, texts=EN):
    _, h = ui.size()
    c = [n for n in s.find(text=txt(texts, name), pkg=pi()) if n.cy < h * 0.3]
    return c[0] if c else None


def open_info(job, tag, texts=EN):
    s = dump()
    i = s.first(desc=texts["info_title"], pkg=pi())
    job.require(i is not None, f"{tag}: the (i) button")
    tap(i)
    s = wait(lambda s: is_info(s, texts), 10, tag=f"{tag}-info") or dump()
    return s


def top_bar(job, s, tag):
    """The one top bar with the build's name and (i)."""
    _, h = ui.size()
    titles = [n for n in s.find(text=app(), pkg=pi()) if n.cy < h * 0.15]
    info = [n for n in s.find(desc=EN["info_title"], pkg=pi()) if n.cy < h * 0.15]
    job.ok(len(titles) == 1 and len(info) == 1, f"{tag}: one top bar with {app()!r} and (i)",
           seen=f"{len(titles)} titles, {len(info)} (i) buttons")


def is_link(c):
    """The link's primary colour (a blue) or its anti-aliased edge, not the body text's grey."""
    r, g, b = c
    return b >= r + 30 and b >= g + 15


def link_point(s, text_node):
    """The centre of the link-coloured pixels inside a text node, or None."""
    frame = ui.raw_frame()
    pts = [(x, y) for y in range(text_node.y1, text_node.y2, 2) for x in range(text_node.x1, text_node.x2, 2)
           if is_link(ui.pixel(frame, x, y))]
    if len(pts) < 6:
        return None
    # The link's last line: the lowest band of link pixels.
    low = max(y for _, y in pts)
    band = [(x, y) for x, y in pts if y >= low - ui.dp(14)]
    return sum(x for x, _ in band) // len(band), sum(y for _, y in band) // len(band)


def tap_link(job, s, text_name, tag, *args):
    """Taps the link inside the text of text_name (its link pixels, or a clickable child node with the link text)."""
    s, n = ui.scroll_to(regex=prefix(text_name, 30, EN, *args), pkg=pi())
    _, h = ui.size()
    for _ in range(3):
        if n is None or n.y2 < h * 0.8:
            break
        ui.swipe_up(0.25)                   # the whole text above the bottom edge, so its link is drawn
        s = dump()
        n = s.first(regex=prefix(text_name, 30, EN, *args), pkg=pi())
    if n is None:
        return job.ok(False, f"{tag}: the text {T(text_name, *args)[:40]!r}")
    pt = link_point(s, n)
    capture(f"{tag}-link")
    if pt is None:
        return job.ok(False, f"{tag}: link pixels in {T(text_name, *args)[:40]!r}")
    tap(*pt)
    time.sleep(1.5)
    return True


def to_main(tag, fresh=True):
    return g3.main(tag, fresh)


# ---------------------------------------------------------------- steps

def step1(job):
    """178: the tabs in order, the one top bar, (i); search texts and the Trash's expansion survive tab switches,
    the Info page and rotation."""
    p = pi()
    issuer, trashed = "G6Alpha", "G6Beta"
    for n, name in enumerate((issuer, trashed)):
        account = f"g6-{n}-{kk.JOB}"
        job.used(name, account, setup.SECRETS[n])
        job.require(kk.add_code(job, p, setup.SECRETS[n], name, account, f"1-code-{n}"), f"the code {name} saved")
    setup.to_trash(job, p, trashed, "code")
    s = to_main("1-start")
    order = [label for label, _ in nav_items(s)]
    job.ok(order == [EN["nav_passkeys"], EN["nav_codes"], EN["nav_settings"]], "the tabs Passkeys, Codes, Settings in "
                                                                                "that order", seen=order)
    for name in ("nav_passkeys", "nav_codes", "nav_settings"):
        g3.nav(name)
        time.sleep(1)
        s = capture(f"1-{name}")
        top_bar(job, s, EN[name])
        s = open_info(job, f"1-{name}")
        job.ok(is_info(s) and info_tab(s) == EN["product_name"], f"{EN[name]}: (i) opens Info directly",
               seen=info_tab(s))
        key(4)
        time.sleep(1.5)
    # The Codes view's search text and Trash expansion.
    g3.nav("nav_codes")
    time.sleep(1)
    s, h = ui.scroll_to(regex="^" + g3.pattern(kk.EN_RAW["codes_recently_deleted_header"]) + "$", pkg=p)
    job.require(h is not None, "the Codes view's Trash header")
    tap(g3.holder(s, h) or h)
    time.sleep(1)
    s = capture("1-trash-open")
    job.require(s.has(contains=trashed, pkg=p), f"the Trash expanded shows {trashed}")
    # The Passkeys view has a search field only with a passkey: the setup's (API 37), unless it ran without it (M27).
    has_passkeys = job.api == 37 and not job.without
    if not has_passkeys and job.api == 37:
        job.info("178: the Passkeys search part is not run: " + job.without)
    if job.api != 37:
        job.info("178: the Passkeys search part is not run: it needs a passkey, which API 34 cannot hold")
    if has_passkeys:
        g3.nav("nav_passkeys")
        time.sleep(1)
        g3.search("kk")
        STATE["passkeys_query"] = "kk"
    g3.nav("nav_settings")
    time.sleep(1)

    def check(what):
        g3.nav("nav_codes")
        time.sleep(1)
        s, _ = ui.scroll_to(contains=trashed, pkg=p)
        job.ok(s.has(contains=trashed, pkg=p), f"{what}: the Codes view's Trash stays expanded")
        if has_passkeys:
            g3.nav("nav_passkeys")
            time.sleep(1)
            s = dump()
            f = s.first(cls="EditText", pkg=p)
            job.ok(f is not None and f.text == "kk", f"{what}: the Passkeys search text stays", seen=f.text if f else None)
    check("after tab switches")
    open_info(job, "1-info")
    key(4)
    time.sleep(1.5)
    check("after the Info page")
    kk.rotate(1)
    capture("1-rotated")
    check("after a rotation")
    kk.rotate(0)
    # The Codes search text.
    g3.nav("nav_codes")
    time.sleep(1)
    s = g3.search("Alph")
    job.require(s.has(contains=issuer, pkg=p), "the Codes search 'Alph' shows G6Alpha")
    for what in ("tab switch", "Info", "rotation"):
        if what == "tab switch":
            g3.nav("nav_settings")
            time.sleep(1)
        elif what == "Info":
            open_info(job, "1-info-codes")
            key(4)
            time.sleep(1.5)
        else:
            kk.rotate(1)
        g3.nav("nav_codes")
        time.sleep(1)
        s = capture(f"1-codes-{what.split()[0].lower()}")
        f = s.first(cls="EditText", pkg=p)
        job.ok(f is not None and f.text == "Alph", f"after {what}: the Codes search text stays",
               seen=f.text if f else None)
    kk.rotate(0)
    g3.clear_search()
    # The rest ran; the Passkeys search part needs the setup's passkey (M27, R3.4).
    if job.api == 37 and job.without and not any(o["ok"] is False for o in job.current["observations"]):
        raise SiteUnavailable(job.without)


def info_texts(job, tag):
    """The selected Info tab's texts from top to bottom (scrolled down and back)."""
    return kk.collect(pi(), swipes=14)


def warning_collapsed(job, s, tag):
    p = pi()
    h = s.first(text=EN["warning_heading"], pkg=p)
    if h is None:
        s, h = ui.scroll_to(text=EN["warning_heading"], pkg=p)
    job.ok(h is not None, f"{tag}: the Warning section")
    if h is None:
        return
    frame = ui.raw_frame()
    cols = ui.region_colours(frame, h.x1 - ui.dp(8), h.y1, h.x2, h.y2)
    job.ok(any(ui.is_reddish(c) for c, share in cols[:2]), f"{tag}: the Warning section is red",
           seen=[ui.hexc(c) for c, _ in cols[:2]])
    job.ok(not s.has(regex=prefix("welcome_reset", 25), pkg=p) and not s.has(text=EN["warning_accepted"], pkg=p),
           f"{tag}: the Warning section is collapsed and its header shows only its heading")


def step2(job):
    """179, 195, 205: the Info tabs, the KeltKey tab's headings and links, the Settings link in the Codes intro."""
    p = pi()
    for name in ("nav_passkeys", "nav_codes", "nav_settings"):
        to_main(f"2-{name}")
        g3.nav(name)
        time.sleep(1)
        s = open_info(job, f"2-{name}")
        tabs = [n.text for n in sorted((tab_node(s, t) for t in ("product_name", "nav_passkeys", "nav_codes")
                                        if tab_node(s, t) is not None), key=lambda n: n.cx)]
        job.ok(tabs == [EN["product_name"], EN["nav_passkeys"], EN["nav_codes"]] and info_tab(s) == EN["product_name"],
               f"from {EN[name]}: the tabs KeltKey, Passkeys, Codes with KeltKey selected", seen=(tabs, info_tab(s)))
        if name == "nav_codes":
            tap(tab_node(s, "nav_codes"))       # (i) opens KeltKey again next time
            time.sleep(1)
        key(4)
        s = wait(lambda s: bool(nav_items(s)), 10) or dump()
        job.ok(selected_nav(s) == EN[name], f"back returns to {EN[name]}", seen=selected_nav(s))
    to_main("2-texts")
    s = open_info(job, "2-keltkey")
    job.ok(info_tab(s) == EN["product_name"], "(i) opens KeltKey every time, also after the Codes tab was shown",
           seen=info_tab(s))
    warning_collapsed(job, s, "KeltKey")
    seen = info_texts(job, "2-keltkey")
    want = [app(), T("info_tagline"), EN["warning_heading"], EN["nav_passkeys"], EN["nav_codes"],
            EN["info_version_heading"], EN["info_legal_heading"]]
    missing = [w for w in want if not any(t == w or t.startswith(w[:30]) for t in seen)]
    job.ok(not missing, "KeltKey tab: the name, the intro, Warning, the headings Passkeys and Codes, Version, Legal",
           seen=f"missing {missing}")
    job.ok(EN["onboarding_setup_heading"] not in seen and EN["attestation_heading"] not in seen
           and EN["section_show"] not in seen, "KeltKey tab: no Setup, no Attestation, no Show button")
    # Passkeys tab.
    s = dump()
    tap(tab_node(s, "nav_passkeys"))
    time.sleep(1.5)
    s = capture("2-passkeys")
    job.ok(info_tab(s) == EN["nav_passkeys"], "the Passkeys tab selected", seen=info_tab(s))
    warning_collapsed(job, s, "Passkeys")
    seen = info_texts(job, "2-passkeys")
    intro = T("info_passkeys_intro", EN["product_name"])
    want = [app(), intro, EN["warning_heading"], EN["onboarding_create_heading"], EN["info_computer_heading"]]
    missing = [w for w in want if not any(t == w or t.startswith(w[:30]) for t in seen)]
    job.ok(not missing, "Passkeys tab: the name, its intro, Warning, Creating a passkey on this phone and from a "
                        "computer", seen=f"missing {missing}")
    job.ok(not re.search(r"\balso\b", intro) and EN["nav_codes"] not in intro,
           "the Passkeys intro says neither 'also' nor anything about Codes")
    job.ok(EN["onboarding_setup_heading"] not in seen and EN["attestation_heading"] not in seen
           and EN["section_show"] not in seen and EN["info_codes_add_heading"] not in seen,
           "Passkeys tab: no Setup, no Attestation, no Show button, nothing of Codes")
    # Its position and expansion: expand Warning, scroll down, switch to Codes and back.
    s, h = ui.scroll_to(text=EN["warning_heading"], pkg=p, up=False)
    if h is not None:
        tap(h)
        time.sleep(1)
    ui.swipe_up(0.3)
    before = capture("2-passkeys-position")
    first = [t for t in kk.texts_of(before, p) if t not in (EN["product_name"], EN["nav_passkeys"], EN["nav_codes"])][:3]
    tap(tab_node(before, "nav_codes"))
    time.sleep(1.5)
    s = capture("2-codes")
    job.ok(info_tab(s) == EN["nav_codes"], "the Codes tab selected", seen=info_tab(s))
    warning_collapsed(job, s, "Codes")
    seen = info_texts(job, "2-codes")
    want = [app(), EN["warning_heading"], EN["info_codes_add_heading"]]
    missing = [w for w in want if w not in seen]
    job.ok(not missing and any(t.startswith(T("info_codes_intro", EN["product_name"], EN["info_codes_settings_link"])[:30])
                               for t in seen), "Codes tab: the name, its intro, Warning, Adding a code",
           seen=f"missing {missing}")
    job.ok(EN["onboarding_create_heading"] not in seen and EN["section_show"] not in seen,
           "Codes tab: nothing of Passkeys, no Show button")
    s = dump()
    tap(tab_node(s, "nav_passkeys"))
    time.sleep(1.5)
    after = capture("2-passkeys-back")
    again = [t for t in kk.texts_of(after, p) if t not in (EN["product_name"], EN["nav_passkeys"], EN["nav_codes"])][:3]
    job.ok(again == first, "the Passkeys tab keeps its position and its expanded Warning", seen=(first, again))
    # 195: the KeltKey tab's links select the Info tabs.
    tap(tab_node(after, "product_name"))
    time.sleep(1.5)
    for text_name, target in (("info_keltkey_passkeys", "nav_passkeys"), ("info_keltkey_codes", "nav_codes")):
        s = dump()
        if info_tab(s) != EN["product_name"]:
            tap(tab_node(s, "product_name"))
            time.sleep(1.5)
        if text_name == "info_keltkey_passkeys":
            done = tap_link(job, s, text_name, f"2-{target}", EN["nav_passkeys"])
        else:
            done = tap_link(job, s, text_name, f"2-{target}", EN["nav_codes"])
        s = capture(f"2-{target}-by-link")
        job.ok(done and is_info(s) and info_tab(s) == EN[target],
               f"195: the link in the {EN[target]} text selects the {EN[target]} tab without leaving the page",
               seen=info_tab(s))
    # 205: the Settings link in the Codes intro, with TOTP codes on and off.
    for totp in (True, False):
        if not totp:
            g3.settings("2-settings-totp")
            g3.set_switch(job, T("settings_totp_toggle", EN["product_name"]), False, "2-totp-off")
            s = open_info(job, "2-totp-off")
            for text_name, target in (("info_keltkey_codes", "nav_codes"),):
                done = tap_link(job, s, text_name, "2-off-codes", EN["nav_codes"])
                s = capture("2-off-codes")
                job.ok(done and info_tab(s) == EN["nav_codes"], "195: with TOTP codes off the Codes link opens Codes",
                       seen=info_tab(s))
        else:
            to_main("2-205")
            s = open_info(job, "2-205")
            tap(tab_node(s, "nav_codes"))
            time.sleep(1.5)
        s = dump()
        if info_tab(s) != EN["nav_codes"]:
            tap(tab_node(s, "nav_codes"))
            time.sleep(1.5)
        done = tap_link(job, dump(), "info_codes_intro", f"2-205-{totp}", EN["product_name"],
                        EN["info_codes_settings_link"])
        s = wait(lambda s: bool(nav_items(s)), 8, tag=f"2-205-{'on' if totp else 'off'}") or dump()
        job.ok(done and selected_nav(s) == EN["nav_settings"] and not is_info(s),
               f"205: with TOTP codes {'on' if totp else 'off'} the Settings link shows the Settings tab",
               seen=selected_nav(s))
    g3.settings("2-totp-on")
    g3.set_switch(job, T("settings_totp_toggle", EN["product_name"]), True, "2-totp-on")


def headings(texts=EN):
    """The Settings tab's section headings in order (scrolled through)."""
    seen = kk.collect(pi(), swipes=14)
    names = {norm(texts[n]): n for n in SECTIONS}
    return [names[t] for t in seen if t in names], seen


def header(name, texts=EN):
    """name's section header, scrolled into view and away from the screen's edges: a header found while it is still
    partly under the top bar (or near the navigation bar) takes a tap on the bar instead (run 49372622890, G6 API
    37 step 3: Site icons' header at y 296-359, its taps at y 322 and 301 did nothing)."""
    s, n = ui.scroll_to(text=texts[name], pkg=pi(), up=False)
    if n is None:
        s, n = ui.scroll_to(text=texts[name], pkg=pi(), up=True)
    _, h = ui.size()
    for _ in range(2):
        if n is None or h * 0.2 <= n.cy <= h * 0.8:
            break
        (ui.swipe_down if n.cy < h * 0.2 else ui.swipe_up)(0.2)
        s = dump()
        n = s.first(text=texts[name], pkg=pi()) or n
    return s, n


def expanded(name, texts=EN):
    s, n = header(name, texts)
    ui.swipe_up(0.15)
    s = dump()
    return s.has(regex=prefix(EXPLAINED[name], 25, texts, EN["product_name"]), pkg=pi()) or \
        s.has(regex=prefix(EXPLAINED[name], 25, texts), pkg=pi())


def control(name, text, texts=EN):
    """The control text of name's section: the header is scrolled into view first and the control is looked for
    below it (expanded() leaves the list scrolled, so the control can sit under the top bar)."""
    header(name, texts)
    return ui.scroll_to(text=text, pkg=pi())[1]


def toggle(name, texts=EN):
    s, n = header(name, texts)
    if n is not None:
        time.sleep(0.8)                     # a tap during a scroll's fling only stops it
        s = dump()
        n = s.first(text=texts[name], pkg=pi()) or n
        tap(g3.holder(s, n) or n)
        time.sleep(1.5)
    return n is not None


def toggled(job, name, want, texts=EN):
    """A tap on name's header that should leave the section expanded (want True) or collapsed, through
    kk.act_verified: a tap after which the section is unchanged is repeated once (the emulator missed it)."""
    return kk.act_verified(job, f"{texts[name]}: the tap on the header", lambda n: toggle(name, texts),
                           lambda: expanded(name, texts) == want)


def provider_block(job, tag, state):
    """180, 329: the provider row for state ("enabled", "disabled" or "unknown") and Open passkey settings: below
    the header when off or unknown, as the explanation's last item when on."""
    p = pi()
    g3.settings(f"{tag}-settings", fresh=True)
    s, h = header("settings_provider_heading")
    s = capture(f"{tag}-provider")
    line = norm(EN["status_enabled"]) if state == "enabled" else T(f"status_{state}", app())
    row = s.first(regex="^" + re.escape(line[:25]), pkg=p)
    reason = None
    if state == "enabled" and row is None and job.api == 34 and \
            s.has(regex="^" + re.escape(T("status_unknown", app())[:25]), pkg=p):
        reason = ("API 34: Android 14's CredentialManager.isEnabledCredentialProviderService throws a "
                  "NullPointerException once KeltKey is turned on, so I reads the status as unknown")
    job.known(row is not None, f"{tag}: the row {line!r}", reason, seen=kk.texts_of(s, p)[:8])
    if row is None:
        return
    frame = ui.raw_frame()
    x1, x2 = max(0, row.x1 - ui.dp(40)), row.x1
    pred = ui.is_primary if state == "enabled" else (lambda c: ui.is_red(c) or ui.is_red(c, True))
    xs = ui.xs_of(frame, x1, row.y1 - ui.dp(2), x2, row.y1 + ui.dp(26), pred)
    job.ok(len(xs) >= 10, f"{tag}: the {'check circle' if state == 'enabled' else 'warning icon'} before the line",
           seen=f"{len(xs)} pixels")
    notif = s.first(regex="^" + re.escape(T("settings_notifications_on")[:20]), pkg=p)
    below = [n for n in s.nodes if n.pkg == p and n.text == EN["open_passkey_settings"] and n.y1 >= row.y2
             and (notif is None or n.y2 <= notif.y1)]
    if state == "enabled":
        job.ok(not below, f"{tag}: no Open passkey settings below the header while turned on")
        if not expanded("settings_provider_heading"):
            toggle("settings_provider_heading")
        s, b = ui.scroll_to(text=EN["open_passkey_settings"], pkg=p)
        s = capture(f"{tag}-explained")
        expl = s.first(regex=prefix("settings_notifications_explanation", 25, EN, EN["product_name"]), pkg=p)
        job.ok(b is not None and (expl is None or b.y1 >= expl.y2),
               f"{tag}: turned on, Open passkey settings is in the explanation, after its text")
        toggle("settings_provider_heading")
    else:
        job.ok(bool(below), f"{tag}: Open passkey settings below the header")


def step3(job):
    """180, 329: six sections in order, each collapsible, controls always shown; the provider row and its button by
    status; expansions survive rotation, tab switches and Info, not a fresh start."""
    p = pi()
    g3.settings("3-settings")
    order, seen = headings()
    job.ok(order == list(SECTIONS), "the six sections Passkey provider, Attestation, Site icons, TOTP codes, Start "
                                    "view, Hardware capabilities in this order", seen=[EN[n] for n in order])
    job.ok(not any(re.fullmatch(r"(?i)app checks", t) for t in seen), "no App checks section")
    controls = {"attestation_heading": EN["attestation_toggle"], "settings_icons_heading": EN["settings_icon_taps_toggle"],
                "settings_totp_heading": T("settings_totp_toggle", EN["product_name"]),
                "settings_hardware_heading": EN["hardware_retest"]}
    for name in SECTIONS:
        was = expanded(name)
        job.ok(not was, f"{EN[name]}: collapsed at first")
        if name in controls:
            c = control(name, controls[name])
            job.ok(c is not None, f"{EN[name]}: its control {controls[name]!r} shows while collapsed")
        job.ok(toggled(job, name, True), f"{EN[name]}: a tap on the header expands its explanation")
        if name in controls:
            c = control(name, controls[name])
            job.ok(c is not None, f"{EN[name]}: its control shows while expanded")
        job.ok(toggled(job, name, False), f"{EN[name]}: a second tap collapses it")
        capture(f"3-{name}-collapsed")
    for state in ("enabled", "disabled"):
        (kk.enable_provider if state == "enabled" else kk.disable_provider)(job, p)
        provider_block(job, f"3-{state}", state)
    kk.enable_provider(job, p)
    # Expansions survive rotation, tab switches and Info, not a fresh start.
    g3.settings("3-expansions")
    toggle("attestation_heading")
    for what in ("rotation", "tab switch", "Info"):
        if what == "rotation":
            kk.rotate(1)
        elif what == "tab switch":
            g3.nav("nav_codes")
            time.sleep(1)
            g3.nav("nav_settings")
            time.sleep(1)
        else:
            open_info(job, "3-info")
            key(4)
            time.sleep(1.5)
        job.ok(expanded("attestation_heading"), f"Attestation stays expanded after {what}")
        kk.rotate(0)
    g3.settings("3-fresh", fresh=True)
    job.ok(not expanded("attestation_heading"), "after a fresh start Attestation is collapsed")


def hardware_rows(s):
    """kind -> the label node of its row in Hardware capabilities, and the screen's texts of that row."""
    p = pi()
    out = {}
    for kind, name, alg in KINDS:
        label = T(name, EN[alg]) if alg else EN[name]
        n = [x for x in s.nodes if x.pkg == p and (x.text == label or x.label.startswith(label + ","))
             and s.first(text=EN["settings_hardware_heading"], pkg=p) is not None
             and x.cy > s.first(text=EN["settings_hardware_heading"], pkg=p).cy]
        if n:
            row = n[0]
            texts = [x.label for x in s.nodes if x.pkg == p and abs(x.cy - row.cy) <= ui.dp(14) and x.label]
            out[kind] = (row, texts)
    return out


def to_hardware(tag):
    g3.settings(f"{tag}-settings")
    s, h = header("settings_hardware_heading")
    ui.swipe_up(0.4)
    return capture(tag)


def step4(job):
    """225, 409, 212: Hardware capabilities shows Software four times with the red crossed-out padlock, no tap
    action, Retest enabled with TOTP codes on and off; Retest tests again."""
    p = pi()
    lines = kk.tagged(kk.app_lines(job.log, kk.uid_names(p)))
    for kind, _, _ in KINDS:
        probe = [ln for ln in lines if f"Probe: TEE {kind} FAILED_FINAL (software key, level=0)" in ln]
        gate = [ln for ln in lines if f"TeeGate: the TEE test failed for {kind}; the insecure build tests on" in ln]
        job.ok(bool(probe) and bool(gate), f"409: the log's TEE failure lines for {kind}",
               seen=f"{len(probe)} Probe, {len(gate)} TeeGate")
    s = to_hardware("4-hardware")
    rows = hardware_rows(s)
    job.ok(len(rows) == 4, "225: the four rows Passkeys, Codes (SHA-1), Codes (SHA-256), Codes (SHA-512)",
           seen=sorted(rows))
    frame = ui.raw_frame()
    w, _ = ui.size()
    for kind, (row, texts) in rows.items():
        job.ok(any(EN["security_level_software"] in t for t in texts) and not any(
            re.search(r"\bTEE\b|StrongBox", t) for t in texts), f"409: {kind} reads Software", seen=texts)
        reds = ui.red_pixels(frame, w // 2, row.y1 - ui.dp(4), w, row.y2 + ui.dp(4))
        job.ok(reds >= 15, f"409: {kind}'s red crossed-out padlock", seen=f"{reds} red pixels")
    clickable = [kind for kind, (row, _) in rows.items()
                 if g3.holder(s, row) is not None and g3.holder(s, row).y2 - g3.holder(s, row).y1 < ui.dp(80)]
    job.ok(not clickable, "409: the rows have no tap action", seen=clickable)
    if rows:
        row = rows["PASSKEY"][0] if "PASSKEY" in rows else list(rows.values())[0][0]
        before = kk.texts_of(s, p)
        tap(row)
        time.sleep(1.5)
        after = dump()
        job.ok(kk.texts_of(after, p) == before and ui.top_package() == p, "409: a tap on a row opens nothing")
    retest = s.first(text=EN["hardware_retest"], pkg=p)
    button = s.first(desc=EN["hardware_retest_a11y"], pkg=p)
    job.ok(retest is not None and (button or retest).enabled, "225: Retest enabled with TOTP codes on")
    job.ok(button is not None and retest is not None and button.x1 <= retest.cx <= button.x2
           and button.y1 <= retest.cy <= button.y2,
           f"212: Retest's label for TalkBack {EN['hardware_retest_a11y']!r}",
           seen=[n.desc for n in s.nodes if n.pkg == p and n.desc][-6:])
    # TOTP codes off: Retest stays enabled.
    g3.settings("4-totp")
    g3.set_switch(job, T("settings_totp_toggle", EN["product_name"]), False, "4-totp-off")
    s = to_hardware("4-hardware-off")
    r = s.first(desc=EN["hardware_retest_a11y"], pkg=p) or s.first(text=EN["hardware_retest"], pkg=p)
    job.ok(r is not None and r.enabled, "225: Retest enabled with TOTP codes off")
    g3.settings("4-totp-on")
    g3.set_switch(job, T("settings_totp_toggle", EN["product_name"]), True, "4-totp-on")
    # 212: Retest.
    counts = entries("4-before")
    s = to_hardware("4-retest")
    r = s.first(text=EN["hardware_retest"], pkg=p)
    job.require(r is not None, "Retest")
    mark = job.log.mark("G6 4 retest")
    tap(g3.holder(s, r) or r)
    states, disabled, banner = set(), False, False
    banner_re = "^" + g3.pattern(kk.EN_RAW["strongbox_probe_banner"])
    for k in range(6):
        s = dump()
        for kind, (row, texts) in hardware_rows(s).items():
            for t in texts:
                if EN["hardware_state_testing"] in t or EN["hardware_state_unknown"] in t:
                    states.add(t)
        r2 = s.first(desc=EN["hardware_retest_a11y"], pkg=p) or s.first(text=EN["hardware_retest"], pkg=p)
        disabled = disabled or (r2 is not None and not r2.enabled)
        banner = banner or s.has(regex=banner_re, pkg=p)
        if k == 0:
            capture("4-testing")
        if not states and k >= 2 and not banner and not disabled:
            break
    probe = kk.tagged(kk.app_lines(job.log, kk.uid_names(p), mark))
    eight = [ln for ln in probe if "FAILED_FINAL (software key" in ln or "the insecure build tests on" in ln]
    job.ok(len(eight) >= 8, "212: Retest logs the TEE failure lines again for all four kinds",
           seen=f"{len(eight)} lines")
    if states or disabled or banner:
        job.ok(bool(states) and disabled and banner, "212: while testing, Testing… or Not tested yet, Retest disabled, "
                                                     "the banner", seen=f"states {sorted(states)}, disabled {disabled}, "
                                                                        f"banner {banner}")
    else:
        job.info("212: the probe finished before the first screen dump after the tap, so Testing…, the disabled "
                 "Retest and the banner were not seen")
    time.sleep(3)
    s = to_hardware("4-after")
    rows = hardware_rows(s)
    job.ok(len(rows) == 4 and all(any(EN["security_level_software"] in t for t in texts) for _, texts in rows.values()),
           "212: the states return: Software four times", seen={k: v[1] for k, v in rows.items()})
    job.ok(entries("4-after-entries") == counts, "212: no passkey or code changes", seen=counts)


def entries(tag):
    """(passkey rows, code rows) on the lists."""
    p = pi()
    out = []
    for name in ("nav_passkeys", "nav_codes"):
        g3.main(f"{tag}-{name}")
        g3.nav(name)
        time.sleep(1)
        s = capture(f"{tag}-{name}")
        out.append(len([n for n in s.nodes if n.pkg == p and n.clickable and n.long_clickable]))
    return tuple(out)


def bounds(n):
    return (n.x1, n.y1, n.x2, n.y2) if n is not None else None


def mirrored(job, what, en, ar, width, start_only=False):
    tol = ui.dp(16)
    if en is None or ar is None:
        return job.ok(False, f"RTL: {what}: found in both languages", seen=(en, ar))
    d1, d2 = abs(en[0] - (width - ar[2])), 0 if start_only else abs(en[2] - (width - ar[0]))
    return job.ok(d1 <= tol and d2 <= tol, f"RTL: {what} mirrored",
                  seen=f"en x {en[0]}–{en[2]}, ar x {ar[0]}–{ar[2]} of {width} (off by {d1}, {d2})")


def layout(job, texts, tag):
    """The bounds of the Info page's back arrow and tabs, and of Settings' headers and switches."""
    p = pi()
    out = {}
    g3.main(f"{tag}-main")
    kk.nav(p, "^" + re.escape(texts["nav_settings"]) + "$")
    time.sleep(1)
    s = capture(f"{tag}-settings")
    for name in ("settings_provider_heading", "attestation_heading"):
        out[name] = bounds(s.first(text=txt(texts, name), pkg=p))
    s, t = ui.scroll_to(text=texts["attestation_toggle"], pkg=p)
    sw = [n for n in s.nodes if n.pkg == p and n.cls.endswith("Switch")] if t is not None else []
    h = g3.holder(s, t, checkable=True) if t is not None else None
    sws = [n for n in s.nodes if n.pkg == p and h and n.y1 >= h.y1 - 2 and n.y2 <= h.y2 + 2 and n is not h
           and n.cls.endswith(("Switch", "View")) and not n.text and n.x2 - n.x1 < ui.dp(80)]
    out["switch"] = bounds(sws[0]) if sws else None
    out["attestation_toggle"] = bounds(t)
    capture(f"{tag}-switch")
    ui.swipe_down(0.8)
    s = dump()
    i = s.first(desc=texts["info_title"], pkg=p)
    out["info_button"] = bounds(i)
    tap(i)
    s = wait(lambda s: is_info(s, texts), 10, tag=f"{tag}-info") or dump()
    out["back"] = bounds(s.first(desc=texts["back"], pkg=p))
    for name in ("product_name", "nav_codes"):
        out[f"tab-{name}"] = bounds(tab_node(s, name, texts))
    w = s.first(text=texts["warning_heading"], pkg=p)
    out["warning"] = bounds(w)
    key(4)
    return out


def step5(job):
    """RTL pass of Info and Settings: the back arrow, the tabs, the section headers and the switches mirrored."""
    p = pi()
    w, _ = ui.size()
    en = layout(job, EN, "5-en")
    kk.app_locale(p, "ar")
    try:
        ar = layout(job, AR, "5-ar")
    finally:
        kk.app_locale(p, "")
    job.info(f"bounds en {en}; ar {ar}")
    for what, k, start in (("the Info button", "info_button", False), ("Info's back arrow", "back", False),
                           ("the KeltKey tab", "tab-product_name", True), ("the Codes tab", "tab-nav_codes", True),
                           ("the Warning heading", "warning", True),
                           ("the Passkey provider heading", "settings_provider_heading", True),
                           ("the Attestation heading", "attestation_heading", True),
                           ("the attestation switch's text", "attestation_toggle", True),
                           ("the attestation switch", "switch", False)):
        if k == "switch" and en.get(k) is None and ar.get(k) is None:
            job.info("the switch itself is not a separate node; its text's start is compared instead")
            continue
        mirrored(job, what, en.get(k), ar.get(k), w, start_only=start)


STEPS = [
    Step(1, ["178"], "Tabs, the one top bar, (i), state across tab switches and rotation", fn=step1),
    Step(2, ["179", "195", "205"], "Info tabs, the KeltKey tab's headings, the Settings link in the Codes intro",
         fn=step2),
    Step(3, ["180", "329"], "Six sections, collapsible, the provider status and button by status", fn=step3),
    Step(4, ["225", "409", "212"], "Hardware capabilities shows Software four times, no tap action; Retest", fn=step4),
    Step(5, [], "RTL pass of Info and Settings", fn=step5),
]
