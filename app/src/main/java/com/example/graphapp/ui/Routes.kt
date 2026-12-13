package com.example.graphapp.ui

import kotlinx.serialization.Serializable

/** Écrans de l'app, pour la navigation. */
@Serializable
data object HomeRoute

/** Éditeur d'une source ; [sourceId] null pour en créer une. */
@Serializable
data class SourceEditorRoute(val sourceId: String? = null)
