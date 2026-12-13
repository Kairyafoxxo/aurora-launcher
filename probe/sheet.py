import sys, zipfile, io, base64
from PIL import Image, ImageDraw
sys.path.insert(0, 'probe')
from faces import F
modern, legacy = sys.argv[1], sys.argv[2]
zm, zl = zipfile.ZipFile(modern), zipfile.ZipFile(legacy)
def load(z, p):
    try: return Image.open(io.BytesIO(z.read('assets/minecraft/textures/entity/' + p))).convert('RGBA')
    except KeyError: return None
cells = []
for k, (mt, lt, u, v, w, h, ov) in F.items():
    for tag, z, t in (('26', zm, mt), ('18', zl, lt)):
        if t is None: continue
        im = load(z, t)
        cell = Image.new('RGBA', (88, 100), (40, 44, 52, 255))
        d = ImageDraw.Draw(cell)
        if im is None:
            d.text((4, 40), 'MISSING', fill=(255, 80, 80))
        else:
            face = im.crop((u, v, u + w, v + h))
            if ov and ov[0] == 'hat':
                face.alpha_composite(im.crop((ov[1], ov[2], ov[1] + w, ov[2] + h)))
            if ov and ov[0] == 'tex':
                o = load(z, ov[1] if tag == '26' else ov[2])
                if o: face.alpha_composite(o.crop((u, v, u + w, v + h)))
            s = 72 // max(w, h)
            face = face.resize((w * s, h * s), Image.NEAREST)
            cell.alpha_composite(face, ((88 - w * s) // 2, 4))
        d.text((3, 86), (k[:12] + ' ' + tag), fill=(255, 255, 255))
        cells.append(cell)
cols = 12
rows = (len(cells) + cols - 1) // cols
sheet = Image.new('RGBA', (cols * 90, rows * 102), (20, 20, 24, 255))
for i, c in enumerate(cells):
    sheet.paste(c, ((i % cols) * 90, (i // cols) * 102))
buf = io.BytesIO(); sheet.save(buf, 'PNG')
b = base64.b64encode(buf.getvalue()).decode()
print('SHEETSTART')
for i in range(0, len(b), 100): print('B64 ' + b[i:i+100])
print('SHEETEND')
