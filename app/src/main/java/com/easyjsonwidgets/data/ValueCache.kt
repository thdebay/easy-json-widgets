package com.easyjsonwidgets.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.Serializer
import androidx.datastore.dataStore
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement
import java.io.InputStream
import java.io.OutputStream

/** Dernières valeurs reçues d'une source. */
@Serializable
data class SourceSnapshot(
    /** Élément JSON de chaque valeur suivie, par identifiant ; absent si le chemin ne mène à rien. */
    val values: Map<String, JsonElement> = emptyMap(),
    /** Heure de la dernière réponse reçue, en millisecondes depuis 1970 ; null si aucune. */
    val fetchedAt: Long? = null,
    /** Échec de la dernière tentative ; null si elle a réussi. */
    val error: FetchError? = null,
)

/**
 * Dernières valeurs connues de chaque source, pour les widgets. On garde
 * l'élément JSON brut plutôt que le texte affiché : un changement d'unité ou
 * de décimales se voit tout de suite, sans nouvelle requête.
 */
@Serializable
data class ValueCache(val sources: Map<String, SourceSnapshot> = emptyMap()) {

    /** Enregistre le résultat d'une requête ; un échec garde les valeurs précédentes. */
    fun withResult(sourceId: String, values: List<TrackedValue>, result: FetchResult): ValueCache {
        val snapshot = when (result) {
            is FetchResult.Success -> SourceSnapshot(
                values = values.mapNotNull { value ->
                    JsonPath.parse(value.path)?.resolve(result.json)?.let { value.id to it }
                }.toMap(),
                fetchedAt = result.fetchedAt.toEpochMilli(),
            )
            is FetchResult.Failure -> (sources[sourceId] ?: SourceSnapshot()).copy(error = result.error)
        }
        return copy(sources = sources + (sourceId to snapshot))
    }

    /** Oublie les sources supprimées. */
    fun retainSources(sourceIds: Set<String>): ValueCache = copy(sources = sources.filterKeys { it in sourceIds })
}

private object ValueCacheSerializer : Serializer<ValueCache> {
    override val defaultValue = ValueCache()

    // Simple cache : illisible, on repart de zéro au lieu de signaler une erreur.
    override suspend fun readFrom(input: InputStream): ValueCache = try {
        configJson.decodeFromString(ValueCache.serializer(), input.readBytes().decodeToString())
    } catch (e: SerializationException) {
        defaultValue
    } catch (e: IllegalArgumentException) {
        defaultValue
    }

    override suspend fun writeTo(t: ValueCache, output: OutputStream) {
        output.write(configJson.encodeToString(ValueCache.serializer(), t).encodeToByteArray())
    }
}

val Context.valueCacheStore: DataStore<ValueCache> by dataStore(
    fileName = "value-cache.json",
    serializer = ValueCacheSerializer,
)
