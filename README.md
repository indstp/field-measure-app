# FieldMate

An Android app to measure land on a map and manage the KML files you create.
Current version: see `appVersionName` in `app/build.gradle.kts` and [CHANGELOG.md](CHANGELOG.md).

## Features

- **Beautiful map**: opens on Google Hybrid at your location, 3D tilt and rotate, compass, scale bar, and search for places or coordinates.
- **Measure** area, perimeter and distance by tapping corners, walking the boundary with GPS, or typing coordinates. Drop single markers too.
- **Edit** with instant corner dragging, midpoint dots to add corners, side lengths, a coordinates list, move, duplicate, merge, split and trim tools.
- **Coordinates** of any corner or any spot on the map, in decimal, degrees-minutes-seconds and UTM.
- **Placemarks**: number every corner or drop named placemarks anywhere, and export them with the field.
- **Photos, land value and backup**: attach photos to fields, see an estimated value at your local price, and back up or restore everything in one file.
- **Units**: 48 area units from around the world (acres, hectares, bigha, katha, guntha, kanal, marla, ropani, mu, rai, dunam, feddan, manzana, alqueire and more) with a searchable picker.
- **My files**: folders, tags, colours, notes, search, sort and filters (type, folders, tags, notes, dates, area and length ranges); bulk share, move, tag, duplicate and delete.
- **Unlimited sharing in 14 formats**: KML, KMZ, GeoJSON, Shapefile, CSV, corner CSV, Excel, text report, GPX, DXF, PDF, image, WKT and map links.
- **Import with preview** from KML, KMZ, GeoJSON, GPX, zipped Shapefiles, CSV and WKT.
- Google Maps with Satellite, Hybrid, Normal and Terrain views. Everything is stored on the phone.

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

The key is restricted to Android apps with package `com.fieldmate.app`. Add each signing key's SHA-1 to it in Google Cloud, or the map stays blank:
- Test builds (the `latest-build` APK), signed with `app/debug.keystore`: `63:45:19:98:4E:3B:C0:1B:2B:31:8E:72:B7:E8:45:6E:2E:61:0B:6A`
- Play upload key: `27:0E:1B:C7:9B:0D:D6:7F:90:B9:E8:4C:17:E8:09:56:8E:AD:49:D6`
- Play app signing key: copy it from Play Console → Setup → App integrity.
