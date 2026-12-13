package com.example.graphapp.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonPrimitive

/** Un pas dans un document JSON : une clé d'objet ou un indice de tableau. */
sealed interface PathSegment {
    data class Key(val name: String) : PathSegment
    data class Index(val index: Int) : PathSegment
}

/**
 * Chemin vers une valeur d'un document JSON, ex. `devices.bureau.temperature`.
 *
 * Forme texte, stockée dans la configuration : clés séparées par des points,
 * indices entre crochets (`items[0].value`), et clés contenant des caractères
 * spéciaux entre crochets et guillemets (`["salle de bain"].temp`). Le chemin
 * vide désigne la racine du document.
 */
data class JsonPath(val segments: List<PathSegment>) {

    fun child(key: String) = JsonPath(segments + PathSegment.Key(key))

    fun child(index: Int) = JsonPath(segments + PathSegment.Index(index))

    /** Élément désigné par le chemin dans [root], ou null s'il n'existe pas. */
    fun resolve(root: JsonElement): JsonElement? =
        segments.fold<PathSegment, JsonElement?>(root) { current, segment ->
            when (segment) {
                is PathSegment.Key -> (current as? JsonObject)?.get(segment.name)
                is PathSegment.Index -> (current as? JsonArray)?.getOrNull(segment.index)
            }
        }

    /** Forme lisible pour l'utilisateur : `devices › bureau › temperature`, `items[0] › value`. */
    fun toDisplayString(): String = buildString {
        segments.forEach { segment ->
            when (segment) {
                is PathSegment.Index -> append('[').append(segment.index).append(']')
                is PathSegment.Key -> {
                    if (isNotEmpty()) append(" › ")
                    append(segment.name)
                }
            }
        }
    }

    /**
     * Libellé proposé quand l'utilisateur choisit la valeur : la dernière clé,
     * avec les indices qui la suivent (`temperature`, `items[0]`), majuscule
     * initiale. Vide pour la racine.
     */
    fun defaultLabel(): String {
        val lastKey = segments.indexOfLast { it is PathSegment.Key }
        return JsonPath(segments.drop(lastKey.coerceAtLeast(0))).toDisplayString()
            .replaceFirstChar { it.uppercaseChar() }
    }

    /** Forme texte canonique, relue par [parse]. */
    override fun toString(): String = buildString {
        segments.forEach { segment ->
            when (segment) {
                is PathSegment.Index -> append('[').append(segment.index).append(']')
                is PathSegment.Key ->
                    if (isPlainKey(segment.name)) {
                        if (isNotEmpty()) append('.')
                        append(segment.name)
                    } else {
                        append('[').append(JsonPrimitive(segment.name).toString()).append(']')
                    }
            }
        }
    }

    companion object {
        val Root = JsonPath(emptyList())

        // Clé écrite telle quelle : ni séparateur, ni guillemet, ni espace.
        private val plainKey = Regex("""[^.\[\]"\\\s]+""")

        private fun isPlainKey(key: String) = plainKey.matches(key)

        /**
         * Lit la forme texte d'un chemin, ou null si elle est invalide. Accepte
         * aussi un `$` ou un `.` initial, comme en JSONPath ou dans KWGT.
         */
        fun parse(text: String): JsonPath? {
            val s = text.trim().removePrefix("$")
            val segments = mutableListOf<PathSegment>()
            var i = 0
            while (i < s.length) {
                if (s[i] == '[') {
                    if (s.startsWith("[\"", i)) {
                        val quote = closingQuote(s, i + 2) ?: return null
                        if (s.getOrNull(quote + 1) != ']') return null
                        val literal = s.substring(i + 1, quote + 1)
                        val key = runCatching { Json.parseToJsonElement(literal).jsonPrimitive.content }
                            .getOrNull() ?: return null
                        segments += PathSegment.Key(key)
                        i = quote + 2
                    } else {
                        val close = s.indexOf(']', i)
                        if (close < 0) return null
                        val index = s.substring(i + 1, close).toIntOrNull()?.takeIf { it >= 0 } ?: return null
                        segments += PathSegment.Index(index)
                        i = close + 1
                    }
                } else {
                    // Clé simple : précédée d'un point, sauf en tout début de chemin.
                    if (s[i] == '.') i++ else if (i != 0) return null
                    val end = s.indexOfAny(charArrayOf('.', '['), i).let { if (it < 0) s.length else it }
                    val key = s.substring(i, end)
                    if (!isPlainKey(key)) return null
                    segments += PathSegment.Key(key)
                    i = end
                }
            }
            return JsonPath(segments)
        }

        /** Position du guillemet fermant une chaîne JSON commencée avant [from]. */
        private fun closingQuote(s: String, from: Int): Int? {
            var i = from
            while (i < s.length) {
                when (s[i]) {
                    '\\' -> i += 2
                    '"' -> return i
                    else -> i++
                }
            }
            return null
        }
    }
}
