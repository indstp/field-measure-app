package com.fieldmate.app

import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.scan.CoordScan
import com.fieldmate.app.scan.ScanPoint
import com.fieldmate.app.scan.ScanText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordScanTest {
    private fun check(rows: List<String>, vararg expected: Pair<Double?, Double?>) {
        val got = CoordScan.parse(rows)
        assertEquals("$got", expected.size, got.size)
        expected.forEachIndexed { i, (lat, lng) ->
            fun same(a: Double?, b: Double?) = if (a == null || b == null) a == b else Math.abs(a - b) < 1e-6
            assertTrue("row $i: ${got[i]}", same(lat, got[i].lat) && same(lng, got[i].lng))
        }
    }

    @Test fun tableWithSerialNumbersAndOtherColumns() = check(
        listOf(
            "Demand No. 1234 dated 12-05-2026", "Point  Latitude  Longitude  Distance (m)",
            "1  29.607312  79.664312  45.20", "2.  29.607500  79.664800  12.345", "3 29.607100, 79.664900", "Area 0.405 ha",
        ),
        29.607312 to 79.664312, 29.6075 to 79.6648, 29.6071 to 79.6649,
    )

    @Test fun headingWithLongitudeFirst() =
        check(listOf("Sr  Longitude  Latitude", "1 79.664312 29.607312"), 29.607312 to 79.664312)

    @Test fun degreesMinutesSeconds() = check(
        listOf(
            "A 29°36'26.3\"N 79°39'51.5\"E", "B 29º36’26.3” 79º39’51.5”", "C 29036'26.3\" N 79039'51.5\" E",
            "D 29-36-26.30 N 79-39-51.50 E", "E 29o36'26.3'' 79o39'51.5''", "F 29°36.438' N 79°39.858' E",
        ),
        *Array(5) { 29 + 36 / 60.0 + 26.3 / 3600 to 79 + 39 / 60.0 + 51.5 / 3600 },
        29 + 36.438 / 60 to 79 + 39.858 / 60,
    )

    @Test fun lettersBeforeAfterAndSouthWest() {
        check(listOf("N 29.6073 E 79.6643 45.20", "S 12.5000 W 45.2500"), 29.6073 to 79.6643, -12.5 to -45.25)
        check(listOf("29.6073° N, 79.6643° E", "-12.5000 -45.2500"), 29.6073 to 79.6643, -12.5 to -45.25)
    }

    /** With the latitude unreadable, its N must not go to the longitude, nor E to the length beside it. */
    @Test fun lettersStayWithTheirOwnNumber() = check(
        listOf("A 29°36'26.32\"N 79°39'51.52\"E 45.20", "B 29?36?27.06N 79°39'53.41\"E 55.71"),
        29 + 36 / 60.0 + 26.32 / 3600 to 79 + 39 / 60.0 + 51.52 / 3600, null to 79 + 39 / 60.0 + 53.41 / 3600,
    )

    @Test fun missedLastDigitsAreFlagged() = assertEquals(
        setOf(1), CoordScan.shorter(listOf("29.607312" to "79.664312", "29.6073" to "79.664835", "29.60710" to "79.664970", "" to "79.664421")),
    )

    @Test fun cornerNamedEIsNotEast() {
        val want = arrayOf<Pair<Double?, Double?>>(29.6073 to 79.6643, 29.6075 to 79.6648)
        check(listOf("D 29.6073 79.6643", "E 29.6075 79.6648"), *want)
        check(listOf("D 29.6073 N 79.6643 E 45.20", "E 29.6075 N 79.6648 E 55.71"), *want)
        check(listOf("D N 29.6073 E 79.6643", "E N 29.6075 E 79.6648"), *want)
    }

    @Test fun labelsOnSeparateLines() = check(
        listOf("Latitude: 29.6073", "Longitude: 79.6643", "Lat", "29.6080", "Long", "79.6650"),
        29.6073 to 79.6643, 29.608 to 79.665,
    )

    /** A number the camera missed leaves a gap; it must not pull in a number of the next corner. */
    @Test fun missingNumberLeavesAGap() {
        check(listOf("1 29.6073 79.6643", "2 29.6075", "3 29.6071 79.6649"), 29.6073 to 79.6643, 29.6075 to null, 29.6071 to 79.6649)
        check(listOf("29.6073 N 79.6643 E", "79.6648 E", "29.6071 N 79.6649 E"), 29.6073 to 79.6643, null to 79.6648, 29.6071 to 79.6649)
    }

    @Test fun repairsCommonReadingMistakes() = check(
        listOf("29.6O7312 79.6643l2", "29,607312 79,664312", "1. 29.607312 79. 664312", "29.607312-79.664312"),
        *Array(4) { 29.607312 to 79.664312 },
    )

    @Test fun samePointInTwoFormatsIsOnePoint() =
        check(listOf("1 29.607306 79.664306 29°36'26.3\" 79°39'51.5\""), 29.607306 to 79.664306)

    /** Exactly what text recognition gave for sample papers on a phone emulator. */
    @Test fun realReadings() {
        val decimals = arrayOf<Pair<Double?, Double?>>(29.607312 to 79.664312, 29.607518 to 79.664835, 29.607106 to 79.664970)
        check(
            listOf(
                "LAND SURVEY REPORT", "Survey No. 51/2 Date 12-05-2026 Area 0.405 ha", "Corner  Latitude  Longitude  Side (m)",
                "29.6073 12  79.664312  45.20", "29.6075 18  79.664835  55.71", "3 3  29.607106  79.664970  47.65",
                "Total perimeter 230.07 m Phone 98765 432 10",
            ), *decimals,
        )
        fun dms(m: Int, s: Double, d: Int) = d + m / 60.0 + s / 3600
        check(
            listOf(
                "Corner Latitude  Longitude  Side (m)", "B  29°36 27.06\"N  79°39'53.41\"E  55.71",
                "C  29°3625.58\"N  79°39'53.89\"E  47.65", "D  29°36'25.03\"N  79°39'5 1.92\"E  55.83", "E  29°3625.52\"N  79°39'51.14\"E  25.68",
            ),
            dms(36, 27.06, 29) to dms(39, 53.41, 79), dms(36, 25.58, 29) to dms(39, 53.89, 79),
            dms(36, 25.03, 29) to dms(39, 51.92, 79), dms(36, 25.52, 29) to dms(39, 51.14, 79),
        )
    }

    /** A whole number in the next column is not part of the coordinate. */
    @Test fun nextColumnIsNotJoined() =
        check(listOf("29.6073 79.6643 45", "29.6075 79.6648 12"), 29.6073 to 79.6643, 29.6075 to 79.6648)

    @Test fun otherPapersGiveNothing() = check(listOf("Invoice 12-05-26", "Total 1,234.56", "Phone 98765 43210", "0.405 ha 12.50 m", "Late fee 20.00"))

    @Test fun rowsAreRebuiltFromATiltedPhoto() {
        // Two columns read as separate blocks, photo leaning 5 degrees.
        val a = Math.toRadians(5.0)
        fun at(t: String, x: Double, y: Double) =
            ScanText(t, x * Math.cos(a) - y * Math.sin(a), x * Math.sin(a) + y * Math.cos(a), 30.0, 5.0)
        val pieces = listOf(
            at("29.6073", 200.0, 100.0), at("29.6075", 200.0, 150.0), at("79.6643", 900.0, 101.0), at("79.6648", 900.0, 149.0),
        )
        assertEquals(listOf("29.6073  79.6643", "29.6075  79.6648"), CoordScan.rows(pieces))
        assertEquals(listOf(ScanPoint(29.6073, 79.6643, 4, 4), ScanPoint(29.6075, 79.6648, 4, 4)), CoordScan.parse(CoordScan.rows(pieces)))
    }

    @Test fun misreadDigitIsFlagged() {
        val p = listOf(LatLng(29.6073, 79.6643), LatLng(29.6075, 79.6648), LatLng(29.8071, 79.6649), LatLng(29.6070, 79.6645), null)
        assertEquals(setOf(2), CoordScan.farAway(p))
        assertEquals(emptySet<Int>(), CoordScan.farAway(p - p[2]))
    }
}
