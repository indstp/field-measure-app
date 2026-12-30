package com.fieldmate.app.ui.map

import kotlin.math.hypot

/**
 * How near a corner a tap may land and still add a new one, chosen by the user. Distances are in dp.
 * A tap within [dot] of a corner picks it; a tap within [side] of a side's middle dot counts as a tap on that dot.
 */
enum class TapSensitivity(val label: String, val detail: String, val dot: Float, val side: Float) {
    HIGH("High", "Tap very close to a corner to add a new one", 8f, 11f),
    /** [dot] is the size of a drawn corner dot. */
    NORMAL("Normal", "Tap beside a corner to add a new one", 14f, 16f),
    LOW("Low", "Taps near a corner pick that corner. Fewer corners added by mistake", 28f, 22f),
}

/**
 * Decides what a finger on the map means while a shape is being edited. Spots are in pixels, distances in dp.
 *
 * Grabbing is generous, so a corner or a side's middle dot is easy to drag. Tapping is strict: only a tap on a
 * dot (see [TapSensitivity]) picks it, and any other tap adds a corner exactly there. The new corner goes at the
 * end of the outline, unless the tap was meant for a side: then it goes into that side.
 */
class EditTouch(private val density: Float) {
    var sensitivity = TapSensitivity.NORMAL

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
        /** Adds a corner to side number [edge]: on its middle dot when [onDot], otherwise at the touched spot. */
        data class Insert(val edge: Int, val onDot: Boolean) : Tap
        data object Add : Tap
    }

    private fun Spot.to(x: Float, y: Float) = hypot(x - this.x, y - this.y) / density

    /** The nearest spot and its distance, if it is [within] reach. */
    private fun List<Spot?>.nearest(x: Float, y: Float, within: Float): Pair<Int, Float>? =
        mapIndexedNotNull { i, s -> s?.let { i to it.to(x, y) } }.minByOrNull { it.second }?.takeIf { it.second <= within }

    /** [middles] has one entry per side, null where the side is too short to show its dot. Whatever is nearest wins. */
    fun grab(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?>, handle: Spot?): Grab? = listOfNotNull(
        handle?.to(x, y)?.takeIf { it <= GRAB }?.let { Grab.Handle to it },
        corners.nearest(x, y, GRAB)?.let { Grab.Corner(it.first) to it.second },
        middles.nearest(x, y, GRAB)?.let { Grab.Middle(it.first) to it.second },
    ).minByOrNull { it.second }?.first

    /** [closed] is true for a field with three or more corners, whose last side runs back to the first corner. */
    fun tap(x: Float, y: Float, corners: List<Spot>, middles: List<Spot?>, closed: Boolean): Tap {
        val corner = corners.nearest(x, y, sensitivity.dot)
        // With only two corners, a tap near the line is far more likely the third corner.
        val middle = middles.nearest(x, y, if (corners.size < 3) MIDDLE_DOT else sensitivity.side)
        if (middle != null && (corner == null || middle.second < corner.second)) {
            // Beside the side back to the first corner is where the next corner goes anyway.
            val next = closed && middle.first == corners.lastIndex && middle.second > MIDDLE_DOT
            return if (next) Tap.Add else Tap.Insert(middle.first, true)
        }
        if (corner != null) return Tap.Pick(corner.first)
        if (closed) sideMeant(Spot(x, y), corners, middles)?.let { return it }
        return Tap.Add
    }

    /**
     * The side a tap right beside it was meant for: adding the corner at the end would fold the outline
     * over itself, and adding it to this side would not. A side whose middle dot is near comes first,
     * even when another side passes closer to the finger.
     */
    private fun sideMeant(p: Spot, corners: List<Spot>, middles: List<Spot?>): Tap.Insert? {
        val n = corners.size
        if (!crosses(corners + p, n)) return null
        middles.withIndex().mapNotNull { (e, s) -> s?.let { e to it.to(p.x, p.y) } }
            .filter { it.second <= NEAR_SIDE }.sortedBy { it.second }
            .firstOrNull { (e, _) -> !crosses(corners.toMutableList().also { it.add(e + 1, middles[e]!!) }, e + 1) }
            ?.let { return Tap.Insert(it.first, true) }
        return (0 until n).map { it to sideDistance(p, corners[it], corners[(it + 1) % n]) / density }
            .filter { it.second <= NEAR_SIDE }.sortedBy { it.second }.map { it.first }
            .firstOrNull { e -> !crosses(corners.toMutableList().also { it.add(e + 1, p) }, e + 1) }?.let { Tap.Insert(it, false) }
    }

    /** True when one of the two sides at corner [i] of a closed outline crosses another side. */
    private fun crosses(o: List<Spot>, i: Int): Boolean {
        val n = o.size
        return listOf((i + n - 1) % n, i).any { a ->
            (0 until n).any { b ->
                a != b && (a + 1) % n != b && (b + 1) % n != a && cross(o[a], o[(a + 1) % n], o[b], o[(b + 1) % n])
            }
        }
    }

    private fun turn(a: Spot, b: Spot, c: Spot) = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)

    private fun cross(a: Spot, b: Spot, c: Spot, d: Spot) =
        turn(a, b, c) * turn(a, b, d) < 0 && turn(c, d, a) * turn(c, d, b) < 0

    private fun sideDistance(p: Spot, a: Spot, b: Spot): Float {
        val dx = b.x - a.x; val dy = b.y - a.y
        val len2 = dx * dx + dy * dy
        val t = if (len2 == 0f) 0f else (((p.x - a.x) * dx + (p.y - a.y) * dy) / len2).coerceIn(0f, 1f)
        return hypot(p.x - (a.x + t * dx), p.y - (a.y + t * dy))
    }

    /** How far the finger must move, in pixels, before it drags [grab] instead of tapping. */
    fun slop(x: Float, y: Float, grab: Grab, corners: List<Spot>): Float {
        // Beside a corner a slightly shaky tap is more likely a new corner than a drag.
        val beside = grab is Grab.Corner && corners[grab.index].to(x, y) > sensitivity.dot
        return density * if (beside) 12f else 6f
    }

    companion object {
        private const val GRAB = 28f
        private const val MIDDLE_DOT = 11f
        /** How far off a side a thick or hurried finger may land when the corner can't belong at the end. */
        private const val NEAR_SIDE = 28f
        /** Sides shorter than this on the screen have no room for a middle dot between the corner dots. */
        const val MIN_SIDE = 36f
    }
}
