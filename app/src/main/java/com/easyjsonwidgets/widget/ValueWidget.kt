package com.easyjsonwidgets.widget

import android.content.Context
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.easyjsonwidgets.MainActivity
import com.easyjsonwidgets.R
import com.easyjsonwidgets.data.AppConfig
import com.easyjsonwidgets.data.FetchError
import com.easyjsonwidgets.data.ValueCache
import com.easyjsonwidgets.data.ValueFormatter
import com.easyjsonwidgets.data.configStore
import com.easyjsonwidgets.data.valueCacheStore
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Widget d'une valeur : libellé, valeur et heure de la dernière mise à jour. */
class ValueWidget : GlanceAppWidget() {

    // Tailles exactes : la taille du texte s'adapte à celle du widget.
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
        // Lues d'avance : le premier affichage a déjà ses données.
        val initialConfig = context.configStore.data.first()
        val initialCache = context.valueCacheStore.data.first()
        val formatter = ValueFormatter(
            locale = context.resources.configuration.locales[0],
            yes = context.getString(R.string.value_yes),
            no = context.getString(R.string.value_no),
        )
        provideContent {
            val config by context.configStore.data.collectAsState(initialConfig)
            val cache by context.valueCacheStore.data.collectAsState(initialCache)
            val refreshing by WidgetUpdates.refreshing.collectAsState()
            GlanceTheme {
                ValueWidgetContent(widgetDisplay(config, cache, appWidgetId, refreshing, formatter), appWidgetId)
            }
        }
    }

    override suspend fun onDelete(context: Context, glanceId: GlanceId) {
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        context.configStore.updateData { it.withoutWidgets(listOf(appWidgetId)) }
    }
}

/** Ce qu'affiche un widget. */
sealed interface WidgetDisplay {
    /** Widget pas encore configuré, ou dont la valeur a été supprimée dans l'app. */
    data object NoValue : WidgetDisplay

    data class Shown(
        val label: String,
        /** Valeur mise en forme ; « — » si la réponse ne la contient pas, null avant la première réponse. */
        val text: String?,
        val fetchedAt: Instant?,
        /** Échec de la dernière tentative : la valeur affichée est alors ancienne. */
        val error: FetchError?,
        val refreshing: Boolean,
    ) : WidgetDisplay
}

internal const val UNAVAILABLE = "—"

fun widgetDisplay(
    config: AppConfig,
    cache: ValueCache,
    appWidgetId: Int,
    refreshing: Set<String>,
    formatter: ValueFormatter,
): WidgetDisplay {
    val valueId = config.widget(appWidgetId)?.valueIds?.firstOrNull() ?: return WidgetDisplay.NoValue
    val value = config.values.firstOrNull { it.id == valueId } ?: return WidgetDisplay.NoValue
    val snapshot = cache.sources[value.sourceId]
    val fetchedAt = snapshot?.fetchedAt?.let(Instant::ofEpochMilli)
    return WidgetDisplay.Shown(
        label = value.label,
        text = if (fetchedAt == null) null else formatter.format(snapshot.values[value.id], value.decimals, value.unit) ?: UNAVAILABLE,
        fetchedAt = fetchedAt,
        error = snapshot?.error,
        refreshing = value.sourceId in refreshing,
    )
}

private const val PADDING = 12f

@Composable
private fun ValueWidgetContent(display: WidgetDisplay, appWidgetId: Int) {
    val context = LocalContext.current
    val action = when {
        display !is WidgetDisplay.Shown -> actionStartActivity(WidgetConfigActivity.intent(context, appWidgetId))
        // L'autorisation se donne dans l'app, qui explique pourquoi elle la demande.
        display.error == FetchError.LocalNetworkDenied -> actionStartActivity<MainActivity>()
        else -> actionRunCallback<RefreshAction>()
    }
    Box(
        contentAlignment = Alignment.CenterStart,
        modifier = GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .background(GlanceTheme.colors.widgetBackground)
            .cornerRadius(R.dimen.widget_radius)
            .clickable(action)
            .padding(PADDING.dp),
    ) {
        when (display) {
            WidgetDisplay.NoValue -> Text(
                text = context.getString(R.string.widget_choose_value),
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
                maxLines = 3,
            )
            is WidgetDisplay.Shown -> ShownValue(display)
        }
    }
}

@Composable
private fun ShownValue(display: WidgetDisplay.Shown) {
    val context = LocalContext.current
    val size = LocalSize.current
    val fontScale = context.resources.configuration.fontScale
    val labelHeight = 13f * LINE_HEIGHT * fontScale
    val statusHeight = 11f * LINE_HEIGHT * fontScale
    val innerWidth = size.width.value - 2 * PADDING
    val innerHeight = size.height.value - 2 * PADDING
    // L'heure n'apparaît que s'il reste de la place pour une valeur lisible.
    val showStatus = innerHeight - labelHeight - statusHeight >= 24f
    // « … » : première réponse attendue ; « — » si elle a échoué.
    val text = display.text ?: if (display.error != null) UNAVAILABLE else "…"
    val valueHeight = innerHeight - labelHeight - if (showStatus) statusHeight else 0f
    // Taille calculée en dp puis convertie : la valeur remplit le widget quel
    // que soit le réglage de taille du texte.
    val valueSize = valueFontSize(text, innerWidth, valueHeight) / fontScale

    Column(verticalAlignment = Alignment.CenterVertically, modifier = GlanceModifier.fillMaxSize()) {
        Text(
            text = display.label,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 13.sp),
            maxLines = 1,
        )
        Text(
            text = text,
            style = TextStyle(
                // Valeur ancienne (dernière actualisation échouée) : grisée.
                color = if (display.error != null) GlanceTheme.colors.onSurfaceVariant else GlanceTheme.colors.onSurface,
                fontSize = valueSize.sp,
                fontWeight = FontWeight.Medium,
            ),
            maxLines = 1,
            modifier = if (text == UNAVAILABLE) {
                GlanceModifier.semantics { contentDescription = context.getString(R.string.value_unavailable) }
            } else {
                GlanceModifier
            },
        )
        if (showStatus) StatusLine(display)
    }
}

@Composable
private fun StatusLine(display: WidgetDisplay.Shown) {
    val context = LocalContext.current
    val time = display.fetchedAt?.let { formatWidgetTime(it, context.resources.configuration.locales[0]) }
    val (text, description) = when {
        display.refreshing -> context.getString(R.string.widget_refreshing).let { it to it }
        display.error == FetchError.LocalNetworkDenied -> context.getString(R.string.widget_local_network).let { it to it }
        time != null -> time to context.getString(R.string.source_updated_at, time)
        // Aucune réponse encore : l'échec doit se voir, sinon le widget semble attendre.
        display.error != null -> context.getString(R.string.widget_update_failed).let { it to it }
        else -> return
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (display.error != null && !display.refreshing && time != null) {
            Image(
                provider = ImageProvider(R.drawable.ic_error),
                contentDescription = context.getString(R.string.widget_update_failed),
                colorFilter = ColorFilter.tint(GlanceTheme.colors.error),
                modifier = GlanceModifier.size(12.dp),
            )
            Spacer(GlanceModifier.width(4.dp))
        }
        Text(
            text = text,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
            maxLines = 1,
            modifier = GlanceModifier.semantics { contentDescription = description },
        )
    }
}

/**
 * Hauteur d'une ligne rapportée à la taille du texte. Les widgets gardent la
 * marge que Roboto prévoit au-dessus et au-dessous des caractères : compter
 * 1,2 coupait la dernière ligne.
 */
private const val LINE_HEIGHT = 1.4f

/** Plus grande taille de texte, en dp, qui loge [text] sur une ligne dans la place donnée. */
internal fun valueFontSize(text: String, width: Float, height: Float): Float {
    // Largeur moyenne d'un caractère : environ 0,6 fois la taille du texte.
    val byWidth = width / (text.length.coerceAtLeast(1) * 0.6f)
    val byHeight = height / LINE_HEIGHT
    return minOf(byWidth, byHeight).coerceIn(12f, 56f)
}

/** Heure de la dernière réponse ; sa date si ce n'était pas aujourd'hui (« 12 déc. »). */
private fun formatWidgetTime(instant: Instant, locale: Locale): String {
    val zone = ZoneId.systemDefault()
    val dateTime = instant.atZone(zone)
    val formatter = if (dateTime.toLocalDate() == LocalDate.now(zone)) {
        DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale)
    } else {
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "dMMM"), locale)
    }
    return formatter.format(dateTime)
}
