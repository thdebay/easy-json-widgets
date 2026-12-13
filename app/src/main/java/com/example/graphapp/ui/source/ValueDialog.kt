package com.example.graphapp.ui.source

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.graphapp.R
import com.example.graphapp.ui.common.rememberValueFormatter
import kotlinx.serialization.json.JsonElement

private val DECIMAL_CHOICES = listOf<Int?>(null, 0, 1, 2, 3)

// Unités courantes, en un toucher : « ° » demande un appui long sur la
// plupart des claviers de téléphone.
private val UNIT_SUGGESTIONS = listOf("°C", "°F", "%", "ppm", "W", "kWh", "V", "A")

/** Réglage d'une valeur choisie : libellé, unité, décimales, avec l'aperçu du résultat. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ValueDialog(
    dialog: ValueDialogState,
    json: JsonElement?,
    onChange: (ValueDialogState) -> Unit,
    onConfirm: () -> Unit,
    onRemove: () -> Unit,
    onDismiss: () -> Unit,
) {
    val formatter = rememberValueFormatter()
    val preview = json?.let { formatter.format(dialog.path.resolve(it), dialog.decimals, dialog.unit) } ?: "—"
    val isNew = dialog.valueId == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(if (isNew) R.string.value_dialog_add else R.string.value_dialog_edit)) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = dialog.path.toDisplayString().ifEmpty { stringResource(R.string.tree_root) },
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // Aperçu, tel que la valeur apparaîtra.
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHighest, shape = MaterialTheme.shapes.medium) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                    ) {
                        Text(
                            text = dialog.label.ifBlank { "…" },
                            style = MaterialTheme.typography.bodyLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(16.dp))
                        Text(preview, style = MaterialTheme.typography.titleLarge)
                    }
                }
                OutlinedTextField(
                    value = dialog.label,
                    onValueChange = { onChange(dialog.copy(label = it)) },
                    label = { Text(stringResource(R.string.field_label)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Next,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = dialog.unit,
                    onValueChange = { onChange(dialog.copy(unit = it)) },
                    label = { Text(stringResource(R.string.field_unit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { if (dialog.label.isNotBlank()) onConfirm() }),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (dialog.isNumber) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        UNIT_SUGGESTIONS.forEach { unit ->
                            val selected = dialog.unit.trim() == unit
                            FilterChip(
                                selected = selected,
                                onClick = { onChange(dialog.copy(unit = if (selected) "" else unit)) },
                                label = { Text(unit) },
                            )
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.field_decimals), style = MaterialTheme.typography.labelLarge)
                        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                            DECIMAL_CHOICES.forEachIndexed { index, choice ->
                                SegmentedButton(
                                    selected = dialog.decimals == choice,
                                    onClick = { onChange(dialog.copy(decimals = choice)) },
                                    shape = SegmentedButtonDefaults.itemShape(index, DECIMAL_CHOICES.size),
                                    // Sans coche : cinq segments étroits n'ont pas la place.
                                    icon = {},
                                    label = { Text(choice?.toString() ?: stringResource(R.string.decimals_auto)) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = dialog.label.isNotBlank()) {
                Text(stringResource(if (isNew) R.string.action_add else R.string.action_save))
            }
        },
        dismissButton = {
            Row {
                if (!isNew) {
                    TextButton(
                        onClick = onRemove,
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(R.string.action_remove))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) }
            }
        },
    )
}
