package com.example.graphapp.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject

/** Une ligne de l'arbre JSON affiché : un nœud visible, à sa profondeur. */
data class TreeRow(
    val path: JsonPath,
    val depth: Int,
    /** Clé (`temperature`) ou indice (`[0]`) ; null pour une racine qui n'est ni objet ni tableau. */
    val name: String?,
    val element: JsonElement,
    val expanded: Boolean,
) {
    val isContainer: Boolean get() = element is JsonObject || element is JsonArray

    val childCount: Int
        get() = when (element) {
            is JsonObject -> element.size
            is JsonArray -> element.size
            else -> 0
        }
}

/**
 * Lignes visibles de l'arbre, dans l'ordre d'affichage. La racine n'a pas de
 * ligne quand c'est un objet ou un tableau : ses enfants sont au premier niveau.
 */
fun visibleRows(root: JsonElement, expanded: Set<JsonPath>): List<TreeRow> {
    val rows = mutableListOf<TreeRow>()
    fun visit(element: JsonElement, path: JsonPath, name: String, depth: Int) {
        val isExpanded = path in expanded
        rows += TreeRow(path, depth, name, element, isExpanded)
        if (isExpanded) children(element, path).forEach { (childPath, childName, child) -> visit(child, childPath, childName, depth + 1) }
    }
    if (root is JsonObject || root is JsonArray) {
        children(root, JsonPath.Root).forEach { (path, name, child) -> visit(child, path, name, 0) }
    } else {
        rows += TreeRow(JsonPath.Root, 0, null, root, expanded = false)
    }
    return rows
}

/**
 * Nœuds dépliés à l'ouverture. Un petit document est entièrement déplié, pour
 * que la valeur cherchée soit visible sans manipulation ; au-delà de
 * [SMALL_DOCUMENT_NODES] nœuds, seuls les deux premiers niveaux le sont.
 */
fun defaultExpanded(root: JsonElement): Set<JsonPath> {
    val containers = mutableListOf<Pair<JsonPath, Int>>()
    var nodes = 0
    fun walk(element: JsonElement, path: JsonPath, depth: Int) {
        nodes++
        if (element is JsonObject || element is JsonArray) containers += path to depth
        children(element, path).forEach { (childPath, _, child) -> walk(child, childPath, depth + 1) }
    }
    walk(root, JsonPath.Root, 0)
    val kept = if (nodes <= SMALL_DOCUMENT_NODES) containers else containers.filter { (_, depth) -> depth <= 1 }
    return kept.map { it.first }.toSet()
}

const val SMALL_DOCUMENT_NODES = 200

private fun children(element: JsonElement, path: JsonPath): List<Triple<JsonPath, String, JsonElement>> =
    when (element) {
        is JsonObject -> element.entries.map { (key, child) -> Triple(path.child(key), key, child) }
        is JsonArray -> element.mapIndexed { index, child -> Triple(path.child(index), "[$index]", child) }
        else -> emptyList()
    }
