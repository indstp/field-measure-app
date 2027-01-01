package com.fieldmate.app.geo

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor

/** Ways of writing a position, as used by Google Earth, GPS units and surveyors. */
object CoordFormat {
    fun decimal(p: LatLng): String = String.format(Locale.US, "%.7f, %.7f", p.lat, p.lng)

    private fun dms(v: Double, pos: Char, neg: Char): String {
        val a = abs(v)
        var d = floor(a).toInt()
        var m = floor((a - d) * 60).toInt()
        var s = ((a - d) * 60 - m) * 60
        if (s >= 59.995) { s = 0.0; m += 1 }
        if (m >= 60) { m = 0; d += 1 }
        return String.format(Locale.US, "%d°%02d'%05.2f\"%c", d, m, s, if (v >= 0) pos else neg)
    }

    /** For example 29°13'19.30"N 77°15'25.78"E */
    fun dms(p: LatLng): String = dms(p.lat, 'N', 'S') + " " + dms(p.lng, 'E', 'W')

    private const val BANDS = "CDEFGHJKLMNPQRSTUVWX"

    /** For example 43R 712345 E 3234567 N */
    fun utm(p: LatLng): String {
        val u = Utm.toUtm(p)
        val band = BANDS[((p.lat + 80) / 8).toInt().coerceIn(0, BANDS.length - 1)]
        return String.format(Locale.US, "%d%c %.0f E %.0f N", u.zone, band, u.easting, u.northing)
    }

    private val COMPASS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

    /** A direction for reading, for example 45.3° */
    fun degrees(bearing: Double): String = String.format(Locale.US, "%.1f°", bearing).let { if (it == "360.0°") "0.0°" else it }

    /** A direction with its compass point, for example 45.3° NE */
    fun heading(bearing: Double): String = degrees(bearing) + " " + COMPASS[Math.round(bearing / 45).toInt() % 8]

    fun mapsLink(p: LatLng): String = String.format(Locale.US, "https://maps.google.com/?q=%.7f,%.7f", p.lat, p.lng)

    fun all(p: LatLng): String = "${decimal(p)}\n${dms(p)}\nUTM ${utm(p)}\n${mapsLink(p)}"
}
