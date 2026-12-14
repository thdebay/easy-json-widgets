package com.easyjsonwidgets.ui

import kotlinx.serialization.Serializable

/** Écrans de l'app, pour la navigation. */
@Serializable
data object HomeRoute

/**
 * Éditeur d'une source ; [sourceId] null pour en créer une. [initialUrl]
 * pré-remplit une nouvelle source, aussitôt testée (exemple de l'accueil).
 */
@Serializable
data class SourceEditorRoute(val sourceId: String? = null, val initialUrl: String? = null)
