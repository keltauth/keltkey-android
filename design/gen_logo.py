#!/usr/bin/env python3
"""Generate the KeltKey logo: a trinity knot (triquetra) interwoven with a
circle, forming the bow of a key.

The artwork is computed, not drawn by hand:
  * every strand is a sampled closed curve,
  * all crossings are found numerically,
  * the over/under pattern is solved so every strand alternates
    over-under-over (the defining property of Celtic knotwork).

Two render modes:
  * colour  - wide ribbons with a dark edge; at each crossing the over-strand
              is redrawn on top, so the weave reads without gaps.
  * mono    - single colour; the under-strand is cut at each crossing
              (for Android's themed / monochrome icon layer).

Usage: python3 gen_logo.py   (needs cairosvg + pillow)
  -> design/logo.svg, design/logo-transparent.svg, the launcher icon layers
     and the cropped in-app logo (ic_logo.xml) in app/src/main/res/drawable/
"""
import math
import sys

BG = "#FFFFFF"        # icon background (generated into values/colors.xml)
EDGE = "#0B1826"      # ribbon edge
KNOT = "#A9C4DA"      # triquetra ribbon (light steel blue)
RING = "#E0A93B"      # circle + key (brass)

BAND = 3.0            # ribbon fill width (icon viewport is 108 x 108)
RIM = 0.65            # dark edge on each side of a ribbon
STEP = math.radians(1.0)


# --------------------------------------------------------------------------
# Geometry
# --------------------------------------------------------------------------
def arc(cx, cy, r, a0, a1):
    n = max(2, int(abs(a1 - a0) / STEP) + 1)
    return [(cx + r * math.cos(a0 + (a1 - a0) * i / (n - 1)),
             cy + r * math.sin(a0 + (a1 - a0) * i / (n - 1))) for i in range(n)]


def circle(r):
    return arc(0, 0, r, 0, 2 * math.pi)[:-1]


def triquetra(rho, f):
    """Trinity knot with tips at radius rho. Each pair of tips is joined by a
    circular arc that bulges past the centre toward the third tip, reaching a
    distance f beyond the centre. One tip points along -x (away from the key
    blade, which runs along +x)."""
    c = (rho * rho - f * f) / (2 * f + rho)   # arc-centre distance from knot centre
    tips = [(rho * math.cos(math.radians(a)), rho * math.sin(math.radians(a)))
            for a in (180, 300, 60)]
    pts = []
    for i in range(3):
        ti, tj, tm = tips[i], tips[(i + 1) % 3], tips[(i + 2) % 3]
        ux, uy = -tm[0] / rho, -tm[1] / rho
        cx, cy = c * ux, c * uy
        r = math.hypot(ti[0] - cx, ti[1] - cy)
        ai = math.atan2(ti[1] - cy, ti[0] - cx)
        aj = math.atan2(tj[1] - cy, tj[0] - cx)
        am = math.atan2(-uy, -ux)
        d = (aj - ai) % (2 * math.pi)
        if (am - ai) % (2 * math.pi) < d:
            seg = arc(cx, cy, r, ai, ai + d)
        else:
            seg = arc(cx, cy, r, ai, ai - (2 * math.pi - d))
        pts += seg[:-1]
    return pts


# --------------------------------------------------------------------------
# Crossings and weave
# --------------------------------------------------------------------------
def cumlen(pts):
    s = [0.0]
    for i in range(len(pts)):
        a, b = pts[i], pts[(i + 1) % len(pts)]
        s.append(s[-1] + math.hypot(b[0] - a[0], b[1] - a[1]))
    return s


def seg_hit(p1, p2, q1, q2):
    d1 = (p2[0] - p1[0], p2[1] - p1[1])
    d2 = (q2[0] - q1[0], q2[1] - q1[1])
    den = d1[0] * d2[1] - d1[1] * d2[0]
    if abs(den) < 1e-12:
        return None
    w = (q1[0] - p1[0], q1[1] - p1[1])
    t = (w[0] * d2[1] - w[1] * d2[0]) / den
    u = (w[0] * d1[1] - w[1] * d1[0]) / den
    if 0 <= t < 1 and 0 <= u < 1:
        return t, u, abs(den) / (math.hypot(*d1) * math.hypot(*d2))
    return None


def find_crossings(strands, lens):
    out = []                                   # (a, sa, b, sb, sin)
    for a in range(len(strands)):
        for b in range(a, len(strands)):
            pa, pb = strands[a], strands[b]
            na, nb = len(pa), len(pb)
            for i in range(na):
                for j in range(i + 2 if a == b else 0, nb):
                    if a == b and (j - i) % na in (0, 1, na - 1):
                        continue
                    h = seg_hit(pa[i], pa[(i + 1) % na], pb[j], pb[(j + 1) % nb])
                    if h:
                        t, u, sin = h
                        out.append((a, lens[a][i] + t * (lens[a][i + 1] - lens[a][i]),
                                    b, lens[b][j] + u * (lens[b][j + 1] - lens[b][j]),
                                    sin))
    return out


def solve_weave(strands, crossings):
    """Return, per crossing, which side (0 = first strand, 1 = second) is OVER,
    such that every strand alternates over/under along its length."""
    visits = []
    for ci, (a, sa, b, sb, _) in enumerate(crossings):
        visits += [(a, sa, ci, 0), (b, sb, ci, 1)]
    idx = {(v[2], v[3]): n for n, v in enumerate(visits)}
    adj = [[] for _ in visits]
    for k in range(len(strands)):
        mine = sorted((v for v in visits if v[0] == k), key=lambda v: v[1])
        for m in range(len(mine)):
            x = idx[(mine[m][2], mine[m][3])]
            nxt = mine[(m + 1) % len(mine)]
            y = idx[(nxt[2], nxt[3])]
            adj[x].append(y)
            adj[y].append(x)
    for ci in range(len(crossings)):
        adj[idx[(ci, 0)]].append(idx[(ci, 1)])
        adj[idx[(ci, 1)]].append(idx[(ci, 0)])
    colour = [None] * len(visits)              # 0 = over, 1 = under
    for start in range(len(visits)):
        if colour[start] is not None:
            continue
        colour[start] = 0
        stack = [start]
        while stack:
            x = stack.pop()
            for y in adj[x]:
                if colour[y] is None:
                    colour[y] = 1 - colour[x]
                    stack.append(y)
                elif colour[y] == colour[x]:
                    sys.exit("no consistent alternating weave")
    return [0 if colour[idx[(ci, 0)]] == 0 else 1 for ci in range(len(crossings))]


def point_at(p, L, s):
    s %= L[-1]
    lo, hi = 0, len(p)
    while lo < hi - 1:
        mid = (lo + hi) // 2
        if L[mid] <= s:
            lo = mid
        else:
            hi = mid
    a, b = p[lo], p[(lo + 1) % len(p)]
    t = (s - L[lo]) / max(L[lo + 1] - L[lo], 1e-12)
    return (a[0] + t * (b[0] - a[0]), a[1] + t * (b[1] - a[1]))


def extract(p, L, s0, s1):
    """Open sub-path of closed polyline p between arclengths s0 < s1 (may wrap)."""
    total = L[-1]
    if s0 < 0:
        s0, s1 = s0 + total, s1 + total
    out = [point_at(p, L, s0)]
    for rep in range(3):
        for i in range(len(p)):
            s = L[i] + rep * total
            if s0 < s < s1:
                out.append(p[i])
    out.append(point_at(p, L, s1))
    return out


# --------------------------------------------------------------------------
# SVG output
# --------------------------------------------------------------------------
def d_open(pts):
    return "M" + " L".join(f"{x:.2f},{y:.2f}" for x, y in pts)


def d_closed(pts):
    return d_open(pts) + " Z"


def ribbon(d, fill, cap="butt"):
    common = f'fill="none" stroke-linejoin="miter" stroke-miterlimit="8" stroke-linecap="{cap}"'
    return (f'<path d="{d}" {common} stroke="{EDGE}" stroke-width="{BAND + 2 * RIM:.2f}"/>'
            f'<path d="{d}" {common} stroke="{fill}" stroke-width="{BAND:.2f}"/>')


def blade_d(x0, x1):
    """Key shaft and bits along +x (local coordinates), one closed outline."""
    w = BAND / 2 + 0.4
    return (f"M{x0:.2f},{-w:.2f} H{x1 - 1.2:.2f} Q{x1:.2f},{-w:.2f} {x1:.2f},{-w + 1.2:.2f} "
            f"V{w + 7.5:.2f} H{x1 - 4.2:.2f} V{w + 3.8:.2f} H{x1 - 6.8:.2f} V{w + 6:.2f} "
            f"H{x1 - 10.5:.2f} V{w:.2f} H{x0:.2f} Z")


def build(mono, rho=19.0, f=4.6, ring_r=12.2, blade_end=40.0):
    """Return (elements, (tx, ty)): drawing elements in paint order, in local
    coordinates, plus the translation that centres the key on the 108 x 108
    adaptive-icon canvas. Each element is a dict with keys d, fill, stroke,
    width, cap, join."""
    strands = [triquetra(rho, f), circle(ring_r)]
    fills = [KNOT, RING]
    lens = [cumlen(p) for p in strands]
    crossings = find_crossings(strands, lens)
    over = solve_weave(strands, crossings)
    total_w = BAND + 2 * RIM

    def el(d, fill=None, stroke=None, width=0.0, cap="butt", join="miter", clip=None):
        return dict(d=d, fill=fill, stroke=stroke, width=width, cap=cap, join=join,
                    clip=clip)

    els = []
    # key blade first, so the ring ribbon is drawn over its root
    blade = blade_d(ring_r - 0.2, blade_end)
    if mono:
        els.append(el(blade, fill=WHITE))
    else:
        # stroke is centred on the outline, so its full width is visible: use RIM
        # to match the visible edge of the ribbons (RIM on each side)
        els.append(el(blade, fill=RING, stroke=EDGE, width=RIM, join="round"))

    if mono:
        # cut each under-strand where it passes beneath the over-strand
        cuts = [[] for _ in strands]
        for ci, (a, sa, b, sb, sin) in enumerate(crossings):
            k, s = (b, sb) if over[ci] == 0 else (a, sa)
            sin = max(sin, 0.25)
            h = (BAND / 2 + 1.1) / sin + (BAND / 2) * math.sqrt(1 - min(sin, 1) ** 2) / sin
            cuts[k].append((s - h, s + h))
        d = []
        for k, p in enumerate(strands):
            cs = sorted(cuts[k])
            for m in range(len(cs)):
                s0 = cs[m][1]
                s1 = cs[(m + 1) % len(cs)][0] + (lens[k][-1] if m == len(cs) - 1 else 0)
                d.append(d_open(extract(p, lens[k], s0, s1)))
        els.append(el(" ".join(d), stroke=WHITE, width=BAND))
    else:
        # full ribbons (dark edge, then fill) ...
        for k, p in enumerate(strands):
            els.append(el(d_closed(p), stroke=EDGE, width=total_w))
            els.append(el(d_closed(p), stroke=fills[k], width=BAND))
        # ... then each crossing's over-strand redrawn on top. The redraw is
        # clipped to the under-strand's ribbon at this crossing, so it covers
        # exactly the part it must hide and can never reach a neighbouring
        # crossing (where it would cut into another strand's edge line).
        for ci, (a, sa, b, sb, sin) in enumerate(crossings):
            (k, s), (ku, su) = ((a, sa), (b, sb)) if over[ci] == 0 else ((b, sb), (a, sa))
            cot = math.sqrt(max(0.0, 1 - sin * sin)) / max(sin, 1e-3)
            h = (total_w / 2) / max(sin, 0.25) + (total_w / 2) * cot + 1.0
            # The fill's clip is a little wider than the edge's, so the fill
            # fully covers the edge layer's anti-aliased clip boundary (which
            # would otherwise show as a hairline across the ribbon).
            piece = d_open(extract(strands[k], lens[k], s - h - 1.0, s + h + 1.0))
            edge_clip = band_d(strands[ku], lens[ku], su - h, su + h, total_w / 2 + CLIP_MARGIN)
            fill_clip = band_d(strands[ku], lens[ku], su - h, su + h,
                               total_w / 2 + CLIP_MARGIN + FILL_EXTRA)
            els.append(el(piece, stroke=EDGE, width=total_w, clip=edge_clip))
            els.append(el(piece, stroke=fills[k], width=BAND, clip=fill_clip))

    shift = (blade_end - rho) / 2                       # centre the whole key
    return els, (54 - shift, 54.0)


WHITE = "#FFFFFF"
CLIP_MARGIN = 0.25     # clip band reaches this far past the under-strand's edge
FILL_EXTRA = 0.5       # fill clip band is this much wider than the edge clip band


def band_d(p, L, s0, s1, half):
    """Closed outline of the ribbon of half-width `half` along closed polyline
    p between arclengths s0 and s1 (used as a clip region)."""
    pts = extract(p, L, s0, s1)
    left, right = [], []
    for i, (x, y) in enumerate(pts):
        ax, ay = pts[max(i - 1, 0)]
        bx, by = pts[min(i + 1, len(pts) - 1)]
        tx, ty = bx - ax, by - ay
        n = math.hypot(tx, ty) or 1.0
        nx, ny = -ty / n, tx / n
        left.append((x + half * nx, y + half * ny))
        right.append((x - half * nx, y - half * ny))
    return d_closed(left + right[::-1])


# --------------------------------------------------------------------------
# Output: SVG
# --------------------------------------------------------------------------
def clip_runs(els):
    """Split elements into runs of consecutive elements sharing one clip."""
    runs = []
    for e in els:
        if runs and runs[-1][0] == e.get("clip"):
            runs[-1][1].append(e)
        else:
            runs.append((e.get("clip"), [e]))
    return runs


def svg_group(els, t):
    defs, out = [], []
    for clip, run in clip_runs(els):
        paths = []
        for e in run:
            a = [f'd="{e["d"]}"', f'fill="{e["fill"] or "none"}"']
            if e["stroke"]:
                a += [f'stroke="{e["stroke"]}"', f'stroke-width="{e["width"]:.2f}"',
                      f'stroke-linecap="{e["cap"]}"', f'stroke-linejoin="{e["join"]}"',
                      'stroke-miterlimit="8"']
            paths.append(f'<path {" ".join(a)}/>')
        if clip:
            cid = f"c{len(defs)}"
            defs.append(f'<clipPath id="{cid}"><path d="{clip}"/></clipPath>')
            out.append(f'<g clip-path="url(#{cid})">{"".join(paths)}</g>')
        else:
            out += paths
    return (f'<g transform="translate({t[0]:.2f} {t[1]:.2f})">'
            f'<defs>{"".join(defs)}</defs>{"".join(out)}</g>')


def write_svg(name, els, t, viewbox, background=""):
    x, y, w, h = viewbox
    with open(name, "w") as fh:
        fh.write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="{x:g} {y:g} {w:g} {h:g}" '
                 f'width="{w * 512 / 72:.0f}" height="{h * 512 / 72:.0f}">'
                 f'<title>KeltKey</title>{background}{svg_group(els, t)}</svg>\n')
    print("wrote", name)


def tight_viewbox(els, t, pad=1.0):
    """Bounding box of the rendered artwork (needs cairosvg + pillow)."""
    import io
    import cairosvg
    from PIL import Image
    scale = 10
    svg = (f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" '
           f'width="{108 * scale}" height="{108 * scale}">{svg_group(els, t)}</svg>')
    img = Image.open(io.BytesIO(cairosvg.svg2png(bytestring=svg.encode())))
    x0, y0, x1, y1 = img.getchannel("A").getbbox()
    x0, y0 = math.floor(x0 / scale - pad), math.floor(y0 / scale - pad)
    x1, y1 = math.ceil(x1 / scale + pad), math.ceil(y1 / scale + pad)
    return (x0, y0, x1 - x0, y1 - y0)


# --------------------------------------------------------------------------
# Output: Android vector drawable (adaptive-icon layers at 108 x 108 dp, and
# the in-app logo cropped to the artwork)
# --------------------------------------------------------------------------
def write_vector(name, els, t, comment, viewbox=(0, 0, 108, 108)):
    """Write an Android vector drawable. `viewbox` gives the size and the viewport;
    the artwork is translated by t - (x, y), so a cropped viewbox keeps it in frame.
    The default is the full 108 x 108 adaptive-icon canvas."""
    x, y, w, h = viewbox
    lines = ['<?xml version="1.0" encoding="utf-8"?>',
             f"<!-- {comment} Generated by design/gen_logo.py; do not edit by hand. -->",
             '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
             f'    android:width="{w:g}dp"', f'    android:height="{h:g}dp"',
             f'    android:viewportWidth="{w:g}"', f'    android:viewportHeight="{h:g}">',
             f'    <group android:translateX="{t[0] - x:.2f}" '
             f'android:translateY="{t[1] - y:.2f}">']
    for clip, run in clip_runs(els):
        ind = "        "
        if clip:
            # a clip-path applies to the paths that follow it within its group
            lines += [f"{ind}<group>", f'{ind}    <clip-path android:pathData="{clip}" />']
            ind += "    "
        for e in run:
            a = [f'android:pathData="{e["d"]}"']
            if e["fill"]:
                a.append(f'android:fillColor="{e["fill"]}"')
            if e["stroke"]:
                a += [f'android:strokeColor="{e["stroke"]}"',
                      f'android:strokeWidth="{e["width"]:.2f}"',
                      f'android:strokeLineCap="{e["cap"]}"',
                      f'android:strokeLineJoin="{e["join"]}"',
                      'android:strokeMiterLimit="8"']
            sep = "\n" + ind + "    "
            lines.append(f"{ind}<path{sep}" + sep.join(a) + " />")
        if clip:
            lines.append("        </group>")
    lines += ["    </group>", "</vector>", ""]
    with open(name, "w") as fh:
        fh.write("\n".join(lines))
    print("wrote", name)


# --------------------------------------------------------------------------
# Output: the icon background colour resource (generated from BG, so the app
# resource can never drift from the artwork)
# --------------------------------------------------------------------------
def write_colors(path):
    with open(path, "w") as fh:
        fh.write('<?xml version="1.0" encoding="utf-8"?>\n'
                 '<!-- Generated by design/gen_logo.py; do not edit by hand. -->\n'
                 '<resources>\n'
                 f'    <color name="ic_launcher_background">{BG}</color>\n'
                 '</resources>\n')
    print("wrote", path)


if __name__ == "__main__":
    import os
    here = os.path.dirname(os.path.abspath(__file__))
    res = os.path.join(here, "..", "app", "src", "main", "res", "drawable")
    values = os.path.join(here, "..", "app", "src", "main", "res", "values")

    colour, t = build(mono=False)
    mono, _ = build(mono=True)
    vb = tight_viewbox(colour, t)

    # README / docs logo: the launcher look (white disc) and a transparent version
    disc = f'<circle cx="54" cy="54" r="36" fill="{BG}"/>'
    write_svg(os.path.join(here, "logo.svg"), colour, t, (18, 18, 72, 72), disc)
    write_svg(os.path.join(here, "logo-transparent.svg"), colour, t, vb)

    # app icon layers
    write_vector(os.path.join(res, "ic_launcher_foreground.xml"), colour, t,
                 "KeltKey logo: trinity knot woven through the bow of a key.")
    write_vector(os.path.join(res, "ic_launcher_monochrome.xml"), mono, t,
                 "KeltKey logo, single colour, for themed icons.")

    # in-app logo: same artwork, cropped to the tight viewbox, no background
    write_vector(os.path.join(res, "ic_logo.xml"), colour, t,
                 "KeltKey logo without background, cropped to the artwork "
                 "(info page, passkey list).", viewbox=vb)

    # the icon background colour, so values/colors.xml cannot drift from BG
    write_colors(os.path.join(values, "colors.xml"))
