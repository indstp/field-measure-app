package com.fieldmate.app.ui.tour

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.fieldmate.app.R
import com.fieldmate.app.i18n.tr
import kotlinx.coroutines.delay
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** The screen a tour step happens on. */
enum class TourTab { MEASURE, FILES, SETTINGS }

/** One stop of the guide: the button it points at ([target], or none), where, and what it says. */
data class TourStep(val target: String?, val tab: TourTab, val title: String, val body: String)

/**
 * The guided tour: a friendly guide walks through the main tools, dimming the screen and
 * lighting up the real button it is talking about. It opens by itself once, and any time from
 * the "?" button on the map or Settings › Guided tour.
 *
 * Buttons take part by adding [tourTarget] with an id; the tour looks the id up to find where
 * the button is on screen. A step whose button is not showing just puts its card in the middle.
 */
object Tour {
    /** Index of the step showing, or -1 when the tour is closed. */
    var step by mutableIntStateOf(-1)
        private set
    val active: Boolean get() = step >= 0

    internal val targets = mutableStateMapOf<String, Rect>()

    /** The steps, in English; they are translated when shown. */
    val steps = listOf(
        TourStep(null, TourTab.MEASURE, "Hello! I'm your FieldMate guide",
            "In one minute I'll show you how the app works. Tap Next to go on, or the cross to stop. You can watch me again any time from the ? button."),
        TourStep("search", TourTab.MEASURE, "Find your land",
            "Tap here and type a village, town, address or coordinates. The map flies there."),
        TourStep("new", TourTab.MEASURE, "Measure a field",
            "Tap New measurement and choose Field. Then tap each corner of your land on the map, or choose Walk with GPS and walk around it. The area and perimeter show at once. Tap Save when done."),
        TourStep("field_card", TourTab.MEASURE, "Your field's tools",
            "Tap a saved field on the map to open its card. Photos: add pictures. Details: owner, survey number, crop and notes. Value: land price over time. Coordinates: every corner. Placemarks: number the corners or add named points. More: split, convert units, duplicate or delete."),
        TourStep(null, TourTab.MEASURE, "Coordinates of any spot",
            "Press and hold anywhere on the map to see that spot's coordinates in decimal, degrees and UTM. You can copy them or save the spot as a marker."),
        TourStep("gpscam", TourTab.MEASURE, "GPS camera",
            "Take photos stamped with a small map, the address, coordinates, date and time. Each photo shows as a pin on the map where it was taken."),
        TourStep("maptools", TourTab.MEASURE, "Map buttons",
            "Change the map type (satellite, normal, terrain), tilt the map in 3D, and jump to where you are standing."),
        TourStep("tab_files", TourTab.FILES, "My files",
            "Every field you save is kept here, on your phone. Tap a field to open it on the map, see its area, add photos and details."),
        TourStep("import", TourTab.FILES, "Open KML files",
            "Tap here to open KML or KMZ files. Files sent to you on WhatsApp, email or Files open in FieldMate too."),
        TourStep("files_search", TourTab.FILES, "Find, share and organise",
            "Search by name, note or tag, and use the filter, folder and sort buttons at the top. Press and hold a file to select it, then share it in 14 formats such as KML, KMZ, PDF, Excel and GPX, or move, tag, duplicate or delete it."),
        TourStep("portfolio", TourTab.FILES, "My land value",
            "See the estimated value of all your land together, at your local price, and how it changes over time."),
        TourStep("tab_settings", TourTab.SETTINGS, "Settings",
            "Choose your language and a light or dark look here. Let's see what else you can change."),
        TourStep("units", TourTab.SETTINGS, "Units of measure",
            "Pick your area unit from 48 units (acre, hectare, bigha, katha, guntha, kanal and more) and your distance unit. Set the bigha size for your region. The area converter changes any area into every unit."),
        TourStep("land_value", TourTab.SETTINGS, "Land price and backup",
            "Enter your local land price to see each field's value. Further down, Back up everything saves all fields and photos in one file for safe keeping or a new phone, and Restore brings them back."),
        TourStep("help", TourTab.MEASURE, "Need help again?",
            "Tap this ? button any time to watch this guide again, or to practise measuring a field. It is also in Settings. Happy measuring!"),
    )

    val current: TourStep? get() = steps.getOrNull(step)

    fun start() { step = 0 }
    fun next() { step = if (step + 1 < steps.size) step + 1 else -1 }
    fun back() { if (step > 0) step -= 1 }
    fun stop() { step = -1 }

    /** Closes the tour early, and says where to find it again. */
    fun skip(context: android.content.Context) {
        stop()
        android.widget.Toast.makeText(
            context, tr("You can open this guide again from the ? button on the map, or in Settings."), android.widget.Toast.LENGTH_LONG,
        ).show()
    }
}

/** Marks this button so the guided tour can point at it. */
fun Modifier.tourTarget(id: String): Modifier = composed {
    DisposableEffect(id) { onDispose { Tour.targets.remove(id) } }
    onGloballyPositioned { c -> if (c.isAttached) Tour.targets[id] = c.boundsInRoot() }
}

/** Draws the tour over the whole app. Put it last in the app's root Box. */
@Composable
fun GuidedTourOverlay() {
    val step = Tour.current ?: return
    val context = androidx.compose.ui.platform.LocalContext.current
    BackHandler { Tour.skip(context) }
    val density = LocalDensity.current
    val layoutDir = LocalLayoutDirection.current
    val pad = with(density) { 6.dp.toPx() }
    // A button off screen, or not drawn right now, has an empty box: show the card in the middle.
    val raw = step.target?.let { Tour.targets[it] }?.takeIf { it.width > 1f && it.height > 1f }
    val hole = raw?.let { Rect(it.left - pad, it.top - pad, it.right + pad, it.bottom + pad) }
    val animHole by animateRectAsState(hole ?: Rect.Zero, tween(350), label = "hole")
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1100), RepeatMode.Restart), label = "pulse",
    )
    val ring = MaterialTheme.colorScheme.primary
    val ringLight = Color(0xFF8BE38F)

    Box(
        Modifier
            .fillMaxSize()
            // The dimmed screen takes every touch so nothing changes behind the guide by accident.
            .clickable(remember { MutableInteractionSource() }, indication = null) { },
    ) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            drawRect(Color.Black.copy(alpha = 0.66f))
            if (hole != null) {
                val r = CornerRadius(16.dp.toPx())
                drawRoundRect(Color.Black, animHole.topLeft, animHole.size, r, blendMode = BlendMode.Clear)
                drawRoundRect(ring, animHole.topLeft, animHole.size, r, style = Stroke(3.dp.toPx()))
                val grow = 10.dp.toPx() * pulse
                drawRoundRect(
                    ringLight.copy(alpha = 1f - pulse),
                    Offset(animHole.left - grow, animHole.top - grow),
                    Size(animHole.width + 2 * grow, animHole.height + 2 * grow),
                    CornerRadius(r.x + grow), style = Stroke(2.dp.toPx()),
                )
            }
        }

        val insets = WindowInsets.safeDrawing
        Layout(content = { TourCard(step) }) { measurables, c ->
            val card = measurables.first()
            val margin = 16.dp.roundToPx()
            val gap = 14.dp.roundToPx()
            val top = insets.getTop(this) + margin
            val bottom = c.maxHeight - insets.getBottom(this) - margin
            val left = insets.getLeft(this, layoutDir) + margin
            val right = c.maxWidth - insets.getRight(this, layoutDir) - margin
            val fullW = max(0, min(right - left, 440.dp.roundToPx()))
            val availH = max(0, bottom - top)

            var w = fullW
            var x: Int
            var y: Int
            var maxH = availH
            if (hole == null) {
                val h = min(card.maxIntrinsicHeight(w), availH)
                x = left + (right - left - w) / 2
                y = top + (availH - h) / 2
            } else {
                val h = card.maxIntrinsicHeight(w)
                val below = bottom - (hole.bottom.roundToInt() + gap)
                val above = (hole.top.roundToInt() - gap) - top
                val spaceRight = right - (hole.right.roundToInt() + gap)
                val spaceLeft = (hole.left.roundToInt() - gap) - left
                val centerX = hole.center.x.roundToInt()
                x = (centerX - w / 2).coerceIn(left, max(left, right - w))
                when {
                    h <= below -> y = hole.bottom.roundToInt() + gap
                    h <= above -> y = hole.top.roundToInt() - gap - h
                    // Wide screens (landscape, tablets): put the card beside the button.
                    max(spaceLeft, spaceRight) >= 240.dp.roundToPx() -> {
                        w = min(fullW, max(spaceLeft, spaceRight))
                        val sh = min(card.maxIntrinsicHeight(w), availH)
                        x = if (spaceRight >= spaceLeft) hole.right.roundToInt() + gap else hole.left.roundToInt() - gap - w
                        y = (hole.center.y.roundToInt() - sh / 2).coerceIn(top, max(top, bottom - sh))
                    }
                    // Otherwise use the bigger side and let the card scroll.
                    below >= above -> {
                        maxH = max(below, availH / 3)
                        y = min(hole.bottom.roundToInt() + gap, bottom - maxH)
                    }
                    else -> {
                        maxH = max(above, availH / 3)
                        y = max(top, hole.top.roundToInt() - gap - min(h, maxH))
                    }
                }
            }
            y = y.coerceIn(top, max(top, bottom))
            maxH = min(maxH, bottom - y)
            val placeable = card.measure(Constraints(minWidth = w, maxWidth = w, maxHeight = max(0, maxH)))
            layout(c.maxWidth, c.maxHeight) { placeable.place(x, y) }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun TourCard(step: TourStep) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val index = Tour.step
    val total = Tour.steps.size
    val title = tr(step.title)
    val body = tr(step.body)
    // The guide "types" its words, like a person talking. Tap the card to show all at once.
    var shown by remember(index) { mutableStateOf(0) }
    LaunchedEffect(index, body) {
        shown = 0
        while (shown < body.length) { delay(14); shown = min(body.length, shown + 2) }
    }
    val faded = MaterialTheme.colorScheme.onSurface.copy(alpha = 0f)
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = 12.dp,
        modifier = Modifier.clickable(remember { MutableInteractionSource() }, indication = null) { shown = body.length },
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(44.dp).clip(CircleShape).background(
                        Brush.linearGradient(listOf(Color(0xFF1F8443), Color(0xFF66BB6A))), CircleShape,
                    ),
                    contentAlignment = Alignment.Center,
                ) {
                    androidx.compose.foundation.Image(
                        painterResource(R.drawable.ic_launcher_foreground), null, Modifier.requiredSize(68.dp),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("FieldMate guide"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Text("${index + 1} / $total", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { Tour.skip(context) }) { Icon(Icons.Filled.Close, contentDescription = tr("Close guide")) }
            }
            LinearProgressIndicator(
                progress = { (index + 1f) / total },
                modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp).height(4.dp),
            )
            Text(
                title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(6.dp))
            Text(
                buildAnnotatedString {
                    append(body.substring(0, shown.coerceAtMost(body.length)))
                    withStyle(SpanStyle(color = faded)) { append(body.substring(shown.coerceAtMost(body.length))) }
                },
                style = MaterialTheme.typography.bodyLarge,
            )
            Spacer(Modifier.height(12.dp))
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End), verticalArrangement = Arrangement.Center) {
                if (index < total - 1) TextButton(onClick = { Tour.skip(context) }) { Text(tr("Skip for now")) }
                // On the measuring step, offer a hands-on try straight away.
                if (step.target == "new") TextButton(onClick = { MeasureLesson.request() }) { Text(tr("Try it now")) }
                if (index > 0) TextButton(onClick = { Tour.back() }) { Text(tr("Back")) }
                Spacer(Modifier.width(8.dp))
                val last = index == total - 1
                Button(onClick = { Tour.next() }) { Text(if (last) tr("Finish") else tr("Next")) }
            }
        }
    }
}
