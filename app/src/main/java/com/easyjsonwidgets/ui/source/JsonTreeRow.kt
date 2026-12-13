package com.easyjsonwidgets.ui.source

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.easyjsonwidgets.R
import com.easyjsonwidgets.data.JsonPath
import com.easyjsonwidgets.data.TreeRow
import com.easyjsonwidgets.ui.theme.EasyJsonWidgetsTheme
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

// Au-delà, le décalage mangerait toute la largeur de l'écran.
private const val MAX_INDENT_LEVEL = 6

/**
 * Une ligne de l'arbre JSON : clé et valeur, ou clé et nombre d'enfants pour
 * un objet ou un tableau, qui se déplie au toucher.
 */
@Composable
fun JsonTreeRow(row: TreeRow, chosen: Boolean, onClick: () -> Unit) {
    val actionLabel = stringResource(
        when {
            !row.isContainer -> R.string.action_choose_value
            row.expanded -> R.string.action_collapse
            else -> R.string.action_expand
        },
    )
    val chosenDescription = stringResource(R.string.state_chosen)
    val highlight = if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = actionLabel, onClick = onClick)
            .semantics { if (chosen) stateDescription = chosenDescription }
            .heightIn(min = 48.dp)
            .padding(start = 16.dp + 20.dp * row.depth.coerceAtMost(MAX_INDENT_LEVEL), end = 16.dp),
    ) {
        if (row.isContainer) {
            Icon(
                painter = painterResource(if (row.expanded) R.drawable.ic_expand_more else R.drawable.ic_chevron_right),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        } else {
            Spacer(Modifier.size(20.dp))
        }
        Spacer(Modifier.width(8.dp))
        // La clé prend la place restante ; la valeur, mesurée d'abord, reste
        // ainsi calée à droite quelle que soit la longueur de la clé.
        Text(
            text = row.name ?: stringResource(R.string.tree_root),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            // Valeur telle qu'en JSON : les textes gardent leurs guillemets,
            // ce qui les distingue des nombres.
            text = if (row.isContainer) containerSummary(row) else row.element.toString(),
            style = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
            color = highlight,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(max = 180.dp),
        )
        if (chosen) {
            Spacer(Modifier.width(8.dp))
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = highlight,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

private fun containerSummary(row: TreeRow): String =
    if (row.element is JsonObject) "{${row.childCount}}" else "[${row.childCount}]"

@Preview(showBackground = true, locale = "fr")
@Composable
private fun JsonTreeRowPreview() {
    val bureau = JsonPath.Root.child("devices").child("bureau")
    EasyJsonWidgetsTheme {
        Column {
            JsonTreeRow(TreeRow(bureau, 1, "bureau", JsonObject(mapOf("t" to JsonPrimitive(1))), expanded = true), false) {}
            JsonTreeRow(TreeRow(bureau.child("temperature"), 2, "temperature", JsonPrimitive(23.76), false), true) {}
            JsonTreeRow(TreeRow(bureau.child("device"), 2, "device", JsonPrimitive("bureau"), false), false) {}
        }
    }
}
