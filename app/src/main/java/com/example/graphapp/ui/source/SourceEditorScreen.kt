package com.example.graphapp.ui.source

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.graphapp.R
import com.example.graphapp.data.FetchError
import com.example.graphapp.data.JsonPath
import com.example.graphapp.data.visibleRows
import com.example.graphapp.ui.common.LocalNetworkPermission
import com.example.graphapp.ui.common.fetchErrorMessage
import com.example.graphapp.ui.common.rememberLocalNetworkPermission
import com.example.graphapp.ui.common.rememberValueFormatter

/** Création ou modification d'une source : URL, test, choix des valeurs dans la réponse. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceEditorScreen(onClose: () -> Unit, viewModel: SourceEditorViewModel = viewModel()) {
    val state = viewModel.state

    LaunchedEffect(state.finished) { if (state.finished) onClose() }

    // Accès au réseau local (Android 17+) : demandé par le bouton de la carte
    // d'erreur, qui explique d'abord pourquoi ; test relancé dès qu'il est accordé.
    val localNetwork = rememberLocalNetworkPermission { granted -> if (granted) viewModel.test() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    // Avec des modifications en cours, le retour demande confirmation ; sans,
    // il reste à la navigation, avec son animation de retour prédictif.
    BackHandler(enabled = viewModel.hasChanges && !state.finished) { viewModel.requestClose() }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.editor_title_new else R.string.editor_title_edit)) },
                navigationIcon = {
                    IconButton(onClick = viewModel::requestClose) {
                        Icon(painterResource(R.drawable.ic_arrow_back), stringResource(R.string.action_back))
                    }
                },
                actions = {
                    if (!state.isNew) {
                        IconButton(onClick = viewModel::requestDelete) {
                            Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.action_delete_source))
                        }
                    }
                    TextButton(onClick = viewModel::save, enabled = state.values.isNotEmpty()) {
                        Text(stringResource(R.string.action_save))
                    }
                },
            )
        },
    ) { padding ->
        if (state.ready) {
            EditorContent(
                state = state,
                viewModel = viewModel,
                localNetwork = localNetwork,
                modifier = Modifier
                    .padding(padding)
                    .consumeWindowInsets(padding)
                    .imePadding(),
            )
        }
    }

    state.dialog?.let { dialog ->
        ValueDialog(
            dialog = dialog,
            json = state.json,
            onChange = viewModel::onDialogChange,
            onConfirm = viewModel::confirmDialog,
            onRemove = viewModel::removeDialogValue,
            onDismiss = viewModel::dismissDialog,
        )
    }
    if (state.confirmDiscard) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDiscard,
            title = { Text(stringResource(R.string.discard_title)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDiscard) { Text(stringResource(R.string.discard_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDiscard) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (state.confirmDelete) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDelete,
            title = { Text(stringResource(R.string.delete_title)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = viewModel::confirmDelete) { Text(stringResource(R.string.delete_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissDelete) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun EditorContent(
    state: EditorState,
    viewModel: SourceEditorViewModel,
    localNetwork: LocalNetworkPermission,
    modifier: Modifier,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val formatter = rememberValueFormatter()
    val json = state.json
    val rows = remember(json, state.expanded) { json?.let { visibleRows(it, state.expanded) }.orEmpty() }
    val chosenPaths = remember(state.values) { state.values.mapNotNull { JsonPath.parse(it.path) }.toSet() }
    val test = {
        keyboard?.hide()
        viewModel.test()
    }

    LazyColumn(modifier = modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "url") {
            OutlinedTextField(
                value = state.url,
                onValueChange = viewModel::onUrlChange,
                label = { Text(stringResource(R.string.field_url)) },
                placeholder = { Text(URL_PLACEHOLDER) },
                singleLine = true,
                isError = state.urlInvalid,
                supportingText = if (state.urlInvalid) {
                    { Text(stringResource(R.string.error_url_invalid)) }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Go,
                    autoCorrectEnabled = false,
                ),
                keyboardActions = KeyboardActions(onGo = { test() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, top = 8.dp, end = 16.dp),
            )
        }
        item(key = "advanced") {
            AdvancedOptions(state, viewModel)
        }
        item(key = "test") {
            Button(
                onClick = test,
                enabled = state.url.isNotBlank() && state.fetch != EditorFetch.Loading,
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text(stringResource(R.string.action_test))
            }
        }
        when (val fetch = state.fetch) {
            EditorFetch.Loading -> item(key = "loading") {
                LinearProgressIndicator(
                    Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                )
            }
            is EditorFetch.Failed -> item(key = "error") {
                ErrorCard(
                    message = fetchErrorMessage(fetch.error),
                    action = if (fetch.error == FetchError.LocalNetworkDenied) {
                        { LocalNetworkButton(localNetwork) }
                    } else {
                        null
                    },
                )
            }
            else -> Unit
        }
        if (state.values.isNotEmpty()) {
            item(key = "chosen") { SectionHeader(stringResource(R.string.section_chosen_values)) }
            items(state.values, key = { "value:${it.id}" }) { value ->
                val path = JsonPath.parse(value.path)
                val shown = json?.let { formatter.format(path?.resolve(it), value.decimals, value.unit) }
                ListItem(
                    headlineContent = { Text(value.label) },
                    supportingContent = {
                        Text(
                            text = path?.toDisplayString() ?: value.path,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Text(shown ?: "—", style = MaterialTheme.typography.titleMedium)
                    },
                    modifier = Modifier.clickable { viewModel.editValue(value) },
                )
            }
        }
        if (json != null) {
            item(key = "response") {
                SectionHeader(stringResource(R.string.section_response), stringResource(R.string.response_hint))
            }
            items(rows, key = { "node:${it.path}" }) { row ->
                JsonTreeRow(
                    row = row,
                    chosen = row.path in chosenPaths,
                    onClick = { if (row.isContainer) viewModel.toggleNode(row.path) else viewModel.selectNode(row.path) },
                )
            }
        }
    }
}

@Composable
private fun AdvancedOptions(state: EditorState, viewModel: SourceEditorViewModel) {
    val expandedDescription = stringResource(if (state.showAdvanced) R.string.action_collapse else R.string.action_expand)
    Column(Modifier.padding(horizontal = 4.dp)) {
        TextButton(
            onClick = viewModel::toggleAdvanced,
            modifier = Modifier.semantics { stateDescription = expandedDescription },
        ) {
            Text(stringResource(R.string.advanced_options))
            Spacer(Modifier.width(4.dp))
            Icon(
                painter = painterResource(R.drawable.ic_expand_more),
                contentDescription = null,
                modifier = Modifier.rotate(if (state.showAdvanced) 180f else 0f),
            )
        }
        if (state.showAdvanced) {
            val invalidLine = state.invalidHeaderLine
            OutlinedTextField(
                value = state.headersText,
                onValueChange = viewModel::onHeadersChange,
                label = { Text(stringResource(R.string.field_headers)) },
                isError = invalidLine != null,
                supportingText = {
                    Text(
                        if (invalidLine != null) {
                            stringResource(R.string.error_header_line, invalidLine)
                        } else {
                            stringResource(R.string.field_headers_help)
                        },
                    )
                },
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                minLines = 2,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
            )
        }
    }
}

/** Bouton d'une erreur d'accès au réseau local : la demande, ou les réglages si Android ne la montre plus. */
@Composable
private fun LocalNetworkButton(localNetwork: LocalNetworkPermission) {
    TextButton(onClick = localNetwork::request) {
        Text(
            stringResource(if (localNetwork.blocked) R.string.action_open_settings else R.string.action_allow_access),
        )
    }
}

@Composable
private fun ErrorCard(message: String, action: (@Composable () -> Unit)? = null) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
            contentColor = MaterialTheme.colorScheme.onErrorContainer,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
            // Annoncé par le lecteur d'écran dès son apparition.
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp),
        ) {
            Icon(painterResource(R.drawable.ic_error), contentDescription = null)
            Text(message, style = MaterialTheme.typography.bodyMedium)
        }
        if (action != null) {
            Box(
                Modifier
                    .align(Alignment.End)
                    .padding(end = 8.dp, bottom = 4.dp),
            ) { action() }
        }
    }
}

@Composable
private fun SectionHeader(title: String, hint: String? = null) {
    Column(Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { heading() },
        )
        if (hint != null) {
            Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val URL_PLACEHOLDER = "http://192.168.1.10:3000/api"
