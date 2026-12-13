package com.easyjsonwidgets.data

import android.content.Context
import androidx.datastore.core.CorruptionException
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.InputStream
import java.io.OutputStream

@Serializable
data class Header(val name: String, val value: String)

/** Une API interrogée par l'app. */
@Serializable
data class Source(
    val id: String,
    val url: String,
    val headers: List<Header> = emptyList(),
)

/** Une valeur extraite d'une source, avec sa mise en forme. */
@Serializable
data class TrackedValue(
    val id: String,
    val sourceId: String,
    /** Forme texte d'un [JsonPath]. */
    val path: String,
    val label: String,
    val unit: String = "",
    /** Nombre de décimales, ou null pour garder celles reçues. */
    val decimals: Int? = null,
)

/** Un widget de l'écran d'accueil et les valeurs qu'il affiche (une seule pour l'instant). */
@Serializable
data class WidgetConfig(
    /** Identifiant attribué par Android au widget posé. */
    val appWidgetId: Int,
    val valueIds: List<String>,
)

/**
 * Configuration complète de l'app. Les champs ajoutés plus tard devront avoir
 * une valeur par défaut, pour relire les configurations déjà enregistrées.
 */
@Serializable
data class AppConfig(
    val sources: List<Source> = emptyList(),
    val values: List<TrackedValue> = emptyList(),
    val widgets: List<WidgetConfig> = emptyList(),
) {
    fun valuesOf(sourceId: String): List<TrackedValue> = values.filter { it.sourceId == sourceId }

    fun widget(appWidgetId: Int): WidgetConfig? = widgets.firstOrNull { it.appWidgetId == appWidgetId }

    /** Ajoute ou remplace la configuration d'un widget. */
    fun withWidget(widget: WidgetConfig): AppConfig =
        copy(widgets = widgets.filterNot { it.appWidgetId == widget.appWidgetId } + widget)

    fun withoutWidgets(appWidgetIds: Collection<Int>): AppConfig =
        copy(widgets = widgets.filterNot { it.appWidgetId in appWidgetIds })

    /** Sources dont au moins une valeur est affichée par un widget : celles à actualiser en arrière-plan. */
    fun widgetSources(): List<Source> {
        val shownValues = widgets.flatMapTo(mutableSetOf()) { it.valueIds }
        val shownSources = values.filter { it.id in shownValues }.mapTo(mutableSetOf()) { it.sourceId }
        return sources.filter { it.id in shownSources }
    }

    /** Ajoute ou remplace [source], et remplace ses valeurs par [sourceValues]. */
    fun withSource(source: Source, sourceValues: List<TrackedValue>): AppConfig = copy(
        sources = if (sources.any { it.id == source.id }) {
            sources.map { if (it.id == source.id) source else it }
        } else {
            sources + source
        },
        values = values.filterNot { it.sourceId == source.id } + sourceValues,
    )

    fun withoutSource(sourceId: String): AppConfig = copy(
        sources = sources.filterNot { it.id == sourceId },
        values = values.filterNot { it.sourceId == sourceId },
    )
}

internal val configJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

private object AppConfigSerializer : Serializer<AppConfig> {
    override val defaultValue = AppConfig()

    override suspend fun readFrom(input: InputStream): AppConfig = try {
        configJson.decodeFromString(AppConfig.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        throw CorruptionException("Configuration illisible", e)
    }

    override suspend fun writeTo(t: AppConfig, output: OutputStream) {
        output.write(configJson.encodeToString(AppConfig.serializer(), t).encodeToByteArray())
    }
}

/**
 * Configuration enregistrée sur le téléphone, en JSON lisible. DataStore exige
 * une seule instance par fichier et par processus : d'où cette propriété
 * unique, partagée par les écrans et par les widgets.
 */
val Context.configStore: DataStore<AppConfig> by dataStore(
    fileName = "config.json",
    serializer = AppConfigSerializer,
)
