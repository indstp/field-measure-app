package com.fieldmate.app.ui.pro

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fieldmate.app.FieldMateApp
import com.fieldmate.app.billing.ProStore
import com.fieldmate.app.i18n.tr

/** Opens the FieldMate Pro screen from anywhere (Settings, the Remove ads link on an ad). */
object ProUi {
    var visible by mutableStateOf(false)
        private set
    fun open() { visible = true }
    fun close() { visible = false }
}

fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) { if (c is Activity) return c; c = c.baseContext }
    return null
}

/** Shown once at the app's root; appears when [ProUi.open] is called. */
@Composable
fun ProDialogHost() {
    if (!ProUi.visible) return
    val context = LocalContext.current
    val app = context.applicationContext as FieldMateApp
    val isPro by app.pro.isPro.collectAsStateWithLifecycle()
    val offers by app.pro.offers.collectAsStateWithLifecycle()
    val note by app.pro.note.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { app.pro.start() }

    AlertDialog(
        onDismissRequest = { ProUi.close() },
        title = { Text(if (isPro) tr("You have FieldMate Pro") else tr("FieldMate Pro")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (isPro) {
                    Text(tr("Thank you for supporting FieldMate! There are no ads in the app."))
                } else {
                    Text(tr("Every tool in FieldMate stays free. Pro removes the ads and supports the app's development."))
                    Column(Modifier.padding(vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Benefit(tr("No ads anywhere in the app"))
                        Benefit(tr("Works offline once bought"))
                        Benefit(tr("Comes back on a new phone with the same Google account"))
                    }
                    if (offers.isEmpty()) {
                        Text(
                            tr("Loading prices from Google Play…"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    offers.forEach { offer ->
                        val label = when (offer.period) {
                            ProStore.Period.MONTH -> offer.price + " " + tr("per month")
                            ProStore.Period.YEAR -> offer.price + " " + tr("per year")
                            ProStore.Period.LIFETIME -> offer.price + " " + tr("once, for life")
                        }
                        val buy = { context.findActivity()?.let { app.pro.buy(it, offer) }; Unit }
                        if (offer.period == ProStore.Period.YEAR) {
                            Button(onClick = buy, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(label) }
                        } else {
                            OutlinedButton(onClick = buy, modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp)) { Text(label) }
                        }
                    }
                    if (offers.any { it.period != ProStore.Period.LIFETIME }) {
                        Text(
                            tr("Subscriptions renew automatically. Cancel any time in Google Play › Subscriptions."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                note?.let {
                    Text(tr(it), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 8.dp))
                }
            }
        },
        confirmButton = { TextButton(onClick = { ProUi.close() }) { Text(tr("Close")) } },
        dismissButton = if (isPro) null else {
            { TextButton(onClick = { app.pro.restore() }) { Text(tr("Restore purchase")) } }
        },
    )
}

@Composable
private fun Benefit(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
        Text(text, modifier = Modifier.padding(start = 8.dp))
    }
}
