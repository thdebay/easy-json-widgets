package com.easyjsonwidgets.widget

import com.easyjsonwidgets.data.AppConfig
import com.easyjsonwidgets.data.FetchError
import com.easyjsonwidgets.data.FetchResult
import com.easyjsonwidgets.data.Source
import com.easyjsonwidgets.data.TrackedValue
import com.easyjsonwidgets.data.ValueCache
import com.easyjsonwidgets.data.ValueFormatter
import com.easyjsonwidgets.data.WidgetConfig
import com.easyjsonwidgets.data.apiLatest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.util.Locale

class WidgetDisplayTest {

    private val formatter = ValueFormatter(Locale.FRANCE, "oui", "non")
    private val source = Source("s1", "http://192.168.1.170:3000/api/latest")
    private val bureau = TrackedValue("v1", "s1", "devices.bureau.temperature", "Bureau", "°C", 1)
    private val grenier = TrackedValue("v2", "s1", "devices.grenier.temperature", "Grenier", "°C", 1)
    private val config = AppConfig(
        sources = listOf(source),
        values = listOf(bureau, grenier),
        widgets = listOf(WidgetConfig(7, listOf("v1")), WidgetConfig(8, listOf("v2")), WidgetConfig(9, listOf("supprimée"))),
    )
    private val at = Instant.parse("2026-12-13T19:00:00Z")
    private val cache = ValueCache().withResult("s1", config.values, FetchResult.Success(apiLatest(), at))

    private fun display(id: Int, cache: ValueCache = this.cache, refreshing: Set<String> = emptySet()) =
        widgetDisplay(config, cache, id, refreshing, formatter)

    @Test
    fun `affiche la valeur mise en forme et l'heure de la reponse`() {
        assertEquals(WidgetDisplay.Shown("Bureau", "23,8 °C", at, null, false), display(7))
    }

    @Test
    fun `un widget sans valeur, ou dont la valeur a ete supprimee, invite a en choisir une`() {
        assertEquals(WidgetDisplay.NoValue, display(42))
        assertEquals(WidgetDisplay.NoValue, display(9))
    }

    @Test
    fun `valeur absente de la reponse`() {
        assertEquals(UNAVAILABLE, (display(8) as WidgetDisplay.Shown).text)
    }

    @Test
    fun `avant la premiere reponse, pas encore de valeur`() {
        val shown = display(7, cache = ValueCache()) as WidgetDisplay.Shown
        assertEquals(null, shown.text)
        assertEquals(null, shown.fetchedAt)
    }

    @Test
    fun `apres un echec, la valeur precedente reste avec l'erreur`() {
        val failed = cache.withResult("s1", config.values, FetchResult.Failure(FetchError.Timeout))
        assertEquals(WidgetDisplay.Shown("Bureau", "23,8 °C", at, FetchError.Timeout, true), display(7, failed, setOf("s1")))
    }

    @Test
    fun `la valeur remplit la place sans deborder`() {
        // 2 × 1 cases environ : la hauteur limite.
        assertEquals(40f, valueFontSize("23,8 °C", 200f, 56f), 0.01f)
        // Texte long dans un widget étroit : la largeur limite.
        assertTrue(valueFontSize("1 234 567 ppm", 120f, 48f) * 13 * 0.6f <= 120f + 0.01f)
        // Bornes : jamais illisible, jamais démesuré.
        assertEquals(12f, valueFontSize("texte très long pour la place disponible", 40f, 40f), 0.01f)
        assertEquals(56f, valueFontSize("5", 300f, 300f), 0.01f)
    }
}
