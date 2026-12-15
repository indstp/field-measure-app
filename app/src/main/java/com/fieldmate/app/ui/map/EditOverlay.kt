package com.fieldmate.app.ui.map

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.view.MotionEvent
import com.fieldmate.app.data.ShapeType
import com.fieldmate.app.geo.Geo
import com.fieldmate.app.geo.LatLng
import org.osmdroid.api.IGeoPoint
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.Projection
import org.osmdroid.views.overlay.Overlay
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * Draws the shape being edited and handles direct touch editing:
 * - drag any corner straight away (no long-press),
 * - drag the small midpoint dot of a side to add a corner there,
 * - drag the move handle next to the selected corner to place it precisely
 *   without your finger covering it,
 * - tap empty map to add a corner.
 */
class EditOverlay(private val density: Float) : Overlay() {

    interface Listener {
        fun onAddPoint(p: LatLng)
        fun onSelect(index: Int)
        fun onDragStart()
        fun onDrag(index: Int, p: LatLng)
        fun onInsert(index: Int, p: LatLng)
    }

    var listener: Listener? = null
    var points: List<LatLng> = emptyList()
    var type: ShapeType = ShapeType.AREA
    var color: Int = Color.RED
    var selected: Int = -1
    var formatLength: (Double) -> String = { "" }

    private fun dp(v: Float) = v * density
    private val handleDx get() = dp(46f)
    private val handleDy get() = dp(46f)
    private val vertexHit get() = dp(28f)
    private val touchSlop get() = dp(6f)

    private var dragIndex = -1
    private var dragViaHandle = false
    private var dragStarted = false
    private var downX = 0f
    private var downY = 0f

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeJoin = Paint.Join.ROUND; strokeCap = Paint.Cap.ROUND
    }
    private val white = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; style = Paint.Style.FILL }
    private val ring = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val labelBg = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCC1B1B1B.toInt() }
    private val labelText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER; isFakeBoldText = true
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xE6D32F2F.toInt() }
    private val handleLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND
    }
    private val guide = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xCCD32F2F.toInt(); style = Paint.Style.STROKE
    }

    private fun px(pj: Projection, p: LatLng): PointF {
        val pt = pj.toPixels(GeoPoint(p.lat, p.lng), null)
        return PointF(pt.x.toFloat(), pt.y.toFloat())
    }

    /** Pairs of point indexes that form the visible sides. */
    private fun edges(): List<Pair<Int, Int>> = when {
        type == ShapeType.POINT || points.size < 2 -> emptyList()
        type == ShapeType.AREA && points.size >= 3 -> points.indices.map { it to (it + 1) % points.size }
        else -> (0 until points.size - 1).map { it to it + 1 }
    }

    override fun draw(canvas: Canvas, mapView: MapView, shadow: Boolean) {
        if (shadow || points.isEmpty()) return
        val pj = mapView.projection
        val p = points.map { px(pj, it) }

        stroke.color = color
        stroke.strokeWidth = dp(3f)
        if (type != ShapeType.POINT && p.size >= 2) {
            val path = Path()
            path.moveTo(p[0].x, p[0].y)
            for (i in 1 until p.size) path.lineTo(p[i].x, p[i].y)
            if (type == ShapeType.AREA && p.size >= 3) {
                path.close()
                fill.color = (color and 0x00FFFFFF) or 0x55000000
                canvas.drawPath(path, fill)
            }
            canvas.drawPath(path, stroke)
        }

        // Side lengths and midpoint "add corner" dots.
        labelText.textSize = dp(12f)
        val edges = edges()
        for ((a, b) in edges) {
            val pa = p[a]; val pb = p[b]
            val len = hypot(pb.x - pa.x, pb.y - pa.y)
            val mx = (pa.x + pb.x) / 2; val my = (pa.y + pb.y) / 2
            if (len > dp(40f)) {
                white.alpha = 230
                canvas.drawCircle(mx, my, dp(6f), white)
                ring.color = color; ring.strokeWidth = dp(1.5f)
                canvas.drawCircle(mx, my, dp(6f), ring)
                white.alpha = 255
            }
            val text = formatLength(Geo.distance(points[a], points[b]))
            val tw = labelText.measureText(text)
            if (len > tw + dp(36f)) {
                var angle = Math.toDegrees(atan2((pb.y - pa.y).toDouble(), (pb.x - pa.x).toDouble())).toFloat()
                if (angle > 90f) angle -= 180f
                if (angle < -90f) angle += 180f
                canvas.save()
                canvas.translate(mx, my)
                canvas.rotate(angle)
                canvas.translate(0f, -dp(16f))
                val h = dp(20f)
                val r = RectF(-tw / 2 - dp(6f), -h / 2, tw / 2 + dp(6f), h / 2)
                canvas.drawRoundRect(r, dp(4f), dp(4f), labelBg)
                canvas.drawText(text, 0f, dp(4.5f), labelText)
                canvas.restore()
            }
        }

        // Corners.
        p.forEachIndexed { i, pt ->
            val isSel = i == selected
            val radius = if (isSel) dp(11f) else dp(9f)
            if (type == ShapeType.POINT) {
                fill.color = color
                canvas.drawCircle(pt.x, pt.y, dp(12f), fill)
                canvas.drawCircle(pt.x, pt.y, dp(5f), white)
            } else {
                canvas.drawCircle(pt.x, pt.y, radius, white)
                ring.color = if (isSel) 0xFFD32F2F.toInt() else color
                ring.strokeWidth = if (isSel) dp(4f) else dp(2.5f)
                canvas.drawCircle(pt.x, pt.y, radius, ring)
            }
        }

        // Move handle beside the selected corner.
        if (selected in p.indices) {
            val s = p[selected]
            val hx = s.x + handleDx; val hy = s.y + handleDy
            guide.strokeWidth = dp(1.5f)
            canvas.drawLine(s.x, s.y, hx, hy, guide)
            canvas.drawCircle(hx, hy, dp(20f), handlePaint)
            handleLine.strokeWidth = dp(2.5f)
            val a = dp(9f); val t = dp(3.5f)
            canvas.drawLine(hx - a, hy, hx + a, hy, handleLine)
            canvas.drawLine(hx, hy - a, hx, hy + a, handleLine)
            canvas.drawLine(hx + a - t, hy - t, hx + a, hy, handleLine); canvas.drawLine(hx + a - t, hy + t, hx + a, hy, handleLine)
            canvas.drawLine(hx - a + t, hy - t, hx - a, hy, handleLine); canvas.drawLine(hx - a + t, hy + t, hx - a, hy, handleLine)
            canvas.drawLine(hx - t, hy - a + t, hx, hy - a, handleLine); canvas.drawLine(hx + t, hy - a + t, hx, hy - a, handleLine)
            canvas.drawLine(hx - t, hy + a - t, hx, hy + a, handleLine); canvas.drawLine(hx + t, hy + a - t, hx, hy + a, handleLine)
        }
    }

    private sealed interface Hit {
        data object Handle : Hit
        data class Vertex(val index: Int) : Hit
        data class Mid(val edgeEnd: Int, val at: LatLng) : Hit
    }

    private fun hitTest(pj: Projection, x: Float, y: Float): Hit? {
        if (points.isEmpty()) return null
        val p = points.map { px(pj, it) }
        if (selected in p.indices) {
            val s = p[selected]
            if (hypot(x - (s.x + handleDx), y - (s.y + handleDy)) <= dp(26f)) return Hit.Handle
        }
        var best = -1
        var bestD = Float.MAX_VALUE
        p.forEachIndexed { i, pt ->
            val d = hypot(x - pt.x, y - pt.y)
            if (d < bestD) { bestD = d; best = i }
        }
        if (best >= 0 && bestD <= vertexHit) return Hit.Vertex(best)
        for ((a, b) in edges()) {
            val pa = p[a]; val pb = p[b]
            if (hypot(pb.x - pa.x, pb.y - pa.y) <= dp(40f)) continue
            val mx = (pa.x + pb.x) / 2; val my = (pa.y + pb.y) / 2
            if (hypot(x - mx, y - my) <= dp(20f)) {
                val at = LatLng((points[a].lat + points[b].lat) / 2, (points[a].lng + points[b].lng) / 2)
                return Hit.Mid(a + 1, at)
            }
        }
        return null
    }

    override fun onTouchEvent(event: MotionEvent, mapView: MapView): Boolean {
        if (!isEnabled) return false
        val pj = mapView.projection
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val hit = hitTest(pj, event.x, event.y) ?: return false
                downX = event.x; downY = event.y
                dragStarted = false
                when (hit) {
                    Hit.Handle -> { dragIndex = selected; dragViaHandle = true }
                    is Hit.Vertex -> { dragIndex = hit.index; dragViaHandle = false; listener?.onSelect(hit.index) }
                    is Hit.Mid -> {
                        listener?.onInsert(hit.edgeEnd, hit.at)
                        dragIndex = hit.edgeEnd; dragViaHandle = false; dragStarted = true
                    }
                }
                mapView.invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (dragIndex < 0) return false
                if (event.pointerCount > 1) return true
                if (!dragStarted) {
                    if (abs(event.x - downX) < touchSlop && abs(event.y - downY) < touchSlop) return true
                    dragStarted = true
                    listener?.onDragStart()
                }
                val x = if (dragViaHandle) event.x - handleDx else event.x
                val y = if (dragViaHandle) event.y - handleDy else event.y
                val g: IGeoPoint = pj.fromPixels(x.toInt(), y.toInt())
                listener?.onDrag(dragIndex, LatLng(g.latitude, g.longitude))
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (dragIndex < 0) return false
                dragIndex = -1
                return true
            }
        }
        return dragIndex >= 0
    }

    override fun onSingleTapConfirmed(e: MotionEvent, mapView: MapView): Boolean {
        if (!isEnabled) return false
        val g = mapView.projection.fromPixels(e.x.toInt(), e.y.toInt())
        listener?.onAddPoint(LatLng(g.latitude, g.longitude))
        return true
    }
}
