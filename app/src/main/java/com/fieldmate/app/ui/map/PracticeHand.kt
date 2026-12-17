package com.fieldmate.app.ui.map

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.fieldmate.app.geo.LatLng
import com.fieldmate.app.ui.tour.MeasureLesson
import com.fieldmate.app.ui.tour.Tour
import kotlin.math.hypot
import kotlin.math.roundToInt

/** One gesture the hand shows: a tap at [from], or a drag from [from] to [to]. */
private data class Gesture(val from: Offset, val to: Offset? = null)

/**
 * The practice field's moving hand. For each lesson step it shows the exact gesture on the real map:
 * tapping the next numbered dot, dragging a side's middle dot onto the orange cross, dragging a corner,
 * tapping Undo and Save. A yellow pulse marks the spot to touch. It never blocks touches.
 */
@Composable
fun PracticeHand(holder: MapController, camera: State<CameraInfo>, points: List<LatLng>) {
    if (!MeasureLesson.active || !MeasureLesson.practice) return
    @Suppress("UNUSED_VARIABLE") val cam = camera.value // redraw as the map moves
    val density = LocalDensity.current
    val outline = MeasureLesson.outline
    val gesture: Gesture? = when (MeasureLesson.step) {
        0, 1 -> outline.getOrNull(points.size)?.let { holder.toScreen(it) }?.let { Gesture(it) }
        2 -> Tour.targets["m_readout"]?.let { Gesture(it.center) }
        3 -> {
            // The middle of the side from corner 5 to 6, dragged onto the orange cross.
            val a = points.getOrNull(4); val b = points.getOrNull(5); val bend = MeasureLesson.bend
            if (a == null || b == null || bend == null) null
            else {
                val mid = holder.toScreen(LatLng((a.lat + b.lat) / 2, (a.lng + b.lng) / 2))
                val end = holder.toScreen(bend)
                if (mid == null || end == null) null else Gesture(mid, end)
            }
        }
        4 -> points.firstOrNull()?.let { holder.toScreen(it) }?.let { c ->
            // Drag corner 1 a little outwards, away from the middle of the field.
            val centre = points.mapNotNull { holder.toScreen(it) }.let { l ->
                Offset(l.sumOf { it.x.toDouble() }.toFloat() / l.size, l.sumOf { it.y.toDouble() }.toFloat() / l.size)
            }
            val d = c - centre
            val len = hypot(d.x, d.y).coerceAtLeast(1f)
            val push = with(density) { 46.dp.toPx() }
            Gesture(c, c + Offset(d.x / len * push, d.y / len * push))
        }
        5 -> Tour.targets["m_toolbar"]?.let { r -> Gesture(Offset(r.left + with(density) { 30.dp.toPx() }, r.center.y)) }
        6 -> Tour.targets["m_save"]?.let { Gesture(it.center) }
        else -> null
    } ?: return

    val drag = gesture.to != null
    val t by rememberInfiniteTransition(label = "hand").animateFloat(
        0f, 1f, infiniteRepeatable(tween(if (drag) 2600 else 1900, easing = LinearEasing), RepeatMode.Restart), label = "t",
    )
    val spot = Color(0xFFFFC107)
    val ripple = with(density) { 30.dp.toPx() }
    // Hand position and press over one loop.
    val (hand, pressed, alpha) = if (!drag) {
        val start = gesture.from + Offset(ripple * 1.6f, ripple * 2.2f)
        val k = (t / 0.35f).coerceIn(0f, 1f)
        val pos = start + (gesture.from - start) * easeOut(k)
        Triple(pos, t in 0.38f..0.6f, if (t > 0.85f) (1f - t) / 0.15f else 1f)
    } else {
        val k = ((t - 0.22f) / 0.5f).coerceIn(0f, 1f)
        val pos = gesture.from + (gesture.to!! - gesture.from) * easeInOut(k)
        Triple(pos, t in 0.12f..0.78f, if (t > 0.85f) (1f - t) / 0.15f else if (t < 0.08f) t / 0.08f else 1f)
    }

    Box(Modifier.fillMaxSize()) {
        Canvas(Modifier.fillMaxSize()) {
            // A pulsing ring where to touch.
            val pulse = (t * 2f) % 1f
            drawCircle(spot.copy(alpha = 0.9f), radius = 9.dp.toPx(), center = gesture.from, style = Stroke(3.dp.toPx()))
            drawCircle(spot.copy(alpha = (1f - pulse) * 0.8f), radius = 9.dp.toPx() + ripple * pulse, center = gesture.from, style = Stroke(2.5.dp.toPx()))
            gesture.to?.let { end ->
                // The path to drag along, ending in an arrow head.
                drawLine(
                    Color.White, gesture.from, end, strokeWidth = 3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 10f)),
                )
                val d = end - gesture.from
                val len = hypot(d.x, d.y).coerceAtLeast(1f)
                val u = Offset(d.x / len, d.y / len); val n = Offset(-u.y, u.x)
                val head = 12.dp.toPx()
                drawLine(Color.White, end, end - u * head + n * (head * 0.6f), strokeWidth = 3.dp.toPx())
                drawLine(Color.White, end, end - u * head - n * (head * 0.6f), strokeWidth = 3.dp.toPx())
            }
            if (pressed) drawCircle(Color.White.copy(alpha = 0.55f), radius = 14.dp.toPx(), center = hand)
        }
        // The hand: its fingertip sits on the spot.
        val size = 58.dp
        val sizePx = with(density) { size.toPx() }
        val tip = Offset(sizePx * 0.40f, sizePx * 0.10f)
        val at = IntOffset((hand.x - tip.x).roundToInt(), (hand.y - tip.y).roundToInt())
        Icon(
            Icons.Filled.TouchApp, null, tint = Color(0x66000000),
            modifier = Modifier.offset { at + IntOffset(4, 5) }.size(size).scale(if (pressed) 0.88f else 1f).alpha(alpha),
        )
        Icon(
            Icons.Filled.TouchApp, null, tint = Color.White,
            modifier = Modifier.offset { at }.size(size).scale(if (pressed) 0.88f else 1f).alpha(alpha),
        )
    }
}

private fun easeOut(x: Float) = 1f - (1f - x) * (1f - x)
private fun easeInOut(x: Float) = if (x < 0.5f) 2f * x * x else 1f - (-2f * x + 2f).let { it * it } / 2f
