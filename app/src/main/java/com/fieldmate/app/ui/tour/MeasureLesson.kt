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

    /**
     * Practice mode: a sample field with nine corners and one bent side is drawn on the map as a dashed
     * outline with numbered dots, and the steps walk through tracing it.
     */
    val practiceSteps = listOf(
        Step("Your practice field",
            "The dashed yellow line is a sample field with 9 corners. Tap the big yellow dot number 1 to place your first corner.",
            null, false),
        Step("Tap corners 2 to 9",
            "Tap each numbered dot in order, going around the field. Move or zoom the map with two fingers if you need to. The shape fills in after three corners.",
            null, false),
        Step("Read the area",
            "The area and perimeter at the top change with every corner. The numbers on each side show its length.",
            "m_readout", true),
        Step("Bend a side",
            "The side from corner 5 to 6 really bends outwards. Drag the small dot in the middle of that side onto the orange cross. This adds a new corner there.",
            null, true),
        Step("Move a corner",
            "Drag any corner dot a little to put it in the exact spot. A zoomed view helps you place it. Try it now.",
            null, true),
        Step("Undo or delete",
            "Tap Undo to take back your last change, and Redo next to it to bring it back. To remove one corner, tap it, then tap the minus button.",
            "m_toolbar", true),
        Step("Save, or throw away",
            "Tap Save to keep this practice field, or the cross at the top left to throw it away. You're ready to measure your own land!",
            "m_save", true),
    )

    /** True when the lesson traces the sample field. */
    var practice by mutableStateOf(false)
        private set

    /** The sample field's corners and the spot its bent side should reach. */
    var outline by mutableStateOf<List<com.fieldmate.app.geo.LatLng>>(emptyList())
        private set
    var bend by mutableStateOf<com.fieldmate.app.geo.LatLng?>(null)
        private set

    val currentSteps: List<Step> get() = if (practice) practiceSteps else steps

    /** Builds the sample field around [center]: about 70 m across, with a notch and a bent side. */
    fun makePractice(center: com.fieldmate.app.geo.LatLng) {
        val east = listOf(-32.0, -6.0, 4.0, 30.0, 14.0, 26.0, -2.0, -11.0, -27.0)
        val north = listOf(10.0, 20.0, 38.0, 40.0, 6.0, -30.0, -26.0, -6.0, -14.0)
        val mLat = 111_320.0
        val mLng = 111_320.0 * kotlin.math.cos(Math.toRadians(center.lat))
        fun at(e: Double, n: Double) = com.fieldmate.app.geo.LatLng(center.lat + n / mLat, center.lng + e / mLng)
        outline = east.indices.map { at(east[it], north[it]) }
        bend = at(31.0, -12.0)
        practice = true
    }

    /** Index of the step showing, or -1 when the lesson is off. */
    var step by mutableIntStateOf(-1)
        private set

    /** Set by the "?" menu, Settings or the tour: the map starts a new field and the lesson. */
    var pendingStart by mutableStateOf(false)

    val active: Boolean get() = step >= 0
    val highlight: String? get() = currentSteps.getOrNull(step)?.highlight

    /** Opens the practice field lesson (from the ? menu, Settings or the tour). */
    fun request() { Tour.stop(); pendingStart = true }
    /** The short lesson on the person's own field, shown the first time they measure by tapping. */
    fun begin() { practice = false; outline = emptyList(); bend = null; step = 0 }
    fun beginPractice(center: com.fieldmate.app.geo.LatLng) { makePractice(center); step = 0 }
    /** Test builds: the practice step to open at start (see MainActivity), or -1. */
    var debugStep = -1
    fun jumpTo(i: Int) { step = i.coerceIn(0, currentSteps.size - 1) }
    fun next() { step = if (step + 1 < currentSteps.size) step + 1 else -1; if (step < 0) clear() }
    fun stop() { step = -1; clear() }
    private fun clear() { practice = false; outline = emptyList(); bend = null }

    /** Moves on by itself as the person measures. */
    fun onCorners(count: Int) {
        if (practice) {
            if (step == 0 && count >= 1) step = 1
            if (step == 1 && count >= outline.size) step = 2
            // A new corner from dragging the in-between dot finishes "Bend a side".
            if (step == 3 && count > outline.size) step = 4
            return
        }
        if (step == 0 && count >= 1) step = 1
        if (step == 1 && count >= 3) step = 2
    }

    fun onCornerDragged() {
        if (practice) { if (step == 4) step = 5; return }
        if (step == 3) step = 4
    }
}

/** The lesson's small card. Put it over the map, above the measuring toolbar. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun MeasureLessonCard(corners: Int, modifier: Modifier = Modifier) {
    val i = MeasureLesson.step
    val all = MeasureLesson.currentSteps
    val s = all.getOrNull(i) ?: return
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
                    tr(if (MeasureLesson.practice) "Practice field" else "Measuring lesson") + " · ${i + 1} / ${all.size}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f),
                )
                if (i == 1) {
                    val goal = if (MeasureLesson.practice) " / ${MeasureLesson.outline.size}" else ""
                    Text(tr("Corners") + ": $corners$goal", style = MaterialTheme.typography.labelMedium)
                }
            }
            LinearProgressIndicator(
                progress = { (i + 1f) / all.size },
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
                    val last = i == all.size - 1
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
