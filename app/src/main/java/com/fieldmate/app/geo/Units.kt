package com.fieldmate.app.geo

import java.util.Locale

enum class AreaUnit(val label: String, val short: String) {
    SQ_M("Square metres", "m²"),
    SQ_FT("Square feet", "sq ft"),
    ACRE("Acres", "ac"),
    HECTARE("Hectares", "ha"),
    BIGHA("Bigha", "bigha"),
    SQ_KM("Square kilometres", "km²");
}

enum class DistanceUnit(val label: String, val short: String, val metres: Double) {
    METRE("Metres", "m", 1.0),
    KILOMETRE("Kilometres", "km", 1000.0),
    FOOT("Feet", "ft", 0.3048),
    MILE("Miles", "mi", 1609.344);
}

/** Common bigha sizes in India and Nepal (they differ by region). */
enum class BighaPreset(val label: String, val sqFt: Double) {
    UP_PUNJAB_HARYANA("Uttar Pradesh / Punjab / Haryana (27,000 sq ft)", 27000.0),
    RAJASTHAN_PUCCA("Rajasthan pucca (27,225 sq ft)", 27225.0),
    BIHAR_JHARKHAND("Bihar / Jharkhand (27,220 sq ft)", 27220.0),
    GUJARAT("Gujarat (17,424 sq ft)", 17424.0),
    BENGAL_ASSAM_TRIPURA("West Bengal / Assam / Tripura (14,400 sq ft)", 14400.0),
    MADHYA_PRADESH("Madhya Pradesh (12,000 sq ft)", 12000.0),
    HIMACHAL("Himachal Pradesh (8,712 sq ft)", 8712.0),
    UTTARAKHAND("Uttarakhand (6,804 sq ft)", 6804.0),
    NEPAL_TERAI("Nepal Terai (72,900 sq ft)", 72900.0);
}

object Units {
    private const val SQ_FT_IN_SQ_M = 10.763910417

    fun convertArea(sqM: Double, unit: AreaUnit, bighaSqFt: Double): Double = when (unit) {
        AreaUnit.SQ_M -> sqM
        AreaUnit.SQ_FT -> sqM * SQ_FT_IN_SQ_M
        AreaUnit.ACRE -> sqM / 4046.8564224
        AreaUnit.HECTARE -> sqM / 10000.0
        AreaUnit.BIGHA -> sqM * SQ_FT_IN_SQ_M / bighaSqFt
        AreaUnit.SQ_KM -> sqM / 1_000_000.0
    }

    fun formatArea(sqM: Double, unit: AreaUnit, bighaSqFt: Double): String {
        val v = convertArea(sqM, unit, bighaSqFt)
        return "${number(v)} ${unit.short}"
    }

    fun formatDistance(m: Double, unit: DistanceUnit): String =
        "${number(m / unit.metres)} ${unit.short}"

    private fun number(v: Double): String = when {
        v >= 1000 -> String.format(Locale.US, "%,.0f", v)
        v >= 10 -> String.format(Locale.US, "%,.1f", v)
        else -> String.format(Locale.US, "%.3f", v)
    }
}
