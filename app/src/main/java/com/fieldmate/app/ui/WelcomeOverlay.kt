package com.fieldmate.app.ui

import com.fieldmate.app.i18n.tr

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldmate.app.BuildConfig
import com.fieldmate.app.R
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Branded welcome screen: a field boundary is traced across the screen with its corners popping in,
 * the pin drops into place, then the name and "Your field companion" rise in. Tap to skip.
 */
@Composable
fun WelcomeOverlay() {
    var visible by remember { mutableStateOf(true) }
    val trace = remember { Animatable(0f) }
    val pin = remember { Animatable(0f) }
    val title = remember { Animatable(0f) }
    val tagline = remember { Animatable(0f) }
    val sub = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { trace.animateTo(1f, tween(1400, easing = FastOutSlowInEasing)) }
        launch { delay(150); pin.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy, stiffness = Spring.StiffnessLow)) }
        launch { delay(550); title.animateTo(1f, tween(550, easing = FastOutSlowInEasing)) }
        launch { delay(850); tagline.animateTo(1f, tween(550, easing = FastOutSlowInEasing)) }
        launch { delay(1150); sub.animateTo(1f, tween(500, easing = LinearEasing)) }
        delay(2600)
        visible = false
    }
    AnimatedVisibility(visible = visible, exit = fadeOut(tween(450))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1F8443), Color(0xFF0E3A1E))))
                .clickable(remember { MutableInteractionSource() }, indication = null) { visible = false },
            contentAlignment = Alignment.Center,
        ) {
            // Faint field strips and a boundary being measured, like a survey drawn over farmland.
            Canvas(Modifier.fillMaxSize()) {
                val w = size.width; val h = size.height
                for (i in -3..8) {
                    val x0 = w * i / 5f
                    drawLine(Color(0x0FFFFFFF), Offset(x0, h), Offset(x0 + w * 0.6f, 0f), strokeWidth = w / 14f)
                }
                val corners = listOf(
                    Offset(w * 0.12f, h * 0.20f), Offset(w * 0.86f, h * 0.13f),
                    Offset(w * 0.92f, h * 0.80f), Offset(w * 0.20f, h * 0.88f),
                )
                val path = Path().apply {
                    moveTo(corners[0].x, corners[0].y); corners.drop(1).forEach { lineTo(it.x, it.y) }; close()
                }
                val measure = PathMeasure().apply { setPath(path, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * trace.value, partial, true)
                drawPath(
                    partial, Color(0x66B9F6CA),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round,
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(18f, 12f))),
                )
                corners.forEachIndexed { i, c ->
                    val appear = ((trace.value * 4f) - i).coerceIn(0f, 1f)
                    if (appear > 0f) {
                        drawCircle(Color(0x33FFFFFF), 14.dp.toPx() * appear, c)
                        drawCircle(Color(0xCCB9F6CA), 6.dp.toPx() * appear, c)
                    }
                }
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Image(
                    painterResource(R.drawable.ic_launcher_foreground), contentDescription = null,
                    modifier = Modifier
                        .size(170.dp)
                        .graphicsLayer {
                            scaleX = 0.6f + 0.4f * pin.value; scaleY = scaleX
                            translationY = (1f - pin.value) * -120f
                            alpha = pin.value.coerceIn(0f, 1f)
                        },
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    tr("FieldMate"), color = Color.White, fontSize = 40.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.graphicsLayer { alpha = title.value; translationY = (1f - title.value) * 40f },
                )
                Text(
                    tr("Your field companion"), color = Color(0xFFE8F5E9), fontSize = 20.sp, fontWeight = FontWeight.Medium,
                    modifier = Modifier.graphicsLayer { alpha = tagline.value; translationY = (1f - tagline.value) * 30f },
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    tr("Measure land  •  Mark corners  •  Manage KML"), color = Color(0xB3FFFFFF), fontSize = 13.sp,
                    modifier = Modifier.graphicsLayer { alpha = sub.value },
                )
            }
            Text(
                (tr("Version") + " ${BuildConfig.VERSION_NAME}"),
                color = Color(0x80FFFFFF),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp).graphicsLayer { alpha = sub.value },
            )
        }
    }
}
