"""Converts design/logo-transparent.svg into an SVG Tiny PS logo for the FIDO MDS entry.

SVG Tiny PS allows no clip paths, so every clipped stroke becomes its filled outline.
The cropped 65 x 40 viewBox is widened to a square, as FIDO's SVG requirements demand.

    pip install shapely
    python3 mds/to_tiny_ps.py design/logo-transparent.svg mds/logo-tiny-ps.svg
"""
import re
import sys

from shapely.geometry import LineString, Polygon
from shapely.geometry.polygon import orient


def points(d):
    return [tuple(map(float, p.split(','))) for p in re.findall(r'[-\d.]+,[-\d.]+', d)]


def fmt(x):
    return f'{x:.2f}'.rstrip('0').rstrip('.')


def ring_d(coords):
    return 'M' + ' L'.join(f'{fmt(x)},{fmt(y)}' for x, y in list(coords)[:-1]) + ' Z'


def geom_d(g):
    polys = [g] if g.geom_type == 'Polygon' else [p for p in getattr(g, 'geoms', []) if p.geom_type == 'Polygon']
    parts = []
    for p in polys:
        p = orient(p)
        parts.append(ring_d(p.exterior.coords))
        parts += [ring_d(i.coords) for i in p.interiors]
    return ' '.join(parts)


def square_viewbox(m):
    x, y, w, h = map(float, m.group(1).split())
    side = max(w, h)
    return f'viewBox="{fmt(x - (side - w) / 2)} {fmt(y - (side - h) / 2)} {fmt(side)} {fmt(side)}"'


def main(src, dst):
    s = open(src).read()
    clips = {m.group(1): Polygon(points(m.group(2)))
             for m in re.finditer(r'<clipPath id="(c\d+)"><path d="([^"]*)"/></clipPath>', s)}

    def flatten(m):
        clip, d, color, width = m.group(1), m.group(2), m.group(3), float(m.group(4))
        outline = LineString(points(d)).buffer(width / 2, cap_style='flat', join_style='mitre', mitre_limit=8)
        return f'<path d="{geom_d(outline.intersection(clips[clip]))}" fill="{color}" fill-rule="evenodd"/>'

    s = re.sub(r'<g clip-path="url\(#(c\d+)\)"><path d="([^"]*)" fill="none" stroke="(#[0-9A-Fa-f]{6})" '
               r'stroke-width="([\d.]+)"[^>]*/></g>', flatten, s)
    s = re.sub(r'<defs>.*?</defs>', '', s, flags=re.S)
    root = re.match(r'<svg [^>]*>', s).group(0)
    new_root = ('<svg xmlns="http://www.w3.org/2000/svg" version="1.2" baseProfile="tiny-ps" '
                + re.sub(r'viewBox="([^"]*)"', square_viewbox, re.search(r'viewBox="[^"]*"', root).group(0))
                + ' width="100%" height="100%">')
    s = new_root + s[len(root):]
    assert 'clip' not in s and '<!--' not in s and '<title>KeltKey</title>' in s, 'conversion incomplete'
    open(dst, 'w').write(s)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
