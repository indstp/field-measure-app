package com.fieldmate.app

import com.fieldmate.app.billing.YearSaving
import com.fieldmate.app.geo.CoordFormat
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class HeadingAndSavingTest {
    @Test fun headingsAreClockwiseFromNorth() {
        val o = LatLng(29.6, 79.6)
        assertEquals(0.0, Geo.bearing(o, LatLng(29.601, 79.6)), 0.01)
        assertEquals(90.0, Geo.bearing(o, LatLng(29.6, 79.601)), 0.01)
        assertEquals(180.0, Geo.bearing(o, LatLng(29.599, 79.6)), 0.01)
        assertEquals(270.0, Geo.bearing(o, LatLng(29.6, 79.599)), 0.01)
        // London to Paris, a well-known example.
        assertEquals(148.1, Geo.bearing(LatLng(51.5074, -0.1278), LatLng(48.8566, 2.3522)), 0.2)
    }

    @Test fun headingText() {
        assertEquals("45.3° NE", CoordFormat.heading(45.3))
        assertEquals("0.0° N", CoordFormat.heading(359.97))
        assertEquals("350.0° N", CoordFormat.heading(350.0))
        assertEquals("270.0° W", CoordFormat.heading(270.0))
    }

    @Test fun yearlySaving() {
        val s = YearSaving.of(49_000_000, 299_000_000, "INR", Locale("en", "IN"))!!
        assertEquals(49, s.percent)
        assertEquals("₹588", s.twelveMonths)
        assertEquals("₹25", s.perMonth)
        val usd = YearSaving.of(990_000, 5_990_000, "USD", Locale.US)!!
        assertEquals(listOf("49", "$11.88", "$0.50"), listOf("${usd.percent}", usd.twelveMonths, usd.perMonth))
        assertNull(YearSaving.of(49_000_000, 588_000_000, "INR", Locale.US))
        assertNull(YearSaving.of(0, 299_000_000, "INR", Locale.US))
    }
}
