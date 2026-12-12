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
