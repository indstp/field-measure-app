package com.fieldmate.app.ui.map

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.fieldmate.app.data.ShapeEntity
import com.fieldmate.app.i18n.tr

/** Owner, crop, survey / khasra number and notes of one field. They appear in PDF reports and exports. */
@Composable
fun FieldDetailsDialog(
    field: ShapeEntity,
    onDismiss: () -> Unit,
    onSave: (owner: String, crop: String, surveyNo: String, notes: String) -> Unit,
) {
    var owner by remember { mutableStateOf(field.owner) }
    var crop by remember { mutableStateOf(field.crop) }
    var survey by remember { mutableStateOf(field.surveyNo) }
    var notes by remember { mutableStateOf(field.notes) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("Field details")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(survey, { survey = it }, label = { Text(tr("Survey / khasra / parcel number")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(owner, { owner = it }, label = { Text(tr("Owner")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(crop, { crop = it }, label = { Text(tr("Crop")) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(notes, { notes = it }, label = { Text(tr("Notes")) }, minLines = 2, modifier = Modifier.fillMaxWidth())
                Text(tr("These details are added to PDF reports, KML and spreadsheet exports, and backups."))
            }
        },
        confirmButton = { TextButton(onClick = { onSave(owner, crop, survey, notes) }) { Text(tr("Save")) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("Cancel")) } },
    )
}
