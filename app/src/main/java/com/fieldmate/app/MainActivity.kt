package com.fieldmate.app

import com.fieldmate.app.i18n.tr
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import com.fieldmate.app.ui.WelcomeOverlay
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
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fieldmate.app.ui.importer.ImportScreen
import com.fieldmate.app.ui.library.LibraryScreen
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.ui.map.MapScreen
import com.fieldmate.app.ui.settings.SettingsScreen
import com.fieldmate.app.ui.theme.FieldMateTheme
import com.fieldmate.app.ui.tour.tourTarget

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIncoming(intent)
        // Test builds only: "adb shell am start ... --ei demo_lesson_step N" opens the practice field at step N,
        // skipping the first-run screens, so an emulator script can take screenshots of every step.
        if (BuildConfig.DEBUG && savedInstanceState == null) intent?.getIntExtra("demo_lesson_step", -1)?.takeIf { it >= 0 }?.let { n ->
            getSharedPreferences("intro", MODE_PRIVATE).edit().putBoolean("done", true).apply()
            getSharedPreferences("tour", MODE_PRIVATE).edit().putBoolean("seen", true).apply()
            getSharedPreferences("whats_new", MODE_PRIVATE).edit().putInt("seenVersion", BuildConfig.VERSION_CODE).apply()
            getSharedPreferences("measure_lesson", MODE_PRIVATE).edit().putBoolean("seen", true).apply()
            com.fieldmate.app.ui.tour.MeasureLesson.debugStep = n
        }
        setContent {
            val appSettings by (application as FieldMateApp).settings.settings.collectAsStateWithLifecycle()
            val direction = if (com.fieldmate.app.i18n.I18n.isRtl) androidx.compose.ui.unit.LayoutDirection.Rtl
                else androidx.compose.ui.unit.LayoutDirection.Ltr
            androidx.compose.runtime.CompositionLocalProvider(androidx.compose.ui.platform.LocalLayoutDirection provides direction) {
            FieldMateTheme(appSettings.theme) {
                Box {
                    AppRoot()
                    com.fieldmate.app.ui.camera.GpsCameraOverlay()
                    val prefs = remember { getSharedPreferences("intro", MODE_PRIVATE) }
                    var showIntro by remember { mutableStateOf(!prefs.getBoolean("done", false)) }
                    // Only a brand-new install gets the tour by itself; people updating the app don't.
                    val newUser by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(!prefs.getBoolean("done", false)) }
                    // Ads (and the consent form where the law needs it) start only after the first-run screens.
                    val isPro by (application as FieldMateApp).pro.isPro.collectAsStateWithLifecycle()
                    androidx.compose.runtime.LaunchedEffect(showIntro, isPro) {
                        if (!showIntro && !isPro) com.fieldmate.app.ads.Ads.start(this@MainActivity, isPro = false)
                    }
                    com.fieldmate.app.ui.pro.ProDialogHost()
                    if (showIntro) com.fieldmate.app.ui.Onboarding(onDone = {
                        prefs.edit().putBoolean("done", true).apply(); showIntro = false
                    })
                    var crash by remember { mutableStateOf(CrashNotes.pending(this@MainActivity)) }
                    crash?.let { report ->
                        androidx.compose.material3.AlertDialog(
                            onDismissRequest = { CrashNotes.clear(this@MainActivity); crash = null },
                            title = { Text(tr("Sorry, FieldMate closed unexpectedly")) },
                            text = { Text(tr("A short technical note about the problem was saved on this phone. Sending it to the developer helps fix it. It contains no fields or personal data.")) },
                            confirmButton = {
                                androidx.compose.material3.TextButton(onClick = {
                                    CrashNotes.share(this@MainActivity, report); CrashNotes.clear(this@MainActivity); crash = null
                                }) { Text(tr("Send report")) }
                            },
                            dismissButton = {
                                androidx.compose.material3.TextButton(onClick = { CrashNotes.clear(this@MainActivity); crash = null }) { Text(tr("Not now")) }
                            },
                        )
                    }
                    // The guided tour opens by itself only once, for a new user right after the intro. It is
                    // marked as seen as soon as it opens, so closing it early or reopening the app never
                    // shows it again. Anyone can still open it from the "?" button on the map or Settings.
                    val tourPrefs = remember { getSharedPreferences("tour", MODE_PRIVATE) }
                    LaunchedEffect(showIntro) {
                        if (!newUser && !tourPrefs.getBoolean("seen", false)) tourPrefs.edit().putBoolean("seen", true).apply()
                        if (newUser && !showIntro && !tourPrefs.getBoolean("seen", false)) {
                            kotlinx.coroutines.delay(800) // let the map settle after the intro closes
                            if ((application as FieldMateApp).pendingImport.value.isEmpty() && !com.fieldmate.app.ui.tour.Tour.active) {
                                tourPrefs.edit().putBoolean("seen", true).apply()
                                com.fieldmate.app.ui.tour.Tour.start()
                            }
                        }
                    }
                    // After an update, people who already used the app see "What's new" once for that version.
                    // New installs get the intro and the tour instead, so they skip it.
                    val versionPrefs = remember { getSharedPreferences("whats_new", MODE_PRIVATE) }
                    var showWhatsNew by remember { mutableStateOf(false) }
                    LaunchedEffect(Unit) {
                        if (versionPrefs.getInt("seenVersion", 0) >= BuildConfig.VERSION_CODE) return@LaunchedEffect
                        if (newUser) { versionPrefs.edit().putInt("seenVersion", BuildConfig.VERSION_CODE).apply(); return@LaunchedEffect }
                        if (savedInstanceState == null) kotlinx.coroutines.delay(3100) // after the welcome animation
                        showWhatsNew = true
                    }
                    if (showWhatsNew) {
                        val close = { versionPrefs.edit().putInt("seenVersion", BuildConfig.VERSION_CODE).apply(); showWhatsNew = false }
                        com.fieldmate.app.ui.WhatsNewDialog(
                            onDismiss = close,
                            onTour = { close(); com.fieldmate.app.ui.tour.Tour.start() },
                        )
                    }
                    com.fieldmate.app.ui.tour.MeasureLessonRing()
                    com.fieldmate.app.ui.tour.GuidedTourOverlay()
                    if (savedInstanceState == null) WelcomeOverlay()
                }
            }
            }
        }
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
        (application as FieldMateApp).requestImport(uris)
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
    const val IMPORT = "import"
}

@androidx.compose.runtime.Composable
private fun AppRoot() {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val route = backStack?.destination?.route ?: ""
    val app = androidx.compose.ui.platform.LocalContext.current.applicationContext as FieldMateApp
    val pending by app.pendingImport.collectAsStateWithLifecycle()
    LaunchedEffect(pending) {
        if (pending.isNotEmpty() && nav.currentDestination?.route != Routes.IMPORT) {
            com.fieldmate.app.ui.tour.Tour.stop()
            nav.navigate(Routes.IMPORT)
        }
    }

    fun goTab(target: String) {
        nav.navigate(target) {
            popUpTo(nav.graph.findStartDestination().id) { saveState = true }
            launchSingleTop = true
            restoreState = true
        }
    }

    // The guided tour moves between the tabs it talks about.
    val tourStep = com.fieldmate.app.ui.tour.Tour.current
    LaunchedEffect(tourStep?.tab) {
        val tab = tourStep?.tab ?: return@LaunchedEffect
        val target = when (tab) {
            com.fieldmate.app.ui.tour.TourTab.MEASURE -> Routes.MEASURE
            com.fieldmate.app.ui.tour.TourTab.FILES -> Routes.FILES
            com.fieldmate.app.ui.tour.TourTab.SETTINGS -> Routes.SETTINGS
        }
        val now = nav.currentDestination?.route ?: ""
        if (if (target == Routes.MEASURE) !now.startsWith(Routes.MEASURE) else now != target) goTab(target)
    }

    // The measuring lesson happens on the map.
    LaunchedEffect(com.fieldmate.app.ui.tour.MeasureLesson.pendingStart) {
        if (com.fieldmate.app.ui.tour.MeasureLesson.pendingStart && !(nav.currentDestination?.route ?: "").startsWith(Routes.MEASURE)) goTab(Routes.MEASURE)
    }

    Scaffold(
        bottomBar = {
            if (route != Routes.IMPORT) NavigationBar {
                NavigationBarItem(
                    selected = route.startsWith(Routes.MEASURE),
                    onClick = { goTab(Routes.MEASURE) },
                    icon = { Icon(Icons.Filled.Map, contentDescription = null) },
                    label = { Text(tr("Measure")) },
                )
                NavigationBarItem(
                    selected = route == Routes.FILES,
                    onClick = { goTab(Routes.FILES) },
                    icon = { Icon(Icons.Filled.Folder, contentDescription = null) },
                    label = { Text(tr("My files")) },
                    modifier = Modifier.tourTarget("tab_files"),
                )
                NavigationBarItem(
                    selected = route == Routes.SETTINGS,
                    onClick = { goTab(Routes.SETTINGS) },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                    label = { Text(tr("Settings")) },
                    modifier = Modifier.tourTarget("tab_settings"),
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
                // Open the field as part of the Measure tab. Pushing it on top of My files made the
                // saved My files tab come back with the map on top, so My files seemed not to open.
                LibraryScreen(onOpenShape = { id ->
                    nav.navigate("${Routes.MEASURE}/$id") {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true
                    }
                })
            }
            composable(Routes.SETTINGS) { SettingsScreen() }
            composable(Routes.IMPORT) {
                ImportScreen(
                    onClose = { nav.popBackStack() },
                    onDone = {
                        nav.popBackStack()
                        goTab(Routes.FILES)
                    },
                )
            }
        }
    }
}
