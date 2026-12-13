package com.easyjsonwidgets.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ValueCacheTest {

    private val bureau = TrackedValue("v1", "s1", "devices.bureau.temperature", "Bureau", "°C", 1)
    private val grenier = TrackedValue("v2", "s1", "devices.grenier.temperature", "Grenier", "°C", 1)
    private val at = Instant.parse("2026-12-13T19:00:00Z")
    private val loaded = ValueCache().withResult("s1", listOf(bureau, grenier), FetchResult.Success(apiLatest(), at))

    @Test
    fun `une reponse enregistre l'element JSON de chaque valeur trouvee`() {
        val snapshot = loaded.sources.getValue("s1")
        assertEquals("23.76", snapshot.values["v1"].toString())
        assertFalse("v2" in snapshot.values)
        assertEquals(at.toEpochMilli(), snapshot.fetchedAt)
        assertNull(snapshot.error)
    }

    @Test
    fun `un echec garde les valeurs precedentes et note l'erreur`() {
        val failed = loaded.withResult("s1", listOf(bureau), FetchResult.Failure(FetchError.Timeout))
        val snapshot = failed.sources.getValue("s1")
        assertEquals("23.76", snapshot.values["v1"].toString())
        assertEquals(at.toEpochMilli(), snapshot.fetchedAt)
        assertEquals(FetchError.Timeout, snapshot.error)

        val recovered = failed.withResult("s1", listOf(bureau), FetchResult.Success(apiLatest(), at.plusSeconds(900)))
        assertNull(recovered.sources.getValue("s1").error)
    }

    @Test
    fun `un echec sans donnees anterieures ne donne aucune valeur`() {
        val snapshot = ValueCache().withResult("s1", listOf(bureau), FetchResult.Failure(FetchError.LocalNetworkDenied))
            .sources.getValue("s1")
        assertEquals(emptyMap<String, Any>(), snapshot.values)
        assertNull(snapshot.fetchedAt)
    }

    @Test
    fun `oublie les sources supprimees`() {
        val cache = loaded.withResult("s2", emptyList(), FetchResult.Failure(FetchError.Timeout))
        assertEquals(setOf("s1"), cache.retainSources(setOf("s1", "s3")).sources.keys)
    }

    @Test
    fun `se relit a l'identique, erreurs comprises`() {
        listOf(FetchError.LocalNetworkDenied, FetchError.Http(503), FetchError.Network(null)).forEach { error ->
            val cache = loaded.withResult("s1", listOf(bureau), FetchResult.Failure(error))
            val text = configJson.encodeToString(ValueCache.serializer(), cache)
            assertEquals(cache, configJson.decodeFromString(ValueCache.serializer(), text))
        }
    }
}
