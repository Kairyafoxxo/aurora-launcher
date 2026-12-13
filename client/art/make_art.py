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


scene = planet_scene()
mark = logo_tile(256)
for flavor, sub in [("modern", "src/main/resources/assets/aurora/textures/gui/sprites"), ("legacy", "src/main/resources/assets/aurora/textures/gui")]:
    out = os.path.join(HERE, "..", flavor, sub)
    os.makedirs(out, exist_ok=True)
    scene.save(os.path.join(out, "title_background.png"))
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
