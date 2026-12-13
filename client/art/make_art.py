"""Generates the original Aurora Client images (title planet, logo, icon, capes).
Run: python3 make_art.py  (needs Pillow and cairocffi). Outputs into ../modern and ../legacy resources.

The title image is only the planet and its orbits on a transparent sky: the moving
starfield is drawn live behind it by TitleUi."""
import math, os, random
import cairocffi as cairo
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
W, H = 1280, 720
random.seed(26)

ACCENT = (124 / 255, 139 / 255, 1.0)  # Aurora's default accent, #7c8bff


def to_pil(surface):
    """Cairo ARGB32 (premultiplied BGRA) to a straight-alpha PIL image."""
    w, h = surface.get_width(), surface.get_height()
    img = Image.frombuffer("RGBA", (w, h), bytes(surface.get_data()), "raw", "BGRA", 0, 1)
    px = img.load()
    out = Image.new("RGBA", (w, h))
    op = out.load()
    for y in range(h):
        for x in range(w):
            r, g, b, a = px[x, y]
            if a:
                op[x, y] = (min(255, r * 255 // a), min(255, g * 255 // a), min(255, b * 255 // a), a)
    return out


def planet_scene():
    surf = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
    c = cairo.Context(surf)
    R = 560
    cx, cy = W * 0.80, H + R * 0.42
    # Soft atmosphere glow (blurred separately below), then the disc.
    lit = (0.72, 0.78, 1.0)
    mid = (0.23, 0.29, 0.69)
    dark = (0.02, 0.03, 0.09)
    # orbit lines behind the planet
    def orbit(rx, ry, alpha, width=1.6):
        c.save(); c.translate(cx, cy - R * 0.55); c.rotate(math.radians(-12)); c.scale(1, ry / rx)
        c.arc(0, 0, rx, 0, 2 * math.pi); c.restore()
        c.set_source_rgba(0.88, 0.91, 1, alpha); c.set_line_width(width); c.stroke()
    orbit(R * 1.35, R * 0.24, 0.10)
    orbit(R * 1.75, R * 0.30, 0.07)
    g = cairo.RadialGradient(cx - R * 0.62, cy - R * 0.72, R * 0.02, cx - R * 0.62, cy - R * 0.72, R * 0.95)
    g.add_color_stop_rgb(0, *lit); g.add_color_stop_rgb(0.32, *mid); g.add_color_stop_rgb(0.85, *dark)
    c.arc(cx, cy, R, 0, 2 * math.pi); c.set_source(g); c.fill()
    # night side
    c.save(); c.arc(cx, cy, R, 0, 2 * math.pi); c.clip()
    n = cairo.LinearGradient(cx - R * 0.45, cy - R * 0.95, cx + R * 0.35, cy - R * 0.35)
    n.add_color_stop_rgba(0, 0, 0, 0, 0); n.add_color_stop_rgba(1, 0, 0, 0, 0.8)
    c.set_source(n); c.paint()
    c.restore()
    # rim light on the lit edge
    rim = cairo.LinearGradient(cx - R * 0.7, cy - R * 0.7, cx + R * 0.2, cy)
    rim.add_color_stop_rgba(0, 1, 1, 1, 0.95); rim.add_color_stop_rgba(0.6, *ACCENT, 0.25); rim.add_color_stop_rgba(1, *ACCENT, 0)
    c.arc(cx, cy, R - 1.5, 0, 2 * math.pi); c.set_source(rim); c.set_line_width(3); c.stroke()
    # a small moon on the outer orbit
    mx, my = cx - R * 0.5, cy - R * 1.28
    mg = cairo.RadialGradient(mx - 5, my - 5, 1, mx, my, 16)
    mg.add_color_stop_rgb(0, 0.95, 0.96, 0.99); mg.add_color_stop_rgb(0.6, 0.48, 0.5, 0.59); mg.add_color_stop_rgb(1, 0.08, 0.09, 0.12)
    c.arc(mx, my, 14, 0, 2 * math.pi); c.set_source(mg); c.fill()
    img = to_pil(surf)
    # atmosphere haze behind everything
    haze = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(haze).ellipse([cx - R - 18, cy - R - 18, cx + R + 18, cy + R + 18], outline=(124, 139, 255, 150), width=34)
    haze = haze.filter(ImageFilter.GaussianBlur(26))
    haze.alpha_composite(img)
    return haze


def logo_tile(size):
    """The Aurora mark: a planet with a tilted orbit and a bright satellite, on a dark tile."""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, size, size)
    c = cairo.Context(s)
    k = size / 1024
    r = 220 * k
    c.new_sub_path()
    for (x, y, a) in [(size - r, r, -90), (size - r, size - r, 0), (r, size - r, 90), (r, r, 180)]:
        c.arc(x, y, r, math.radians(a), math.radians(a + 90))
    c.close_path()
    g = cairo.RadialGradient(size * 0.3, size * 0.2, 0, size * 0.5, size * 0.5, size * 0.8)
    g.add_color_stop_rgb(0, 0.07, 0.08, 0.15); g.add_color_stop_rgb(1, 0.015, 0.02, 0.04)
    c.set_source(g); c.fill_preserve()
    c.set_source_rgba(0.67, 0.73, 1, 0.16); c.set_line_width(6 * k); c.stroke()
    for (x, y, rr, a) in [(250, 230, 7, .9), (760, 200, 5, .7), (820, 760, 6, .6), (200, 700, 4, .5), (640, 130, 3, .5), (380, 860, 4, .5)]:
        c.arc(x * k, y * k, rr * k, 0, 2 * math.pi); c.set_source_rgba(0.93, 0.95, 1, a); c.fill()
    cx, cy, R = 512 * k, 520 * k, 210 * k
    pg = cairo.RadialGradient(cx - 90 * k, cy - 100 * k, 10 * k, cx, cy, R)
    pg.add_color_stop_rgb(0, *[min(1, v * 1.25 + 0.15) for v in ACCENT])
    pg.add_color_stop_rgb(0.55, ACCENT[0] * 0.55, ACCENT[1] * 0.55, ACCENT[2] * 0.65)
    pg.add_color_stop_rgb(1, 0.03, 0.04, 0.1)

    def orbit(front):
        c.save(); c.translate(cx, cy); c.rotate(math.radians(-18)); c.scale(1, 0.30)
        c.arc(0, 0, R * 1.7, 0, math.pi) if front else c.arc(0, 0, R * 1.7, math.pi, 2 * math.pi)
        c.restore()
        c.set_source_rgba(0.88, 0.91, 1, 0.9 if front else 0.35); c.set_line_width(16 * k); c.stroke()
    orbit(False)
    c.arc(cx, cy, R, 0, 2 * math.pi); c.set_source(pg); c.fill()
    c.arc(cx, cy, R - 4 * k, math.radians(150), math.radians(300)); c.set_source_rgba(1, 1, 1, 0.7); c.set_line_width(5 * k); c.stroke()
    orbit(True)
    a, rot = math.radians(35), math.radians(-18)
    sx, sy = R * 1.7 * math.cos(a), R * 1.7 * 0.30 * math.sin(a)
    px, py = cx + sx * math.cos(rot) - sy * math.sin(rot), cy + sx * math.sin(rot) + sy * math.cos(rot)
    for rr, al in [(60, 0.10), (40, 0.18), (26, 0.35)]:
        c.arc(px, py, rr * k, 0, 2 * math.pi); c.set_source_rgba(*ACCENT, al); c.fill()
    c.arc(px, py, 17 * k, 0, 2 * math.pi); c.set_source_rgb(1, 1, 1); c.fill()
    return to_pil(s)


def disc(c, cx, cy, R, lit, mid, dark, light_dx=-0.6, light_dy=-0.7, night=0.8):
    """A shaded planet: lit side, terminator, night side."""
    g = cairo.RadialGradient(cx + R * light_dx, cy + R * light_dy, R * 0.02, cx + R * light_dx, cy + R * light_dy, R * 1.6)
    g.add_color_stop_rgb(0, *lit); g.add_color_stop_rgb(0.3, *mid); g.add_color_stop_rgb(0.75, *dark)
    c.arc(cx, cy, R, 0, 2 * math.pi); c.set_source(g); c.fill()
    c.save(); c.arc(cx, cy, R, 0, 2 * math.pi); c.clip()
    n = cairo.LinearGradient(cx + R * light_dx * 0.6, cy + R * light_dy * 0.6, cx - R * light_dx * 0.9, cy - R * light_dy * 0.9)
    n.add_color_stop_rgba(0, 0, 0, 0, 0); n.add_color_stop_rgba(1, 0, 0, 0, night)
    c.set_source(n); c.paint(); c.restore()


def glow_layer(draw_fn, blur):
    """Draws with PIL onto a transparent layer and blurs it (for halos and coronas)."""
    layer = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    draw_fn(ImageDraw.Draw(layer))
    return layer.filter(ImageFilter.GaussianBlur(blur))


def finish(surface, *under):
    img = to_pil(surface)
    base = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    for u in under:
        base.alpha_composite(u)
    base.alpha_composite(img)
    return base


def scene_options():
    """Options: an eclipse. A dark planet in the upper right with a bright corona behind it."""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); c = cairo.Context(s)
    cx, cy, R = W * 0.88, H * 0.16, 190
    # thin light rays from the hidden star
    for i in range(14):
        a = i / 14 * 2 * math.pi + 0.2
        c.move_to(cx + math.cos(a) * (R + 8), cy + math.sin(a) * (R + 8))
        c.line_to(cx + math.cos(a) * (R + 160 + (i % 3) * 70), cy + math.sin(a) * (R + 160 + (i % 3) * 70))
        c.set_source_rgba(*ACCENT, 0.08 if i % 2 else 0.05); c.set_line_width(1.2); c.stroke()
    # the corona ring
    c.arc(cx, cy, R + 2, 0, 2 * math.pi); c.set_source_rgba(1, 1, 1, 0.95); c.set_line_width(2.5); c.stroke()
    # the dark disc in front
    c.arc(cx, cy, R, 0, 2 * math.pi); c.set_source_rgb(0.012, 0.014, 0.03); c.fill()
    # a faint orbit drawn across the screen
    c.save(); c.translate(cx, cy); c.rotate(math.radians(18)); c.scale(1, 0.22)
    c.arc(0, 0, R * 3.4, 0, 2 * math.pi); c.restore()
    c.set_source_rgba(0.88, 0.91, 1, 0.07); c.set_line_width(1.4); c.stroke()
    corona = glow_layer(lambda d: d.ellipse([cx - R - 30, cy - R - 30, cx + R + 30, cy + R + 30], outline=(150, 165, 255, 200), width=40), 30)
    inner = glow_layer(lambda d: d.ellipse([cx - R - 6, cy - R - 6, cx + R + 6, cy + R + 6], outline=(235, 240, 255, 230), width=8), 6)
    return finish(s, corona, inner)


def scene_multiplayer():
    """Multiplayer: a constellation network of servers, plus a small planet ringed by satellites."""
    rnd = random.Random(7)
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); c = cairo.Context(s)
    # nodes mostly in the side margins so the server list stays clear
    nodes = []
    for side in (0, 1):
        for _ in range(9):
            x = rnd.uniform(40, W * 0.24) if side == 0 else rnd.uniform(W * 0.76, W - 40)
            nodes.append((x, rnd.uniform(70, H - 90)))
    for i, (x, y) in enumerate(nodes):
        near = sorted(nodes, key=lambda n: (n[0] - x) ** 2 + (n[1] - y) ** 2)[1:3]
        for (nx, ny) in near:
            c.move_to(x, y); c.line_to(nx, ny)
            c.set_source_rgba(0.78, 0.83, 1, 0.16); c.set_line_width(1.1); c.stroke()
    # a few long links across the middle, very faint
    for (a, b) in [(1, 12), (4, 15), (7, 10)]:
        c.move_to(*nodes[a]); c.line_to(*nodes[b]); c.set_source_rgba(*ACCENT, 0.06); c.set_line_width(1); c.stroke()
    def draw_halos(d):
        for (x, y) in nodes:
            d.ellipse([x - 10, y - 10, x + 10, y + 10], fill=(124, 139, 255, 150))
    halos = glow_layer(draw_halos, 6)
    for (x, y) in nodes:
        c.arc(x, y, 2.6, 0, 2 * math.pi); c.set_source_rgb(0.95, 0.96, 1); c.fill()
    # small planet bottom-left with satellites on rings
    px, py, R = W * 0.12, H * 0.92, 120
    for k, (rx, ry, rot) in enumerate([(R * 1.7, R * 0.45, -20), (R * 2.3, R * 0.6, -8)]):
        c.save(); c.translate(px, py); c.rotate(math.radians(rot)); c.scale(1, ry / rx)
        c.arc(0, 0, rx, 0, 2 * math.pi); c.restore()
        c.set_source_rgba(0.88, 0.91, 1, 0.12); c.set_line_width(1.3); c.stroke()
    disc(c, px, py, R, (0.66, 0.9, 1.0), (0.18, 0.42, 0.62), (0.02, 0.05, 0.1), 0.5, -0.8)
    for (a, rx, ry, rot) in [(0.4, R * 1.7, R * 0.45, -20), (2.6, R * 2.3, R * 0.6, -8), (4.4, R * 1.7, R * 0.45, -20)]:
        x0, y0 = rx * math.cos(a), ry * math.sin(a)
        r = math.radians(rot)
        sx, sy = px + x0 * math.cos(r) - y0 * math.sin(r), py + x0 * math.sin(r) + y0 * math.cos(r)
        c.arc(sx, sy, 3.2, 0, 2 * math.pi); c.set_source_rgb(1, 1, 1); c.fill()
    return finish(s, halos)


def scene_mods():
    """Mods: a solar system. A star at the left edge, planets on long sweeping orbits."""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); c = cairo.Context(s)
    sx, sy = -60, H * 0.55
    colors = [((1.0, 0.78, 0.55), (0.7, 0.35, 0.18)), ((0.7, 0.95, 0.8), (0.15, 0.5, 0.4)), ((0.8, 0.82, 1.0), (0.3, 0.33, 0.7)),
              ((1.0, 0.9, 0.7), (0.6, 0.45, 0.25)), ((0.75, 0.9, 1.0), (0.2, 0.4, 0.65))]
    radii = [260, 430, 620, 830, 1060]
    for i, r in enumerate(radii):
        c.arc(sx, sy, r, -math.pi / 2, math.pi / 2); c.set_source_rgba(0.88, 0.91, 1, 0.09 if i % 2 else 0.12); c.set_line_width(1.3); c.stroke()
    for i, r in enumerate(radii):
        a = [-0.55, 0.32, -0.18, 0.47, -0.36][i]
        px, py = sx + math.cos(a) * r, sy + math.sin(a) * r
        pr = [14, 24, 34, 20, 28][i]
        lit, mid = colors[i]
        disc(c, px, py, pr, lit, mid, (0.02, 0.02, 0.05), -0.9, 0.0, 0.85)
        if i == 2:
            c.save(); c.translate(px, py); c.rotate(math.radians(-20)); c.scale(1, 0.3)
            c.arc(0, 0, pr * 1.9, 0, 2 * math.pi); c.restore()
            c.set_source_rgba(*lit, 0.6); c.set_line_width(1.5); c.stroke()
    star = glow_layer(lambda d: (d.ellipse([sx - 220, sy - 220, sx + 220, sy + 220], fill=(255, 214, 160, 70)),
                                 d.ellipse([sx - 130, sy - 130, sx + 130, sy + 130], fill=(255, 236, 210, 170))), 40)
    c.arc(sx, sy, 105, 0, 2 * math.pi)
    g = cairo.RadialGradient(sx, sy, 10, sx, sy, 105); g.add_color_stop_rgb(0, 1, 1, 0.98); g.add_color_stop_rgb(1, 1, 0.86, 0.62)
    c.set_source(g); c.fill()
    return finish(s, star)


def scene_worlds():
    """Select World: a home world rising from the bottom, with its moon."""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H); c = cairo.Context(s)
    R = 900
    cx, cy = W * 0.5, H + R * 0.78
    c.save(); c.translate(cx, cy - R * 0.2); c.scale(1, 0.18)
    c.arc(0, 0, R * 1.25, 0, 2 * math.pi); c.restore()
    c.set_source_rgba(0.88, 0.91, 1, 0.08); c.set_line_width(1.4); c.stroke()
    disc(c, cx, cy, R, (0.72, 1.0, 0.9), (0.12, 0.48, 0.45), (0.01, 0.06, 0.07), -0.25, -0.95, 0.7)
    # continents: soft darker patches on the lit limb
    c.save(); c.arc(cx, cy, R, 0, 2 * math.pi); c.clip()
    rnd = random.Random(3)
    for _ in range(9):
        a0 = rnd.uniform(-2.5, -0.65)
        d0 = rnd.uniform(0.84, 0.97)
        for _ in range(7):  # each continent is a cluster of overlapping blobs
            a = a0 + rnd.uniform(-0.05, 0.05)
            dd = d0 + rnd.uniform(-0.025, 0.025)
            x, y = cx + math.cos(a) * R * dd, cy + math.sin(a) * R * dd
            c.save(); c.translate(x, y); c.rotate(a + rnd.uniform(-0.6, 0.6)); c.scale(1, rnd.uniform(0.3, 0.6))
            c.arc(0, 0, rnd.uniform(14, 40), 0, 2 * math.pi); c.restore()
            c.set_source_rgba(0.04, 0.22, 0.16, 0.16); c.fill()
    c.restore()
    c.arc(cx, cy, R - 1.5, math.pi * 1.05, math.pi * 1.95); c.set_source_rgba(0.85, 1, 0.97, 0.85); c.set_line_width(2.5); c.stroke()
    # moon, upper right
    mx, my = W * 0.86, H * 0.2
    disc(c, mx, my, 34, (0.95, 0.96, 0.99), (0.5, 0.52, 0.6), (0.06, 0.07, 0.1), -0.7, 0.5, 0.8)
    haze = glow_layer(lambda d: d.ellipse([cx - R - 20, cy - R - 20, cx + R + 20, cy + R + 20], outline=(120, 240, 210, 150), width=36), 28)
    return finish(s, haze)


# ---------- "Aurora Style": vanilla widgets restyled (a built-in resource pack) ----------

AC = (124, 139, 255)          # accent
LINE = (170, 186, 255)        # cool hairline


def box(w, h, fill, border=None, inner=None, top=None):
    """A flat glass box: fill, 1px border, optional second inner ring and top highlight."""
    img = Image.new("RGBA", (w, h), fill)
    d = ImageDraw.Draw(img)
    if border:
        d.rectangle([0, 0, w - 1, h - 1], outline=border)
    if inner:
        d.rectangle([1, 1, w - 2, h - 2], outline=inner)
    if top:
        d.line([1, 1, w - 2, 1], fill=top)
    return img


def nine(path, img, w, h, border):
    img.save(path)
    b = border if isinstance(border, int) else border
    import json
    with open(path + ".mcmeta", "w") as f:
        json.dump({"gui": {"scaling": {"type": "nine_slice", "width": w, "height": h, "border": b}}}, f, indent=2)


def aurora_style_pack(root):
    gui = os.path.join(root, "assets", "minecraft", "textures", "gui")
    wid = os.path.join(gui, "sprites", "widget")
    os.makedirs(wid, exist_ok=True)
    # Buttons: glass with a hairline; hover gets the accent border and a soft inner glow.
    nine(os.path.join(wid, "button.png"), box(200, 20, (14, 18, 32, 178), LINE + (64,), None, (255, 255, 255, 18)), 200, 20, 2)
    nine(os.path.join(wid, "button_highlighted.png"), box(200, 20, (34, 40, 84, 220), AC + (255,), AC + (90,)), 200, 20, 2)
    nine(os.path.join(wid, "button_disabled.png"), box(200, 20, (10, 12, 20, 120), LINE + (26,)), 200, 20, 2)
    # Sliders: a dark track and an accent knob.
    nine(os.path.join(wid, "slider.png"), box(200, 20, (8, 10, 18, 190), LINE + (56,)), 200, 20, 1)
    nine(os.path.join(wid, "slider_highlighted.png"), box(200, 20, (12, 15, 28, 210), AC + (220,)), 200, 20, 1)
    handle = Image.new("RGBA", (8, 20), AC + (255,))
    ImageDraw.Draw(handle).line([1, 1, 6, 1], fill=(200, 208, 255, 255))
    ImageDraw.Draw(handle).rectangle([0, 0, 7, 19], outline=(205, 212, 255, 255))
    nine(os.path.join(wid, "slider_handle.png"), handle, 8, 20, {"left": 2, "top": 2, "right": 2, "bottom": 3})
    handle_h = Image.new("RGBA", (8, 20), (236, 240, 255, 255))
    ImageDraw.Draw(handle_h).rectangle([0, 0, 7, 19], outline=AC + (255,))
    nine(os.path.join(wid, "slider_handle_highlighted.png"), handle_h, 8, 20, {"left": 2, "top": 2, "right": 2, "bottom": 3})
    # Text fields: deep void with a hairline, accent when focused.
    nine(os.path.join(wid, "text_field.png"), box(200, 20, (4, 5, 10, 225), LINE + (60,)), 200, 20, 1)
    nine(os.path.join(wid, "text_field_highlighted.png"), box(200, 20, (6, 8, 16, 235), AC + (255,)), 200, 20, 1)
    # Scrollbar
    nine(os.path.join(wid, "scroller.png"), box(6, 32, AC + (200,), (205, 212, 255, 220)), 6, 32, 1)
    nine(os.path.join(wid, "scroller_background.png"), box(6, 32, (255, 255, 255, 10)), 6, 32, 1)
    # Backgrounds: translucent so the space scene (or the world) shows through.
    Image.new("RGBA", (16, 16), (4, 5, 10, 150)).save(os.path.join(gui, "menu_background.png"))
    Image.new("RGBA", (16, 16), (4, 5, 10, 130)).save(os.path.join(gui, "inworld_menu_background.png"))
    Image.new("RGBA", (16, 16), (8, 10, 20, 105)).save(os.path.join(gui, "menu_list_background.png"))
    Image.new("RGBA", (16, 16), (4, 5, 10, 120)).save(os.path.join(gui, "inworld_menu_list_background.png"))
    # Header and footer lines: one cool hairline with a shadow on the list side.
    for name, rows in [("header_separator", [LINE + (70,), (0, 0, 0, 70)]), ("footer_separator", [(0, 0, 0, 70), LINE + (70,)])]:
        for prefix in ("", "inworld_"):
            img = Image.new("RGBA", (32, 2))
            for x in range(32):
                img.putpixel((x, 0), rows[0]); img.putpixel((x, 1), rows[1])
            img.save(os.path.join(gui, prefix + name + ".png"))
    import json
    with open(os.path.join(root, "pack.mcmeta"), "w") as f:
        json.dump({"pack": {"description": {"text": "Aurora Client's space look for menus and buttons"}, "min_format": 71, "max_format": 2048}}, f, indent=2)
    logo_tile(256).resize((128, 128), Image.LANCZOS).save(os.path.join(root, "pack.png"))


SCENES = {"scene_options": scene_options, "scene_multiplayer": scene_multiplayer, "scene_mods": scene_mods, "scene_worlds": scene_worlds}

scene = planet_scene()
mark = logo_tile(256)
for flavor, sub in [("modern", "src/main/resources/assets/aurora/textures/gui/sprites"), ("legacy", "src/main/resources/assets/aurora/textures/gui")]:
    out = os.path.join(HERE, "..", flavor, sub)
    os.makedirs(out, exist_ok=True)
    scene.save(os.path.join(out, "title_background.png"))
    if flavor == "modern":
        for name, fn in SCENES.items():
            fn().save(os.path.join(out, name + ".png"))
        aurora_style_pack(os.path.join(HERE, "..", "modern", "src/main/resources/resourcepacks/aurora_style"))
    mark.resize((64, 64), Image.LANCZOS).save(os.path.join(out, "logo.png"))
    icon_dir = os.path.join(HERE, "..", flavor, "src/main/resources/assets/aurora")
    mark.resize((128, 128), Image.LANCZOS).save(os.path.join(icon_dir, "icon.png"))
print("ok")

# ---------- capes (64x32, standard cape + elytra layout) ----------

CAPES = {
    "aurora":  ((14, 22, 48), (29, 43, 82), [(70, 230, 176), (91, 140, 255)]),
    "prism":   ((59, 91, 255), (120, 70, 210), [(169, 123, 255), (255, 255, 255)]),
    "ember":   ((74, 23, 20), (160, 60, 25), [(255, 155, 61), (255, 209, 92)]),
    "frost":   ((37, 73, 110), (20, 40, 70), [(159, 244, 255), (230, 250, 255)]),
    "verdant": ((22, 58, 55), (10, 30, 28), [(92, 242, 160), (47, 211, 196)]),
}

def cape(top, bottom, ribbons):
    img = Image.new("RGBA", (64, 32), (0, 0, 0, 0))
    px = img.load()
    def grad(y, h):
        t = y / max(1, h - 1)
        return tuple(int(top[i] + (bottom[i] - top[i]) * t) for i in range(3)) + (255,)
    # cape faces: front (1,1) and back (12,1), 10x16; sides and top/bottom edges
    for (ox, oy, w, h) in [(1, 1, 10, 16), (12, 1, 10, 16), (0, 1, 1, 16), (11, 1, 1, 16), (1, 0, 10, 1), (11, 0, 10, 1)]:
        for y in range(h):
            for x in range(w):
                px[ox + x, oy + y] = grad(y if h > 1 else 0, h)
    # aurora ribbons across both big faces
    for face_x in (1, 12):
        for i, col in enumerate(ribbons):
            for x in range(10):
                y = int(5 + i * 4 + 1.6 * math.sin((x + i * 3) / 1.7))
                if 0 <= y < 16:
                    px[face_x + x, 1 + y] = col + (255,)
                    if y + 1 < 16 and i == 0:
                        c = tuple(int(col[k] * 0.6 + top[k] * 0.4) for k in range(3))
                        px[face_x + x, 2 + y] = c + (255,)
        # small star emblem
        px[face_x + 7, 3] = (255, 255, 255, 255)
    # elytra area (22,0)-(46,22): same gradient with one ribbon
    for y in range(22):
        for x in range(22, 46):
            px[x, y] = grad(y, 22)
    for x in range(22, 46):
        y = int(9 + 2 * math.sin(x / 2.2))
        px[x, y] = ribbons[0] + (255,)
    return img

for flavor in ("modern", "legacy"):
    out = os.path.join(HERE, "..", flavor, "src/main/resources/assets/aurora/textures/cape")
    os.makedirs(out, exist_ok=True)
    for name, (a, b, r) in CAPES.items():
        cape(a, b, r).save(os.path.join(out, name + ".png"))
print("capes ok")
