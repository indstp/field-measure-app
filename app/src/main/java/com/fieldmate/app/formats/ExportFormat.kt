package com.fieldmate.app.formats

enum class ExportFormat(
    val label: String,
    val detail: String,
    val extension: String,
    val mime: String,
    /** Can make one file per shape instead of one file for all. */
    val canSplit: Boolean,
) {
    KML("KML", "Google Earth, Google My Maps and most map apps", "kml", "application/vnd.google-earth.kml+xml", true),
    KMZ("KMZ", "Compressed KML, smaller to send", "kmz", "application/vnd.google-earth.kmz", true),
    GEOJSON("GeoJSON", "QGIS, web maps and developers", "geojson", "application/geo+json", true),
    SHAPEFILE("Esri Shapefile (.shp, .shx, .dbf, .prj)", "ArcGIS and QGIS, sent as one ZIP", "zip", "application/zip", true),
    CSV("CSV (.csv)", "One row per field: area, perimeter and shape", "csv", "text/csv", false),
    CORNERS_CSV("Corner points CSV (.csv)", "One row per corner with latitude and longitude", "csv", "text/csv", false),
    EXCEL("Excel (.xlsx)", "Fields sheet and corner points sheet", "xlsx", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet", false),
    TXT("Text report (.txt)", "Areas in all units, side lengths and coordinates", "txt", "text/plain", true),
    GPX("GPX (.gpx)", "GPS devices, Garmin and navigation apps", "gpx", "application/gpx+xml", true),
    DXF("DXF (.dxf)", "AutoCAD and CAD software, in UTM metres", "dxf", "application/dxf", true),
    PDF("PDF report", "Printable drawing with side lengths and coordinates", "pdf", "application/pdf", true),
    IMAGE("Image (.png)", "A picture of each field with its measurements", "png", "image/png", false),
    WKT("WKT (.wkt)", "Well-known text, for databases and GIS", "wkt", "text/plain", false),
    LINK("Message with map links", "Name, area and a Google Maps link, for WhatsApp or SMS", "", "text/plain", false),
}
