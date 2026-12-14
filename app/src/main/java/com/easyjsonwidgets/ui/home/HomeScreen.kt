package com.easyjsonwidgets.ui.home

import android.content.res.Configuration
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.easyjsonwidgets.R
import com.easyjsonwidgets.data.FetchError
import com.easyjsonwidgets.data.JsonPath
import com.easyjsonwidgets.data.Source
import com.easyjsonwidgets.data.TrackedValue
import com.easyjsonwidgets.ui.common.displayUrl
import com.easyjsonwidgets.ui.common.fetchErrorMessage
import com.easyjsonwidgets.ui.common.formatTime
import com.easyjsonwidgets.ui.common.rememberLocalNetworkPermission
import com.easyjsonwidgets.ui.common.rememberValueFormatter
import com.easyjsonwidgets.ui.theme.EasyJsonWidgetsTheme
import com.easyjsonwidgets.widget.ValuePicker
import com.easyjsonwidgets.widget.WidgetPinning
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.time.Instant

@Composable
fun HomeScreen(
    onAddSource: () -> Unit,
    onTryExample: () -> Unit,
    onEditSource: (sourceId: String) -> Unit,
    viewModel: HomeViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Accès au réseau local (Android 17+) : demandé seulement par le bouton
    // des cartes en erreur, jamais à l'ouverture de l'app.
    val localNetwork = rememberLocalNetworkPermission { granted -> if (granted) viewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    // Poser un widget depuis l'app, si le lanceur le permet : plus simple que
    // de le chercher dans la liste des widgets du lanceur.
    val context = LocalContext.current
    val canPinWidgets = remember(context) { WidgetPinning.isSupported(context) }
    HomeContent(
        state = state,
        onAddSource = onAddSource,
        onEditSource = onEditSource,
        onRefresh = viewModel::refresh,
        onTryExample = onTryExample,
        localNetworkBlocked = localNetwork.blocked,
        onAllowLocalNetwork = localNetwork::request,
        onPinWidget = if (canPinWidgets) { value -> WidgetPinning.request(context, value.id) } else null,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HomeContent(
    state: HomeState,
    onAddSource: () -> Unit,
    onEditSource: (sourceId: String) -> Unit,
    onRefresh: () -> Unit,
    onTryExample: () -> Unit = {},
    localNetworkBlocked: Boolean = false,
    onAllowLocalNetwork: () -> Unit = {},
    onPinWidget: ((TrackedValue) -> Unit)? = null,
) {
    val isEmpty = state.loaded && state.sources.isEmpty()
    var choosingWidgetValue by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (onPinWidget != null && state.sources.any { it.values.isNotEmpty() }) {
                        IconButton(onClick = { choosingWidgetValue = true }) {
                            Icon(painterResource(R.drawable.ic_widgets), stringResource(R.string.action_add_widget))
                        }
                    }
                    // Doublon du geste « tirer pour actualiser », inaccessible à certains utilisateurs.
                    if (state.sources.isNotEmpty()) {
                        IconButton(onClick = onRefresh, enabled = !state.refreshing) {
                            Icon(painterResource(R.drawable.ic_refresh), stringResource(R.string.action_refresh))
                        }
                    }
                },
            )
        },
        floatingActionButton = {
            if (isEmpty) {
                // Variante à contenu libre : celle à icône et texte animés
                // n'exposait pas son texte aux lecteurs d'écran (bouton muet).
                ExtendedFloatingActionButton(onClick = onAddSource) {
                    Icon(painterResource(R.drawable.ic_add), contentDescription = null)
                    Spacer(Modifier.width(12.dp))
                    Text(stringResource(R.string.action_add_source))
                }
            } else if (state.loaded) {
                FloatingActionButton(onClick = onAddSource) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.action_add_source))
                }
            }
        },
    ) { padding ->
        when {
            !state.loaded -> Unit
            isEmpty -> EmptyState(onTryExample, Modifier.padding(padding))
            else -> PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = onRefresh,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) {
                LazyColumn(
                    // Marge basse : le bouton flottant ne doit pas masquer la dernière carte.
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize(),
                ) {
                    items(state.sources, key = { it.source.id }) { card ->
                        SourceCard(
                            card = card,
                            onClick = { onEditSource(card.source.id) },
                            localNetworkBlocked = localNetworkBlocked,
                            onAllowLocalNetwork = onAllowLocalNetwork,
                        )
                    }
                }
            }
        }
    }

    if (choosingWidgetValue && onPinWidget != null) {
        WidgetValueSheet(
            state = state,
            onPick = { value ->
                choosingWidgetValue = false
                onPinWidget(value)
            },
            onDismiss = { choosingWidgetValue = false },
        )
    }
}

/** Choix de la valeur du widget à poser ; Android demande ensuite confirmation. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetValueSheet(state: HomeState, onPick: (TrackedValue) -> Unit, onDismiss: () -> Unit) {
    val formatter = rememberValueFormatter()
    val jsonBySource = state.sources.associate { it.source.id to it.status.json }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            text = stringResource(R.string.action_add_widget),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ValuePicker(
            sections = state.sources.map { it.source to it.values }.filter { (_, values) -> values.isNotEmpty() },
            shown = { value ->
                jsonBySource[value.sourceId]?.let { json ->
                    formatter.format(JsonPath.parse(value.path)?.resolve(json), value.decimals, value.unit)
                }
            },
            selectedId = null,
            onPick = onPick,
            contentPadding = PaddingValues(bottom = 24.dp),
        )
    }
}

/** Dernières données reçues, même si la requête suivante a échoué. */
private val SourceStatus.json: JsonElement?
    get() = when (this) {
        is SourceStatus.Loaded -> json
        is SourceStatus.Failed -> lastJson
        SourceStatus.Loading -> null
    }

@Composable
private fun EmptyState(onTryExample: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.empty_sources_title),
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(R.string.empty_sources_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        // Sans serveur sous la main, une API publique pour essayer.
        Spacer(Modifier.height(16.dp))
        OutlinedButton(onClick = onTryExample) {
            Text(stringResource(R.string.action_try_example))
        }
        Text(
            text = stringResource(R.string.example_source_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SourceCard(
    card: SourceCardState,
    onClick: () -> Unit,
    localNetworkBlocked: Boolean = false,
    onAllowLocalNetwork: () -> Unit = {},
) {
    val formatter = rememberValueFormatter()
    val status = card.status
    val json = status.json
    // Valeurs d'une requête précédente : affichées, mais grisées.
    val stale = status is SourceStatus.Failed
    val unavailable = stringResource(R.string.value_unavailable)

    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = displayUrl(card.source.url),
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            StatusLine(status)
            if (status is SourceStatus.Failed && status.error == FetchError.LocalNetworkDenied) {
                TextButton(
                    onClick = onAllowLocalNetwork,
                    // Aligne le texte du bouton, et non sa marge intérieure, sur le reste de la carte.
                    modifier = Modifier.offset(x = -ButtonDefaults.TextButtonContentPadding.calculateLeftPadding(LayoutDirection.Ltr)),
                ) {
                    Text(
                        stringResource(if (localNetworkBlocked) R.string.action_open_settings else R.string.action_allow_access),
                    )
                }
            }
            if (card.values.isEmpty()) {
                Text(
                    text = stringResource(R.string.source_no_values),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            card.values.forEach { value ->
                val shown = json?.let { formatter.format(JsonPath.parse(value.path)?.resolve(it), value.decimals, value.unit) }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp)
                        // Lecteur d'écran : « Bureau, 23,8 °C » d'un seul tenant.
                        .semantics(mergeDescendants = true) {},
                ) {
                    Text(
                        text = value.label,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.width(16.dp))
                    // « … » seulement pendant le premier chargement ; ensuite,
                    // une valeur absente ou une requête échouée donnent « — ».
                    val loading = status is SourceStatus.Loading
                    Text(
                        text = shown ?: if (loading) "…" else "—",
                        // « — » n'est pas lu par les lecteurs d'écran : on le dit en toutes lettres.
                        modifier = if (shown == null && !loading) {
                            Modifier.semantics { contentDescription = unavailable }
                        } else {
                            Modifier
                        },
                        style = MaterialTheme.typography.titleLarge,
                        color = if (stale) {
                            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusLine(status: SourceStatus) {
    val (text, isError) = when (status) {
        SourceStatus.Loading -> stringResource(R.string.source_loading) to false
        is SourceStatus.Loaded -> stringResource(R.string.source_updated_at, formatTime(status.fetchedAt)) to false
        is SourceStatus.Failed -> fetchErrorMessage(status.error) to true
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private val previewJson = Json.parseToJsonElement(
    """{"devices": {"bureau": {"temperature": 23.76, "co2": 801}, "cave": {"temperature": 14.73}}}""",
)

private val previewState = HomeState(
    loaded = true,
    sources = listOf(
        SourceCardState(
            source = Source("s1", "http://192.168.1.170:3000/api/latest"),
            values = listOf(
                TrackedValue("v1", "s1", "devices.bureau.temperature", "Bureau", "°C", 1),
                TrackedValue("v2", "s1", "devices.cave.temperature", "Cave", "°C", 1),
                TrackedValue("v3", "s1", "devices.bureau.co2", "CO₂ bureau", "ppm", 0),
            ),
            status = SourceStatus.Loaded(previewJson, Instant.parse("2026-12-13T15:47:00Z")),
        ),
        SourceCardState(
            source = Source("s2", "https://meteo.example.com/now"),
            values = listOf(TrackedValue("v4", "s2", "temp", "Extérieur", "°C", 1)),
            status = SourceStatus.Failed(FetchError.Unreachable, null, null),
        ),
    ),
)

@Preview(name = "Sources", showSystemUi = true, locale = "fr")
@Preview(name = "Sources, sombre", showSystemUi = true, locale = "fr", uiMode = Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun HomePreview() {
    EasyJsonWidgetsTheme { HomeContent(previewState, {}, {}, {}) }
}

@Preview(name = "Vide", showSystemUi = true)
@Composable
private fun HomeEmptyPreview() {
    EasyJsonWidgetsTheme { HomeContent(HomeState(loaded = true), {}, {}, {}) }
}
