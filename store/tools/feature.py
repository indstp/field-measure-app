import sys
from PIL import Image, ImageDraw, ImageFilter, ImageFont
W, H = 1024, 500
FB = "/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf"
FS = "/usr/share/fonts/opentype/inter/Inter-SemiBold.otf"
AMBER = (255, 193, 7)
shot = sys.argv[1]; out = sys.argv[2]
import numpy as np
yy, xx = np.mgrid[0:H, 0:W]
grad = Image.fromarray(((xx / W * 0.55 + yy / H * 0.45) * 255).clip(0, 255).astype("uint8"))
img = Image.composite(Image.new("RGB", (W, H), (14, 70, 36)), Image.new("RGB", (W, H), (31, 125, 62)), grad)
d = ImageDraw.Draw(img, "RGBA")
d.ellipse((780, -260, 1240, 200), fill=(255, 255, 255, 14))
# phone on the right, cropped at the bottom
s = Image.open(shot).convert("RGB")
s = s.crop((0, 0, 1080, 1700))
sw = 300; sh = round(s.height * sw / s.width); s = s.resize((sw, sh), Image.LANCZOS)
bez = 10; x0 = 680; y0 = 40
sh_l = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(sh_l).rounded_rectangle((x0 + 8, y0 + 18, x0 + sw + 2 * bez + 8, H + 60), 40, fill=(0, 0, 0, 110))
sh_l = sh_l.filter(ImageFilter.GaussianBlur(14)); img.paste(sh_l, (0, 0), sh_l)
d = ImageDraw.Draw(img, "RGBA")
d.rounded_rectangle((x0, y0, x0 + sw + 2 * bez, H + 60), 40, fill=(18, 20, 22))
m = Image.new("L", (sw, sh), 0); ImageDraw.Draw(m).rounded_rectangle((0, 0, sw, sh + 40), 30, fill=255)
img.paste(s, (x0 + bez, y0 + bez), m)
# pin logo
pin = Image.open("/home/user/work/pin.png"); ph = 150; pin = pin.resize((round(pin.width * ph / pin.height), ph), Image.LANCZOS)
img.paste(pin, (58, 62), pin)
d.text((198, 78), "FieldMate", font=ImageFont.truetype(FB, 74), fill="white")
d.text((202, 166), "Your field companion", font=ImageFont.truetype(FS, 28), fill=(200, 236, 205))
# tagline with GPS pills
f = ImageFont.truetype(FB, 44)
def line(y, runs):
    x = 60
    for t, hl in runs:
        w = d.textlength(t, font=f)
        if hl:
            d.rounded_rectangle((x, y - 4, x + w + 24, y + 54), 14, fill=AMBER)
            d.text((x + 12, y), t, font=f, fill=(20, 40, 20)); x += w + 24 + 12
        else:
            d.text((x, y), t, font=f, fill="white"); x += w
line(256, [("GPS", True), ("Area Measure", False)])
line(322, [("GPS", True), ("Photo Camera", False)])
f2 = ImageFont.truetype(FS, 24)
d.text((62, 410), "Acre · Bigha · Hectare  •  KML  •  18 languages", font=f2, fill=(200, 236, 205))
img.save(out)
