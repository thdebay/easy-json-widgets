package com.example.graphapp.data

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class JsonPathTest {

    private fun path(vararg segments: Any) = JsonPath(
        segments.map { if (it is Int) PathSegment.Index(it) else PathSegment.Key(it as String) },
    )

    @Test
    fun `lit un chemin de cles`() {
        assertEquals(path("devices", "bureau", "temperature"), JsonPath.parse("devices.bureau.temperature"))
    }

    @Test
    fun `accepte la syntaxe JSONPath et KWGT`() {
        val expected = path("devices", "bureau", "temperature")
        assertEquals(expected, JsonPath.parse("$.devices.bureau.temperature"))
        assertEquals(expected, JsonPath.parse(".devices.bureau.temperature"))
        assertEquals(expected, JsonPath.parse("  devices.bureau.temperature  "))
    }

    @Test
    fun `lit les indices de tableau`() {
        assertEquals(path("items", 0, "value"), JsonPath.parse("items[0].value"))
        assertEquals(path(2), JsonPath.parse("[2]"))
        assertEquals(path("grid", 1, 3), JsonPath.parse("grid[1][3]"))
    }

    @Test
    fun `lit les cles entre guillemets`() {
        assertEquals(path("salle de bain", "temp"), JsonPath.parse("""["salle de bain"].temp"""))
        assertEquals(path("a.b"), JsonPath.parse("""["a.b"]"""))
        assertEquals(path("""dit "oui""""), JsonPath.parse("""["dit \"oui\""]"""))
        assertEquals(path(""), JsonPath.parse("""[""]"""))
    }

    @Test
    fun `le chemin vide est la racine`() {
        assertEquals(JsonPath.Root, JsonPath.parse(""))
        assertEquals(JsonPath.Root, JsonPath.parse("$"))
    }

    @Test
    fun `refuse les chemins invalides`() {
        listOf("a..b", "a.", "a[", "a[x]", "a[-1]", "a[0]b", "a b", "a]b", """["ouvert""", """["a"x]""")
            .forEach { assertNull("« $it » devrait être refusé", JsonPath.parse(it)) }
    }

    @Test
    fun `la forme texte se relit a l'identique`() {
        listOf(
            path("devices", "bureau", "temperature"),
            path("items", 0, "value"),
            path(0, "name"),
            path("salle de bain", "temp"),
            path("a.b", "c[d]", """e"f""", ""),
            JsonPath.Root,
        ).forEach { assertEquals(it, JsonPath.parse(it.toString())) }
        assertEquals("devices.bureau.temperature", path("devices", "bureau", "temperature").toString())
        assertEquals("""items[0]["salle de bain"]""", path("items", 0, "salle de bain").toString())
    }

    @Test
    fun `trouve les valeurs de l'API de reference`() {
        val json = apiLatest()
        assertEquals(JsonPrimitive(23.76), JsonPath.parse("devices.bureau.temperature")!!.resolve(json))
        assertEquals(JsonPrimitive(14.73), JsonPath.parse("devices.cave.temperature")!!.resolve(json))
        assertEquals(JsonPrimitive(true), JsonPath.parse("ventilation.canVentilate")!!.resolve(json))
        assertEquals(json, JsonPath.Root.resolve(json))
    }

    @Test
    fun `renvoie null pour une valeur absente`() {
        val json = apiLatest()
        assertNull(JsonPath.parse("devices.grenier.temperature")!!.resolve(json))
        assertNull(JsonPath.parse("devices[0]")!!.resolve(json))
        assertNull(JsonPath.parse("devices.bureau.temperature.x")!!.resolve(json))
    }

    @Test
    fun `forme lisible et libelle propose`() {
        assertEquals("devices › bureau › temperature", path("devices", "bureau", "temperature").toDisplayString())
        assertEquals("items[0] › value", path("items", 0, "value").toDisplayString())
        assertEquals("Temperature", path("devices", "bureau", "temperature").defaultLabel())
        assertEquals("Items[0]", path("data", "items", 0).defaultLabel())
        assertEquals("[1]", path(1).defaultLabel())
        assertEquals("", JsonPath.Root.defaultLabel())
    }
}
