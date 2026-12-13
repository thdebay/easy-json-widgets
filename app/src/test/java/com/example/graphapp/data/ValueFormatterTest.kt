package com.example.graphapp.data

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonUnquotedLiteral
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

// JsonUnquotedLiteral : nombres écrits tels quels, sans passer par un Double.
@OptIn(ExperimentalSerializationApi::class)
class ValueFormatterTest {

    private val fr = ValueFormatter(Locale.FRANCE, yes = "Oui", no = "Non")
    private val en = ValueFormatter(Locale.US, yes = "Yes", no = "No")

    // Les séparateurs de milliers varient selon la version des données de
    // langue (espace insécable, espace fine) : on les ramène à une espace.
    private fun String?.spaces() = this?.replace(' ', ' ')?.replace(' ', ' ')

    @Test
    fun `arrondit et ecrit selon la langue`() {
        assertEquals("23,8", fr.format(JsonPrimitive(23.76), 1, ""))
        assertEquals("23.8", en.format(JsonPrimitive(23.76), 1, ""))
        assertEquals("24", fr.format(JsonPrimitive(23.76), 0, ""))
        assertEquals("5,680", fr.format(JsonPrimitive(5.68), 3, ""))
    }

    @Test
    fun `arrondit au plus proche sur la valeur exacte`() {
        // 23.65 n'est pas représentable exactement en Double (23.649999…).
        assertEquals("23,7", fr.format(JsonUnquotedLiteral("23.65"), 1, ""))
        assertEquals("1", fr.format(JsonPrimitive(0.5), 0, ""))
    }

    @Test
    fun `pas de moins devant zero`() {
        assertEquals("0,0", fr.format(JsonPrimitive(-0.04), 1, ""))
        assertEquals("-0,1", fr.format(JsonPrimitive(-0.06), 1, ""))
    }

    @Test
    fun `sans decimales imposees garde celles recues`() {
        assertEquals("23,76", fr.format(JsonPrimitive(23.76), null, ""))
        assertEquals("801", fr.format(JsonPrimitive(801), null, ""))
        assertEquals("14,5", fr.format(JsonUnquotedLiteral("14.50"), null, ""))
        assertEquals("1 000", fr.format(JsonUnquotedLiteral("1e3"), null, "").spaces())
        assertEquals("1,000", en.format(JsonUnquotedLiteral("1e3"), null, ""))
    }

    @Test
    fun `ajoute l'unite avec une espace insecable`() {
        assertEquals("23,8 °C", fr.format(JsonPrimitive(23.76), 1, "°C"))
        assertEquals("801 ppm", fr.format(JsonPrimitive(801), null, "  ppm "))
        assertEquals("801", fr.format(JsonPrimitive(801), null, "   "))
    }

    @Test
    fun `traduit les booleens`() {
        assertEquals("Oui", fr.format(JsonPrimitive(true), null, ""))
        assertEquals("No", en.format(JsonPrimitive(false), null, ""))
    }

    @Test
    fun `les textes restent tels quels sauf arrondi demande`() {
        assertEquals("en ligne", fr.format(JsonPrimitive("en ligne"), null, ""))
        assertEquals("007", fr.format(JsonPrimitive("007"), null, ""))
        assertEquals("21,6", fr.format(JsonPrimitive("21.55"), 1, ""))
        assertEquals("true", fr.format(JsonPrimitive("true"), null, ""))
    }

    @Test
    fun `rien a afficher pour null, absent, objet ou tableau`() {
        assertNull(fr.format(null, 1, "°C"))
        assertNull(fr.format(JsonNull, 1, "°C"))
        assertNull(fr.format(JsonObject(emptyMap()), null, ""))
        assertNull(fr.format(JsonArray(emptyList()), null, ""))
    }

    @Test
    fun `valeurs de l'API de reference`() {
        val json = apiLatest()
        fun show(path: String, decimals: Int?, unit: String) = fr.format(JsonPath.parse(path)!!.resolve(json), decimals, unit)
        assertEquals("23,8 °C", show("devices.bureau.temperature", 1, "°C"))
        assertEquals("5,7 °C", show("devices.exterieur.temperature", 1, "°C"))
        assertEquals("801 ppm", show("devices.bureau.co2", null, "ppm"))
        assertNull(show("devices.cave.co2", null, "ppm"))
        assertEquals("Oui", show("ventilation.canVentilate", null, ""))
    }

    @Test
    fun `reconnait les valeurs numeriques`() {
        assertTrue(ValueFormatter.isNumeric(JsonPrimitive(23.76)))
        assertTrue(ValueFormatter.isNumeric(JsonPrimitive("21.5")))
        assertFalse(ValueFormatter.isNumeric(JsonPrimitive(true)))
        assertFalse(ValueFormatter.isNumeric(JsonPrimitive("abc")))
        assertFalse(ValueFormatter.isNumeric(JsonNull))
        assertFalse(ValueFormatter.isNumeric(null))
    }
}
