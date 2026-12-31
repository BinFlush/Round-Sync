#!/usr/bin/env python3
"""Generate every Square Sync icon file from the numbers in icon.json.

    python3 artwork/icon/generate.py            write the files
    python3 artwork/icon/generate.py --check    compare the files on disk with
                                                what would be written; change
                                                nothing; exit 1 on a difference
    python3 artwork/icon/generate.py --root DIR write into DIR, not the repository

Needs Python 3.8 or newer and nothing else: no third-party packages, no other
programs, no network. It reads icon.json, which lies next to this script, and
writes only the paths listed in outputs() below.

The mark is one line: it starts top left, runs clockwise round a rounded
square, comes up the left side, bends in and points right at the centre. All
measures are in dp on the 108 x 108 adaptive-icon canvas, y pointing down.
"""
import argparse
import binascii
import json
import math
import os
import struct
import sys
import zlib

HERE = os.path.dirname(os.path.abspath(__file__))
REPO_ROOT = os.path.normpath(os.path.join(HERE, os.pardir, os.pardir))

CANVAS = 108.0        # the adaptive-icon canvas
CENTRE = CANVAS / 2.0
VIEWPORT = 72.0       # the middle part of the canvas that a launcher shows
SAFE_RADIUS = 33.0    # the 66dp safe zone, taken as a circle
LEGACY_CIRCLE = 44.0 / 48.0   # legacy PNG icons: a 44dp circle in a 48dp image
LEGACY_SIZES = (('mdpi', 48), ('hdpi', 72), ('xhdpi', 96), ('xxhdpi', 144),
                ('xxxhdpi', 192))
STORE_SIZE = 512

RES = 'app/src/main/res'
SRC = 'artwork/icon'


# ---------------------------------------------------------------- parameters

def load_parameters(path):
    with open(path, encoding='utf-8') as fh:
        p = json.load(fh)
    for key in ('background', 'mark', 'debug_dot'):
        colour = p['colours'][key]
        if not (isinstance(colour, str) and len(colour) == 7 and colour[0] == '#'):
            raise ValueError('colours.%s must look like #RRGGBB' % key)
        int(colour[1:], 16)
    for key in ('half_side', 'corner_radius', 'bend_radius', 'tail',
                'tip_past_centre', 'head_length', 'head_half_width', 'stroke'):
        if not isinstance(p['mark'][key], (int, float)) or p['mark'][key] < 0:
            raise ValueError('mark.%s must be a number, not negative' % key)
    if p['store_icon_shape'] not in ('square', 'circle'):
        raise ValueError('store_icon_shape must be "square" or "circle"')
    return p


def rgb(colour):
    return tuple(int(colour[i:i + 2], 16) for i in (1, 3, 5))


def num(value):
    """A number as short text: 54.0 -> 54, 46.50 -> 46.5."""
    text = ('%.3f' % value).rstrip('0').rstrip('.')
    return '0' if text in ('-0', '') else text


# ------------------------------------------------------------------ geometry

class Mark:
    """The line of the mark, as straight pieces and quarter circles."""

    def __init__(self, m):
        a, r, b = float(m['half_side']), float(m['corner_radius']), float(m['bend_radius'])
        self.stroke = float(m['stroke'])
        x0, x1 = CENTRE - a, CENTRE + a      # left, right
        y0, y1 = CENTRE - a, CENTRE + a      # top, bottom
        tip = CENTRE + float(m['tip_past_centre'])
        hl, hh = float(m['head_length']), float(m['head_half_width'])
        start = (x0, y0 + r + float(m['tail']))

        # Straight pieces: (x1, y1, x2, y2).
        self.segments = [
            (start[0], start[1], x0, y0 + r),     # the tail, up the left side
            (x0 + r, y0, x1 - r, y0),             # top
            (x1, y0 + r, x1, y1 - r),             # right side
            (x1 - r, y1, x0 + r, y1),             # bottom
            (x0, y1 - r, x0, CENTRE + b),         # left side, upward
            (x0 + b, CENTRE, tip, CENTRE),        # the shaft, into the centre
            (tip - hl, CENTRE + hh, tip, CENTRE), # arrowhead, lower stroke
            (tip, CENTRE, tip - hl, CENTRE - hh), # arrowhead, upper stroke
        ]
        # Quarter circles: (centre x, centre y, radius, side x, side y). The
        # arc lies where (x - cx) has the sign of side x and (y - cy) that of
        # side y.
        self.arcs = [
            (x0 + r, y0 + r, r, -1, -1),          # top left
            (x1 - r, y0 + r, r, +1, -1),          # top right
            (x1 - r, y1 - r, r, +1, +1),          # bottom right
            (x0 + r, y1 - r, r, -1, +1),          # bottom left
            (x0 + b, CENTRE + b, b, -1, -1),      # the bend toward the centre
        ]
        # The same line as path commands, in drawing order.
        self._line = [
            ('M', start[0], start[1]), ('L', x0, y0 + r),
            ('A', r, x0 + r, y0), ('L', x1 - r, y0),
            ('A', r, x1, y0 + r), ('L', x1, y1 - r),
            ('A', r, x1 - r, y1), ('L', x0 + r, y1),
            ('A', r, x0, y1 - r), ('L', x0, CENTRE + b),
            ('A', b, x0 + b, CENTRE), ('L', tip, CENTRE),
            ('M', tip - hl, CENTRE + hh), ('L', tip, CENTRE),
            ('L', tip - hl, CENTRE - hh),
        ]
        reach = self.stroke / 2.0
        xs = [v for s in self.segments for v in (s[0], s[2])]
        ys = [v for s in self.segments for v in (s[1], s[3])]
        self.box = (min(xs) - reach, min(ys) - reach, max(xs) + reach, max(ys) + reach)

    def path(self, dx=0.0, dy=0.0):
        """Path data, valid for Android vector drawables and for SVG. Every
        arc is a quarter circle turning clockwise."""
        out = []
        for c in self._line:
            if c[0] == 'A':
                out.append('A%s,%s 0 0 1 %s,%s' % (num(c[1]), num(c[1]),
                                                   num(c[2] + dx), num(c[3] + dy)))
            else:
                out.append('%s%s,%s' % (c[0], num(c[1] + dx), num(c[2] + dy)))
        return ' '.join(out)

    def distance(self, x, y):
        """Distance from a point to the line. Uses only + - * / and sqrt, so
        the result is the same on every machine."""
        best = 1e30
        for (ax, ay, bx, by) in self.segments:
            vx, vy = bx - ax, by - ay
            wx, wy = x - ax, y - ay
            length2 = vx * vx + vy * vy
            t = (wx * vx + wy * vy) / length2 if length2 > 0.0 else 0.0
            t = 0.0 if t < 0.0 else (1.0 if t > 1.0 else t)
            ex, ey = wx - t * vx, wy - t * vy
            d2 = ex * ex + ey * ey
            if d2 < best:
                best = d2
        best = math.sqrt(best)
        for (cx, cy, r, sx, sy) in self.arcs:
            ex, ey = x - cx, y - cy
            if ex * sx >= 0.0 and ey * sy >= 0.0:
                d = abs(math.sqrt(ex * ex + ey * ey) - r)
                if d < best:
                    best = d
            # Otherwise the nearest point of the arc is one of its ends, and
            # each end is also the end of a straight piece, measured above.
        return best

    def furthest_ink(self):
        """How far from the canvas centre the drawn line reaches."""
        far = 0.0
        for (ax, ay, bx, by) in self.segments:
            for (px, py) in ((ax, ay), (bx, by)):
                ex, ey = px - CENTRE, py - CENTRE
                far = max(far, math.sqrt(ex * ex + ey * ey))
        for (cx, cy, r, sx, sy) in self.arcs:
            # The furthest point of a circle lies straight out from the canvas
            # centre through the circle's centre. It counts if it is on the
            # arc; if not, an end of the arc is furthest, and the ends are
            # ends of straight pieces, measured above.
            ex, ey = cx - CENTRE, cy - CENTRE
            if ex * sx >= 0.0 and ey * sy >= 0.0:
                far = max(far, math.sqrt(ex * ex + ey * ey) + r)
        return far + self.stroke / 2.0


def dot_path(dot, dx=0.0, dy=0.0):
    x, y, r = dot['x'] + dx, dot['y'] + dy, dot['radius']
    return 'M%s,%s A%s,%s 0 1 0 %s,%s A%s,%s 0 1 0 %s,%s Z' % (
        num(x - r), num(y), num(r), num(r), num(x + r), num(y),
        num(r), num(r), num(x - r), num(y))


# ------------------------------------------------------------- Android files

DRAWABLE_HEAD = '''<?xml version="1.0" encoding="utf-8"?>
<!--
%s

  Made by artwork/icon/generate.py from artwork/icon/icon.json. Change the
  numbers there and run the script again; do not edit this file by hand.
-->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="%sdp"
    android:height="%sdp"
    android:viewportWidth="%s"
    android:viewportHeight="%s">
'''

STROKE_PATH = '''    <path
        android:pathData="%s"
        android:strokeColor="%s"
        android:strokeWidth="%s"
        android:strokeLineCap="round"
        android:strokeLineJoin="round" />
'''

FILL_PATH = '''    <path
        android:pathData="%s"
        android:fillColor="%s" />
'''


def foreground_xml(p, mark, debug):
    if debug:
        note = ('  Square Sync launcher mark for debug builds: the release mark plus a dot,\n'
                '  so the two can be told apart on a home screen, also as a themed icon.')
    else:
        note = ('  Square Sync launcher mark: one line that runs clockwise round a rounded\n'
                '  square, then bends in and points at the centre. Drawn on the 108dp\n'
                '  adaptive-icon canvas and kept inside the 66dp safe zone. Strokes only,\n'
                '  so the same drawable serves as foreground, monochrome layer and\n'
                '  notification icon.')
    text = DRAWABLE_HEAD % (note, '108', '108', '108', '108')
    text += STROKE_PATH % (mark.path(), p['colours']['mark'], num(mark.stroke))
    if debug:
        text += FILL_PATH % (dot_path(p['debug_dot']), p['colours']['debug_dot'])
    return text + '</vector>\n'


def tight_xml(mark, size_dp, note):
    """The mark alone, cropped to the middle 54dp of the canvas, in white.
    For places that tint the drawable themselves."""
    crop = CANVAS / 2.0
    offset = -(CANVAS - crop) / 2.0
    text = DRAWABLE_HEAD % (note, num(size_dp), num(size_dp), num(crop), num(crop))
    text += STROKE_PATH % (mark.path(offset, offset), '#FFFFFF', num(mark.stroke))
    return text + '</vector>\n'


def background_xml(p):
    return ('<?xml version="1.0" encoding="utf-8"?>\n'
            '<!-- Made by artwork/icon/generate.py from artwork/icon/icon.json. -->\n'
            '<resources>\n'
            '    <color name="ic_launcher_background">%s</color>\n'
            '</resources>\n' % p['colours']['background'])


# ------------------------------------------------------------------ SVG files

def svg_mark(mark, colour, dx=0.0, dy=0.0):
    return ('<path d="%s" fill="none" stroke="%s" stroke-width="%s" '
            'stroke-linecap="round" stroke-linejoin="round"/>'
            % (mark.path(dx, dy), colour, num(mark.stroke)))


def svg_dot(p):
    d = p['debug_dot']
    return '<circle cx="%s" cy="%s" r="%s" fill="%s"/>' % (
        num(d['x']), num(d['y']), num(d['radius']), p['colours']['debug_dot'])


def mark_svg(p, mark):
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108" '
            'width="432" height="432">\n'
            '  <title>%s mark on the 108dp adaptive-icon canvas</title>\n'
            '  %s\n</svg>\n' % (p['name'], svg_mark(mark, p['colours']['mark'])))


def icon_svg(p, mark, debug):
    extra = ('\n  ' + svg_dot(p)) if debug else ''
    title = p['name'] + (' debug icon' if debug else ' icon') + ', circle'
    return ('<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" '
            'width="432" height="432">\n'
            '  <title>%s</title>\n'
            '  <circle cx="54" cy="54" r="36" fill="%s"/>\n'
            '  %s%s\n</svg>\n'
            % (title, p['colours']['background'],
               svg_mark(mark, p['colours']['mark']), extra))


# A squircle for the preview sheet, from fixed numbers: no file this script
# writes depends on sin, cos or pow, which can differ between machines.
SQUIRCLE = ('M54,18 C82,18 90,26 90,54 C90,82 82,90 54,90 '
            'C26,90 18,82 18,54 C18,26 26,18 54,18 Z')


def preview_svg(p, mark):
    """A sheet for people: the icon in the shapes launchers use, small, in
    one colour, the debug twin and the drawer mark. Plain SVG; open it in a
    browser."""
    bg, fg = p['colours']['background'], p['colours']['mark']
    masks = {
        'circle': '<circle cx="54" cy="54" r="36"/>',
        'squircle': '<path d="%s"/>' % SQUIRCLE,
        'rounded': '<rect x="18" y="18" width="72" height="72" rx="17"/>',
        'square': '<rect x="18" y="18" width="72" height="72"/>',
    }
    count = [0]

    def tile(x, y, size, mask='circle', back=bg, front=fg, debug=False):
        count[0] += 1
        clip = 'c%d' % count[0]
        return ('<svg x="%s" y="%s" width="%s" height="%s" viewBox="18 18 72 72">'
                '<clipPath id="%s">%s</clipPath><g clip-path="url(#%s)">'
                '<rect width="108" height="108" fill="%s"/>%s%s</g></svg>'
                % (num(x), num(y), num(size), num(size), clip, masks[mask], clip,
                   back, svg_mark(mark, front), svg_dot(p) if debug else ''))

    def bare(x, y, size, colour):
        return ('<svg x="%s" y="%s" width="%s" height="%s" viewBox="27 27 54 54">%s</svg>'
                % (num(x), num(y), num(size), num(size), svg_mark(mark, colour)))

    def label(x, y, text, size=26, weight='normal', colour='#4A4A4A', anchor='start'):
        return ('<text x="%s" y="%s" font-family="sans-serif" font-size="%d" '
                'font-weight="%s" fill="%s" text-anchor="%s">%s</text>'
                % (num(x), num(y), size, weight, colour, anchor, text))

    ink = '#1B1B1F'
    out = ['<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 1080 1420" '
           'width="1080" height="1420">',
           '<title>%s icon set</title>' % p['name'],
           '<rect width="1080" height="1420" fill="#ECE9E3"/>',
           label(60, 92, p['name'], 50, 'bold', ink),
           label(60, 136, 'Icon set, made by artwork/icon/generate.py', 26, 'normal', '#6A6A6A')]

    out.append(label(60, 216, 'Launcher shapes', 28, 'bold', ink))
    for i, (mask, name) in enumerate((('circle', 'circle'), ('squircle', 'squircle'),
                                      ('rounded', 'rounded square'))):
        x = 60 + i * 330
        out.append(tile(x, 240, 300, mask))
        out.append(label(x + 150, 582, name, 26, 'normal', '#4A4A4A', 'middle'))

    out.append(label(60, 672, 'Themed icon', 28, 'bold', ink))
    out.append(tile(60, 696, 170, back='#D9E2FF', front='#1A2B4C'))
    out.append(tile(250, 696, 170, back='#2A3145', front='#D5E0FF'))
    out.append(label(480, 672, 'Small sizes', 28, 'bold', ink))
    x = 480
    for size in (144, 96, 64, 48):
        out.append(tile(x, 696 + (170 - size) / 2.0, size))
        x += size + 26

    out.append(label(60, 956, 'One colour', 28, 'bold', ink))
    out.append('<rect x="60" y="980" width="200" height="92" rx="18" fill="#1B1B1F"/>')
    out.append('<rect x="280" y="980" width="200" height="92" rx="18" fill="#FFFFFF"/>')
    for x0, colour in ((60, '#FFFFFF'), (280, '#1B1B1F')):
        x = x0 + 20
        for size in (60, 42, 28):
            out.append(bare(x, 980 + (92 - size) / 2.0, size, colour))
            x += size + 14
    out.append(label(560, 956, 'Store icon', 28, 'bold', ink))
    out.append(tile(560, 980, 170, 'square' if p['store_icon_shape'] == 'square' else 'circle'))
    out.append(label(790, 956, 'Debug build', 28, 'bold', ink))
    out.append(tile(790, 980, 170, debug=True))

    out.append(label(60, 1240, 'Navigation drawer', 28, 'bold', ink))
    out.append('<rect x="60" y="1264" width="960" height="110" rx="24" fill="#3A3F45"/>')
    out.append(label(96, 1332, p['name'], 30, 'bold', '#FFFFFF'))
    out.append(bare(916, 1283, 72, '#FFFFFF'))
    out.append('</svg>')
    return '\n'.join(out) + '\n'


# -------------------------------------------------------------------- pixels

def coverage(signed_distance, scale):
    """Share of a pixel covered, from the distance to an edge (dp, negative
    inside) and the scale (pixels per dp)."""
    c = 0.5 - signed_distance * scale
    return 0.0 if c <= 0.0 else (1.0 if c >= 1.0 else c)


def render(p, mark, size, scale, disc):
    """Paint the icon into size x size pixels. scale is pixels per dp; the
    canvas centre lands on the image centre. With disc, only the launcher's
    72dp circle is painted and the rest stays transparent. Returns RGBA bytes."""
    bg, fg = rgb(p['colours']['background']), rgb(p['colours']['mark'])
    half_stroke = mark.stroke / 2.0
    reach = 1.0 / scale
    bx0, by0, bx1, by1 = (mark.box[0] - reach, mark.box[1] - reach,
                          mark.box[2] + reach, mark.box[3] + reach)
    empty = bytes((bg[0], bg[1], bg[2], 0))
    plain = bytes((bg[0], bg[1], bg[2], 255))
    half = size / 2.0
    rows = bytearray()
    for j in range(size):
        y = CENTRE + (j + 0.5 - half) / scale
        for i in range(size):
            x = CENTRE + (i + 0.5 - half) / scale
            if disc:
                ex, ey = x - CENTRE, y - CENTRE
                alpha = coverage(math.sqrt(ex * ex + ey * ey) - VIEWPORT / 2.0, scale)
                if alpha == 0.0:
                    rows += empty
                    continue
            else:
                alpha = 1.0
            if bx0 <= x <= bx1 and by0 <= y <= by1:
                ink = coverage(mark.distance(x, y) - half_stroke, scale)
            else:
                ink = 0.0
            if ink == 0.0 and alpha == 1.0:
                rows += plain
                continue
            rows.append(int(bg[0] + (fg[0] - bg[0]) * ink + 0.5))
            rows.append(int(bg[1] + (fg[1] - bg[1]) * ink + 0.5))
            rows.append(int(bg[2] + (fg[2] - bg[2]) * ink + 0.5))
            rows.append(int(alpha * 255.0 + 0.5))
    return bytes(rows)


def png_chunk(kind, data):
    return (struct.pack('>I', len(data)) + kind + data
            + struct.pack('>I', binascii.crc32(kind + data) & 0xFFFFFFFF))


def png_encode(size, rgba):
    stride = size * 4
    raw = b''.join(b'\x00' + rgba[r * stride:(r + 1) * stride] for r in range(size))
    return (b'\x89PNG\r\n\x1a\n'
            + png_chunk(b'IHDR', struct.pack('>IIBBBBB', size, size, 8, 6, 0, 0, 0))
            + png_chunk(b'sRGB', b'\x00')
            + png_chunk(b'IDAT', zlib.compress(raw, 9))
            + png_chunk(b'IEND', b''))


def png_decode(data):
    """Read an 8-bit RGBA PNG without interlacing. Returns (width, height,
    RGBA bytes). Enough to compare the icons on disk with fresh ones."""
    if data[:8] != b'\x89PNG\r\n\x1a\n':
        raise ValueError('not a PNG file')
    pos, packed, header = 8, b'', None
    while pos < len(data):
        length, kind = struct.unpack('>I4s', data[pos:pos + 8])
        body = data[pos + 8:pos + 8 + length]
        pos += 12 + length
        if kind == b'IHDR':
            header = struct.unpack('>IIBBBBB', body)
        elif kind == b'IDAT':
            packed += body
        elif kind == b'IEND':
            break
    if header is None:
        raise ValueError('PNG without a header')
    width, height, depth, colour_type, _, _, interlace = header
    if (depth, colour_type, interlace) != (8, 6, 0):
        raise ValueError('PNG is not plain 8-bit RGBA')
    raw = zlib.decompress(packed)
    stride, bpp = width * 4, 4
    out = bytearray()
    previous = bytearray(stride)
    pos = 0
    for _ in range(height):
        kind = raw[pos]
        line = bytearray(raw[pos + 1:pos + 1 + stride])
        pos += 1 + stride
        if kind == 1:
            for k in range(bpp, stride):
                line[k] = (line[k] + line[k - bpp]) & 255
        elif kind == 2:
            for k in range(stride):
                line[k] = (line[k] + previous[k]) & 255
        elif kind == 3:
            for k in range(stride):
                left = line[k - bpp] if k >= bpp else 0
                line[k] = (line[k] + ((left + previous[k]) >> 1)) & 255
        elif kind == 4:
            for k in range(stride):
                left = line[k - bpp] if k >= bpp else 0
                up = previous[k]
                corner = previous[k - bpp] if k >= bpp else 0
                guess = left + up - corner
                dl, du, dc = abs(guess - left), abs(guess - up), abs(guess - corner)
                nearest = left if (dl <= du and dl <= dc) else (up if du <= dc else corner)
                line[k] = (line[k] + nearest) & 255
        elif kind != 0:
            raise ValueError('PNG with an unknown filter')
        out += line
        previous = line
    return width, height, bytes(out)


# ------------------------------------------------------------------- outputs

def outputs(p):
    """Every file this script makes: a list of (path, kind, content). For
    kind "text", content is the file's bytes. For kind "png", content is
    (size, RGBA bytes)."""
    mark = Mark(p['mark'])
    furthest = mark.furthest_ink()
    if furthest > SAFE_RADIUS:
        raise ValueError('the mark reaches %.2f dp from the centre; the safe zone '
                         'ends at %.0f dp' % (furthest, SAFE_RADIUS))

    def text(content):
        return content.encode('utf-8')

    drawer_note = ('  Square Sync mark for the navigation drawer, which tints it. The mark\n'
                   '  alone, cropped to the middle 54dp of the launcher canvas.')
    status_note = ('  Square Sync mark as a 24dp notification icon. Not used by the app\n'
                   '  yet; see artwork/icon/README.md.')
    files = [
        (RES + '/drawable/ic_launcher_foreground.xml', 'text',
         text(foreground_xml(p, mark, debug=False))),
        (RES + '/drawable/ic_launcher_foreground_debug.xml', 'text',
         text(foreground_xml(p, mark, debug=True))),
        (RES + '/values/ic_launcher_background.xml', 'text', text(background_xml(p))),
        (RES + '/drawable/appicon.xml', 'text', text(tight_xml(mark, 64, drawer_note))),
        (SRC + '/optional/ic_stat_square_sync.xml', 'text',
         text(tight_xml(mark, 24, status_note))),
        (SRC + '/square-sync-mark.svg', 'text', text(mark_svg(p, mark))),
        (SRC + '/square-sync-icon.svg', 'text', text(icon_svg(p, mark, debug=False))),
        (SRC + '/square-sync-icon-debug.svg', 'text', text(icon_svg(p, mark, debug=True))),
        (SRC + '/preview.svg', 'text', text(preview_svg(p, mark))),
    ]
    # Legacy launcher icons, for Android 7 and older: the launcher's 72dp
    # circle, drawn as a 44dp circle in a 48dp image. The plain and the round
    # icon are the same picture on purpose.
    for density, size in LEGACY_SIZES:
        pixels = render(p, mark, size, LEGACY_CIRCLE * size / VIEWPORT, disc=True)
        for name in ('ic_launcher.png', 'ic_launcher_round.png'):
            files.append(('%s/mipmap-%s/%s' % (RES, density, name), 'png', (size, pixels)))
    # Store icons: the launcher's 72dp view filling the whole image.
    pixels = render(p, mark, STORE_SIZE, STORE_SIZE / VIEWPORT,
                    disc=(p['store_icon_shape'] == 'circle'))
    files.append(('app/src/main/ic_launcher-playstore.png', 'png', (STORE_SIZE, pixels)))
    files.append(('fastlane/metadata/android/en-US/images/icon.png', 'png',
                  (STORE_SIZE, pixels)))
    return files, furthest


def write(root, files):
    for path, kind, content in files:
        target = os.path.join(root, *path.split('/'))
        os.makedirs(os.path.dirname(target), exist_ok=True)
        data = content if kind == 'text' else png_encode(*content)
        with open(target, 'wb') as fh:
            fh.write(data)
        print('wrote   ' + path)


def check(root, files):
    """Compare without writing. Text files must match byte for byte; PNG
    files must hold the same pixels, however they are compressed."""
    different = 0
    for path, kind, content in files:
        target = os.path.join(root, *path.split('/'))
        try:
            with open(target, 'rb') as fh:
                on_disk = fh.read()
            if kind == 'text':
                same = on_disk == content
            else:
                width, height, pixels = png_decode(on_disk)
                same = (width, height, pixels) == (content[0], content[0], content[1])
            verdict = 'same   ' if same else 'DIFFERS'
        except (OSError, ValueError, zlib.error, struct.error, IndexError) as problem:
            same, verdict = False, 'DIFFERS'
            path = '%s (%s)' % (path, problem)
        different += 0 if same else 1
        print(verdict + ' ' + path)
    return different


def main(argv=None):
    parser = argparse.ArgumentParser(description='Generate the Square Sync icon files.')
    parser.add_argument('--check', action='store_true',
                        help='compare the files on disk with fresh ones; write nothing')
    parser.add_argument('--root', default=REPO_ROOT,
                        help='directory to write into or to check (default: the repository)')
    args = parser.parse_args(argv)
    try:
        parameters = load_parameters(os.path.join(HERE, 'icon.json'))
        files, furthest = outputs(parameters)
    except (OSError, KeyError, TypeError, ValueError) as problem:
        print('error: %s' % problem, file=sys.stderr)
        return 2
    print('the mark reaches %.2f dp from the centre; the safe zone ends at %.0f dp'
          % (furthest, SAFE_RADIUS))
    if args.check:
        different = check(args.root, files)
        print('%d of %d files differ' % (different, len(files)))
        return 1 if different else 0
    write(args.root, files)
    print('%d files written' % len(files))
    return 0


if __name__ == '__main__':
    sys.exit(main())
