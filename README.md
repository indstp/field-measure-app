# FieldMate

An Android app to measure land on a map and manage the KML files you create.
Current version: see `appVersionName` in `app/build.gradle.kts` and [CHANGELOG.md](CHANGELOG.md).

## Features

- **Beautiful map**: opens on Google Hybrid at your location, 3D tilt and rotate, compass, scale bar, and search for places or coordinates.
- **Guided tour**: a step-by-step guide inside the app that lights up each button and explains it. Open it any time from the **?** button on the map or Settings.
- **Measure** area, perimeter and distance by tapping corners, walking the boundary with GPS, or typing coordinates. Drop single markers too.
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

New to the app? Tap the round **?** button next to the search bar on the map (or **Settings › Guided tour**).
A friendly guide lights up each button and explains it, one step at a time, in your language.
You can open it as often as you like. The same steps are written below.

### 1. Find your land
Tap the **search bar** at the top of the map and type a village, town, address or coordinates
(for example `28.61, 77.20`). The map flies there. The buttons on the right change the map type
(satellite, normal, terrain), tilt the map in **3D**, and jump to **where you are standing**.

### 2. Measure a field
1. Tap **New measurement** at the bottom of the map and choose **Field** (or **Distance** for a line, **Marker** for one spot).
2. Choose how:
   - **Tap on the map**: tap each corner of your land. Drag a corner to move it; tap a small dot between corners to add one.
   - **Walk with GPS**: walk around the boundary with your phone. Use **Corners only** to add a corner only when you press **Add corner**.
   - **Enter coordinates**: type latitude and longitude for each corner.
3. The **area** and **perimeter** show at once, in your unit. Tap **Save** and give the field a name.

### 3. Take GPS photos
Tap the **camera button** on the right of the map (or **New measurement › GPS photo**). Each photo is stamped
with a small map, the address, coordinates, date and time. It shows as a pin on the map where it was taken,
and a copy goes to your phone's gallery.

### 4. Open and manage KML files
- Go to **My files** (bottom of the screen). Every saved field is kept here, on your phone.
- Tap a field to open it on the map: see its area, add photos, owner and survey number, and its land value.
- Tap the **open file** button at the top to import **KML** or **KMZ** files (also GeoJSON, GPX, Shapefile, CSV).
  Files sent to you on WhatsApp, email or Files open in FieldMate too.
- Search by name, note or tag. **Press and hold** a file to select it, then **share** it as KML, KMZ, PDF, Excel and more,
  or move it to a folder.

### 5. Settings
Choose your **language**, **area unit** (acre, hectare, bigha, kanal, guntha and many more), local **land price**,
and light or dark look. **Back up everything** keeps all your fields and photos in one file for a new phone.

## Getting the app

Every change to `main` is built by GitHub Actions. Download `FieldMate.apk` from the
[latest build release](../../releases/tag/latest-build) on your phone and open it to install
(allow "install unknown apps" when Android asks).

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
