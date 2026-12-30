package com.fieldmate.app.ads

import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.Button
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.i18n.tr
import com.fieldmate.app.ui.pro.ProUi
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdLoader
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.nativead.NativeAd
import com.google.android.gms.ads.nativead.NativeAdOptions
import com.google.android.gms.ads.nativead.NativeAdView
import com.google.android.gms.ads.nativead.MediaView
import kotlinx.coroutines.delay

/** True when this person should see ads: no Pro, consent given and the SDK running. */
@Composable
fun adsOn(): Boolean {
    val app = LocalContext.current.applicationContext as FieldMateApp
    val pro by app.pro.isPro.collectAsStateWithLifecycle()
    val ready by Ads.ready.collectAsStateWithLifecycle()
    return ready && !pro
}

/** One small banner, sized to the space it is given. Shows nothing until an ad has loaded. */
@Composable
fun BannerAd(modifier: Modifier = Modifier, compact: Boolean = false) {
    if (!adsOn() || Ads.bannerId.isBlank()) return
    BoxWithConstraints(modifier.fillMaxWidth()) {
        // The width inside the screen's margins, not the whole screen, so no part of the ad is cut off.
        val widthDp = maxWidth.value.toInt()
        key(widthDp) {
            var loaded by remember { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                AndroidView(
                    factory = { ctx ->
                        AdView(ctx).apply {
                            adUnitId = Ads.bannerId
                            // A short banner (at most 60 dp tall), so Settings stays calm.
                            setAdSize(AdSize.getInlineAdaptiveBannerAdSize(widthDp, 60))
                            adListener = object : AdListener() {
                                override fun onAdLoaded() { loaded = true }
                                override fun onAdFailedToLoad(error: LoadAdError) = logAdFailure("Banner", error)
                            }
                            loadAd(AdRequest.Builder().build())
                        }
                    },
                    onRelease = { it.destroy() },
                )
                if (loaded) {
                    if (compact) {
                        // A pinned banner keeps its Remove ads link small, so the list loses as little room as possible.
                        Text(
                            tr("Remove ads"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.clickable { ProUi.open() }.padding(horizontal = 12.dp, vertical = 4.dp),
                        )
                    } else RemoveAdsLink()
                }
            }
        }
    }
}

private fun logAdFailure(place: String, error: LoadAdError) {
    Log.w("FieldMateAds", "$place ad did not load: code ${error.code}, ${error.message}")
}

/** Waits before asking again for a My files ad that did not load. After the last one, it stops asking. */
private val NATIVE_RETRY_MS = longArrayOf(10_000, 30_000, 60_000)

/**
 * One native ad drawn like a row of My files, clearly marked "Ad", with a Remove ads link.
 * Shows nothing until an ad has loaded, so the list never jumps around an empty box.
 * If an ad does not load, it asks again a few times while the card's place is on screen.
 */
@Composable
fun NativeAdCard(modifier: Modifier = Modifier) {
    if (!adsOn() || Ads.nativeId.isBlank()) return
    val context = LocalContext.current
    var ad by remember { mutableStateOf<NativeAd?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(failed) {
        if (failed && attempt < NATIVE_RETRY_MS.size) {
            delay(NATIVE_RETRY_MS[attempt])
            failed = false
            attempt++
        }
    }
    DisposableEffect(attempt) {
        var disposed = false
        AdLoader.Builder(context, Ads.nativeId)
            .forNativeAd { loaded -> if (disposed) loaded.destroy() else ad = loaded }
            .withAdListener(object : AdListener() {
                override fun onAdFailedToLoad(error: LoadAdError) {
                    logAdFailure("My files", error)
                    if (!disposed) failed = true
                }
            })
            .withNativeAdOptions(
                NativeAdOptions.Builder()
                    .setAdChoicesPlacement(NativeAdOptions.ADCHOICES_TOP_RIGHT)
                    // Wide pictures and videos suit a card under the list row best.
                    .setMediaAspectRatio(NativeAdOptions.NATIVE_MEDIA_ASPECT_RATIO_LANDSCAPE)
                    .build()
            )
            .build()
            .loadAd(AdRequest.Builder().build())
        onDispose { disposed = true; ad?.destroy() }
    }
    val current = ad ?: return
    val colors = MaterialTheme.colorScheme
    val onSurface = colors.onSurface.toArgb()
    val muted = colors.onSurfaceVariant.toArgb()
    val badgeBg = colors.secondaryContainer.toArgb()
    val badgeFg = colors.onSecondaryContainer.toArgb()
    val ctaBg = colors.primary.toArgb()
    val ctaFg = colors.onPrimary.toArgb()
    val adLabel = tr("Ad")
    Column(modifier.fillMaxWidth()) {
        AndroidView(
            modifier = Modifier.fillMaxWidth(),
            factory = { ctx ->
                fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), ctx.resources.displayMetrics).toInt()
                val view = NativeAdView(ctx)
                val row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                    setPadding(dp(16), dp(10), dp(16), dp(6))
                }
                val icon = ImageView(ctx).apply { layoutParams = LinearLayout.LayoutParams(dp(40), dp(40)).apply { marginEnd = dp(12) } }
                val texts = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
                }
                val top = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                val badge = TextView(ctx).apply {
                    text = adLabel
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                    setTypeface(typeface, Typeface.BOLD)
                    setTextColor(badgeFg)
                    background = GradientDrawable().apply { setColor(badgeBg); cornerRadius = dp(4).toFloat() }
                    setPadding(dp(6), dp(1), dp(6), dp(1))
                    layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { marginEnd = dp(8) }
                }
                val headline = TextView(ctx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
                    setTextColor(onSurface)
                    maxLines = 1; ellipsize = TextUtils.TruncateAt.END
                }
                top.addView(badge); top.addView(headline)
                val body = TextView(ctx).apply {
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setTextColor(muted)
                    maxLines = 2; ellipsize = TextUtils.TruncateAt.END
                }
                texts.addView(top); texts.addView(body)
                val cta = Button(ctx).apply {
                    isAllCaps = false
                    setTextColor(ctaFg)
                    background = GradientDrawable().apply { setColor(ctaBg); cornerRadius = dp(18).toFloat() }
                    minHeight = dp(36); minimumHeight = dp(36)
                    setPadding(dp(14), 0, dp(14), 0)
                    layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, dp(36)).apply { marginStart = dp(8) }
                }
                row.addView(icon); row.addView(texts); row.addView(cta)
                // AdMob requires the ad's main picture or video to be shown in a MediaView.
                val media = MediaView(ctx).apply {
                    layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(180)).apply {
                        setMargins(dp(16), dp(4), dp(16), dp(6))
                    }
                    setImageScaleType(ImageView.ScaleType.CENTER_CROP)
                }
                val column = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
                column.addView(row, MATCH_PARENT, WRAP_CONTENT)
                column.addView(media)
                view.addView(column, MATCH_PARENT, WRAP_CONTENT)
                view.mediaView = media
                view.iconView = icon
                view.headlineView = headline
                view.bodyView = body
                view.callToActionView = cta
                view
            },
            update = { view ->
                val icon = view.iconView as ImageView
                val headline = view.headlineView as TextView
                val body = view.bodyView as TextView
                val cta = view.callToActionView as Button
                headline.text = current.headline
                body.text = current.body ?: ""
                body.visibility = if (current.body.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
                cta.text = current.callToAction ?: ""
                cta.visibility = if (current.callToAction.isNullOrBlank()) android.view.View.GONE else android.view.View.VISIBLE
                icon.setImageDrawable(current.icon?.drawable)
                icon.visibility = if (current.icon == null) android.view.View.GONE else android.view.View.VISIBLE
                view.mediaView?.let { media ->
                    val content = current.mediaContent
                    media.visibility = if (content == null) android.view.View.GONE else android.view.View.VISIBLE
                    // Keep the picture's own shape, at most 180 dp tall, so the card stays small.
                    val ratio = content?.aspectRatio ?: 0f
                    val width = view.width.takeIf { it > 0 } ?: view.resources.displayMetrics.widthPixels
                    val maxH = (180 * view.resources.displayMetrics.density).toInt()
                    media.layoutParams = media.layoutParams.apply {
                        height = if (ratio > 0f) minOf(maxH, (width / ratio).toInt()) else maxH
                    }
                }
                view.setNativeAd(current)
            },
        )
        RemoveAdsLink(Modifier.padding(start = 8.dp))
    }
}

@Composable
private fun RemoveAdsLink(modifier: Modifier = Modifier) {
    Row(modifier) {
        TextButton(onClick = { ProUi.open() }) {
            Text(tr("Remove ads"), style = MaterialTheme.typography.labelMedium)
        }
    }
}
