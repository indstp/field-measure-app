#!/usr/bin/env python3
"""Prints the centre "x y" of the first node in a uiautomator dump whose text or content-desc matches.

Usage: ui-find.py DUMP.xml TEXT [exact|contains] [index]
"""
import sys
import xml.etree.ElementTree as ET

path, want = sys.argv[1], sys.argv[2]
mode = sys.argv[3] if len(sys.argv) > 3 else "exact"
index = int(sys.argv[4]) if len(sys.argv) > 4 else 0
try:
    root = ET.parse(path).getroot()
except Exception:
    sys.exit(1)
hits = []
for n in root.iter("node"):
    for attr in ("text", "content-desc"):
        v = n.get(attr) or ""
        if (mode == "exact" and v == want) or (mode == "contains" and want in v):
            b = n.get("bounds").replace("][", ",").strip("[]").split(",")
            x1, y1, x2, y2 = map(int, b)
            if x2 > x1 and y2 > y1:
                hits.append(((x1 + x2) // 2, (y1 + y2) // 2))
            break
if len(hits) > index:
    print(*hits[index])
else:
    sys.exit(1)
