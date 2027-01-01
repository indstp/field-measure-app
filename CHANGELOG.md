# Changelog

All notable changes to FieldMate are listed here. Newest first.
Versions follow MAJOR.MINOR.PATCH. Every release bumps `appVersionCode` and `appVersionName` in `app/build.gradle.kts`.

## 0.10.0 — 2027-01-01
### Added
- Ready-made shapes, free for everyone: rectangle, square, circle, ellipse, sector, polygon, star and arrow. Type the size in metres, feet or yards, place the shape on the map, turn it, and save it like any field. Find them under New measurement › Field › Ready-made shape, or with the Shapes button while measuring.
- Plots: type the size of one plot, how many side by side, how many rows and the road between them, and save up to 100 plots at once in their own folder.
- Text: put words on the map. They are saved as a marker with that name.
- Draw with a finger: trace the edge of a field or a path in one go.
- The eye button while measuring hides your other saved fields until you finish.

## 0.9.0 — 2026-12-31
### Added
- Scan coordinates from a photo: take or pick a photo of a paper with printed latitude and longitude, check the numbers beside the photo, and add them as corners. Find it under New measurement › Scan from a photo. It works offline, and the photo never leaves the phone.
- Lines show their direction in degrees from north, on the map and at the top while measuring. Coordinates on a saved field or line lists the length and direction of every side.
- Suggest a feature, in Settings, opens an email to the developer.
- The guided tour has a clear Skip for now button, and says where to open the tour again.
### Changed
- My files no longer has the big ad card in the list; only the small banner at the bottom stays.
- The app is just FieldMate, with every feature free for everyone. The only thing to pay for, if you want, is no ads; that screen now shows how much paying yearly saves.

## 0.8.4 — 2026-12-30
### Fixed
- Corners can be tapped close together without zooming in first. A tap beside a corner, or on the red handle, now adds a corner exactly where you tapped; before, it was ignored or put a hidden second corner on top of the last one.
- Just missing the small dot in the middle of a side now uses that dot, ready to drag, instead of adding a corner at the end that folds the field over itself. A tap just outside a side goes into that side too.
- Shorter sides show their middle dot too.
- While measuring, tapping a saved field's name adds the corner where you tapped, not at the middle of the name.
### Added
- Touch sensitivity: the hand button at the top while measuring sets how close to a corner a tap may add a new one: High, Normal or Low. FieldMate remembers it, and it is also in Settings.
- When a tap lands right on an existing corner, the top panel says to zoom in to add a new corner that close.

## 0.8.3 — 2026-12-23
### Changed
- My files shows one small banner at the bottom, above the tabs (hidden while selecting files). It goes away if you pay to remove ads.

## 0.8.2 — 2026-12-28
### Fixed
- The ad at the bottom of Settings now fits inside the screen's margins; its right edge was cut off.
- My files: when the ad card does not load, the app asks for it again a few times instead of leaving it out until you come back to the screen.

## 0.8.1 — 2026-12-27
### Changed
- Builds for Google Play testing tracks can now show only Google's test ads, so testers never see or tap real ads. The production release keeps FieldMate's own ads exactly as before.

## 0.8.0 — 2026-12-23
### Added
- Open a village map PDF and get the area of any plot: type its number, or tap it on the map. Each plot shows its area in your unit plus square metres, cents (decimals), acres and square feet, and its perimeter. If the map holds two sets of plots, such as red and blue lines, both answers show and you can pick one set. Save puts the plot in My files at its real place on the map. Open the PDF with New measurement › Open map PDF, or the Open map PDF button in My files, or share it to FieldMate from WhatsApp or Files.
- Works with map PDFs that are drawn with lines and carry their map location, as ArcGIS makes them. Scanned pictures and PDFs without a location get a clear message instead. Areas are measured from the drawing; the official land record may differ.

## 0.7.3 — 2026-12-23
### Fixed
- The ad card in My files shows the ad's picture or video the way AdMob requires.

## 0.7.2 — 2026-12-22
### Fixed
- Ads now show in the Google Play build: it is built with FieldMate's own AdMob app and ad units.

## 0.7.1 — 2026-12-18
### Changed
- Paying to remove ads is now monthly or yearly only; the one-time lifetime option is gone.

## 0.7.0 — 2026-12-18
### Added
- A few quiet ads (Google AdMob): one card in My files once you have 5 or more fields, one banner at the bottom of Settings, and a full-screen ad after saving a field at most once every 15 minutes and twice a day (never in your first 3 days or first 5 saves). No ads on the map while measuring or walking, in the GPS camera, import, sharing, the tour or when the app opens. Every tool stays free.
- You can pay to remove all ads: monthly, yearly or once for life, through Google Play. Settings › Remove ads, or the Remove ads link under an ad. Restore purchase brings it back on a new phone.
- Google's consent form where the law needs it, and Settings › Ad privacy choices to change it.

## 0.6.1 — 2026-12-18
### Fixed
- Map was blank in the Google Play build: the app now uses the Maps key from the Cloud project that allows the Play package name `com.himoralabs.fieldmate`.

## 0.6.0 — 2026-12-17
### Added
- GPS camera with a live viewfinder: the stamp is shown over the camera view while you frame the shot, with flash, front/back camera, pinch to zoom and tap to focus. Take photos stamped with a small map, the place name and address, latitude and longitude, and the date and time with time zone, plus an optional note. The GPS position, time and address are also written inside the photo file (EXIF), so other apps can read them. Open it from the camera button on the map or Create new › GPS photo.
- A copy of each GPS photo goes to the phone's gallery in Pictures › FieldMate (Android 10 and newer).
- My GPS photos: see all of them, share, delete, or jump to where each one was taken. They show as round photo pins on the map (can be turned off), and tapping a pin opens the photo.
- Backups include GPS photos.
- Guided tour: a friendly guide walks you through the app step by step, lighting up the real buttons as it explains them: search, measuring a field, the GPS camera, map buttons, My files, opening and sharing KML files, and Settings. It opens by itself only once, for new users after the first screens (never again after that, even if closed early), and any time from the new ? button next to the search bar or Settings › Guided tour. Translated into all 18 languages and fits every screen size, in portrait and landscape.
- Practice field: from the ? button, Settings › Help or the tour's Try it now, a sample 9-corner field with a bent side is drawn on the map as a dashed outline with numbered dots, and the lesson walks you through tracing it: tap the dots in order, read the area, drag a side's middle dot onto the orange cross to bend it, move a corner, undo, then save or throw it away.
- While the practice field is on screen, the map stays on it: flying to your location when the app opens, and other automatic moves, wait until the lesson ends.
- Measuring lesson: a hands-on walkthrough on the real map. A small card tells you what to do while you tap corners, read the area, drag a corner, undo or delete, and save. It starts by itself the first time you measure a field by tapping, and any time from the ? button, Settings › Help or the tour's Try it now button.
- After an update, a What's new note shows once with the version's changes and a Show me around button that starts the guided tour.
- The GPS camera works on every phone: it fits small screens and phones with on-screen buttons, offers to turn location on when it is off, asks for precise location when only approximate is allowed, and on Android 8 and 9 asks once for storage so gallery copies are saved there too.


### Added
- 18 languages, chosen in Settings or on the first screen: English, Hindi, Punjabi, Marathi, Gujarati, Bengali, Odia, Telugu, Tamil, Kannada, Urdu (right to left), Nepali, Spanish, Portuguese, French, Indonesian, Vietnamese and Swahili. The app follows the phone's language when it has it.
- First-run tutorial: three short screens on measuring, refining and sharing, with a language choice.
- Walk to measure: a GPS panel with live accuracy (Excellent, Good, Fair, Weak), pause and resume, and a Corners only mode where you press Add corner at each corner. Weak fixes are never added.
- Field details: survey / khasra / parcel number, owner, crop and notes, shown on the field card and added to PDF reports, KML, GeoJSON and spreadsheet exports, and backups.
- Appearance: choose Same as phone, Light or Dark.
- Crash notes: if the app ever closes unexpectedly, the next start offers to share a short technical note (nothing is sent automatically).
- A one-time Play Store rating prompt after a few fields have been saved.
- Map type picker shows a picture of each type (Normal, Satellite, Terrain, Hybrid) with its icon: a live preview of the place you are looking at, with a drawn preview while offline.
- Search suggests places as you type: your own fields and placemarks first, then towns, villages and addresses near where the map is looking, then the rest of the world. Recent searches show when the box is empty. It all uses the phone's built-in search, so it costs nothing however many people use it.
- The app opens on the Hybrid map (satellite with roads and place names) and flies to your location, shown with the blue dot.
- 3D view: tilt and rotate the map with two fingers, or tap the 3D button. A compass appears when the map is turned; tap it to go back to north-up.
- Search bar on the map: find a village, town or address, or type coordinates, and fly there with a pin.
- Scale bar that follows the zoom (metric or imperial to match your distance unit).
- New floating map controls grouped in white rounded panels, and 3D buildings where Google has them.
- Field photos: add pictures from the gallery or camera to any field, view them full screen, share or delete. They go into KMZ and PDF exports.
- New animated welcome screen: a field boundary is traced with its corners, the pin drops in, then "FieldMate" and "Your field companion" rise in. It stays about a second longer (tap to skip).
- Magnifier: while you drag a corner, a zoomed map with a crosshair appears on the side away from your finger, with the live coordinates and how far the corner has moved. Roads and place names from the Hybrid map help you line it up.
- Land value history: record what you paid, market prices, government (circle) rates, offers or a sale for each field, by date, as a price per unit or a total. The Value screen shows the current value, the change and the growth per year, with a line chart over time and a bar chart of each change.
- My land value (chart button in My files): total value of all your fields, how it changed over time, and each field's share.
- The field card shows when the field was created and the nearest town. Exports (KML/KMZ) now carry created and updated dates, and backups include value history.
- Land value: the currency starts as your phone's region's currency, and you can pick any world currency from a searchable list. Numbers are grouped the local way.
- Land value: when the phone is online, FieldMate downloads today's exchange rates (free, once or twice a day) and converts prices saved in another currency into the one you chose. The last rates are kept for offline use, and the value screen shows their date. Rates by ExchangeRate-API.
- Land value: set a price per unit (any of the 48 units, any currency) to see an estimated value on each field and in PDF reports.
- Area converter: convert any amount between all 48 units, from Settings or a field's menu. The field card also shows the area in other common units.
- Back up everything (fields, folders, placemarks, photos) to one file and restore it on any phone.
- Targets Android 16 (API 36), as Google Play requires for new apps. Store icon and feature graphic in `docs/store`.
- Placemarks panel: "All corners" numbers every corner, then each tap on the map adds the next number. Undo, Clear all (with a check), a list you can show or hide, tap a list item to fly to it, Save to finish, and the phone's Back button leaves the panel. Map buttons move to the top so they don't cover it.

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
