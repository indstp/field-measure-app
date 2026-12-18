package com.fieldmate.app.ads

import android.app.Activity
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.fieldmate.app.BuildConfig
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback
import com.google.android.ump.ConsentInformation
import com.google.android.ump.ConsentRequestParameters
import com.google.android.ump.UserMessagingPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Ads in FieldMate, kept few and out of the way. The rules:
 * - Never on the map while measuring or walking, in the GPS camera, import, sharing, or the tour.
 * - Never when the app opens, and no feature is ever locked behind an ad.
 * - Only three places: one card in My files (5+ fields), one banner at the bottom of Settings,
 *   and now and then a full-screen ad after saving a field (see [maybeShowAfterSave]).
 * - FieldMate Pro removes all of them, and the ads SDK is then never started.
 * - Ads load only after Google's consent form allows it (shown in the EU, UK and other regions that need it).
 */
object Ads {
    /** True once consent allows ads and the SDK is running. Screens also check Pro. */
    private val _ready = MutableStateFlow(false)
    val ready: StateFlow<Boolean> = _ready.asStateFlow()

    /** True when the consent provider says Settings must offer a "Privacy choices" button. */
    private val _privacyOptionsRequired = MutableStateFlow(false)
    val privacyOptionsRequired: StateFlow<Boolean> = _privacyOptionsRequired.asStateFlow()

    private val started = AtomicBoolean(false)
    private val sdkStarted = AtomicBoolean(false)
    private var interstitial: InterstitialAd? = null
    private var loadingInterstitial = false

    val nativeId: String get() = BuildConfig.ADMOB_NATIVE_ID
    val bannerId: String get() = BuildConfig.ADMOB_BANNER_ID
    private val interstitialId: String get() = BuildConfig.ADMOB_INTERSTITIAL_ID

    /** The Play build has no ads until real ad unit IDs are set at build time. */
    private val configured: Boolean get() = nativeId.isNotBlank() || bannerId.isNotBlank() || interstitialId.isNotBlank()

    /**
     * Asks for consent where needed, then starts the ads SDK. Call once the first-run screens are done.
     * Does nothing for Pro users.
     */
    fun start(activity: Activity, isPro: Boolean) {
        if (isPro || !configured || !started.compareAndSet(false, true)) return
        val consent = UserMessagingPlatform.getConsentInformation(activity)
        consent.requestConsentInfoUpdate(
            activity,
            ConsentRequestParameters.Builder().build(),
            {
                UserMessagingPlatform.loadAndShowConsentFormIfRequired(activity) {
                    _privacyOptionsRequired.value = consent.privacyOptionsRequirementStatus ==
                        ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED
                    if (consent.canRequestAds()) startSdk(activity)
                }
            },
            { /* Could not reach the consent service; use the answer saved last time, if any. */
                if (consent.canRequestAds()) startSdk(activity)
            },
        )
        // A person who already answered on an earlier day can see ads straight away.
        if (consent.canRequestAds()) startSdk(activity)
    }

    private fun startSdk(context: Context) {
        if (!sdkStarted.compareAndSet(false, true)) return
        val app = context.applicationContext
        Thread {
            MobileAds.initialize(app) { Handler(Looper.getMainLooper()).post { _ready.value = true } }
        }.start()
    }

    /** Shows Google's form to change ad privacy choices (Settings › Privacy choices). */
    fun showPrivacyOptions(activity: Activity) {
        UserMessagingPlatform.showPrivacyOptionsForm(activity) {
            val consent = UserMessagingPlatform.getConsentInformation(activity)
            if (consent.canRequestAds()) startSdk(activity)
        }
    }

    /** Pro was just bought: drop anything loaded. */
    fun onPro() {
        interstitial = null
    }

    // ---- Full-screen ad after saving a field ----

    private fun prefs(context: Context) = context.getSharedPreferences("ads", Context.MODE_PRIVATE)

    /** Remembers the first day the app was used, so the first days stay free of full-screen ads. */
    fun noteFirstUse(context: Context) {
        val p = prefs(context)
        if (!p.contains("firstUse")) p.edit().putLong("firstUse", System.currentTimeMillis()).apply()
    }

    private fun eligible(context: Context, now: Long = System.currentTimeMillis()): Boolean {
        val p = prefs(context)
        val day = now / (24 * 60 * 60 * 1000)
        val shownToday = if (p.getLong("day", -1) == day) p.getInt("shownToday", 0) else 0
        return AfterSaveRule.allowed(
            now = now,
            firstUse = p.getLong("firstUse", now),
            saves = p.getInt("saves", 0),
            lastShown = p.getLong("lastShown", 0),
            shownToday = shownToday,
        )
    }

    /** Loads a full-screen ad in the background when the next save could show one. */
    fun preloadAfterSave(context: Context, isPro: Boolean) {
        if (isPro || !_ready.value || interstitialId.isBlank() || interstitial != null || loadingInterstitial) return
        if (!eligible(context)) return
        loadingInterstitial = true
        InterstitialAd.load(context.applicationContext, interstitialId, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
            override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad; loadingInterstitial = false }
            override fun onAdFailedToLoad(error: LoadAdError) { loadingInterstitial = false }
        })
    }

    /**
     * Called after a field is saved. Counts the save and, only if every rule allows it and an ad is
     * already loaded, shows one full-screen ad. Never waits for an ad to load.
     */
    fun maybeShowAfterSave(activity: Activity, isPro: Boolean) {
        val p = prefs(activity)
        p.edit().putInt("saves", p.getInt("saves", 0) + 1).apply()
        if (isPro) return
        val ad = interstitial
        if (ad == null || !eligible(activity)) { preloadAfterSave(activity, isPro); return }
        interstitial = null
        val now = System.currentTimeMillis()
        val day = now / (24 * 60 * 60 * 1000)
        val shownToday = if (p.getLong("day", -1) == day) p.getInt("shownToday", 0) else 0
        p.edit().putLong("lastShown", now).putLong("day", day).putInt("shownToday", shownToday + 1).apply()
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() = preloadAfterSave(activity, false)
        }
        ad.show(activity)
    }
}

/** When a full-screen ad may follow a save. Kept separate so it can be unit tested. */
object AfterSaveRule {
    private const val DAY_MS = 24L * 60 * 60 * 1000
    const val FREE_DAYS = 3
    const val MIN_SAVES = 5
    const val MIN_GAP_MS = 15L * 60 * 1000
    const val MAX_PER_DAY = 2

    fun allowed(now: Long, firstUse: Long, saves: Int, lastShown: Long, shownToday: Int): Boolean =
        now - firstUse >= FREE_DAYS * DAY_MS &&
            saves >= MIN_SAVES &&
            now - lastShown >= MIN_GAP_MS &&
            shownToday < MAX_PER_DAY
}
