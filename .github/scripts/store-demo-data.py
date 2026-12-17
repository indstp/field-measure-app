#!/usr/bin/env python3
"""Writes a FieldMate backup zip with sample fields, used by the store screenshots workflow.

Usage: store-demo-data.py OUT.zip [LAT LNG]
"""
import json, math, sys, time, zipfile

LAT0, LNG0 = (float(sys.argv[2]), float(sys.argv[3])) if len(sys.argv) > 3 else (30.6650, 75.5700)  # farmland in Punjab, India
M_PER_DEG_LAT = 111_320.0
M_PER_DEG_LNG = 111_320.0 * math.cos(math.radians(LAT0))

def pt(dx, dy):
    """A point dx metres east and dy metres north of the centre."""
    return (LAT0 + dy / M_PER_DEG_LAT, LNG0 + dx / M_PER_DEG_LNG)

def area_perimeter(pts):
    xy = [((p[1] - LNG0) * M_PER_DEG_LNG, (p[0] - LAT0) * M_PER_DEG_LAT) for p in pts]
    a = 0.0; per = 0.0
    for i in range(len(xy)):
        x1, y1 = xy[i]; x2, y2 = xy[(i + 1) % len(xy)]
        a += x1 * y2 - x2 * y1
        per += math.hypot(x2 - x1, y2 - y1)
    return abs(a) / 2, per

def argb(hex6):
    v = int(hex6, 16) | 0xFF000000
    return v - (1 << 32)  # Kotlin Int

DAY = 86400_000
now = int(time.time() * 1000)
YEAR = 365 * DAY

# Corners traced from the satellite map, in screen points of a 900-point-wide screenshot centred on
# (LAT0, LNG0) at the app's starting zoom (1 point = 0.2243 m).
def px(*xy):
    return [((x - 450) * 0.2243, -(y - 886) * 0.2243) for x, y in xy]

FIELDS = [
    # name, corners (m), colour, folder, tags, owner, crop, survey, notes, values [(years ago, rate/acre, kind)]
    ("Home field", px((562, 845), (712, 850), (712, 1350), (645, 1355), (645, 1235), (562, 1235)), "FFC107", 1,
     "wheat, irrigated", "Gurpreet Singh", "Wheat", "Khasra 112/3", "Tube well on the north side",
     [(8, 1_200_000, "PURCHASE"), (4, 1_650_000, "GOVERNMENT"), (2, 2_100_000, "MARKET"), (0, 2_600_000, "MARKET")]),
    ("Road side plot", px((143, 1142), (432, 1145), (436, 1428), (143, 1248)), "29B6F6", 1, "mustard, for sale",
     "Gurpreet Singh", "Mustard", "Khasra 118", "Buyer visit next week",
     [(5, 1_400_000, "PURCHASE"), (1, 2_200_000, "OFFER"), (0, 2_500_000, "MARKET")]),
    ("Canal side plot", px((135, 540), (435, 540), (437, 770), (140, 770)), "4CAF50", 1, "paddy",
     "Harjit Kaur", "Paddy", "Khasra 113", "Canal water on Tuesdays",
     [(3, 1_900_000, "MARKET"), (0, 2_300_000, "MARKET")]),
    ("Fodder plot", px((458, 315), (600, 315), (600, 522), (458, 522)), "FF7043", 2, "fodder, lease",
     "", "Berseem", "Khasra 97", "Leased till March",
     [(1, 2_000_000, "ESTIMATE")]),
    ("Village road", px((40, 1185), (880, 1707)), "E91E63", None, "survey", "", "", "", "", []),
]

folders = [{"id": 1, "name": "Rampur village", "createdAt": now - 400 * DAY},
           {"id": 2, "name": "Lease land", "createdAt": now - 300 * DAY}]
shapes, values, pms = [], [], []
for i, (name, corners, col, folder, tags, owner, crop, survey, notes, vals) in enumerate(FIELDS, start=1):
    pts = [pt(*c) for c in corners]
    is_line = name == "Village road"
    a, per = area_perimeter(pts)
    if is_line:
        length = sum(math.hypot((pts[k + 1][1] - pts[k][1]) * M_PER_DEG_LNG, (pts[k + 1][0] - pts[k][0]) * M_PER_DEG_LAT)
                     for k in range(len(pts) - 1))
    shapes.append({
        "id": i, "name": name, "notes": notes, "type": "DISTANCE" if is_line else "AREA",
        "points": " ".join(f"{p[1]:.7f},{p[0]:.7f}" for p in pts), "color": argb(col),
        "folderId": folder, "tags": tags, "areaSqM": 0.0 if is_line else a,
        "lengthM": length if is_line else per,
        "createdAt": now - (60 - i * 7) * DAY, "updatedAt": now - (20 - i * 2) * DAY,
        "owner": owner, "crop": crop, "surveyNo": survey,
    })
    if i == 1:
        for k, p in enumerate(pts):
            pms.append({"shapeId": i, "name": str(k + 1), "lat": p[0], "lng": p[1], "sortOrder": k, "cornerIndex": k, "notes": ""})
    for yrs, rate, kind in vals:
        values.append({"shapeId": i, "date": now - int(yrs * YEAR), "rate": rate, "rateUnit": "ACRE",
                       "currency": "INR", "kind": kind, "note": ""})

backup = {"app": "FieldMate", "backupVersion": 1, "createdAt": now, "folders": folders, "shapes": shapes,
          "placemarks": pms, "values": values, "photos": [], "gpsPhotos": []}
with zipfile.ZipFile(sys.argv[1], "w") as z:
    z.writestr("backup.json", json.dumps(backup))
for s in shapes:
    print(s["name"], round(s["areaSqM"] / 4046.86, 2), "acres")
