package com.example.graphapp.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import java.math.BigDecimal
import java.math.RoundingMode
import java.text.NumberFormat
import java.util.Locale

/**
 * Met en forme une valeur JSON pour l'affichage : nombre arrondi et écrit selon
 * la langue (virgule décimale en français), booléen traduit, unité séparée par
 * une espace insécable.
 *
 * @param yes libellé de `true` dans la langue de l'utilisateur.
 * @param no libellé de `false`.
 */
class ValueFormatter(
    private val locale: Locale,
    private val yes: String,
    private val no: String,
) {
    /**
     * Texte affiché pour [element], ou null s'il n'y a rien à afficher (valeur
     * absente, `null`, objet ou tableau).
     *
     * @param decimals nombre de décimales, ou null pour garder celles reçues.
     */
    fun format(element: JsonElement?, decimals: Int?, unit: String): String? {
        if (element !is JsonPrimitive || element is JsonNull) return null
        val text = when {
            // Un nombre transmis sous forme de texte ("21.5") n'est arrondi que
            // si on le demande : "007" peut être un identifiant.
            element.isString ->
                decimals?.let { element.content.toBigDecimalOrNull()?.let { formatNumber(it, decimals) } }
                    ?: element.content
            element.booleanOrNull != null -> if (element.booleanOrNull == true) yes else no
            else -> element.content.toBigDecimalOrNull()?.let { formatNumber(it, decimals) } ?: element.content
        }
        val trimmedUnit = unit.trim()
        return if (trimmedUnit.isEmpty()) text else "$text $trimmedUnit"
    }

    private fun formatNumber(value: BigDecimal, decimals: Int?): String {
        // Arrondi sur la valeur décimale exacte (23,65 → 23,7) plutôt que sur un
        // Double. Arrondir avant NumberFormat évite aussi « -0,0 » pour -0,04 :
        // un BigDecimal nul n'a pas de signe, contrairement à un Double.
        val rounded = if (decimals != null) value.setScale(decimals, RoundingMode.HALF_UP) else value.stripTrailingZeros()
        val digits = decimals ?: rounded.scale().coerceAtLeast(0)
        return NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }.format(rounded)
    }

    companion object {
        /** Vrai si [element] est un nombre, ou un texte qui en contient un : seul cas où les décimales ont un sens. */
        fun isNumeric(element: JsonElement?): Boolean =
            element is JsonPrimitive && element !is JsonNull &&
                (element.isString || element.booleanOrNull == null) &&
                element.content.toBigDecimalOrNull() != null
    }
}
