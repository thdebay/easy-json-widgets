package com.example.graphapp.data

import java.net.URI
import java.net.URISyntaxException

/**
 * Adresse saisie par l'utilisateur → URL http(s) complète, ou null si elle est
 * invalide. Sans schéma, ajoute `http://` pour une adresse locale (les API
 * domestiques n'ont généralement pas de certificat) et `https://` sinon.
 */
fun normalizeUrl(input: String): String? {
    val trimmed = input.trim()
    if (trimmed.isEmpty() || trimmed.any { it.isWhitespace() }) return null
    val withScheme = if (hasScheme.containsMatchIn(trimmed)) {
        trimmed
    } else {
        val host = trimmed.substringBefore('/').substringBefore('?').substringBefore(':')
        (if (isLocalHost(host)) "http://" else "https://") + trimmed
    }
    val uri = try {
        // parseServerAuthority : exige un hôte et un port numérique valides
        // (« 192.168.1.170:300RDC » serait sinon accepté comme adresse).
        URI(withScheme).parseServerAuthority()
    } catch (e: URISyntaxException) {
        return null
    }
    if (uri.scheme?.lowercase() !in setOf("http", "https")) return null
    if (uri.host.isNullOrEmpty()) return null
    return withScheme
}

private val hasScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")

/** Nom d'hôte ou adresse IPv4 du réseau local (privée, `.local`, sans domaine). */
internal fun isLocalHost(host: String): Boolean {
    val h = host.lowercase()
    if (h == "localhost" || !h.contains('.')) return true
    if (localSuffixes.any { h.endsWith(it) }) return true
    val parts = h.split('.')
    val octets = parts.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 0..255 } }
    if (parts.size != 4 || octets.size != 4) return false
    val (a, b) = octets
    return a == 10 || a == 127 || (a == 172 && b in 16..31) || (a == 192 && b == 168) || (a == 169 && b == 254)
}

private val localSuffixes = listOf(".local", ".lan", ".home", ".home.arpa", ".internal")

/** Résultat de la lecture des en-têtes HTTP saisis, un par ligne. */
sealed interface HeadersInput {
    data class Valid(val headers: List<Header>) : HeadersInput

    /** La ligne [line] (comptée à partir de 1) n'a pas la forme `Nom: valeur`. */
    data class InvalidLine(val line: Int) : HeadersInput
}

/** Lit des en-têtes saisis sous la forme `Nom: valeur`, un par ligne ; les lignes vides sont ignorées. */
fun parseHeaders(text: String): HeadersInput {
    val headers = mutableListOf<Header>()
    text.lines().forEachIndexed { index, raw ->
        val line = raw.trim()
        if (line.isEmpty()) return@forEachIndexed
        val colon = line.indexOf(':')
        val name = if (colon > 0) line.substring(0, colon).trim() else ""
        if (!headerName.matches(name)) return HeadersInput.InvalidLine(index + 1)
        headers += Header(name, line.substring(colon + 1).trim())
    }
    return HeadersInput.Valid(headers)
}

/** Forme texte des en-têtes, relue par [parseHeaders]. */
fun formatHeaders(headers: List<Header>): String =
    headers.joinToString("\n") { "${it.name}: ${it.value}" }

// Caractères autorisés dans un nom d'en-tête (RFC 9110, « token »).
private val headerName = Regex("[!#\$%&'*+.^_`|~0-9A-Za-z-]+")
