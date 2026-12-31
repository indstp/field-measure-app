#!/usr/bin/env python3
"""Writes a made-up village map PDF (plots drawn with lines, numbered, with a map location), laid out
like the maps ArcGIS exports, for the store screenshots. Nothing in it comes from a real map.

Usage: store-map-pdf.py OUT.pdf LAT LNG
"""
import math, random, sys, zlib

out, LAT0, LNG0 = sys.argv[1], float(sys.argv[2]), float(sys.argv[3])
SCALE = 2000
MPP = SCALE * 0.0254 / 72  # metres per point
W, H = 600, 800
mlat = 111320.0; mlng = 111320.0 * math.cos(math.radians(LAT0))

def latlng(x, y):  # page point -> lat, lng (page centre at LAT0, LNG0)
    return LAT0 + (y - H / 2) * MPP / mlat, LNG0 + (x - W / 2) * MPP / mlng

random.seed(4)
cols, rows = 7, 9
x0, y0, cw, ch = 40, 60, 74, 76
grid = [[(x0 + i * cw + (random.uniform(-14, 14) if 0 < i < cols else 0),
          y0 + j * ch + (random.uniform(-14, 14) if 0 < j < rows else 0)) for j in range(rows + 1)] for i in range(cols + 1)]
red, labels = [], []
n = 0
for j in reversed(range(rows)):
    for i in range(cols):
        n += 1
        a, b, c, d = grid[i][j], grid[i][j + 1], grid[i + 1][j + 1], grid[i + 1][j]
        red.append(f"{a[0]:.1f} {a[1]:.1f} m {b[0]:.1f} {b[1]:.1f} l {c[0]:.1f} {c[1]:.1f} l {d[0]:.1f} {d[1]:.1f} l {a[0]:.1f} {a[1]:.1f} l S\n")
        cx = sum(p[0] for p in (a, b, c, d)) / 4; cy = sum(p[1] for p in (a, b, c, d)) / 4
        t = str(n); size = 9
        tx = cx - len(t) * 0.55 * size / 2; ty = cy - size / 3
        labels.append(f"BT /F1 1 Tf {size} 0 0 {size} {tx:.1f} {ty:.1f} Tm ({t[0]})Tj " + "".join(f"0.55 0 Td ({ch_})Tj " for ch_ in t[1:]) + "ET\n")
content = ("/OC /R BDC 0.85 0 0 RG 0.8 w\n" + "".join(red) + "EMC\n" +
           "/OC /RL BDC 0.85 0 0 rg\n" + "".join(labels) + "EMC\n" +
           "0 0 0 RG 10 10 m 10 790 l 590 790 l 590 10 l h S\n")
corners = [latlng(x, y) for x, y in ((10, 10), (10, 790), (590, 790), (590, 10))]
gpts = " ".join(f"{v:.6f}" for p in corners for v in p)
objs = {
    1: "<</Type /Catalog /Pages 2 0 R>>",
    2: "<</Type /Pages /Kids [3 0 R] /Count 1 /Resources <</Font <</F1 5 0 R>> /Properties <</R 6 0 R /RL 8 0 R>>>>>>",
    3: f"<</Type /Page /Parent 2 0 R /MediaBox [0 0 {W} {H}] /Contents 4 0 R /VP [<</BBox [10 790 590 10] /Measure 9 0 R>>]>>",
    5: "<</Type /Font /Subtype /TrueType /BaseFont /Arial /FirstChar 48 /Widths [556 556 556 556 556 556 556 556 556 556]>>",
    6: "<</Type /OCG /Name (Plots)>>", 8: "<</Type /OCG /Name (Plot numbers)>>",
    9: f"<</Type /Measure /Subtype /GEO /GPTS [{gpts}] /LPTS [0 1 0 0 1 0 1 1]>>",
}
b = bytearray(b"%PDF-1.6\n")
for k, v in objs.items():
    b += f"{k} 0 obj\n{v}\nendobj\n".encode("latin-1")
data = zlib.compress(content.encode("latin-1"))
b += f"4 0 obj\n<</Filter /FlateDecode /Length {len(data)}>>\nstream\n".encode() + data + b"\nendstream\nendobj\n"
b += b"trailer\n<</Root 1 0 R>>\n%%EOF"
open(out, "wb").write(b)
print(n, "plots,", round(cw * ch * MPP * MPP), "sq m each")
