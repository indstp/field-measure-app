package com.fieldmate.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fieldmate.app.BuildConfig
import com.fieldmate.app.R
import kotlinx.coroutines.delay

/** Branded welcome screen shown briefly when the app starts. */
@Composable
fun WelcomeOverlay() {
    var visible by remember { mutableStateOf(true) }
    var showText by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        showText = true
        delay(1300)
        visible = false
    }
    AnimatedVisibility(visible = visible, exit = fadeOut(tween(400))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Brush.verticalGradient(listOf(Color(0xFF1E7A3C), Color(0xFF0F3D20)))),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Box(
                    Modifier
                        .size(120.dp)
                        .clip(RoundedCornerShape(32.dp))
                        .background(Color(0x22FFFFFF)),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(R.drawable.ic_launcher_foreground), contentDescription = null, modifier = Modifier.size(150.dp))
                }
                Spacer(Modifier.height(20.dp))
                AnimatedVisibility(showText, enter = fadeIn(tween(500)) + scaleIn(tween(500), initialScale = 0.9f)) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("FieldMate", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
                        Text("Your field companion", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Medium)
                        Text("Measure land · Mark corners · Manage KML", color = Color(0xB3FFFFFF), fontSize = 13.sp)
                    }
                }
            }
            Text(
                "Version ${BuildConfig.VERSION_NAME}",
                color = Color(0x99FFFFFF),
                fontSize = 12.sp,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 48.dp),
            )
        }
    }
}
