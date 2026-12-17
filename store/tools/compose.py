"""Composes Play Store screenshots: green background, bold caption with highlighted words, framed phone."""
import sys, json
from PIL import Image, ImageDraw, ImageFilter, ImageFont

W, H = 1080, 1920
F_BLACK = "/usr/share/fonts/opentype/inter/Inter-ExtraBold.otf"
F_SEMI = "/usr/share/fonts/opentype/inter/Inter-SemiBold.otf"
GREEN_TOP, GREEN_BOT = (30, 125, 62), (14, 70, 36)
AMBER = (255, 193, 7)

def background():
    bg = Image.new("RGB", (W, H))
    px = Image.linear_gradient("L").resize((W, H))
    top = Image.new("RGB", (W, H), GREEN_TOP); bot = Image.new("RGB", (W, H), GREEN_BOT)
    bg = Image.composite(bot, top, px)
    d = ImageDraw.Draw(bg, "RGBA")
    d.ellipse((W - 330, -200, W + 230, 360), fill=(255, 255, 255, 14))
    d.ellipse((-260, H - 520, 300, H + 40), fill=(255, 255, 255, 10))
    return bg

def caption(img, lines, sub, top=96, fontpath=None, subfont=None):
    """lines: list of lists of (text, highlighted) runs; each line centred."""
    d = ImageDraw.Draw(img)
    latin = ImageFont.truetype(F_BLACK, 82)
    other = ImageFont.truetype(fontpath, 76) if fontpath else latin
    pick = lambda t: latin if t.isascii() else other
    y = top
    for runs in lines:
        widths = [d.textlength(t, font=pick(t)) + (36 if hl else 0) for t, hl in runs]
        x = (W - sum(widths)) / 2
        for (t, hl), w in zip(runs, widths):
            font = pick(t)
            if hl:
                core = t.strip(); lead = t[: len(t) - len(t.lstrip())]
                lx = x + 18 + d.textlength(lead, font=font); cw = d.textlength(core, font=font)
                d.rounded_rectangle((lx - 16, y - 2, lx + cw + 16, y + 98), 22, fill=AMBER)
                d.text((lx, y + 4), core, font=font, fill=(20, 40, 20))
            else:
                d.text((x, y + 4), t, font=font, fill="white")
            x += w
        y += 112
    if sub:
        f2 = ImageFont.truetype(subfont or F_SEMI, 40)
        w = d.textlength(sub, font=f2)
        d.text(((W - w) / 2, y + 14), sub, font=f2, fill=(200, 236, 205))
        y += 70
    return y

def phone(img, shot_path, top, crop=None):
    s = Image.open(shot_path).convert("RGB")
    if crop: s = s.crop(crop)
    avail = H - top - 40
    sh = avail - 36; sw = round(sh * s.width / s.height)
    s = s.resize((sw, sh), Image.LANCZOS)
    bez = 18; r = 64
    pw, ph = sw + 2 * bez, sh + 2 * bez
    x0 = (W - pw) // 2; y0 = top
    # shadow
    sh_layer = Image.new("RGBA", (W // 4, H // 4), (0, 0, 0, 0))
    ImageDraw.Draw(sh_layer).rounded_rectangle(((x0 + 10) // 4, (y0 + 26) // 4, (x0 + pw + 10) // 4, (y0 + ph + 26) // 4), r // 4, fill=(0, 0, 0, 120))
    sh_layer = sh_layer.filter(ImageFilter.GaussianBlur(8)).resize((W, H))
    img.paste(sh_layer, (0, 0), sh_layer)
    d = ImageDraw.Draw(img)
    d.rounded_rectangle((x0, y0, x0 + pw, y0 + ph), r, fill=(18, 20, 22))
    d.rounded_rectangle((x0 + 2, y0 + 2, x0 + pw - 2, y0 + ph - 2), r - 2, outline=(70, 74, 78), width=2)
    mask = Image.new("L", (sw, sh), 0)
    ImageDraw.Draw(mask).rounded_rectangle((0, 0, sw, sh), r - bez, fill=255)
    img.paste(s, (x0 + bez, y0 + bez), mask)
    # punch-hole camera
    cx = x0 + pw // 2; cy = y0 + bez + 22
    d.ellipse((cx - 11, cy - 11, cx + 11, cy + 11), fill=(10, 10, 12))

def make(spec, out):
    img = background()
    y = caption(img, spec["lines"], spec.get("sub"), fontpath=spec.get("font"), subfont=spec.get("font"))
    phone(img, spec["shot"], y + 30, spec.get("crop"))
    img.save(out)

if __name__ == "__main__":
    specs = json.load(open(sys.argv[1]))
    for name, spec in specs.items():
        make(spec, f"{sys.argv[2]}/{name}.png"); print(name)
