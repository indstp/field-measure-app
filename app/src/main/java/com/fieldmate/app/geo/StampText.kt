package com.fieldmate.app.geo

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs

/** The texts written on a GPS camera photo, kept free of Android so they can be tested. */
object StampText {
    /** "Lat 29.606598° Long 79.663998°" */
    fun latLong(lat: Double, lng: Double): String =
        String.format(Locale.US, "Lat %.6f° Long %.6f°", lat, lng)

    /** "GMT +05:30" for the given zone at the given moment (summer time included). */
    fun gmtOffset(time: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val minutes = zone.getOffset(time) / 60_000
        val sign = if (minutes < 0) "-" else "+"
        val m = abs(minutes)
        return String.format(Locale.US, "GMT %s%02d:%02d", sign, m / 60, m % 60)
    }

    /** "Thursday, 17/12/2026 04:36 PM GMT +05:30" */
    fun dateTime(time: Long, zone: TimeZone = TimeZone.getDefault(), locale: Locale = Locale.getDefault()): String {
        val f = SimpleDateFormat("EEEE, dd/MM/yyyy hh:mm a", locale).apply { timeZone = zone }
        return f.format(Date(time)) + " " + gmtOffset(time, zone)
    }

    /** The country's flag as an emoji, from its two letter code ("IN" gives 🇮🇳). Empty when unknown. */
    fun flag(countryCode: String?): String {
        val code = countryCode?.trim()?.uppercase(Locale.US) ?: return ""
        if (code.length != 2 || !code.all { it in 'A'..'Z' }) return ""
        return code.map { String(Character.toChars(0x1F1E6 + (it - 'A'))) }.joinToString("")
    }

    /** "Almora, Uttarakhand, India" from the parts the phone's address lookup gives, skipping blanks and repeats. */
    fun placeTitle(vararg parts: String?): String =
        parts.mapNotNull { it?.trim()?.takeIf { s -> s.isNotEmpty() } }
            .distinctBy { it.lowercase(Locale.ROOT) }
            .joinToString(", ")
}
