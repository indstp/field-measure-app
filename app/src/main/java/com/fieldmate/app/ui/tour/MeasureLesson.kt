package com.fieldmate.app.ui.tour

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.School
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fieldmate.app.i18n.tr

/**
 * A hands-on lesson on the measuring screen. Unlike the tour it doesn't cover the map: the person
 * really measures while a small card says what to do next and a ring points at the right button.
 * Steps 1–2 move on by themselves as corners are added; step 4 moves on when a corner is dragged.
 */
object MeasureLesson {
    data class Step(val title: String, val body: String, val highlight: String?, val manual: Boolean)

    val steps = listOf(
        Step("Tap the first corner",
            "Zoom in close to your land with two fingers. Then tap the map exactly where one corner of your field is. A dot appears there.",
            null, false),
        Step("Tap the next corners",
            "Go around the edge in order and tap each corner. After three corners the shape fills in.",
            null, false),
        Step("Read the area",
            "The area and perimeter at the top change as you add corners. Keep tapping corners until the shape covers your whole field.",
            "m_readout", true),
        Step("Fix a corner",
            "Drag any corner dot to the exact spot. A zoomed view helps you place it. Drag a small dot between two corners to add a new corner there. Try it now.",
            null, true),
        Step("Undo or delete",
            "Undo takes back your last change. To remove one corner, tap it, then tap the minus button. The bin removes all corners.",
            "m_toolbar", true),
        Step("Save your field",
            "When the shape matches your field, tap Save and give it a name. It is kept in My files, where you can share it as KML or PDF.",
            "m_save", true),
    )

    /** Index of the step showing, or -1 when the lesson is off. */
    var step by mutableIntStateOf(-1)
        private set

    /** Set by the "?" menu, Settings or the tour: the map starts a new field and the lesson. */
    var pendingStart by mutableStateOf(false)

    val active: Boolean get() = step >= 0
    val highlight: String? get() = steps.getOrNull(step)?.highlight

    fun request() { Tour.stop(); pendingStart = true }
    fun begin() { step = 0 }
    fun next() { step = if (step + 1 < steps.size) step + 1 else -1 }
    fun stop() { step = -1 }

    /** Moves on by itself as the person measures. */
    fun onCorners(count: Int) {
        if (step == 0 && count >= 1) step = 1
        if (step == 1 && count >= 3) step = 2
    }

    fun onCornerDragged() { if (step == 3) step = 4 }
}

/** The lesson's small card. Put it over the map, above the measuring toolbar. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MeasureLessonCard(corners: Int, modifier: Modifier = Modifier) {
    val i = MeasureLesson.step
    val s = MeasureLesson.steps.getOrNull(i) ?: return
    Surface(
        modifier.widthIn(max = 480.dp).fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 10.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.School, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    tr("Measuring lesson") + " · ${i + 1} / ${MeasureLesson.steps.size}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (i == 1) Text(tr("Corners") + ": $corners", style = MaterialTheme.typography.labelMedium)
            }
            LinearProgressIndicator(
                progress = { (i + 1f) / MeasureLesson.steps.size },
                modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).height(3.dp),
            )
            Text(
                tr(s.title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Text(tr(s.body), style = MaterialTheme.typography.bodyMedium)
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalArrangement = Arrangement.Center) {
                TextButton(onClick = { MeasureLesson.stop() }) { Text(tr("End lesson")) }
                if (s.manual) {
                    Spacer(Modifier.width(6.dp))
                    val last = i == MeasureLesson.steps.size - 1
                    Button(onClick = { MeasureLesson.next() }) { Text(if (last) tr("Finish") else tr("Next")) }
                }
            }
        }
    }
}

/** A pulsing ring round the button the lesson talks about. It never blocks touches. */
@Composable
fun MeasureLessonRing() {
    val id = MeasureLesson.highlight ?: return
    val r = Tour.targets[id]?.takeIf { it.width > 1f && it.height > 1f } ?: return
    val pulse by rememberInfiniteTransition(label = "ring").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "ring",
    )
    val color = Color(0xFF43A047)
    Canvas(Modifier.fillMaxSize()) {
        val pad = 4.dp.toPx() + 8.dp.toPx() * pulse
        val radius = CornerRadius(14.dp.toPx() + pad)
        drawRoundRect(
            color.copy(alpha = 1f - 0.7f * pulse), Offset(r.left - pad, r.top - pad),
            Size(r.width + 2 * pad, r.height + 2 * pad), radius, style = Stroke(3.dp.toPx()),
        )
    }
}
