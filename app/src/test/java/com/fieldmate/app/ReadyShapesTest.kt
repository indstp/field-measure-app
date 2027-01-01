package com.fieldmate.app

import com.fieldmate.app.data.PointCodec
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.GeometryOps
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.geo.ReadyShape
import com.fieldmate.app.geo.ShapeDraft
import com.fieldmate.app.geo.SizeField
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sqrt

class ReadyShapesTest {
    private val almora = LatLng(29.6073, 79.6643)
    private val ft = 0.3048

    private fun draft(kind: ReadyShape, vararg sizes: Pair<SizeField, Double>, at: LatLng = almora, turn: Double = 0.0) =
        ShapeDraft(kind, mapOf(*sizes), at, turn)

    private fun near(want: Double, got: Double, part: Double = 0.001) = assertEquals(want, got, want * part)

    @Test fun rectangleHasTheTypedSizeWhereverAndHoweverItIsTurned() {
        for (at in listOf(almora, LatLng(-33.9, 18.4), LatLng(60.2, 24.9), LatLng(0.0, 0.0)))
            for (turn in listOf(0.0, 37.0, 90.0, 251.0)) {
                val o = draft(ReadyShape.RECTANGLE, SizeField.WIDTH to 30 * ft, SizeField.LENGTH to 40 * ft, at = at, turn = turn).outlines.single()
                assertEquals(4, o.size)
                near(1200 * ft * ft, Geo.area(o))
                near(30 * ft, Geo.distance(o[0], o[1])); near(40 * ft, Geo.distance(o[1], o[2]))
                assertEquals(180.0, (Geo.bearing(o[1], o[2]) - turn + 540) % 360, 0.05)
            }
    }

    @Test fun roundShapesHaveTheTrueArea() {
        near(PI * 25, Geo.area(draft(ReadyShape.CIRCLE, SizeField.RADIUS to 5.0).outlines[0]))
        near(PI * 1e6, Geo.area(draft(ReadyShape.CIRCLE, SizeField.RADIUS to 1000.0).outlines[0]))
        near(2 * PI * 5, Geo.perimeter(draft(ReadyShape.CIRCLE, SizeField.RADIUS to 5.0).outlines[0]))
        near(PI * 10 * 4, Geo.area(draft(ReadyShape.ELLIPSE, SizeField.WIDTH to 20.0, SizeField.LENGTH to 8.0, turn = 20.0).outlines[0]))
        for (a in listOf(1.0, 90.0, 200.0, 359.0))
            near(PI * 400 * a / 360, Geo.area(draft(ReadyShape.SECTOR, SizeField.RADIUS to 20.0, SizeField.ANGLE to a).outlines[0]), 0.002)
    }

    @Test fun otherShapes() {
        near(100.0, Geo.area(draft(ReadyShape.SQUARE, SizeField.SIDE to 10.0).outlines[0]))
        val hex = draft(ReadyShape.POLYGON, SizeField.SIDES to 6.0, SizeField.SIDE to 10.0).outlines[0]
        near(150 * sqrt(3.0), Geo.area(hex)); near(60.0, Geo.perimeter(hex))
        assertEquals(10, draft(ReadyShape.STAR).outlines[0].size)
        assertEquals(7, draft(ReadyShape.ARROW).outlines[0].size)
    }

    @Test fun plotsAreEqualDoNotOverlapAndLeaveTheRoad() {
        val d = draft(ReadyShape.PLOTS, SizeField.WIDTH to 9.0, SizeField.LENGTH to 12.0, SizeField.COLUMNS to 3.0,
            SizeField.ROWS to 2.0, SizeField.ROAD to 6.0, turn = 30.0)
        assertEquals(6, d.outlines.size)
        d.outlines.forEach { near(108.0, Geo.area(it)) }
        near(27.0 * 30.0, Geo.area(d.frame))
        near(18.0, Geo.distance(d.outlines[0][0], d.outlines[3][0]))
        // Neighbours share their side.
        near(9.0, Geo.distance(d.outlines[0][0], d.outlines[1][0]))
        assertTrue(Geo.distance(d.outlines[0][1], d.outlines[1][0]) < 0.001)
        assertFalse(GeometryOps.overlaps(d.outlines[0], d.outlines[3]))
    }

    @Test fun outlinesSurviveSaving() {
        ReadyShape.entries.filter { it != ReadyShape.TEXT }.forEach { k ->
            draft(k).outlines.forEach { assertEquals(k.name, it, PointCodec.decode(PointCodec.encode(it))) }
        }
    }

    @Test fun badSizesAreHeldInRange() {
        assertEquals(12, draft(ReadyShape.POLYGON, SizeField.SIDES to 5000.0).outlines[0].size)
        assertTrue(Geo.area(draft(ReadyShape.SQUARE, SizeField.SIDE to 0.0).outlines[0]) > 0)
    }

    @Test fun fingerLineKeepsItsCornersOnly() {
        val sq = draft(ReadyShape.SQUARE, SizeField.SIDE to 100.0).outlines[0]
        val path = sq.zipWithNext().flatMap { (a, b) ->
            (0 until 25).map { LatLng(a.lat + (b.lat - a.lat) * it / 25, a.lng + (b.lng - a.lng) * it / 25) }
        } + sq.last()
        val s = ShapeDraft.simplify(path, 1.0)
        assertEquals(4, s.size)
        near(10_000.0, Geo.area(s))
        assertEquals(2, ShapeDraft.simplify(path.take(2), 1.0).size)
    }
}
