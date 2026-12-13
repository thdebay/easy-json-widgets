plugins {
    alias(libs.plugins.android.application) apply false
    // AGP 9 compile le Kotlin lui-même : le plugin Kotlin n'est pas appliqué
    // dans app/, il est seulement déclaré ici pour fixer la version du
    // compilateur, qui doit être celle du plugin Compose.
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
}
