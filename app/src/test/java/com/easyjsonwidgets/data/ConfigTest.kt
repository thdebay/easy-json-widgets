package com.easyjsonwidgets.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigTest {

    private val salon = Source("s1", "http://192.168.1.170:3000/api/latest")
    private val meteo = Source("s2", "https://meteo.example.com/now")
    private fun value(id: String, sourceId: String) = TrackedValue(id, sourceId, "a.b", "Valeur $id")

    @Test
    fun `ajoute une source et ses valeurs`() {
        val config = AppConfig().withSource(salon, listOf(value("v1", "s1"), value("v2", "s1")))
        assertEquals(listOf(salon), config.sources)
        assertEquals(listOf("v1", "v2"), config.valuesOf("s1").map { it.id })
    }

    @Test
    fun `modifier une source la garde a sa place et remplace ses valeurs`() {
        val config = AppConfig()
            .withSource(salon, listOf(value("v1", "s1")))
            .withSource(meteo, listOf(value("v2", "s2")))
            .withSource(salon.copy(url = "http://192.168.1.171:3000/api/latest"), listOf(value("v3", "s1")))
        assertEquals(listOf("s1", "s2"), config.sources.map { it.id })
        assertEquals("http://192.168.1.171:3000/api/latest", config.sources.first().url)
        assertEquals(listOf("v3"), config.valuesOf("s1").map { it.id })
        assertEquals(listOf("v2"), config.valuesOf("s2").map { it.id })
    }

    @Test
    fun `supprimer une source supprime ses valeurs`() {
        val config = AppConfig()
            .withSource(salon, listOf(value("v1", "s1")))
            .withSource(meteo, listOf(value("v2", "s2")))
            .withoutSource("s1")
        assertEquals(listOf(meteo), config.sources)
        assertEquals(listOf("v2"), config.values.map { it.id })
    }

    @Test
    fun `relit une configuration enregistree par une version plus ancienne ou plus recente`() {
        // Champs facultatifs absents, champ inconnu ajouté par une version future.
        val stored = """
            {"sources": [{"id": "s1", "url": "http://pi:3000/api", "refresh": 30}],
             "values": [{"id": "v1", "sourceId": "s1", "path": "a.b", "label": "Bureau"}]}
        """
        val config = configJson.decodeFromString(AppConfig.serializer(), stored)
        assertTrue(config.sources.single().headers.isEmpty())
        assertEquals("", config.values.single().unit)
        assertEquals(null, config.values.single().decimals)
    }

    @Test
    fun `relit une configuration enregistree avant les widgets`() {
        val old = """{"sources": [{"id": "s1", "url": "http://a"}], "values": []}"""
        assertEquals(emptyList<WidgetConfig>(), configJson.decodeFromString(AppConfig.serializer(), old).widgets)
    }

    @Test
    fun `ajoute, remplace et retire des widgets`() {
        val config = AppConfig()
            .withWidget(WidgetConfig(1, listOf("v1")))
            .withWidget(WidgetConfig(2, listOf("v2")))
            .withWidget(WidgetConfig(1, listOf("v3")))
        assertEquals(listOf("v3"), config.widget(1)?.valueIds)
        assertEquals(listOf(2), config.withoutWidgets(listOf(1)).widgets.map { it.appWidgetId })
    }

    @Test
    fun `seules les sources affichees par un widget sont actualisees en arriere-plan`() {
        val config = AppConfig()
            .withSource(salon, listOf(value("v1", "s1")))
            .withSource(meteo, listOf(value("v2", "s2")))
            .withWidget(WidgetConfig(1, listOf("v2")))
            .withWidget(WidgetConfig(2, listOf("supprimée")))
        assertEquals(listOf(meteo), config.widgetSources())
    }
}
