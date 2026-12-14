package com.easyjsonwidgets.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class LabelSuggestionTest {

    private fun suggest(json: String, path: String, vararg taken: String) =
        suggestLabel(JsonPath.parse(path)!!, Json.parseToJsonElement(json), taken.toList())

    private fun suggestLatest(path: String, vararg taken: String) =
        suggestLabel(JsonPath.parse(path)!!, apiLatest(), taken.toList())

    @Test
    fun `une cle unique reste le libelle`() {
        assertEquals("Temperature", suggest("""{"temperature": 21}""", "temperature"))
        assertEquals("CanVentilate", suggestLatest("ventilation.canVentilate"))
        // Le voisin n'a pas la même clé : elle suffit à distinguer.
        assertEquals("Temperature", suggest("""{"d": {"a": {"temperature": 1}, "b": {"humidity": 2}}}""", "d.a.temperature"))
    }

    @Test
    fun `une cle partagee par des objets voisins cede la place au parent`() {
        assertEquals("Bureau", suggestLatest("devices.bureau.temperature"))
        assertEquals("Rdc", suggestLatest("devices.rdc.temperature"))
        val quotes = """{"quotes": {"AAPL": {"price": 1}, "MSFT": {"price": 2}}}"""
        assertEquals("AAPL", suggest(quotes, "quotes.AAPL.price"))
        assertEquals("MSFT", suggest(quotes, "quotes.MSFT.price"))
    }

    @Test
    fun `une meme cle qui porte un autre genre de valeur ne compte pas`() {
        // Forme des réponses d'Open-Meteo : les unités à côté des valeurs.
        val weather = """{"current_units": {"temperature_2m": "°C"}, "current": {"temperature_2m": 9.1}}"""
        assertEquals("Temperature_2m", suggest(weather, "current.temperature_2m"))
        assertEquals("Temperature_2m", suggest(weather, "current_units.temperature_2m"))
        // Un capteur sans mesure (null) ne fait pas perdre le nom des pièces.
        val rooms = """{"r": {"a": {"t": 1}, "b": {"t": null}, "c": {"t": 2.5}}}"""
        assertEquals("A", suggest(rooms, "r.a.t"))
        assertEquals("B", suggest(rooms, "r.b.t"))
        // Seul le bureau a un capteur de CO₂ ; les autres pièces valent null.
        assertEquals("Bureau", suggestLatest("devices.bureau.co2"))
    }

    @Test
    fun `un libelle deja pris est complete par la cle`() {
        assertEquals("Bureau humidity", suggestLatest("devices.bureau.humidity", "Bureau"))
        // Comparaison sans tenir compte de la casse.
        assertEquals("Bureau co2", suggestLatest("devices.bureau.co2", "bureau"))
        assertEquals("Ventilation canVentilate", suggestLatest("ventilation.canVentilate", "CanVentilate"))
    }

    @Test
    fun `un element de tableau garde sa cle`() {
        val sensors = """{"sensors": [{"value": 1}, {"value": 2}]}"""
        assertEquals("Value", suggest(sensors, "sensors[1].value"))
        assertEquals("Items[0]", suggest("""{"data": {"items": [5]}}""", "data.items[0]"))
        assertEquals("[1]", suggest("[1, 2]", "[1]"))
    }
}
