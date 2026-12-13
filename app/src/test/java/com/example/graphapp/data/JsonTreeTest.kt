package com.example.graphapp.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class JsonTreeTest {

    @Test
    fun `un petit document est entierement deplie`() {
        val json = apiLatest()
        val rows = visibleRows(json, defaultExpanded(json))
        // La température du bureau est visible d'emblée, au troisième niveau.
        val temperature = rows.single { it.path.toString() == "devices.bureau.temperature" }
        assertEquals(2, temperature.depth)
        assertEquals("temperature", temperature.name)
        assertFalse(temperature.isContainer)
        // Toutes les valeurs sont visibles : 41 nœuds moins la racine.
        assertEquals(40, rows.size)
    }

    @Test
    fun `replie, seul le premier niveau est visible`() {
        val rows = visibleRows(apiLatest(), emptySet())
        assertEquals(listOf("devices", "ventilation"), rows.map { it.name })
        assertTrue(rows.all { it.depth == 0 && it.isContainer && !it.expanded })
        assertEquals(4, rows.first().childCount)
    }

    @Test
    fun `deplier un noeud montre ses enfants juste en dessous`() {
        val devices = JsonPath.Root.child("devices")
        val rows = visibleRows(apiLatest(), setOf(devices))
        assertEquals(listOf("devices", "bureau", "cave", "exterieur", "rdc", "ventilation"), rows.map { it.name })
        assertEquals(1, rows[1].depth)
    }

    @Test
    fun `les elements d'un tableau sont nommes par leur indice`() {
        val json = Json.parseToJsonElement("""[{"v": 1}, {"v": 2}]""")
        val rows = visibleRows(json, defaultExpanded(json))
        assertEquals(listOf("[0]", "v", "[1]", "v"), rows.map { it.name })
        assertEquals("[1].v", rows.last().path.toString())
    }

    @Test
    fun `une racine simple a une seule ligne`() {
        val rows = visibleRows(JsonPrimitive(21.5), emptySet())
        assertEquals(1, rows.size)
        assertNull(rows.single().name)
        assertEquals(JsonPath.Root, rows.single().path)
    }

    @Test
    fun `un gros document n'est deplie que sur deux niveaux`() {
        val json = buildJsonObject {
            put(
                "items",
                JsonArray(
                    List(SMALL_DOCUMENT_NODES) { i -> buildJsonObject { put("v", i); put("nested", buildJsonObject { put("x", i) }) } },
                ),
            )
        }
        val expanded = defaultExpanded(json)
        assertTrue(JsonPath.Root in expanded)
        assertTrue(JsonPath.Root.child("items") in expanded)
        assertFalse(JsonPath.Root.child("items").child(0) in expanded)
    }
}
