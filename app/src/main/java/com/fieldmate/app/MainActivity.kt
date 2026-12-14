package com.fieldmate.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fieldmate.app.ui.library.LibraryScreen
import com.fieldmate.app.ui.map.MapScreen
import com.fieldmate.app.ui.settings.SettingsScreen
import com.fieldmate.app.ui.theme.FieldMateTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIncoming(intent)
        setContent { FieldMateTheme { AppRoot() } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncoming(intent)
    }

    /** Imports KML/KMZ files opened or shared from other apps (WhatsApp, Files, Gmail...). */
    private fun handleIncoming(intent: Intent?) {
        intent ?: return
        val uris: List<Uri> = when (intent.action) {
            Intent.ACTION_VIEW -> listOfNotNull(intent.data)
            Intent.ACTION_SEND -> listOfNotNull(streamExtra(intent))
            Intent.ACTION_SEND_MULTIPLE -> streamListExtra(intent)
            else -> emptyList()
        }
        if (uris.isEmpty()) return
        val app = application as FieldMateApp
        lifecycleScope.launch {
            val r = app.transfer.import(uris)
            Toast.makeText(
                this@MainActivity,
                "Imported ${r.shapes} shape(s)" + if (r.failed > 0) ", ${r.failed} file(s) failed" else "",
                Toast.LENGTH_LONG,
            ).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun streamExtra(intent: Intent): Uri? =
        if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableExtra(Intent.EXTRA_STREAM)

    @Suppress("DEPRECATION")
    private fun streamListExtra(intent: Intent): List<Uri> =
        (if (Build.VERSION.SDK_INT >= 33) intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)) ?: emptyList()
}

private object Routes {
    const val MEASURE = "measure"
    const val FILES = "files"
    const val SETTINGS = "settings"
}

@androidx.compose.runtime.Composable
private fun AppRoot() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: ""

    fun goTab(target: String) {
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = route.startsWith(Routes.MEASURE),
                    onClick = { goTab(Routes.MEASURE) },
                    icon = { Icon(Icons.Filled.Map, contentDescription = null) },
                    label = { Text("Measure") },
                )
                NavigationBarItem(
                    selected = route == Routes.FILES,
                    onClick = { goTab(Routes.FILES) },
                    icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                    label = { Text("My files") },
                )
                NavigationBarItem(
                    selected = route == Routes.SETTINGS,
                    onClick = { goTab(Routes.SETTINGS) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text("Settings") },
                )
            }
        },
    ) { padding ->
        val bottom = PaddingValues(bottom = padding.calculateBottomPadding())
        NavHost(
            nav,
            startDestination = Routes.MEASURE,
            modifier = Modifier.padding(bottom).consumeWindowInsets(bottom),
        ) {
            composable(Routes.MEASURE) { MapScreen(shapeId = null) }
            composable(
                "${Routes.MEASURE}/{shapeId}",
                arguments = listOf(navArgument("shapeId") { type = NavType.LongType }),
            ) { entry ->
                MapScreen(shapeId = entry.arguments?.getLong("shapeId"))
            }
            composable(Routes.FILES) {
                LibraryScreen(onOpenShape = { id -> nav.navigate("${Routes.MEASURE}/$id") })
            }
            composable(Routes.SETTINGS) { SettingsScreen() }
        }
    }
}
