# FieldMate

**Your field companion.** An Android app to measure land on a map, take GPS-stamped photos and manage
the KML files you create, with a built-in guided tour and a hands-on practice field for new users.
Available in 18 languages. Everything is stored on your phone.
Current version: see `appVersionName` in `app/build.gradle.kts` and [CHANGELOG.md](CHANGELOG.md).

## Features

- **Beautiful map**: opens on Google Hybrid at your location, 3D tilt and rotate, compass, scale bar, and search for places or coordinates.
- **Guided tour and measuring lesson**: a step-by-step guide inside the app that lights up each button and explains it, plus a hands-on lesson for measuring a field. Open them any time from the **?** button on the map or Settings.
- **Measure** area, perimeter and distance by tapping corners, walking the boundary with GPS, or typing coordinates. Drop single markers too.
- **Ready-made shapes**: type the size of a rectangle, circle or a whole grid of plots, place it on the map and turn it. Or draw the edge with a finger.
- **Scan coordinates from a photo**: reads printed latitude and longitude from a paper on the phone itself (free, offline), and lets you check every number before adding the corners.
- **Line headings**: the direction of each part of a line, in degrees from true north.
- **Edit** with instant corner dragging, midpoint dots to add corners, side lengths, a coordinates list, move, duplicate, merge, split and trim tools.
- **Coordinates** of any corner or any spot on the map, in decimal, degrees-minutes-seconds and UTM.
- **Placemarks**: number every corner or drop named placemarks anywhere, and export them with the field.
- **GPS camera**: photos stamped with a map, address, coordinates and time, with GPS tags inside the file, shown as pins on the map.
- **Photos, land value and backup**: attach photos to fields, see an estimated value at your local price, and back up or restore everything in one file.
- **Units**: 48 area units from around the world (acres, hectares, bigha, katha, guntha, kanal, marla, ropani, mu, rai, dunam, feddan, manzana, alqueire and more) with a searchable picker.
- **My files**: folders, tags, colours, notes, search, sort and filters (type, folders, tags, notes, dates, area and length ranges); bulk share, move, tag, duplicate and delete.
- **Unlimited sharing in 14 formats**: KML, KMZ, GeoJSON, Shapefile, CSV, corner CSV, Excel, text report, GPX, DXF, PDF, image, WKT and map links.
- **Import with preview** from KML, KMZ, GeoJSON, GPX, zipped Shapefiles, CSV and WKT.
- Google Maps with Satellite, Hybrid, Normal and Terrain views. Everything is stored on the phone.

## How to use FieldMate (user guide)

New to the app? Tap the round **?** button next to the search bar on the map:
- **App tour**: a friendly guide lights up each button and explains it, one step at a time, in your language.
- **Practice measuring a field**: a hands-on demo on the real map. A sample field with 9 corners appears as a dashed yellow outline with numbered dots. You tap the dots in order, read the area, drag the middle of a side to make it bend, move a corner, undo, and then save or throw it away, while a small card tells you what to do next.

Both are also in **Settings › Help**, and you can open them as often as you like. The same steps are written below.

### 1. Find your land
- Tap the **search bar** at the top of the map and type a village, town, address or coordinates (for example `28.61, 77.20`). The map flies there.
- The buttons on the right change the **map type** (Hybrid, Satellite, Normal, Terrain), tilt the map in **3D**, jump to **where you are standing**, show **all your fields**, and zoom in and out. A compass appears when the map is turned; tap it to point north again.
- **Press and hold** anywhere on the map to see that spot's coordinates in decimal, degrees-minutes-seconds and UTM. Copy them, or save the spot as a marker.

### 2. Measure a field
1. Tap **New measurement** at the bottom of the map and choose **Field** (or **Distance** for a line, **Marker** for one spot).
2. Choose how:
   - **Tap on the map**: zoom in close, then tap each corner of your land in order. After three corners the shape fills in.
   - **Walk with GPS**: walk around the boundary with your phone. The panel shows GPS accuracy; use **Corners only** to add a corner only when you press **Add corner**.
   - **Enter coordinates**: type latitude and longitude for each corner.
3. The **area** and **perimeter** show at the top at once, in your unit.
4. To fix it:
   - **Drag** any corner dot to the exact spot (a zoomed view helps).
   - Drag a **small dot between two corners** to add a corner there.
   - **Undo** / **Redo** take back or repeat a change.
   - Corners close together? The **hand** button at the top sets the touch sensitivity: High, Normal or Low.
   - Tap a corner and press the **minus** button to delete it; the **bin** clears all corners.
   - The **⋮** menu has the coordinates list, move whole shape, merge with another field and trim overlaps.
5. Tap **Save** and give the field a name.

### 3. Your field's tools
Tap a saved field on the map to open its card:
- **Share** it (see step 5), **Edit** its corners.
- **Photos**: add pictures from the camera or gallery. They go into KMZ and PDF exports.
- **Details**: owner, survey / khasra / parcel number, crop and notes.
- **Value**: an estimated price at your local rate, with history over time.
- **Coordinates** of every corner.
- **Placemarks**: number every corner or drop named placemarks anywhere, and share them.
- **⋮ More**: number all corners, split with a line, convert the area to other units, duplicate or delete.

### 4. Take GPS photos
Tap the **camera button** on the right of the map (or **New measurement › GPS photo**). Each photo is stamped
with a small map, the address, coordinates, date and time, and you can add a note. It shows as a pin on the map
where it was taken, and a copy goes to your phone's gallery.

### 5. Open, find and share files (KML and more)
- Go to **My files** (bottom of the screen). Every saved field is kept here, on your phone.
- The **open file** button at the top imports **KML**, **KMZ**, GeoJSON, GPX, zipped Shapefile, CSV and WKT, with a preview first.
  Tap **Open map PDF** in My files or under **New measurement** (a village map drawn with lines and its location inside) to type a plot number or tap a plot and see its area.
  Files sent to you on WhatsApp, email or Files open in FieldMate too.
- **Search** by name, note or tag. Use **Filter** (type, folders, tags, notes, dates, area and length), **Folders** and **Sort** at the top.
- **Press and hold** a file to select it (or several), then **share** it in 14 formats: KML, KMZ, GeoJSON, Shapefile, CSV,
  corner CSV, Excel, text report, GPX, DXF, PDF, image, WKT and map links. You can also move, tag, duplicate or delete.
- The **value** button at the top shows the estimated value of all your land together.

### 6. Settings
- **Language**: 18 languages.
- **Appearance**: same as phone, light or dark.
- **Area unit**: 48 units from around the world (acre, hectare, bigha, katha, guntha, kanal, marla, ropani and more), with search.
  **Distance unit**: metres, feet, and more. **Bigha size**: pick your region's bigha or type your own.
- **Land value**: your local price per unit and currency, used for field values.
- **Tools**: the **area converter**, **Back up everything** (all fields, folders, placemarks and photos in one file, for safe keeping or a new phone) and **Restore from backup**.
- **Placemarks**: number corners automatically when you save.
- **Help**: the app tour and the measuring lesson. **About**: what's new and the privacy policy.

## Getting the app

- **Stable version**: download `FieldMate-<version>.apk` from the [latest release](../../releases/latest) on your phone
  and open it to install (allow "install unknown apps" when Android asks). The same release has the signed
  `.aab` bundle for the Play Store.
- **Test build**: every change is also built by GitHub Actions as `FieldMate.apk` in the
  [latest build](../../releases/tag/latest-build) pre-release.

## Building yourself

Install Android Studio, open this folder, and press Run. Or from a terminal:

```
./gradlew assembleDebug
```

Tech: Kotlin, Jetpack Compose, Room, Google Maps SDK, JTS (geometry).

## Project layout

- `app/src/main/java/com/fieldmate/app/data` – database (Room) and settings
- `.../geo` – area, distance, units and UTM maths
- `.../formats` – every import and export format
- `.../ui` – screens (map, library, import, settings)
- `docs/RELEASING.md` – how to version, build and publish
- `CHANGELOG.md` – what changed in each version
- `PRIVACY.md` – privacy policy for the Play Store

## Google Maps key

The map needs a Google Maps API key. It is never stored in the code:
- GitHub Actions reads it from the `MAPS_API_KEY` repository secret.
- On your own computer, add a line `MAPS_API_KEY=your-key` to `local.properties`.
