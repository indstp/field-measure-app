# Changelog

All notable changes to FieldMate are listed here. Newest first.
Versions follow MAJOR.MINOR.PATCH. Every release bumps `appVersionCode` and `appVersionName` in `app/build.gradle.kts`.

## 0.4.0 — 2026-12-15
### Added
- 48 area units from around the world (South Asia, East & Southeast Asia, Middle East & Africa, Europe, Americas) with a searchable picker, plus yards, chains and nautical miles for distance. New installs start in acres or hectares depending on the phone's country.
- "Number corners automatically" setting: saving a field puts placemarks 1, 2, 3… on its corners.
- "Number all corners" in the field's More menu.
- Export or save with a numbered placemark on every corner, from the share dialog or the field's Coordinates list.
- Tagline "Your field companion" on the welcome screen. The launcher name is now "FieldMate Area Measure".
### Fixed
- My files sometimes stayed on the map after opening a field from it.
### Changed
- Bigha size settings only show when Bigha is the chosen unit.

## 0.3.0 — 2026-12-15
### Added
- Splash screen, new logo (with themed icon support) and brand colours.
- Version number, "What's new" and privacy policy in Settings.
- Filters for My files: type, folders, tags, notes, date range, area range and length range.
- Check the coordinates of any corner or any spot on the map (decimal, degrees-minutes-seconds and UTM), copy or share them.
- Placemarks: number every corner automatically or drop placemarks anywhere, rename them, and export them with the field in every format.
- Editing tools: coordinates list (edit, reorder, delete, add), move the whole shape, duplicate, merge with another field, split with a line, and trim overlaps with other fields.
- Signed release (AAB) build for the Play Store when the upload key is configured.

## 0.2.1 — 2026-12-15
### Added
- Share or save in 14 formats: KML, KMZ, GeoJSON, Esri Shapefile, CSV, corner-points CSV, Excel, text report, GPX, DXF (UTM), PDF report, PNG image, WKT and a message with Google Maps links. One file for all or one file per field.
- Import preview for KML, KMZ, GeoJSON, GPX, zipped Shapefiles (WGS84 or UTM), CSV and WKT: thumbnails, checkboxes, search, filters, rename and already-saved detection, then choose a folder and tags.

## 0.2.0 — 2026-12-15
### Changed
- Map switched to Google Maps (Satellite, Hybrid, Normal, Terrain).
- Corners drag instantly, midpoint dots add corners, side lengths shown, move handle for precise placing.
### Added
- Saved fields drawn on the map with names and areas; tap to view, edit or share.
- Create menu: Field, Distance, Marker or Import; start by tapping, walking with GPS or typing coordinates.

## 0.1.0 — 2026-12-14
### Added
- First version: measure area, perimeter and distance; save with folders, tags, colours and notes; KML/KMZ sharing without limits; KML/KMZ import.
