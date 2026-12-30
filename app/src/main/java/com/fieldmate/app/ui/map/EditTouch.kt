package com.fieldmate.app.ui.map

import kotlin.math.hypot

/**
 * Decides what a finger on the map means while a shape is being edited. Distances are in dp-scaled pixels.
 *
 * Grabbing is generous, so a corner is easy to drag. Tapping is strict: only a tap right on a dot picks
 * that dot, and any other tap adds a corner exactly there, however near the other corners are.
 */
class EditTouch(private val density: Float) {
    data class Spot(val x: Float, val y: Float)

    /** What a drag starting here would move. */
    sealed interface Grab {
        data object Handle : Grab
        data class Corner(val index: Int) : Grab
        /** The small dot in the middle of side number [edge]. */
        data class Middle(val edge: Int) : Grab
    }

    /** What a tap here does. */
    sealed interface Tap {
        data class Pick(val index: Int) : Tap
        data class Insert(val edge: Int) : Tap
        data object Add : Tap
    }

    private fun Spot.to(x: Float, y: Float) = hypot(x - this.x, y - this.y) / density

    private fun List<Spot?>.nearest(x: Float, y: Float, within: Float): Int? =
        indices.filter { this[it] != null }.minByOrNull { this[it]!!.to(x, y) }?.takeIf { this[it]!!.to(x, y) <= within }

    /** [middles] has one entry per side, null where the side is too short to show its dot. */
    fun grab(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?>, handle: Spot?): Grab? {
        val corner = corners.nearest(x, y, GRAB)
        if (handle != null) {
            val d = handle.to(x, y)
            // A corner under the edge of the handle can still be grabbed when the finger is nearer to it.
            if (d <= GRAB && (corner == null || d <= corners[corner].to(x, y))) return Grab.Handle
        }
        if (corner != null) return Grab.Corner(corner)
        return middles.nearest(x, y, GRAB_MIDDLE)?.let { Grab.Middle(it) }
    }

    fun tap(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?>): Tap {
        corners.nearest(x, y, DOT)?.let { return Tap.Pick(it) }
        middles.nearest(x, y, DOT_MIDDLE)?.let { return Tap.Insert(it) }
        return Tap.Add
    }

    /** How far the finger must move, in pixels, before it drags [grab] instead of tapping. */
    fun slop(x: Float, y: Float, grab: Grab, corners: List<Spot>): Float {
        // Beside a dot a slightly shaky tap is more likely a new corner than a drag.
        val beside = grab is Grab.Corner && corners[grab.index].to(x, y) > DOT
        return density * if (beside) 12f else 6f
    }

    private companion object {
        const val GRAB = 28f
        const val GRAB_MIDDLE = 22f
        /** Radius of a drawn corner dot. */
        const val DOT = 14f
        const val DOT_MIDDLE = 11f
    }
}
