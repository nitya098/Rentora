"""Draws the app icons from the logo's geometry (components/brand/logo.tsx): a navy seal with ledger lines.

Run from web/: python3 scripts/make-icons.py  (needs cairocffi). Writes public/icons/*.png.
"any" icons keep the logo's rounded square on transparency; "maskable" ones fill the square edge to edge with the
seal inside the 80% safe zone, so launchers can crop them to any shape.
"""
import os
import cairocffi as cairo

NAVY = (0x16 / 255, 0x23 / 255, 0x3A / 255)
SAGE = (0xA9 / 255, 0xBF / 255, 0xA9 / 255)
OUT = os.path.join(os.path.dirname(__file__), "..", "public", "icons")


def rounded(ctx, x, y, w, h, r):
    ctx.new_sub_path()
    ctx.arc(x + w - r, y + r, r, -1.5708, 0)
    ctx.arc(x + w - r, y + h - r, r, 0, 1.5708)
    ctx.arc(x + r, y + h - r, r, 1.5708, 3.1416)
    ctx.arc(x + r, y + r, r, 3.1416, 4.7124)
    ctx.close_path()


def marks(ctx):
    """The ledger lines and dot, in the logo's 28-unit coordinate space."""
    ctx.set_source_rgb(*SAGE)
    ctx.set_line_width(1.8)
    ctx.set_line_cap(cairo.LINE_CAP_ROUND)
    for x2, y in ((20, 10), (20, 14), (15, 18)):
        ctx.move_to(8, y)
        ctx.line_to(x2, y)
    ctx.stroke()
    ctx.arc(19.5, 18, 2.2, 0, 6.2832)
    ctx.fill()


def icon(size, name, maskable=False, background=None):
    surface = cairo.ImageSurface(cairo.FORMAT_ARGB32, size, size)
    ctx = cairo.Context(surface)
    if background:
        ctx.set_source_rgb(*background)
        ctx.paint()
    if maskable:
        ctx.set_source_rgb(*NAVY)
        ctx.paint()
        # The logo's marks span x 7.1..21.7 and y 9.1..20.2 (with stroke caps): half the icon wide, centred,
        # which keeps them well inside the 80% safe circle.
        s = size * 0.5 / 14.6
        ctx.translate(size / 2 - 14.4 * s, size / 2 - 14.65 * s)
        ctx.scale(s, s)
    else:
        s = size / 28
        ctx.scale(s, s)
        ctx.set_source_rgb(*NAVY)
        rounded(ctx, 1, 1, 26, 26, 7) if not background else rounded(ctx, 0, 0, 28, 28, 0)
        ctx.fill()
    marks(ctx)
    surface.write_to_png(os.path.join(OUT, name))


os.makedirs(OUT, exist_ok=True)
icon(192, "icon-192.png")
icon(512, "icon-512.png")
icon(192, "maskable-192.png", maskable=True)
icon(512, "maskable-512.png", maskable=True)
# iOS ignores transparency and rounds corners itself: a full navy square.
icon(180, "apple-touch-icon.png", background=NAVY)
