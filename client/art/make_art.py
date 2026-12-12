"""Generates the original Aurora Client images (title background + logo).
Run: python3 make_art.py  (needs Pillow). Outputs into ../modern and ../legacy resources."""
import math, os, random
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
W, H = 1024, 576
random.seed(26)

def background():
    img = Image.new("RGBA", (W, H))
    d = ImageDraw.Draw(img)
    for y in range(H):
        t = y / H
        c = (int(7 + t * 20), int(11 + t * 30), int(29 + t * 60), 255)
        d.line([0, y, W, y], fill=c)
    for _ in range(140):
        x, y = random.randrange(W), random.randrange(int(H * 0.55))
        a = random.randint(70, 220)
        s = 1 if random.random() < 0.8 else 2
        d.rectangle([x, y, x + s - 1, y + s - 1], fill=(255, 255, 255, a))
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    g = ImageDraw.Draw(glow)
    for i, (col, off, amp, ph) in enumerate([((70, 230, 176), 150, 45, 0.3), ((91, 140, 255), 195, 38, 1.7), ((169, 123, 255), 235, 30, 3.1)]):
        pts = [(x, off + amp * math.sin(x / 140 + ph) + amp * 0.3 * math.sin(x / 55 + ph * 2)) for x in range(-20, W + 30, 10)]
        for w, a in [(80, 55), (40, 110), (12, 210)]:
            g.line(pts, fill=col + (a,), width=w, joint="curve")
    glow = glow.filter(ImageFilter.GaussianBlur(10))
    img.alpha_composite(glow)
    d = ImageDraw.Draw(img)
    def ridge(base, amp, step, col):
        h = amp * 0.5
        pts = [(0, H)]
        for x in range(0, W + step, step):
            h = max(amp * 0.1, min(amp, h + (random.random() - 0.5) * amp * 0.55))
            pts += [(x, base - h), (x + step, base - h)]
        pts.append((W, H))
        d.polygon(pts, fill=col)
    ridge(430, 200, 40, (29, 43, 82, 255))
    ridge(500, 160, 30, (19, 29, 58, 255))
    ridge(576, 110, 24, (11, 17, 38, 255))
    return img

def logo():
    s = 64
    img = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    m = Image.new("L", (s, s), 0)
    ImageDraw.Draw(m).rounded_rectangle([0, 0, s - 1, s - 1], radius=14, fill=255)
    bg = background().resize((s * 2, int(s * 2 * H / W))).crop((20, 0, 20 + s, s))
    img.paste(bg, (0, 0), m)
    return img

bgimg, lg = background(), logo()
for flavor, sub in [("modern", "src/main/resources/assets/aurora/textures/gui/sprites"), ("legacy", "src/main/resources/assets/aurora/textures/gui")]:
    out = os.path.join(HERE, "..", flavor, sub)
    os.makedirs(out, exist_ok=True)
    bgimg.convert("RGB").save(os.path.join(out, "title_background.png"))
    lg.save(os.path.join(out, "logo.png"))
    icon_dir = os.path.join(HERE, "..", flavor, "src/main/resources/assets/aurora")
    lg.resize((128, 128), Image.LANCZOS).save(os.path.join(icon_dir, "icon.png"))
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
