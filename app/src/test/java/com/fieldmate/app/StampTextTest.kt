package com.fieldmate.app

import com.fieldmate.app.geo.StampText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class StampTextTest {
    private val india = TimeZone.getTimeZone("Asia/Kolkata")
    // Thursday 17 December 2026, 16:36 in India (11:06 UTC).
    private val time = 1797505560000L

    @Test
    fun latLongHasSixDecimals() {
        assertEquals("Lat 29.606598° Long 79.663998°", StampText.latLong(29.606598, 79.663998))
        assertEquals("Lat -33.868800° Long -151.209300°", StampText.latLong(-33.8688, -151.2093))
    }

    @Test
    fun offsets() {
        assertEquals("GMT +05:30", StampText.gmtOffset(time, india))
        assertEquals("GMT -03:00", StampText.gmtOffset(time, TimeZone.getTimeZone("America/Sao_Paulo")))
        assertEquals("GMT +00:00", StampText.gmtOffset(time, TimeZone.getTimeZone("UTC")))
    }

    @Test
    fun dateLine() {
        assertEquals("Thursday, 17/12/2026 04:36 PM GMT +05:30", StampText.dateTime(time, india, Locale.US))
    }

    @Test
    fun flags() {
        assertEquals("\uD83C\uDDEE\uD83C\uDDF3", StampText.flag("in"))
        assertEquals("", StampText.flag(null))
        assertEquals("", StampText.flag("IND"))
    }

    @Test
    fun placeTitleSkipsBlanksAndRepeats() {
        assertEquals("Almora, Uttarakhand, India", StampText.placeTitle("Almora", null, "Almora", " ", "Uttarakhand", "India"))
    }
}
