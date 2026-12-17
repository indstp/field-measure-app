import numpy as np
from PIL import Image, ImageFilter
rng = np.random.default_rng(7)
W, H = 1280, 960
hz = 380
img = np.zeros((H, W, 3), np.float32)
y = np.arange(H)[:, None]
# sky
t = np.clip(y / hz, 0, 1)
sky = np.stack([95 + 120 * t, 150 + 85 * t, 225 + 25 * t], -1) * np.ones((1, W, 1))
img[:] = sky
# clouds: smooth noise
def smooth_noise(h, w, scale, seed):
    r = np.random.default_rng(seed).random((h // scale + 2, w // scale + 2))
    return np.array(Image.fromarray((r * 255).astype(np.uint8)).resize((w, h), Image.BICUBIC), np.float32) / 255
c = smooth_noise(hz, W, 90, 1) * 0.6 + smooth_noise(hz, W, 30, 2) * 0.4
c = np.array(Image.fromarray((np.clip((c - 0.55) * 3, 0, 1) * 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(10)), np.float32) / 255; c = c * np.linspace(1, 0.3, hz)[:, None]
img[:hz] = img[:hz] * (1 - c[..., None]) + 250 * c[..., None]
# distant tree line
xs = np.arange(W)
tl = hz - 18 - 22 * smooth_noise(1, W, 25, 3)[0] - 10 * smooth_noise(1, W, 6, 4)[0]
for x in range(W):
    top = int(tl[x]); img[top:hz + 4, x] = [52, 78, 45]
# field: wheat-green with rows converging to a vanishing point
fy = np.arange(hz, H)[:, None].astype(np.float32)
d = (fy - hz + 1) / (H - hz)  # 0 far -> 1 near
X = (xs[None, :] - W * 0.45) / (d + 0.02)
rows = 0.5 + 0.5 * np.sin(X / 9.0)
base = np.stack([88 + 40 * d, 140 + 30 * d, 52 + 10 * d], -1)
tex = smooth_noise(H - hz, W, 4, 5)[..., None] * 30 - 15
field = base * (0.82 + 0.25 * rows[..., None] * np.clip(d, 0.15, 1)[..., None]) + tex * d[..., None]
# a dirt path on the left side
path = np.abs(X / 200 + 4.5) < (0.6)
field[path] = field[path] * 0.3 + np.array([150, 125, 90]) * 0.7
img[hz:] = field
# haze near horizon
hzband = np.exp(-((y - hz) / 40.0) ** 2)
img = img * (1 - 0.25 * hzband[..., None]) + 220 * 0.25 * hzband[..., None]
im = Image.fromarray(np.clip(img, 0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(0.8))
im.save('/home/user/field-measure-app/store/camera-photo.jpg', quality=92)
