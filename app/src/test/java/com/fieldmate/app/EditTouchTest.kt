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

class EditTouchTest {
    private val density = 2.5f
    private val touch = EditTouch(density)
    private fun at(x: Float, y: Float) = Spot(x * density, y * density)
    private fun tap(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?> = emptyList()) =
        touch.tap(x * density, y * density, corners, middles)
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
        assertEquals(Tap.Insert(1), tap(104f, 50f, corners, middles))
        assertEquals(Tap.Add, tap(116f, 50f, corners, middles))
        assertEquals(Grab.Middle(1), grab(116f, 50f, corners, middles))
        assertEquals(Tap.Add, tap(50f, 0f, corners, middles))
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
