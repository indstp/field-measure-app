package com.fieldmate.app.ui.value

import com.fieldmate.app.i18n.tr

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextDecoration
import com.fieldmate.app.data.FxRates
import com.fieldmate.app.data.Rates

/**
 * Shown when some prices were saved in another currency: says when the exchange rates are from,
 * or that the phone needs to go online once to fetch them. Links to the rates provider.
 */
@Composable
fun FxNote(rates: Rates, currencyCode: String) {
    val context = LocalContext.current
    val known = rates.perUsd.containsKey(currencyCode)
    val text = if (known) {
        (tr("Prices in other currencies are converted to") + " $currencyCode at rates of ${shortDate(rates.updatedAt)}. ${FxRates.ATTRIBUTION}")
    } else {
        "Some prices are in another currency. Go online once to convert them to $currencyCode; until then they show as saved."
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textDecoration = if (known) TextDecoration.Underline else null,
        modifier = if (known) Modifier.clickable {
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(FxRates.ATTRIBUTION_URL))) }
        } else Modifier,
    )
}
