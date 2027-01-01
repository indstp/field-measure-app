package com.fieldmate.app.ads

import android.util.Log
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.i18n.tr
import com.fieldmate.app.ui.pro.ProUi
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.LoadAdError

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

@Composable
private fun RemoveAdsLink(modifier: Modifier = Modifier) {
    Row(modifier) {
        TextButton(onClick = { ProUi.open() }) {
            Text(tr("Remove ads"), style = MaterialTheme.typography.labelMedium)
        }
    }
}
