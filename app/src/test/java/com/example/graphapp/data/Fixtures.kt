package com.example.graphapp.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * Réponse réelle de `/api/latest` du serveur domotique (mqtt-server),
 * enregistrée le 2026-12-13 : le cas d'usage de référence de la V1.
 */
fun apiLatest(): JsonElement = Json.parseToJsonElement(resource("api-latest.json"))

private fun resource(name: String): String =
    requireNotNull(object {}.javaClass.getResource("/$name")) { "Ressource de test absente : $name" }.readText()
