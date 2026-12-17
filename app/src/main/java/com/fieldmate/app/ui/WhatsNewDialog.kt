package com.fieldmate.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.fieldmate.app.BuildConfig
import com.fieldmate.app.i18n.tr

/** The newest version's part of CHANGELOG.md, as plain lines ("- " items become "• "). */
fun latestChanges(changelog: String): String {
    val lines = changelog.lines()
    val start = lines.indexOfFirst { it.startsWith("## ") }
    if (start < 0) return ""
    val end = lines.drop(start + 1).indexOfFirst { it.startsWith("## ") }.let { if (it < 0) lines.size else start + 1 + it }
    return lines.subList(start + 1, end)
        .filter { it.isNotBlank() && !it.startsWith("### ") }
        .joinToString("\n") { if (it.startsWith("- ")) "• " + it.removePrefix("- ") else it }
        .trim()
}

/** Shown once after the app is updated: what this version adds, with a button to take the guided tour. */
@Composable
fun WhatsNewDialog(onDismiss: () -> Unit, onTour: () -> Unit) {
    val context = LocalContext.current
    val text = remember {
        runCatching { latestChanges(context.assets.open("CHANGELOG.md").bufferedReader().readText()) }.getOrDefault("")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("What's new") + " · " + BuildConfig.VERSION_NAME) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                if (text.isNotBlank()) Text(text, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = { Button(onClick = onTour) { Text(tr("Show me around")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Close")) } },
    )
}
