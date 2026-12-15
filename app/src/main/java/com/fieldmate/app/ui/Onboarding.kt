package com.fieldmate.app.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pentagon
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.i18n.I18n
import com.fieldmate.app.i18n.tr
import kotlinx.coroutines.launch

private data class Page(val icon: ImageVector, val title: String, val body: String, val colors: List<Color>)

/** Three short screens shown the first time the app opens: measure, refine, share. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun Onboarding(onDone: () -> Unit) {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val settings by app.settings.settings.collectAsState()
    val pages = listOf(
        Page(
            Icons.Filled.Pentagon, tr("Measure any land"),
            tr("Tap New measurement, then tap the corners of your field on the map or walk around it with GPS. The area and perimeter appear at once, in any unit."),
            listOf(Color(0xFF2E7D32), Color(0xFF66BB6A)),
        ),
        Page(
            Icons.Filled.TouchApp, tr("Fine-tune and keep records"),
            tr("Drag corners with the zoomed view for exact placing. Number the corners, add photos, owner and survey number, and follow the land's value over time."),
            listOf(Color(0xFF1565C0), Color(0xFF42A5F5)),
        ),
        Page(
            Icons.Filled.Share, tr("Share without limits"),
            tr("Send KML, KMZ, PDF reports, Excel and more to anyone, as often as you like. Open KML files straight from WhatsApp, email or Files."),
            listOf(Color(0xFFEF6C00), Color(0xFFFFB74D)),
        ),
    )
    val pager = rememberPagerState { pages.size }
    val scope = rememberCoroutineScope()
    Surface(
        Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { },
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("FieldMate", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                TextButton(onClick = onDone) { Text(tr("Skip")) }
            }
            HorizontalPager(pager, Modifier.weight(1f)) { i ->
                val p = pages[i]
                val scale by animateFloatAsState(if (pager.currentPage == i) 1f else 0.85f, label = "scale")
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(
                        Modifier.size(170.dp).scale(scale).background(Brush.linearGradient(p.colors), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Icon(p.icon, null, Modifier.size(84.dp), tint = Color.White) }
                    Spacer(Modifier.height(32.dp))
                    Text(p.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    Text(p.body, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (i == 0) {
                        Spacer(Modifier.height(24.dp))
                        Text(tr("Language"), style = MaterialTheme.typography.labelLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                            I18n.LANGUAGES.forEach { (code, name) ->
                                FilterChip(
                                    selected = I18n.lang == code,
                                    onClick = { app.settings.update { it.copy(language = code) } },
                                    label = { Text(name.substringBefore(" (")) },
                                )
                            }
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.Center) {
                repeat(pages.size) { i ->
                    Box(
                        Modifier.padding(4.dp).size(if (pager.currentPage == i) 22.dp else 8.dp, 8.dp)
                            .background(
                                if (pager.currentPage == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                RoundedCornerShape(4.dp),
                            )
                    )
                }
            }
            val last = pager.currentPage == pages.size - 1
            Button(
                onClick = { if (last) onDone() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) { Text(if (last) tr("Start measuring") else tr("Next")) }
        }
    }
}
