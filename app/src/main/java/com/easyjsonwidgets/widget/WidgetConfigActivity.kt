package com.easyjsonwidgets.widget

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.easyjsonwidgets.MainActivity
import com.easyjsonwidgets.R
import com.easyjsonwidgets.data.JsonPath
import com.easyjsonwidgets.data.Source
import com.easyjsonwidgets.data.TrackedValue
import com.easyjsonwidgets.data.configStore
import com.easyjsonwidgets.data.valueCacheStore
import com.easyjsonwidgets.ui.common.displayUrl
import com.easyjsonwidgets.ui.common.rememberValueFormatter
import com.easyjsonwidgets.ui.theme.EasyJsonWidgetsTheme
import kotlinx.coroutines.launch

/**
 * Choix de la valeur d'un widget : ouvert par le lanceur quand on pose le
 * widget, puis par le widget lui-même si sa valeur a été supprimée, ou par
 * « Paramètres du widget » (appui long, Android 12 et suivants).
 */
class WidgetConfigActivity : ComponentActivity() {
    private var choosing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val appWidgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        // Quitter sans choisir annule la pose du widget.
        setResult(RESULT_CANCELED, resultIntent(appWidgetId))
        // L'activité est ouverte à tous (le lanceur doit pouvoir la lancer) :
        // on n'accepte que nos propres widgets.
        val provider = AppWidgetManager.getInstance(this).getAppWidgetInfo(appWidgetId)?.provider
        if (provider != ComponentName(this, ValueWidgetReceiver::class.java)) {
            finish()
            return
        }
        setContent {
            EasyJsonWidgetsTheme {
                WidgetConfigScreen(
                    appWidgetId = appWidgetId,
                    onPick = { choose(appWidgetId, it) },
                    onClose = ::finish,
                    onOpenApp = {
                        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        finish()
                    },
                )
            }
        }
    }

    private fun choose(appWidgetId: Int, value: TrackedValue) {
        if (choosing) return
        choosing = true
        lifecycleScope.launch {
            WidgetUpdates.configure(applicationContext, appWidgetId, value.id)
            setResult(RESULT_OK, resultIntent(appWidgetId))
            finish()
        }
    }

    private fun resultIntent(appWidgetId: Int) = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)

    companion object {
        /** Ouverture depuis un widget ; l'adresse rend l'intention propre à ce widget. */
        fun intent(context: Context, appWidgetId: Int): Intent = Intent(context, WidgetConfigActivity::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            .setData("widget://configure/$appWidgetId".toUri())
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetConfigScreen(
    appWidgetId: Int,
    onPick: (TrackedValue) -> Unit,
    onClose: () -> Unit,
    onOpenApp: () -> Unit,
) {
    val context = LocalContext.current
    val config by context.configStore.data.collectAsStateWithLifecycle(initialValue = null)
    val cache by context.valueCacheStore.data.collectAsStateWithLifecycle(initialValue = null)
    val formatter = rememberValueFormatter()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.widget_config_title)) },
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(painterResource(R.drawable.ic_close), stringResource(R.string.action_close))
                    }
                },
            )
        },
    ) { padding ->
        val current = config
        val sections = current?.sources.orEmpty()
            .map { it to current!!.valuesOf(it.id) }
            .filter { (_, values) -> values.isNotEmpty() }
        when {
            current == null -> Unit
            sections.isEmpty() -> NoValues(onOpenApp, Modifier.padding(padding))
            else -> ValuePicker(
                sections = sections,
                shown = { value ->
                    cache?.sources?.get(value.sourceId)?.values?.get(value.id)
                        ?.let { formatter.format(it, value.decimals, value.unit) }
                },
                selectedId = current.widget(appWidgetId)?.valueIds?.firstOrNull(),
                onPick = onPick,
                contentPadding = padding,
            )
        }
    }
}

@Composable
private fun NoValues(onOpenApp: () -> Unit, modifier: Modifier) {
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
    ) {
        Text(
            stringResource(R.string.widget_config_empty_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            stringResource(R.string.widget_config_empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onOpenApp) { Text(stringResource(R.string.action_open_app)) }
    }
}

/**
 * Valeurs enregistrées, regroupées par source, à toucher pour en choisir une.
 * Sert au choix de la valeur d'un widget, ici comme dans l'app.
 */
@Composable
fun ValuePicker(
    sections: List<Pair<Source, List<TrackedValue>>>,
    shown: (TrackedValue) -> String?,
    selectedId: String?,
    onPick: (TrackedValue) -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(),
) {
    LazyColumn(modifier = modifier, contentPadding = contentPadding) {
        sections.forEach { (source, values) ->
            item(key = "source:${source.id}") {
                Text(
                    text = displayUrl(source.url),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 4.dp),
                )
            }
            items(values, key = { it.id }) { value ->
                val selected = value.id == selectedId
                ListItem(
                    headlineContent = { Text(value.label) },
                    supportingContent = {
                        Text(
                            text = JsonPath.parse(value.path)?.toDisplayString() ?: value.path,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    trailingContent = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            shown(value)?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
                            if (selected) {
                                Icon(painterResource(R.drawable.ic_check), contentDescription = null)
                            }
                        }
                    },
                    colors = if (selected) {
                        ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                    } else {
                        ListItemDefaults.colors()
                    },
                    modifier = Modifier.selectable(selected = selected, role = Role.RadioButton) { onPick(value) },
                )
            }
        }
    }
}
