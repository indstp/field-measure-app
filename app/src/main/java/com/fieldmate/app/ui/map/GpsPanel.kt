package com.fieldmate.app.ui.map

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fieldmate.app.i18n.tr
import kotlin.math.roundToInt

/** Quality of a GPS fix, from its accuracy radius in metres. */
private fun quality(acc: Float?): Pair<String, Color> = when {
    acc == null -> tr("Waiting for GPS…") to Color(0xFF757575)
    acc <= 5f -> tr("Excellent") to Color(0xFF2E7D32)
    acc <= 10f -> tr("Good") to Color(0xFF558B2F)
    acc <= 25f -> tr("Fair") to Color(0xFFF9A825)
    else -> tr("Weak, points paused") to Color(0xFFC62828)
}

/**
 * Walk-to-measure controls: live GPS accuracy, auto-tracking or corner-by-corner mode,
 * pause / resume, and the area or length so far.
 */
@Composable
fun GpsPanel(
    accuracy: Float?,
    recording: Boolean,
    cornersOnly: Boolean,
    points: Int,
    readout: String,
    onPause: () -> Unit,
    onCornersOnly: (Boolean) -> Unit,
    onAddCorner: () -> Unit,
    onUndo: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val (label, color) = quality(accuracy)
    Surface(
        modifier.padding(12.dp).fillMaxWidth().navigationBarsPadding(),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 3.dp,
        shadowElevation = 8.dp,
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).background(color, CircleShape))
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        "GPS " + (accuracy?.let { "±" + it.roundToInt() + " m · " } ?: "") + label,
                        fontWeight = FontWeight.SemiBold, color = color,
                    )
                    Text(
                        tr("Points") + ": $points" + if (points > 0) "  ·  $readout" else "",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onUndo, enabled = points > 0) { Icon(Icons.AutoMirrored.Filled.Undo, tr("Undo")) }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = !cornersOnly, onClick = { onCornersOnly(false) }, label = { Text(tr("Track my path")) })
                FilterChip(selected = cornersOnly, onClick = { onCornersOnly(true) }, label = { Text(tr("Corners only")) })
            }
            Text(
                if (cornersOnly) tr("Stand on each corner and press Add corner.")
                else if (recording) tr("Walk along the boundary. Points are added as you move.")
                else tr("Paused. Press Resume to continue."),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (cornersOnly) {
                    Button(onClick = onAddCorner, enabled = accuracy != null && accuracy <= 25f, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Filled.AddLocationAlt, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Add corner"))
                    }
                } else {
                    Button(onClick = onPause, modifier = Modifier.weight(1f)) {
                        Icon(if (recording) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp)); Text(if (recording) tr("Pause") else tr("Resume"))
                    }
                }
                FilledTonalButton(onClick = onStop) {
                    Icon(Icons.Filled.Stop, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Finish"))
                }
            }
        }
    }
}
