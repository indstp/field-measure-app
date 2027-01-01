package com.fieldmate.app.ui.map

import com.fieldmate.app.i18n.tr

import android.content.Context
import android.location.Geocoder
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CropFree
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldmate.app.geo.CoordFormat
import com.fieldmate.app.ui.tour.tourTarget
import com.fieldmate.app.geo.DistanceUnit
import com.fieldmate.app.geo.LatLng
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

private val PillShape = RoundedCornerShape(24.dp)

/** A white rounded group of map buttons, like a floating toolbar. */
@Composable
private fun Pill(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Surface(
        modifier = modifier,
        shape = PillShape,
        color = Color.White.copy(alpha = 0.96f),
        contentColor = Color(0xFF263238),
        shadowElevation = 6.dp,
    ) { Column(horizontalAlignment = Alignment.CenterHorizontally) { content() } }
}

/**
 * The map buttons on the right: a compass (only when the map is turned or tilted), map type,
 * 3D, my location and show-all in one group, then zoom in and out.
 */
@Composable
fun MapControls(
    camera: State<CameraInfo>,
    onLayers: () -> Unit,
    on3D: () -> Unit,
    onNorth: () -> Unit,
    onMyLocation: () -> Unit,
    onFitAll: (() -> Unit)?,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    modifier: Modifier = Modifier,
    onGpsCamera: (() -> Unit)? = null,
    /** Shows or hides the other saved fields while measuring; null leaves the button out. */
    onHideOthers: (() -> Unit)? = null,
    othersHidden: Boolean = false,
) {
    val cam by camera
    val turned = cam.tilt > 1f || (cam.bearing % 360f).let { it > 1f && it < 359f }
    Column(
        modifier.padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (turned) {
            Surface(
                shape = CircleShape, color = Color.White.copy(alpha = 0.96f), shadowElevation = 6.dp,
                modifier = Modifier.size(44.dp).clickable(onClick = onNorth),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Filled.Navigation, contentDescription = tr("Point north"),
                        tint = Color(0xFFE53935), modifier = Modifier.size(26.dp).rotate(-cam.bearing),
                    )
                }
            }
        }
        Pill(Modifier.tourTarget("maptools")) {
            IconButton(onClick = onLayers) { Icon(Icons.Filled.Layers, contentDescription = tr("Map type")) }
            IconButton(onClick = on3D) {
                Text(
                    if (cam.tilt > 5f) "2D" else "3D",
                    fontWeight = FontWeight.Bold, fontSize = 15.sp,
                )
            }
            IconButton(onClick = onMyLocation) {
                Icon(Icons.Filled.MyLocation, contentDescription = tr("My location"), tint = Color(0xFF1A73E8))
            }
            if (onFitAll != null) {
                IconButton(onClick = onFitAll) { Icon(Icons.Filled.CropFree, contentDescription = tr("Show all my fields")) }
            }
            if (onHideOthers != null) {
                IconButton(onClick = onHideOthers) {
                    Icon(
                        if (othersHidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                        contentDescription = if (othersHidden) tr("Show my other fields") else tr("Hide my other fields"),
                        tint = if (othersHidden) Color(0xFFC62828) else androidx.compose.material3.LocalContentColor.current,
                    )
                }
            }
        }
        if (onGpsCamera != null) {
            Pill(Modifier.tourTarget("gpscam")) {
                IconButton(onClick = onGpsCamera) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = tr("GPS camera"), tint = Color(0xFF2E7D32))
                }
            }
        }
        Pill {
            IconButton(onClick = onZoomIn) { Icon(Icons.Filled.Add, contentDescription = tr("Zoom in")) }
            HorizontalDivider(Modifier.width(28.dp))
            IconButton(onClick = onZoomOut) { Icon(Icons.Filled.Remove, contentDescription = tr("Zoom out")) }
        }
    }
}

/** A map scale bar that follows the zoom level, in metric or imperial to match the distance unit. */
@Composable
fun ScaleBar(camera: State<CameraInfo>, distanceUnit: DistanceUnit, modifier: Modifier = Modifier) {
    val cam by camera
    val density = LocalDensity.current
    // Google Maps tiles are 256 dp wide, so this is metres per dp at the map centre.
    val metresPerDp = 156543.03392 * cos(Math.toRadians(cam.lat)) / 2.0.pow(cam.zoom.toDouble())
    if (metresPerDp <= 0 || cam.tilt > 5f) return // a single scale is wrong on a tilted map
    val imperial = distanceUnit == DistanceUnit.FOOT || distanceUnit == DistanceUnit.MILE ||
        distanceUnit == DistanceUnit.YARD || distanceUnit == DistanceUnit.CHAIN
    val maxDp = 90.0
    val (lengthDp, label) = if (imperial) {
        val feet = maxDp * metresPerDp / 0.3048
        if (feet < 5280) {
            val n = nice(feet); n / 3.28084 / metresPerDp to "${fmt(n)} ft"
        } else {
            val n = nice(feet / 5280); n * 1609.344 / metresPerDp to "${fmt(n)} mi"
        }
    } else {
        val m = nice(maxDp * metresPerDp)
        m / metresPerDp to (if (m >= 1000) "${fmt(m / 1000)} km" else "${fmt(m)} m")
    }
    Column(modifier) {
        Text(
            label, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelSmall.copy(
                shadow = androidx.compose.ui.graphics.Shadow(Color.Black, Offset(1f, 1f), 3f)
            ),
        )
        Canvas(Modifier.width(lengthDp.dp).height(6.dp)) {
            val w = size.width; val h = size.height
            val sw = with(density) { 3.dp.toPx() }
            listOf(Color(0x99000000) to sw + 2f, Color.White to sw).forEach { (c, width) ->
                drawLine(c, Offset(0f, h), Offset(w, h), width, StrokeCap.Round)
                drawLine(c, Offset(0f, 0f), Offset(0f, h), width, StrokeCap.Round)
                drawLine(c, Offset(w, 0f), Offset(w, h), width, StrokeCap.Round)
            }
        }
    }
}

/** Largest 1, 2 or 5 × 10ⁿ that is not more than [v]. */
private fun nice(v: Double): Double {
    if (v <= 0) return 1.0
    val p = 10.0.pow(floor(log10(v)))
    val f = v / p
    return p * when { f >= 5 -> 5.0; f >= 2 -> 2.0; else -> 1.0 }
}

private fun fmt(v: Double) = if (v >= 1 || v == 0.0) String.format(Locale.US, "%,.0f", v) else String.format(Locale.US, "%.1f", v)

/** The round "?" button next to the search bar: opens the guided tour. */
@Composable
fun HelpButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.96f),
        contentColor = Color(0xFF2E7D32),
        shadowElevation = 6.dp,
        modifier = modifier.size(48.dp).clickable(onClick = onClick),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = tr("Guided tour"), modifier = Modifier.size(28.dp))
        }
    }
}

/** The tr("Search places or coordinates") bar shown over the map. */
@Composable
fun SearchPill(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        shape = PillShape,
        color = Color.White.copy(alpha = 0.96f),
        contentColor = Color(0xFF455A64),
        shadowElevation = 6.dp,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Search, contentDescription = null)
            Spacer(Modifier.width(10.dp))
            Text(tr("Search a place or coordinates"), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

data class PlaceResult(val title: String, val detail: String, val at: LatLng)

/** Reads "28.6139, 77.2090" style text as a position. */
fun parseLatLng(text: String): LatLng? {
    val nums = Regex("-?\\d+(?:\\.\\d+)?").findAll(text).map { it.value.toDouble() }.toList()
    if (nums.size != 2) return null
    val (a, b) = nums
    return if (a in -90.0..90.0 && b in -180.0..180.0) LatLng(a, b) else null
}

/**
 * Places for [query] from the phone's own geocoder (free, no API key, no per-search cost).
 * When [near] is given, places within about 150 km of it are listed first.
 */
@Suppress("DEPRECATION")
private suspend fun findPlaces(context: Context, query: String, near: LatLng? = null, max: Int = 8): List<PlaceResult> = withContext(Dispatchers.IO) {
    parseLatLng(query)?.let { return@withContext listOf(PlaceResult(CoordFormat.decimal(it), tr("Coordinates"), it)) }
    if (!Geocoder.isPresent()) return@withContext emptyList()
    val g = Geocoder(context, Locale.getDefault())
    val local = near?.let { c ->
        runCatching { g.getFromLocationName(query, max, c.lat - 1.4, c.lng - 1.4, c.lat + 1.4, c.lng + 1.4) }.getOrNull()
    }.orEmpty()
    val anywhere = runCatching { g.getFromLocationName(query, max) }.getOrNull().orEmpty()
    (local + anywhere).map { a ->
        val line = (0..a.maxAddressLineIndex).joinToString(", ") { a.getAddressLine(it) }
        val title = a.featureName?.takeIf { it.isNotBlank() && it != a.subThoroughfare } ?: line.substringBefore(",")
        PlaceResult(title, line.removePrefix("$title, ").ifBlank { line }, LatLng(a.latitude, a.longitude))
    }.distinctBy { String.format(Locale.US, "%.3f,%.3f", it.at.lat, it.at.lng) }.take(max)
}

private fun recentPlaces(context: Context): List<PlaceResult> = runCatching {
    val arr = org.json.JSONArray(context.getSharedPreferences("search", Context.MODE_PRIVATE).getString("recent", "[]"))
    (0 until arr.length()).map { i ->
        val o = arr.getJSONObject(i)
        PlaceResult(o.getString("t"), o.getString("d"), LatLng(o.getDouble("lat"), o.getDouble("lng")))
    }
}.getOrDefault(emptyList())

private fun rememberRecent(context: Context, r: PlaceResult) {
    val list = (listOf(r) + recentPlaces(context).filter { it.title != r.title || it.detail != r.detail }).take(8)
    val arr = org.json.JSONArray()
    list.forEach { arr.put(org.json.JSONObject().put("t", it.title).put("d", it.detail).put("lat", it.at.lat).put("lng", it.at.lng)) }
    context.getSharedPreferences("search", Context.MODE_PRIVATE).edit().putString("recent", arr.toString()).apply()
}

private enum class ItemKind { PLACE, RECENT, MINE }

/** One line in the search list. */
private data class SearchItem(val title: String, val detail: String, val at: LatLng, val kind: ItemKind = ItemKind.PLACE)

/**
 * Search for a town, village, address or typed coordinates, then fly there.
 * Everything runs on the phone at no cost: suggestions appear while typing from your own saved
 * fields and placemarks and from the phone's geocoder (places near the map view first), and recent
 * searches show when the box is empty.
 */
@Composable
fun PlaceSearchDialog(onDismiss: () -> Unit, onPick: (PlaceResult) -> Unit) {
    val context = LocalContext.current
    val dao = remember { (context.applicationContext as com.fieldmate.app.FieldMateApp).database.dao() }
    var query by remember { mutableStateOf("") }
    val recents = { recentPlaces(context).map { SearchItem(it.title, it.detail, it.at, ItemKind.RECENT) } }
    var rows by remember { mutableStateOf(recents()) }
    var busy by remember { mutableStateOf(false) }
    var searched by remember { mutableStateOf(false) }
    val focus = remember { androidx.compose.ui.focus.FocusRequester() }
    val near = LastCamera.center.takeIf { LastCamera.zoom >= 5f }?.let { LatLng(it.latitude, it.longitude) }

    fun pick(item: SearchItem) {
        val r = PlaceResult(item.title, item.detail, item.at)
        if (item.kind != ItemKind.MINE && item.detail != tr("Coordinates")) rememberRecent(context, r)
        onPick(r)
    }

    // Suggestions after a short pause in typing: your own fields first, then places.
    androidx.compose.runtime.LaunchedEffect(query) {
        val q = query.trim()
        busy = false
        if (q.isEmpty()) { rows = recents(); searched = false; busy = false; return@LaunchedEffect }
        parseLatLng(q)?.let { rows = listOf(SearchItem(CoordFormat.decimal(it), tr("Coordinates"), it)); searched = true; return@LaunchedEffect }
        kotlinx.coroutines.delay(300)
        val mine = withContext(Dispatchers.IO) {
            val shapes = runCatching { dao.getAllShapes() }.getOrDefault(emptyList())
            val fields = shapes.filter { it.name.contains(q, true) }.mapNotNull { s ->
                val pts = s.latLngs
                if (pts.isEmpty()) null
                else SearchItem(s.name, tr("My field"), LatLng(pts.sumOf { it.lat } / pts.size, pts.sumOf { it.lng } / pts.size), ItemKind.MINE)
            }
            val byId = shapes.associateBy { it.id }
            val marks = runCatching { dao.getPlacemarks(shapes.map { it.id }) }.getOrDefault(emptyList())
                .filter { it.name.contains(q, true) }
                .map { SearchItem(it.name, tr("Placemark · ") + (byId[it.shapeId]?.name ?: ""), LatLng(it.lat, it.lng), ItemKind.MINE) }
            (fields + marks).take(5)
        }
        val recentHits = recents().filter { it.title.contains(q, true) || it.detail.contains(q, true) }.take(3)
        rows = mine + recentHits
        if (q.length < 3) { searched = true; return@LaunchedEffect }
        busy = true
        val places = findPlaces(context, q, near).map { SearchItem(it.title, it.detail, it.at) }
        rows = (mine + recentHits + places).distinctBy { it.title + "|" + it.detail }
        busy = false; searched = true
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Search")) },
        text = {
            Column {
                OutlinedTextField(
                    value = query, onValueChange = { query = it },
                    placeholder = { Text(tr("Village, town, address or 28.61, 77.20")) },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = {
                        if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        else if (query.isNotEmpty()) IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, tr("Clear")) }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { rows.firstOrNull()?.let { pick(it) } }),
                    modifier = Modifier.fillMaxWidth().focusRequester(focus),
                )
                Spacer(Modifier.height(8.dp))
                if (query.isBlank() && rows.isNotEmpty()) Text(tr("Recent"), style = MaterialTheme.typography.labelMedium)
                when {
                    rows.isEmpty() && searched && !busy -> Text(
                        tr("Nothing found. Check the spelling or your internet connection."),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    rows.isNotEmpty() -> LazyColumn(Modifier.heightIn(max = 360.dp)) {
                        items(rows) { r ->
                            ListItem(
                                leadingContent = {
                                    when (r.kind) {
                                        ItemKind.RECENT -> Icon(Icons.Filled.History, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        ItemKind.MINE -> Icon(Icons.Filled.CropFree, null, tint = MaterialTheme.colorScheme.primary)
                                        ItemKind.PLACE -> Icon(Icons.Filled.Place, null, tint = Color(0xFFE53935))
                                    }
                                },
                                headlineContent = { Text(r.title, maxLines = 1) },
                                supportingContent = { if (r.detail.isNotBlank()) Text(r.detail, maxLines = 2) },
                                modifier = Modifier.clickable { pick(r) },
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}

private val placeCache = HashMap<String, String?>()

/** Town or area name near the middle of a shape, found once with the phone's geocoder. */
@Composable
fun rememberPlaceName(points: List<LatLng>): String? {
    val context = LocalContext.current
    if (points.isEmpty()) return null
    val c = LatLng(points.sumOf { it.lat } / points.size, points.sumOf { it.lng } / points.size)
    val key = String.format(Locale.US, "%.3f,%.3f", c.lat, c.lng)
    val state = androidx.compose.runtime.produceState(placeCache[key], key) {
        if (placeCache.containsKey(key)) { value = placeCache[key]; return@produceState }
        value = withContext(Dispatchers.IO) {
            runCatching {
                if (!Geocoder.isPresent()) return@runCatching null
                @Suppress("DEPRECATION")
                val a = Geocoder(context, Locale.getDefault()).getFromLocation(c.lat, c.lng, 1)?.firstOrNull() ?: return@runCatching null
                listOfNotNull(a.subLocality ?: a.locality ?: a.subAdminArea, a.adminArea).distinct().joinToString(", ").ifBlank { null }
            }.getOrNull()
        }
        placeCache[key] = value
    }
    return state.value
}
