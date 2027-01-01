package com.fieldmate.app

import com.fieldmate.app.ui.map.EditTouch
import com.fieldmate.app.ui.map.TapSensitivity
import com.fieldmate.app.ui.map.EditTouch.Grab
import com.fieldmate.app.ui.map.EditTouch.Spot
import com.fieldmate.app.ui.map.EditTouch.Tap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.hypot

class EditTouchTest {
    private val density = 2.5f
    private val touch = EditTouch(density)
    private fun at(x: Float, y: Float) = Spot(x * density, y * density)
    private fun tap(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?> = emptyList(), closed: Boolean = corners.size >= 3) =
        touch.tap(x * density, y * density, corners, middles, closed)
    private fun grab(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?> = emptyList(), handle: Spot? = null) =
        touch.grab(x * density, y * density, corners, middles, handle)

    private val corner = listOf(at(100f, 100f))
    private val handle = at(148f, 148f)

    @Test
    fun tapBesideACornerAddsANewOne() {
        assertEquals(Tap.Add, tap(116f, 100f, corner))
        assertEquals(Tap.Add, tap(100f, 80f, corner))
    }

    @Test
    fun tapOnTheHandleOrItsLineAddsACorner() {
        assertEquals(Tap.Add, tap(148f, 148f, corner))
        assertEquals(Tap.Add, tap(124f, 124f, corner))
    }

    @Test
    fun tapOnADotPicksTheNearestOne() {
        assertEquals(Tap.Pick(0), tap(108f, 100f, corner))
        assertEquals(Tap.Pick(1), tap(112f, 100f, listOf(at(100f, 100f), at(118f, 100f))))
    }

    @Test
    fun sensitivityDecidesHowNearATapAddsACorner() {
        fun at(level: TapSensitivity, dp: Float): Tap {
            touch.sensitivity = level
            return tap(100f + dp, 100f, corner)
        }
        assertEquals(Tap.Pick(0), at(TapSensitivity.HIGH, 6f))
        assertEquals(Tap.Add, at(TapSensitivity.HIGH, 11f))
        assertEquals(Tap.Pick(0), at(TapSensitivity.NORMAL, 11f))
        assertEquals(Tap.Add, at(TapSensitivity.NORMAL, 20f))
        assertEquals(Tap.Pick(0), at(TapSensitivity.LOW, 20f))
        assertEquals(Tap.Add, at(TapSensitivity.LOW, 30f))
    }

    @Test
    fun tapOnAMiddleDotInsertsThere() {
        val corners = listOf(at(0f, 0f), at(100f, 0f), at(100f, 100f))
        val middles = listOf(null, at(100f, 50f), at(50f, 50f))
        assertEquals(Tap.Insert(1, true), tap(104f, 50f, corners, middles))
        // A near miss still uses the dot.
        assertEquals(Tap.Insert(1, true), tap(114f, 50f, corners, middles))
        assertEquals(Tap.Add, tap(130f, 50f, corners, middles))
        assertEquals(Grab.Middle(1), grab(116f, 50f, corners, middles))
    }

    /** The middle dots as the map draws them. */
    private fun middles(c: List<Spot>): List<Spot?> = c.indices.map { i ->
        val a = c[i]; val b = c[(i + 1) % c.size]
        if (hypot(b.x - a.x, b.y - a.y) <= EditTouch.MIN_SIDE * density) null else Spot((a.x + b.x) / 2, (a.y + b.y) / 2)
    }

    /** Real cases from a phone: small triangles, and taps 11 and 17 dp right of the middle dot between corners 2 and 3. */
    @Test
    fun nearMissOnAMiddleDotUsesThatDot() {
        val first = listOf(at(134f, 398f), at(179f, 392f), at(149f, 432f))
        val second = listOf(at(119f, 355f), at(163f, 344f), at(134f, 413f))
        for (level in TapSensitivity.entries) {
            touch.sensitivity = level
            assertEquals("$level", Tap.Insert(1, true), tap(175f, 413f, first, middles(first)))
            assertEquals("$level", Tap.Insert(1, true), tap(164f, 385f, second, middles(second)))
        }
        assertEquals(Grab.Middle(1), grab(175f, 413f, first, middles(first)))
        assertEquals(Grab.Middle(1), grab(164f, 385f, second, middles(second)))
    }

    /** Near a sharp corner another side can pass closer to the finger than the side whose dot was missed. */
    @Test
    fun nearMissPrefersTheMiddleDotOverACloserSide() {
        val c = listOf(at(100f, 0f), at(300f, 50f), at(536f, 110f), at(300f, 400f), at(360f, 400f), at(300f, 480f))
        assertEquals(Tap.Insert(3, true), tap(330f, 383f, c, middles(c)))
    }

    @Test
    fun thirdCornerCanBeCloseToTheFirstSide() {
        val c = listOf(at(0f, 0f), at(100f, 0f))
        val middle = listOf(at(50f, 0f))
        assertEquals(Tap.Add, tap(50f, 14f, c, middle))
        assertEquals(Tap.Insert(0, true), tap(50f, 8f, c, middle))
    }

    @Test
    fun tapJustOutsideALongSideGoesIntoThatSide() {
        val c = listOf(at(0f, 0f), at(300f, 0f), at(300f, 300f), at(0f, 300f))
        assertEquals(Tap.Insert(1, false), tap(310f, 80f, c, middles(c)))
        assertEquals(Tap.Add, tap(400f, 80f, c, middles(c)))
        // Beside the closing side is the normal place for the next corner; nothing folds over.
        assertEquals(Tap.Add, tap(-10f, 80f, c, middles(c)))
    }

    @Test
    fun tracingAFieldInOrderAlwaysAddsAtTheEnd() {
        val east = listOf(-32f, -6f, 4f, 30f, 14f, 26f, -2f, -11f, -27f)
        val north = listOf(10f, 20f, 38f, 40f, 6f, -30f, -26f, -6f, -14f)
        val strip = listOf(at(0f, 0f), at(200f, 0f), at(200f, 24f), at(0f, 24f))
        for (level in TapSensitivity.entries) {
            touch.sensitivity = level
            for (dpPerMetre in listOf(3f, 4f, 6f)) {
                val field = east.indices.map { at(200f + east[it] * dpPerMetre, 300f - north[it] * dpPerMetre) }
                checkTrace(field, "$level at $dpPerMetre")
            }
            if (level != TapSensitivity.LOW) checkTrace(strip, "$level strip")
        }
    }

    private fun checkTrace(field: List<Spot>, name: String) {
        for (n in 3 until field.size) {
            val c = field.take(n)
            assertEquals("$name, corner ${n + 1}", Tap.Add, touch.tap(field[n].x, field[n].y, c, middles(c), true))
        }
    }

    @Test
    fun draggingStaysEasyToStart() {
        assertEquals(Grab.Corner(0), grab(125f, 100f, corner, handle = handle))
        assertEquals(Grab.Handle, grab(160f, 160f, corner, handle = handle))
        assertNull(grab(124f, 124f, corner, handle = handle))
        assertNull(grab(200f, 100f, corner, handle = handle))
    }

    @Test
    fun aCornerNearTheHandleCanBeGrabbed() {
        val corners = corner + at(160f, 130f)
        assertEquals(Grab.Corner(1), grab(161f, 129f, corners, handle = handle))
        assertEquals(Grab.Handle, grab(148f, 148f, corners, handle = handle))
    }

    @Test
    fun shakyTapBesideADotNeedsMoreMovementToDrag() {
        val on = touch.slop(100f * density, 100f * density, Grab.Corner(0), corner)
        val beside = touch.slop(120f * density, 100f * density, Grab.Corner(0), corner)
        assertTrue(beside > on)
    }
}
