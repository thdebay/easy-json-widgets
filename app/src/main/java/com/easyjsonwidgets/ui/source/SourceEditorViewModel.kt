package com.easyjsonwidgets.ui.source

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.easyjsonwidgets.data.FetchError
import com.easyjsonwidgets.data.FetchResult
import com.easyjsonwidgets.data.Header
import com.easyjsonwidgets.data.HeadersInput
import com.easyjsonwidgets.data.JsonFetcher
import com.easyjsonwidgets.data.JsonPath
import com.easyjsonwidgets.data.Source
import com.easyjsonwidgets.data.TrackedValue
import com.easyjsonwidgets.data.ValueFormatter
import com.easyjsonwidgets.data.configStore
import com.easyjsonwidgets.data.defaultExpanded
import com.easyjsonwidgets.data.formatHeaders
import com.easyjsonwidgets.data.hasLocalNetworkAccess
import com.easyjsonwidgets.data.normalizeUrl
import com.easyjsonwidgets.data.parseHeaders
import com.easyjsonwidgets.data.suggestLabel
import com.easyjsonwidgets.ui.SourceEditorRoute
import com.easyjsonwidgets.widget.WidgetUpdates
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import java.util.UUID

/** Requête de test de la source, dans l'éditeur. */
sealed interface EditorFetch {
    data object Idle : EditorFetch
    data object Loading : EditorFetch
    data class Loaded(val json: JsonElement) : EditorFetch
    data class Failed(val error: FetchError) : EditorFetch
}

/** Boîte de dialogue de réglage d'une valeur. */
data class ValueDialogState(
    /** Null pour une valeur pas encore ajoutée. */
    val valueId: String?,
    val path: JsonPath,
    val label: String,
    val unit: String,
    val decimals: Int?,
    /** Les décimales ne sont proposées que pour un nombre. */
    val isNumber: Boolean,
)

data class EditorState(
    val isNew: Boolean,
    /** Faux pendant la lecture d'une source existante. */
    val ready: Boolean,
    val url: String = "",
    val urlInvalid: Boolean = false,
    val headersText: String = "",
    val invalidHeaderLine: Int? = null,
    val showAdvanced: Boolean = false,
    val fetch: EditorFetch = EditorFetch.Idle,
    val expanded: Set<JsonPath> = emptySet(),
    val values: List<TrackedValue> = emptyList(),
    val dialog: ValueDialogState? = null,
    val confirmDiscard: Boolean = false,
    val confirmDelete: Boolean = false,
    /** Vrai quand l'écran doit se fermer (enregistré, abandonné ou supprimé). */
    val finished: Boolean = false,
) {
    val json: JsonElement? get() = (fetch as? EditorFetch.Loaded)?.json
}

class SourceEditorViewModel(
    application: Application,
    savedStateHandle: SavedStateHandle,
) : AndroidViewModel(application) {

    private val store = application.configStore
    private val route = savedStateHandle.toRoute<SourceEditorRoute>()
    private val existingId = route.sourceId
    private val sourceId = existingId ?: UUID.randomUUID().toString()

    // État en mémoire Compose plutôt qu'en StateFlow : les champs de saisie
    // sont mis à jour sans délai, ce qui évite les sauts de curseur.
    var state by mutableStateOf(EditorState(isNew = existingId == null, ready = existingId == null))
        private set

    /** Contenu enregistré, pour savoir s'il y a des modifications à perdre. */
    private var savedContent = Content("", "", emptyList())

    private data class Content(val url: String, val headers: String, val values: List<TrackedValue>)

    private val EditorState.content get() = Content(url.trim(), headersText.trim(), values)

    /** Vrai si quitter l'écran perdrait des modifications. */
    val hasChanges: Boolean get() = state.ready && state.content != savedContent

    private var fetchJob: Job? = null

    init {
        if (existingId != null) {
            viewModelScope.launch {
                val config = store.data.first()
                val source = config.sources.firstOrNull { it.id == existingId }
                if (source == null) {
                    // Supprimée entre-temps : rien à modifier.
                    state = state.copy(finished = true)
                    return@launch
                }
                state = state.copy(
                    ready = true,
                    url = source.url,
                    headersText = formatHeaders(source.headers),
                    showAdvanced = source.headers.isNotEmpty(),
                    values = config.valuesOf(source.id),
                )
                savedContent = state.content
                test()
            }
        } else if (route.initialUrl != null) {
            state = state.copy(url = route.initialUrl)
            // Rien à perdre tant qu'aucune valeur n'est ajoutée : quitter
            // l'exemple aussitôt ne demande pas de confirmation.
            savedContent = state.content
            test()
        }
    }

    fun onUrlChange(url: String) {
        state = state.copy(url = url, urlInvalid = false)
    }

    fun onHeadersChange(text: String) {
        state = state.copy(headersText = text, invalidHeaderLine = null)
    }

    fun toggleAdvanced() {
        state = state.copy(showAdvanced = !state.showAdvanced)
    }

    /** Interroge l'URL saisie et affiche sa réponse. */
    fun test() {
        val (url, headers) = validatedInput() ?: return
        state = state.copy(url = url, fetch = EditorFetch.Loading)
        fetchJob?.cancel()
        fetchJob = viewModelScope.launch {
            val localNetworkAllowed = getApplication<Application>().hasLocalNetworkAccess()
            state = when (val result = JsonFetcher.fetch(url, headers, localNetworkAllowed)) {
                is FetchResult.Success -> state.copy(
                    fetch = EditorFetch.Loaded(result.json),
                    // Un nouveau test garde les nœuds que l'utilisateur a dépliés.
                    expanded = state.expanded.ifEmpty { defaultExpanded(result.json) },
                )
                is FetchResult.Failure -> state.copy(fetch = EditorFetch.Failed(result.error))
            }
        }
    }

    /** Retour à l'écran, des réglages par exemple : refait le test si l'accès au réseau local vient d'être accordé. */
    fun onResume() {
        val fetch = state.fetch
        if (fetch is EditorFetch.Failed && fetch.error == FetchError.LocalNetworkDenied &&
            getApplication<Application>().hasLocalNetworkAccess()
        ) {
            test()
        }
    }

    fun toggleNode(path: JsonPath) {
        val expanded = state.expanded
        state = state.copy(expanded = if (path in expanded) expanded - path else expanded + path)
    }

    /** Ouvre le réglage de la valeur touchée dans l'arbre : nouvelle, ou déjà choisie. */
    fun selectNode(path: JsonPath) {
        val existing = state.values.firstOrNull { JsonPath.parse(it.path) == path }
        state = state.copy(
            dialog = existing?.toDialog() ?: ValueDialogState(
                valueId = null,
                path = path,
                label = state.json
                    ?.let { suggestLabel(path, it, state.values.map(TrackedValue::label)) }
                    ?: path.defaultLabel(),
                unit = "",
                decimals = null,
                isNumber = isNumber(path),
            ),
        )
    }

    /** Ouvre le réglage d'une valeur déjà choisie. */
    fun editValue(value: TrackedValue) {
        state = state.copy(dialog = value.toDialog())
    }

    fun onDialogChange(dialog: ValueDialogState) {
        state = state.copy(dialog = dialog)
    }

    fun confirmDialog() {
        val dialog = state.dialog ?: return
        if (dialog.label.isBlank()) return
        val value = TrackedValue(
            id = dialog.valueId ?: UUID.randomUUID().toString(),
            sourceId = sourceId,
            path = dialog.path.toString(),
            label = dialog.label.trim(),
            unit = dialog.unit.trim(),
            decimals = dialog.decimals,
        )
        val values = if (dialog.valueId == null) {
            state.values + value
        } else {
            state.values.map { if (it.id == dialog.valueId) value else it }
        }
        state = state.copy(values = values, dialog = null)
    }

    fun removeDialogValue() {
        val id = state.dialog?.valueId ?: return
        state = state.copy(values = state.values.filterNot { it.id == id }, dialog = null)
    }

    fun dismissDialog() {
        state = state.copy(dialog = null)
    }

    fun save() {
        if (state.values.isEmpty()) return
        val (url, headers) = validatedInput() ?: return
        val values = state.values
        viewModelScope.launch {
            store.updateData { it.withSource(Source(sourceId, url, headers), values) }
            // Libellé, unité ou décimales changés : les widgets suivent.
            WidgetUpdates.redraw(getApplication())
            state = state.copy(finished = true)
        }
    }

    /** Retour ou flèche de la barre : demande confirmation s'il y a des modifications. */
    fun requestClose() {
        state = if (hasChanges) state.copy(confirmDiscard = true) else state.copy(finished = true)
    }

    fun confirmDiscard() {
        state = state.copy(confirmDiscard = false, finished = true)
    }

    fun dismissDiscard() {
        state = state.copy(confirmDiscard = false)
    }

    fun requestDelete() {
        state = state.copy(confirmDelete = true)
    }

    fun confirmDelete() {
        viewModelScope.launch {
            store.updateData { it.withoutSource(sourceId) }
            WidgetUpdates.redraw(getApplication())
            state = state.copy(confirmDelete = false, finished = true)
        }
    }

    fun dismissDelete() {
        state = state.copy(confirmDelete = false)
    }

    /** URL complète et en-têtes lus, ou null après avoir signalé l'erreur à l'écran. */
    private fun validatedInput(): Pair<String, List<Header>>? {
        val url = normalizeUrl(state.url)
        val headers = parseHeaders(state.headersText)
        state = state.copy(
            urlInvalid = url == null,
            invalidHeaderLine = (headers as? HeadersInput.InvalidLine)?.line,
            // Une erreur dans les en-têtes doit être visible, même repliés.
            showAdvanced = state.showAdvanced || headers is HeadersInput.InvalidLine,
        )
        if (url == null || headers !is HeadersInput.Valid) return null
        return url to headers.headers
    }

    private fun isNumber(path: JsonPath): Boolean =
        // Sans réponse pour en juger, on propose les décimales.
        state.json?.let { ValueFormatter.isNumeric(path.resolve(it)) } ?: true

    private fun TrackedValue.toDialog(): ValueDialogState {
        val path = JsonPath.parse(path) ?: JsonPath.Root
        return ValueDialogState(id, path, label, unit, decimals, isNumber(path))
    }
}
