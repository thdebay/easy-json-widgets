package com.example.graphapp.data

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonFetcherTest {

    @Test
    fun `lit une reponse JSON, meme precedee d'un BOM`() {
        val result = JsonFetcher.parseBody("\uFEFF{\"t\": 21.5}")
        assertTrue(result is FetchResult.Success)
        assertEquals(JsonPrimitive(21.5), JsonPath.parse("t")!!.resolve((result as FetchResult.Success).json))
    }

    @Test
    fun `signale une reponse qui n'est pas du JSON`() {
        listOf("", "<html>Erreur</html>", "{\"t\": ", "{\"t\": abc}", "[1, 2, NaN]", "Bad Gateway").forEach {
            assertEquals("« $it »", FetchResult.Failure(FetchError.NotJson), JsonFetcher.parseBody(it))
        }
    }

    @Test
    fun `accepte toutes les valeurs JSON valides`() {
        listOf("21.5", "-0.5e-3", "true", "null", "\"texte\"", "{\"a\": [1, false, null, \"x\", {\"b\": 1E6}]}").forEach {
            assertTrue("« $it »", JsonFetcher.parseBody(it) is FetchResult.Success)
        }
    }
}
