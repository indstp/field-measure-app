package com.fieldmate.app.ui.value

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val Up = Color(0xFF2E7D32)
private val Down = Color(0xFFC62828)

fun shortDate(ms: Long): String = SimpleDateFormat("d MMM yy", Locale.getDefault()).format(Date(ms))

/** Value over time: a filled line with a dot for every entry, real time spacing on the x axis. */
@Composable
fun ValueLineChart(points: List<Pair<Long, Double>>, label: (Double) -> String, modifier: Modifier = Modifier) {
    if (points.isEmpty()) return
    val line = MaterialTheme.colorScheme.primary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val minV = points.minOf { it.second }
    val maxV = points.maxOf { it.second }
    val pad = if (maxV == minV) maxOf(1.0, maxV * 0.1) else (maxV - minV) * 0.15
    val lo = maxOf(0.0, minV - pad); val hi = maxV + pad
    val t0 = points.first().first; val t1 = points.last().first
    Column(modifier) {
        Row(Modifier.fillMaxWidth()) {
            Text(label(maxV), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
        }
        Canvas(Modifier.fillMaxWidth().height(160.dp)) {
            val w = size.width; val h = size.height
            fun x(t: Long) = if (t1 == t0) w / 2 else ((t - t0).toFloat() / (t1 - t0)) * (w - 16f) + 8f
            fun y(v: Double) = (h - ((v - lo) / (hi - lo)).toFloat() * h)
            for (i in 0..3) {
                val gy = h * i / 3f
                drawLine(grid, Offset(0f, gy), Offset(w, gy), 1f)
            }
            val path = Path(); val fill = Path()
            points.forEachIndexed { i, (t, v) ->
                if (i == 0) { path.moveTo(x(t), y(v)); fill.moveTo(x(t), h); fill.lineTo(x(t), y(v)) }
                else { path.lineTo(x(t), y(v)); fill.lineTo(x(t), y(v)) }
            }
            fill.lineTo(x(points.last().first), h); fill.close()
            drawPath(fill, Brush.verticalGradient(listOf(line.copy(alpha = 0.28f), line.copy(alpha = 0.02f))))
            drawPath(path, line, style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round))
            points.forEach { (t, v) ->
                drawCircle(Color.White, 5.dp.toPx(), Offset(x(t), y(v)))
                drawCircle(line, 3.5.dp.toPx(), Offset(x(t), y(v)))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text(shortDate(t0), style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
            if (t1 != t0) Text(shortDate(t1), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

/** How much the value moved between one entry and the next: green bars up, red bars down. */
@Composable
fun ChangeBarChart(points: List<Pair<Long, Double>>, label: (Double) -> String, modifier: Modifier = Modifier) {
    if (points.size < 2) return
    val changes = points.zipWithNext { a, b -> b.first to (b.second - a.second) }.takeLast(6)
    val maxAbs = changes.maxOf { kotlin.math.abs(it.second) }.takeIf { it > 0 } ?: 1.0
    val axis = MaterialTheme.colorScheme.outline
    val hasNeg = changes.any { it.second < 0 }
    val hasPos = changes.any { it.second > 0 }
    Column(modifier) {
        Canvas(Modifier.fillMaxWidth().height(120.dp)) {
            val w = size.width; val h = size.height
            val zero = when { hasNeg && hasPos -> h / 2; hasNeg -> 0f; else -> h }
            val span = if (hasNeg && hasPos) h / 2 else h
            val slot = w / changes.size
            val bw = minOf(slot * 0.6f, 48.dp.toPx())
            changes.forEachIndexed { i, (_, d) ->
                val bh = (kotlin.math.abs(d) / maxAbs).toFloat() * span
                val left = i * slot + (slot - bw) / 2
                val top = if (d >= 0) zero - bh else zero
                drawRoundRect(
                    if (d >= 0) Up else Down, Offset(left, top), Size(bw, maxOf(bh, 2f)),
                    androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()),
                )
            }
            drawLine(axis, Offset(0f, zero), Offset(w, zero), 1.5f)
        }
        Row(Modifier.fillMaxWidth()) {
            changes.forEach { (t, d) ->
                Box(Modifier.weight(1f)) {
                    Column {
                        Text(shortDate(t), style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                        Text(
                            (if (d >= 0) "+" else "−") + label(kotlin.math.abs(d)),
                            style = MaterialTheme.typography.labelSmall, color = if (d >= 0) Up else Down,
                            textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(), maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}
