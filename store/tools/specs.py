import json, sys
R = sys.argv[1]
HI = "/home/user/fonts/NotoSansDevanagari-Bold.ttf"
def L(*runs): return [[t, h] for t, h in runs]
S = {
 "01-gps-area-measure": {"shot": "01b_near", "lines": [L(("GPS", 1), (" Area Measure", 0)), L(("on a satellite map", 0),)], "sub": "Land area & perimeter for every field"},
 "02-tap-to-measure": {"shot": "14_tap_measure", "lines": [L(("Tap the corners,", 0),), L(("see the area live", 0),)], "sub": "Every side length, ready for fencing"},
 "03-walk-with-gps": {"shot": "15_walk_gps", "lines": [L(("Walk the boundary", 0),), L(("with ", 0), ("GPS", 1))], "sub": "Field area & fence length as you walk"},
 "04-gps-camera": {"shot": "16_camera", "lines": [L(("GPS", 1), (" Camera", 0)), L(("with location stamp", 0),)], "sub": "Geotag photos with map, address & time"},
 "05-gps-coordinates": {"shot": "08_point_coords", "lines": [L(("GPS", 1), (" coordinates", 0)), L(("of any spot", 0),)], "sub": "Decimal, DMS & UTM in one press"},
 "06-share-kml": {"shot": "04_share", "lines": [L(("Share KML, KMZ", 0),), L(("& 12 more formats", 0),)], "sub": "PDF, Excel, Shapefile, GPX, DXF & more"},
 "07-land-units": {"shot": "10_converter", "lines": [L(("48 land units", 0),), L(("acre, bigha, hectare", 0),)], "sub": "With a built-in area converter"},
 "08-land-value": {"shot": "11b_portfolio", "lines": [L(("Land value", 0),), L(("of all your fields", 0),)], "sub": "At your local price, with history charts"},
 "extra-my-files": {"shot": "02_files", "lines": [L(("All your fields,", 0),), L(("organised", 0),)], "sub": "Folders, tags, search & backup"},
 "extra-guided-tour": {"shot": "TOUR", "lines": [L(("Easy to learn", 0),), L(("with a guided tour", 0),)], "sub": "18 languages, light & dark themes"},
 "extra-hindi": {"shot": "19_hindi_card", "font": HI, "lines": [L(("GPS", 1), (" से ज़मीन नापें", 0)), L(("अब हिंदी में", 0),)], "sub": "18 भाषाएँ: हिंदी, पंजाबी, मराठी और भी"},
 "extra-geotag-photo": {"shot": "17_camera_saved", "lines": [L(("Geotag photos,", 0),), L(("ready to share", 0),)], "sub": "Saved to your gallery and pinned on the map"},
 "extra-field-details": {"shot": "05_value", "lines": [L(("Price history", 0),), L(("for every field", 0),)], "sub": "Bought, market, government & offer prices"},
}
import os
tour = sorted([f for f in os.listdir(R) if f.startswith("18_tour") and f.endswith(".png")])
out = {}
for k, v in S.items():
    shot = v["shot"]
    if shot == "TOUR": shot = ("18_tour_3" if "18_tour_3.png" in tour else tour[0][:-4] if tour else "18_tour")
    p = f"{R}/{shot}.png"
    if os.path.exists(p): v = dict(v, shot=p); out[k] = v
json.dump(out, open("/tmp/specs.json", "w"), ensure_ascii=False)
print(list(out))
