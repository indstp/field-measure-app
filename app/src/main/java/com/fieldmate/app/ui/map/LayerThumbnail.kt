package com.fieldmate.app.ui.map

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.google.android.gms.maps.GoogleMapOptions
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.CameraPosition

/**
 * A small preview of one map type: a live, non-interactive snapshot of the place the map is showing
 * (Google lite mode, a static image with no extra cost), drawn over a FieldMate illustration that
 * also stands in while offline or loading.
 */
@Composable
fun LayerThumbnail(layer: MapLayer, modifier: Modifier = Modifier) {
    Box(modifier) {
        Canvas(Modifier.fillMaxSize()) { drawLayerArt(layer) }
        val context = LocalContext.current
        val view = remember(layer) {
            val zoom = (LastCamera.zoom - 1.5f).coerceIn(3f, 16f)
            val options = GoogleMapOptions()
                .liteMode(true)
                .mapType(layer.googleType)
                .mapToolbarEnabled(false)
                .camera(CameraPosition.fromLatLngZoom(LastCamera.center, zoom))
            MapView(context, options).apply {
                onCreate(null)
                isClickable = false
                getMapAsync { m ->
                    m.uiSettings.isMapToolbarEnabled = false
                    m.setOnMapClickListener { }
                }
            }
        }
        DisposableEffect(view) {
            view.onResume()
            onDispose { view.onPause(); view.onDestroy() }
        }
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
    }
}

private fun DrawScope.drawLayerArt(layer: MapLayer) {
    val w = size.width; val h = size.height
    fun path(vararg p: Pair<Float, Float>) = Path().apply {
        moveTo(p[0].first * w, p[0].second * h); p.drop(1).forEach { lineTo(it.first * w, it.second * h) }; close()
    }
    when (layer) {
        MapLayer.STREET -> {
            drawRect(Color(0xFFF1F3F4))
            drawPath(path(0f to 0.55f, 0.35f to 0.5f, 0.42f to 1f, 0f to 1f), Color(0xFFC8E6C9))
            drawPath(path(0.7f to 0f, 1f to 0f, 1f to 0.3f, 0.78f to 0.25f), Color(0xFFAAD3F5))
            drawLine(Color.White, Offset(0f, 0.3f * h), Offset(w, 0.45f * h), w * 0.09f, StrokeCap.Round)
            drawLine(Color.White, Offset(0.55f * w, 0f), Offset(0.62f * w, h), w * 0.07f, StrokeCap.Round)
            drawLine(Color(0xFFFFD54F), Offset(0f, 0.85f * h), Offset(w, 0.68f * h), w * 0.08f, StrokeCap.Round)
        }
        MapLayer.SATELLITE, MapLayer.HYBRID -> {
            drawRect(Color(0xFF5D6B3A))
            val fields = listOf(
                path(0f to 0f, 0.45f to 0f, 0.4f to 0.4f, 0f to 0.45f) to Color(0xFF7A8A45),
                path(0.5f to 0f, 1f to 0f, 1f to 0.35f, 0.46f to 0.42f) to Color(0xFF8D7B4E),
                path(0f to 0.52f, 0.38f to 0.48f, 0.45f to 1f, 0f to 1f) to Color(0xFF4E6B34),
                path(0.48f to 0.5f, 1f to 0.42f, 1f to 1f, 0.52f to 1f) to Color(0xFF9C8A5C),
            )
            fields.forEach { (p, c) -> drawPath(p, c) }
            drawLine(Color(0xFF6D5B45), Offset(0.43f * w, 0f), Offset(0.49f * w, h), w * 0.05f)
            if (layer == MapLayer.HYBRID) {
                drawLine(Color(0xFFFFD54F), Offset(0f, 0.47f * h), Offset(w, 0.38f * h), w * 0.06f, StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.9f), Offset(0.46f * w, 0f), Offset(0.5f * w, h), w * 0.025f)
                drawCircle(Color(0xFFE53935), w * 0.07f, Offset(0.72f * w, 0.7f * h))
                drawCircle(Color.White, w * 0.03f, Offset(0.72f * w, 0.7f * h))
            }
        }
        MapLayer.TERRAIN -> {
            drawRect(Color(0xFFE8F0E3))
            val c = Offset(0.55f * w, 0.45f * h)
            for (i in 5 downTo 1) {
                drawOval(
                    if (i % 2 == 0) Color(0xFFD5E4C8) else Color(0xFFDCE8D0),
                    topLeft = Offset(c.x - i * 0.16f * w, c.y - i * 0.11f * h),
                    size = androidx.compose.ui.geometry.Size(i * 0.32f * w, i * 0.22f * h),
                )
                drawOval(
                    Color(0xFFB0A48A), style = Stroke(w * 0.012f),
                    topLeft = Offset(c.x - i * 0.16f * w, c.y - i * 0.11f * h),
                    size = androidx.compose.ui.geometry.Size(i * 0.32f * w, i * 0.22f * h),
                )
            }
            drawLine(Color.White, Offset(0f, 0.9f * h), Offset(w, 0.75f * h), w * 0.06f, StrokeCap.Round)
        }
    }
}
