import sys, zipfile, io, base64
from PIL import Image, ImageDraw
z = zipfile.ZipFile(sys.argv[1])
names = [n for n in z.namelist() if 'wandering' in n or 'trader' in n]
print('TRADER', names)
paths = ['cow/cow_temperate.png', 'ghast/ghast.png', 'ghast/happy_ghast.png', 'wither/wither.png', 'slime/slime.png']
ims = []
for p in paths:
    im = Image.open(io.BytesIO(z.read('assets/minecraft/textures/entity/' + p))).convert('RGBA')
    s = max(1, 512 // im.size[0])
    big = im.resize((im.size[0] * s, im.size[1] * s), Image.NEAREST)
    d = ImageDraw.Draw(big)
    for x in range(0, im.size[0], 8): d.line([(x * s, 0), (x * s, big.size[1])], fill=(255, 0, 255, 90))
    for y in range(0, im.size[1], 8): d.line([(0, y * s), (big.size[0], y * s)], fill=(255, 0, 255, 90))
    d.text((4, 4), p + ' scale %d grid 8px' % s, fill=(255, 255, 0))
    ims.append(big)
W = max(i.size[0] for i in ims); H = sum(i.size[1] + 6 for i in ims)
sheet = Image.new('RGBA', (W, H), (30, 30, 36, 255)); y = 0
for i in ims: sheet.paste(i, (0, y)); y += i.size[1] + 6
buf = io.BytesIO(); sheet.save(buf, 'PNG'); b = base64.b64encode(buf.getvalue()).decode()
for i in range(0, len(b), 100): print('F64 ' + b[i:i+100])
