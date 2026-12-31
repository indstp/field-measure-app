import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

// The Google Maps key comes from local.properties (MAPS_API_KEY=...) on a computer,
// or from the MAPS_API_KEY GitHub Actions secret in CI. It is never committed.
val localProps = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}
val mapsApiKey: String = localProps.getProperty("MAPS_API_KEY") ?: System.getenv("MAPS_API_KEY") ?: ""

// Release signing (Play Store upload key). Provided by CI secrets or local.properties; never committed.
fun secret(name: String): String? = localProps.getProperty(name) ?: System.getenv(name)
val releaseKeystore: String? = secret("RELEASE_KEYSTORE_FILE")

// AdMob. Test builds always use Google's sample IDs, so taps on our own ads never count.
// The Play build uses FieldMate's own IDs below. These are not secret (they ship inside every app);
// local.properties or CI secrets with the same names override them. A blank unit shows no ad there.
val testAdmobAppId = "ca-app-pub-3940256099942544~3347511713"
val testAdmobUnits = mapOf(
    "ADMOB_BANNER_ID" to "ca-app-pub-3940256099942544/9214589741",
    "ADMOB_INTERSTITIAL_ID" to "ca-app-pub-3940256099942544/1033173712",
)
val fieldmateAdmob = mapOf(
    "ADMOB_APP_ID" to "ca-app-pub-6116083305609886~7360514913",
    "ADMOB_BANNER_ID" to "ca-app-pub-6116083305609886/1313981314",
    "ADMOB_INTERSTITIAL_ID" to "ca-app-pub-6116083305609886/4491322347",
)
fun adSetting(name: String): String = secret(name)?.takeIf { it.isNotBlank() } ?: fieldmateAdmob[name].orEmpty()
val admobAppId: String = adSetting("ADMOB_APP_ID").ifBlank { testAdmobAppId }

// Tester build: a Play-signed release build for the internal or closed testing track that shows
// only Google's test ads, so testers' views and taps never count as real ad traffic.
// Turn it on with `-PtesterBuild=true`, or TESTER_BUILD=true in local.properties or the environment.
// Never promote a tester build to production: build production again without the flag.
// Its version name ends in "-testads" so it is easy to tell apart in Play Console.
val testerBuild: Boolean = listOf(
    findProperty("testerBuild")?.toString(),
    secret("TESTER_BUILD"),
).any { it?.trim().equals("true", ignoreCase = true) }

val releaseTask = gradle.startParameter.taskNames.any { it.contains("Release") }
if (releaseTask && testerBuild) {
    logger.warn("w: TESTER BUILD: this release build shows Google's test ads only. Upload it to a testing track, never to production.")
} else if (releaseTask) {
    val blank = listOf("ADMOB_BANNER_ID", "ADMOB_INTERSTITIAL_ID").filter { adSetting(it).isBlank() }
    if (blank.isNotEmpty()) logger.warn("w: Play build has no AdMob ID for ${blank.joinToString()}; that ad spot stays empty.")
}
fun adUnit(name: String): String = adSetting(name)
fun releaseAdUnit(name: String): String = if (testerBuild) testAdmobUnits.getValue(name) else adUnit(name)
val releaseAdmobAppId: String = if (testerBuild) testAdmobAppId else admobAppId

// App version: bump these for every release and add an entry to CHANGELOG.md.
val appVersionCode = 19
val appVersionName = "0.10.0"

android {
    namespace = "com.fieldmate.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.himoralabs.fieldmate"
        minSdk = 26
        targetSdk = 36
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        versionCode = appVersionCode
        versionName = appVersionName
        manifestPlaceholders["MAPS_API_KEY"] = mapsApiKey
    }

    signingConfigs {
        // A fixed debug key kept in the repo so every test build can be installed
        // over the previous one without uninstalling. Not for Play Store releases.
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (releaseKeystore != null && file(releaseKeystore).exists()) {
            create("release") {
                storeFile = file(releaseKeystore)
                storePassword = secret("RELEASE_KEYSTORE_PASSWORD")
                keyAlias = secret("RELEASE_KEY_ALIAS")
                keyPassword = secret("RELEASE_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
            manifestPlaceholders["ADMOB_APP_ID"] = testAdmobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${testAdmobUnits.getValue("ADMOB_BANNER_ID")}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${testAdmobUnits.getValue("ADMOB_INTERSTITIAL_ID")}\"")
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            if (testerBuild) versionNameSuffix = "-testads"
            manifestPlaceholders["ADMOB_APP_ID"] = releaseAdmobAppId
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${releaseAdUnit("ADMOB_BANNER_ID")}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${releaseAdUnit("ADMOB_INTERSTITIAL_ID")}\"")
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

// Ship CHANGELOG.md inside the app so "What's new" always matches the build.
val copyChangelog by tasks.registering(Copy::class) {
    from(rootProject.file("CHANGELOG.md"))
    into(layout.buildDirectory.dir("generated/changelog"))
}
android.sourceSets["main"].assets.srcDir(layout.buildDirectory.dir("generated/changelog"))
tasks.named("preBuild") { dependsOn(copyChangelog) }

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("org.locationtech.jts:jts-core:1.19.0")
    implementation("androidx.exifinterface:exifinterface:1.3.7")
    // Google Play in-app review prompt (free).
    implementation("com.google.android.play:review:2.0.2")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.navigation:navigation-compose:2.8.5")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("com.google.android.gms:play-services-maps:19.0.0")

    // In-app camera for the GPS camera (live stamp over the viewfinder).
    val cameraX = "1.4.1"
    implementation("androidx.camera:camera-camera2:$cameraX")
    implementation("androidx.camera:camera-lifecycle:$cameraX")
    implementation("androidx.camera:camera-view:$cameraX")

    // Ads (AdMob) with Google's consent form, and Google Play Billing for the ad-free FieldMate Pro.
    // 25.x is built with Kotlin 2.3+ and needs a newer Kotlin than this project uses; 24.4 works with Kotlin 2.1.
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    implementation("com.google.android.ump:user-messaging-platform:3.2.0")
    implementation("com.android.billingclient:billing:8.3.0")

    // Reads printed coordinates from a photo, on the phone (free, no API key). The bundled version works offline
    // from the first use, which matters in a field without signal.
    implementation("com.google.mlkit:text-recognition:16.0.1")

    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
}
