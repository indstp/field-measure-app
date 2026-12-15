# FieldMate

An Android app to measure land on a map and manage the KML files you create.

## Features

- **Measure** area, perimeter and distance by tapping corners on the map, or by walking the boundary with GPS. Drop single points too.
- **Units**: acres, hectares, bigha (size set for your region), square feet, square metres, km².
- **My files**: folders, tags, colours, notes, search, sort, rename, duplicate, move and delete, one at a time or many at once.
- **Unlimited sharing**: pick any number of saved shapes and share them as one KML, separate KML files, or one KMZ. Save to the phone's storage too.
- **Import** KML/KMZ files (KML folders become app folders), including files opened or shared from WhatsApp, Gmail or a file manager.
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

Tech: Kotlin, Jetpack Compose, Room, osmdroid (OpenStreetMap).

## Google Maps key

The map needs a Google Maps API key. It is never stored in the code:
- GitHub Actions reads it from the `MAPS_API_KEY` repository secret.
- On your own computer, add a line `MAPS_API_KEY=your-key` to `local.properties`.
