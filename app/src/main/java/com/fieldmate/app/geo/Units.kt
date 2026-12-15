package com.fieldmate.app.geo

import java.util.Locale

/** Groups for the unit picker, so people anywhere can find their local unit. */
enum class UnitRegion(val label: String) {
    COMMON("Common"),
    SOUTH_ASIA("South Asia"),
    EAST_ASIA("East & Southeast Asia"),
    MIDDLE_EAST_AFRICA("Middle East & Africa"),
    EUROPE("Europe & Central Asia"),
    AMERICAS("Americas"),
}

private const val ONE_SQ_FT_IN_M2 = 0.09290304

/**
 * Area units. [sqM] is the size of one unit in square metres; null means the size comes from
 * the user's bigha setting. Enum names are stored in settings, so never rename one.
 */
enum class AreaUnit(val label: String, val short: String, val sqM: Double?, val region: UnitRegion) {
    SQ_M("Square metres", "m²", 1.0, UnitRegion.COMMON),
    SQ_FT("Square feet", "sq ft", ONE_SQ_FT_IN_M2, UnitRegion.COMMON),
    SQ_YD("Square yards (gaj)", "sq yd", 0.83612736, UnitRegion.COMMON),
    ARE("Ares", "a", 100.0, UnitRegion.COMMON),
    ACRE("Acres", "ac", 4046.8564224, UnitRegion.COMMON),
    HECTARE("Hectares", "ha", 10000.0, UnitRegion.COMMON),
    SQ_KM("Square kilometres", "km²", 1_000_000.0, UnitRegion.COMMON),
    SQ_MI("Square miles", "sq mi", 2_589_988.110336, UnitRegion.COMMON),

    BIGHA("Bigha (size set below)", "bigha", null, UnitRegion.SOUTH_ASIA),
    BISWA_UP("Biswa (1/20 of a 27,000 sq ft bigha)", "biswa", 1350 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    KATHA_BIHAR("Katha – Bihar / Jharkhand (1,361.25 sq ft)", "katha", 1361.25 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    KATHA_BENGAL("Katha – West Bengal / Bangladesh (720 sq ft)", "katha", 720 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    DHUR_BIHAR("Dhur – Bihar (68.06 sq ft)", "dhur", 68.0625 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    GUNTHA("Guntha (1,089 sq ft)", "guntha", 1089 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    CENT("Cent / decimal (435.6 sq ft)", "cent", 435.6 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    GROUND("Ground – Tamil Nadu (2,400 sq ft)", "ground", 2400 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    ANKANAM("Ankanam – Andhra / Telangana (72 sq ft)", "ankanam", 72 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    KANAL("Kanal – Punjab / Pakistan (5,445 sq ft)", "kanal", 5445 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    MARLA("Marla – Punjab / Pakistan (272.25 sq ft)", "marla", 272.25 * ONE_SQ_FT_IN_M2, UnitRegion.SOUTH_ASIA),
    MURABBA("Murabba / killa square (25 acres)", "murabba", 25 * 4046.8564224, UnitRegion.SOUTH_ASIA),
    ROPANI("Ropani – Nepal hills (5,476 sq ft)", "ropani", 508.737, UnitRegion.SOUTH_ASIA),
    AANA("Aana – Nepal hills (342.25 sq ft)", "aana", 31.796, UnitRegion.SOUTH_ASIA),
    KATTHA_NEPAL("Kattha – Nepal Terai (3,645 sq ft)", "kattha", 338.63, UnitRegion.SOUTH_ASIA),
    PERCH_LK("Perch – Sri Lanka (272.25 sq ft)", "perch", 25.2929, UnitRegion.SOUTH_ASIA),

    MU("Mu – China", "mu", 666.6667, UnitRegion.EAST_ASIA),
    RAI("Rai – Thailand", "rai", 1600.0, UnitRegion.EAST_ASIA),
    NGAN("Ngan – Thailand", "ngan", 400.0, UnitRegion.EAST_ASIA),
    TSUBO("Tsubo / pyeong – Japan, Korea", "tsubo", 3.305785, UnitRegion.EAST_ASIA),
    TAN("Tan – Japan", "tan", 991.7355, UnitRegion.EAST_ASIA),
    CHO("Chō – Japan", "chō", 9917.355, UnitRegion.EAST_ASIA),
    SAO("Sào – Vietnam (north)", "sào", 360.0, UnitRegion.EAST_ASIA),
    BAU("Bahu – Indonesia", "bahu", 7096.5, UnitRegion.EAST_ASIA),

    DUNAM("Dunam / dönüm (metric)", "dunam", 1000.0, UnitRegion.MIDDLE_EAST_AFRICA),
    FEDDAN("Feddan – Egypt, Sudan", "feddan", 4200.83, UnitRegion.MIDDLE_EAST_AFRICA),
    JERIB("Jerib – Afghanistan, Iran", "jerib", 2000.0, UnitRegion.MIDDLE_EAST_AFRICA),
    MORGEN_ZA("Morgen – South Africa", "morgen", 8565.3, UnitRegion.MIDDLE_EAST_AFRICA),

    STREMMA("Stremma – Greece", "stremma", 1000.0, UnitRegion.EUROPE),
    SOTKA("Sotka – Russia, Ukraine (100 m²)", "sotka", 100.0, UnitRegion.EUROPE),
    MORGEN_DE("Morgen – Germany (traditional)", "morgen", 2500.0, UnitRegion.EUROPE),
    ROOD("Rood – UK, Ireland", "rood", 1011.7141056, UnitRegion.EUROPE),
    PERCH("Perch / rod² – UK", "perch", 25.29285264, UnitRegion.EUROPE),

    ARPENT("Arpent – Quebec, Louisiana", "arpent", 3418.89, UnitRegion.AMERICAS),
    MANZANA("Manzana – Central America", "mz", 6987.0, UnitRegion.AMERICAS),
    CUERDA("Cuerda – Puerto Rico", "cuerda", 3930.39, UnitRegion.AMERICAS),
    TAREA("Tarea – Dominican Republic", "tarea", 628.86, UnitRegion.AMERICAS),
    ALQUEIRE_SP("Alqueire paulista – Brazil", "alq", 24200.0, UnitRegion.AMERICAS),
    ALQUEIRE_MG("Alqueire mineiro – Brazil", "alq", 48400.0, UnitRegion.AMERICAS),
    CABALLERIA("Caballería – Cuba", "cab", 134202.0, UnitRegion.AMERICAS);

    fun matches(query: String): Boolean =
        query.isBlank() || label.contains(query, ignoreCase = true) || short.contains(query, ignoreCase = true) ||
            region.label.contains(query, ignoreCase = true)
}

enum class DistanceUnit(val label: String, val short: String, val metres: Double) {
    METRE("Metres", "m", 1.0),
    KILOMETRE("Kilometres", "km", 1000.0),
    FOOT("Feet", "ft", 0.3048),
    YARD("Yards (gaj)", "yd", 0.9144),
    CHAIN("Chains (Gunter's)", "ch", 20.1168),
    MILE("Miles", "mi", 1609.344),
    NAUTICAL_MILE("Nautical miles", "nmi", 1852.0);
}

/** Common bigha sizes in India, Nepal and Bangladesh (they differ by region). */
enum class BighaPreset(val label: String, val sqFt: Double) {
    UP_PUNJAB_HARYANA("Uttar Pradesh / Punjab / Haryana (27,000 sq ft)", 27000.0),
    RAJASTHAN_PUCCA("Rajasthan pucca (27,225 sq ft)", 27225.0),
    BIHAR_JHARKHAND("Bihar / Jharkhand (27,220 sq ft)", 27220.0),
    GUJARAT("Gujarat (17,424 sq ft)", 17424.0),
    BENGAL_ASSAM_TRIPURA("West Bengal / Assam / Tripura / Bangladesh (14,400 sq ft)", 14400.0),
    MADHYA_PRADESH("Madhya Pradesh (12,000 sq ft)", 12000.0),
    HIMACHAL("Himachal Pradesh (8,712 sq ft)", 8712.0),
    UTTARAKHAND("Uttarakhand (6,804 sq ft)", 6804.0),
    NEPAL_TERAI("Nepal Terai (72,900 sq ft)", 72900.0);
}

object Units {
    private const val SQ_FT_IN_SQ_M = 10.763910417

    fun convertArea(sqM: Double, unit: AreaUnit, bighaSqFt: Double): Double =
        unit.sqM?.let { sqM / it } ?: (sqM * SQ_FT_IN_SQ_M / bighaSqFt)

    /** A sensible first unit for the phone's country: acres where people use them, hectares elsewhere. */
    fun defaultAreaUnit(country: String): AreaUnit =
        if (country.uppercase() in setOf("US", "GB", "IN", "PK", "BD", "NP", "LK", "CA", "AU", "NZ", "LR", "MM", "IE")) AreaUnit.ACRE
        else AreaUnit.HECTARE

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
