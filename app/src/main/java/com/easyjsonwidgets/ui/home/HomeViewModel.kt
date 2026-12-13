package com.easyjsonwidgets.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.easyjsonwidgets.data.FetchError
import com.easyjsonwidgets.data.FetchResult
import com.easyjsonwidgets.data.JsonFetcher
import com.easyjsonwidgets.data.Source
import com.easyjsonwidgets.data.TrackedValue
import com.easyjsonwidgets.data.configStore
import com.easyjsonwidgets.data.hasLocalNetworkAccess
import com.easyjsonwidgets.widget.WidgetUpdates
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonElement
import java.time.Instant

/** Dernier état connu d'une source. */
sealed interface SourceStatus {
    data object Loading : SourceStatus

    data class Loaded(val json: JsonElement, val fetchedAt: Instant) : SourceStatus

    /** Échec de la dernière requête ; on garde les données précédentes, si on en a, pour les afficher grisées. */
    data class Failed(val error: FetchError, val lastJson: JsonElement?, val lastFetchedAt: Instant?) : SourceStatus
}

data class SourceCardState(val source: Source, val values: List<TrackedValue>, val status: SourceStatus)

data class HomeState(
    /** Faux tant que la configuration n'est pas lue, pour ne pas afficher l'état vide par erreur. */
    val loaded: Boolean = false,
    val sources: List<SourceCardState> = emptyList(),
    val refreshing: Boolean = false,
)

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val store = application.configStore
    private val statuses = MutableStateFlow<Map<String, SourceStatus>>(emptyMap())
    private val refreshing = MutableStateFlow(false)

    val state: StateFlow<HomeState> = combine(store.data, statuses, refreshing) { config, statuses, refreshing ->
        HomeState(
            loaded = true,
            sources = config.sources.map { source ->
                SourceCardState(source, config.valuesOf(source.id), statuses[source.id] ?: SourceStatus.Loading)
            },
            refreshing = refreshing,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeState())

    init {
        // Interroge les sources à l'ouverture, puis après chaque ajout,
        // modification ou suppression de source, ou de valeur suivie : les
        // widgets ont besoin de la nouvelle valeur. Un simple changement de
        // libellé ou d'unité ne relance rien.
        viewModelScope.launch {
            store.data
                .map { config -> config.sources to config.values.map { it.sourceId to it.path } }
                .distinctUntilChanged()
                .collectLatest { (sources, _) -> fetchAll(sources) }
        }
    }

    fun refresh() {
        if (refreshing.value) return
        viewModelScope.launch {
            refreshing.value = true
            try {
                fetchAll(store.data.first().sources)
            } finally {
                refreshing.value = false
            }
        }
    }

    /** Retour à l'écran, des réglages par exemple : actualise si l'accès au réseau local vient d'être accordé. */
    fun onResume() {
        val denied = statuses.value.values.any { it is SourceStatus.Failed && it.error == FetchError.LocalNetworkDenied }
        if (denied && getApplication<Application>().hasLocalNetworkAccess()) refresh()
    }

    private suspend fun fetchAll(sources: List<Source>) = coroutineScope {
        // Oublie les sources supprimées ; les autres gardent leur état en attendant la réponse.
        statuses.update { current -> sources.associate { it.id to (current[it.id] ?: SourceStatus.Loading) } }
        sources.forEach { source ->
            launch {
                val localNetworkAllowed = getApplication<Application>().hasLocalNetworkAccess()
                val result = JsonFetcher.fetch(source.url, source.headers, localNetworkAllowed)
                statuses.update { current ->
                    if (source.id !in current) current else current + (source.id to result.toStatus(current[source.id]))
                }
                // Les widgets profitent de chaque requête de l'app.
                WidgetUpdates.record(getApplication(), source.id, result)
            }
        }
    }
}

private fun FetchResult.toStatus(previous: SourceStatus?): SourceStatus = when (this) {
    is FetchResult.Success -> SourceStatus.Loaded(json, fetchedAt)
    is FetchResult.Failure -> when (previous) {
        is SourceStatus.Loaded -> SourceStatus.Failed(error, previous.json, previous.fetchedAt)
        is SourceStatus.Failed -> SourceStatus.Failed(error, previous.lastJson, previous.lastFetchedAt)
        else -> SourceStatus.Failed(error, null, null)
    }
}
