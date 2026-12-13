package com.easyjsonwidgets.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/**
 * Libellé proposé pour une valeur touchée dans l'arbre : le nom le plus court
 * qui la distingue de ses voisines. L'utilisateur peut toujours le modifier.
 *
 * - Par défaut, la dernière clé : `{"temperature": 21}` donne « Temperature ».
 * - Si des objets voisins portent la même clé (`quotes.AAPL.price`,
 *   `quotes.MSFT.price`), elle ne distingue rien : on prend la clé du parent,
 *   « AAPL ».
 * - Si ce libellé est déjà pris par une autre valeur, on combine les deux :
 *   « AAPL volume ».
 *
 * Un élément de tableau (`sensors[0].value`) n'a pas de parent nommé : il
 * garde la dernière clé.
 */
fun suggestLabel(path: JsonPath, root: JsonElement, taken: Collection<String>): String {
    val leaf = path.defaultLabel()
    val segments = path.segments
    val lastKey = segments.indexOfLast { it is PathSegment.Key }
    val parent = segments.getOrNull(lastKey - 1) as? PathSegment.Key ?: return leaf
    val leafKey = (segments[lastKey] as PathSegment.Key).name

    val neighbours = JsonPath(segments.take(lastKey - 1)).resolve(root) as? JsonObject
    val shared = neighbours.orEmpty().any { (name, child) ->
        name != parent.name && child is JsonObject && leafKey in child
    }
    val parentLabel = parent.name.replaceFirstChar { it.uppercaseChar() }
    val candidate = if (shared) parentLabel else leaf
    if (taken.none { it.equals(candidate, ignoreCase = true) }) return candidate
    return parentLabel + " " + JsonPath(segments.drop(lastKey)).toDisplayString()
}
