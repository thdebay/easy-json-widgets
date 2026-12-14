package com.easyjsonwidgets

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.easyjsonwidgets.data.EXAMPLE_SOURCE_URL
import com.easyjsonwidgets.ui.HomeRoute
import com.easyjsonwidgets.ui.SourceEditorRoute
import com.easyjsonwidgets.ui.home.HomeScreen
import com.easyjsonwidgets.ui.source.SourceEditorScreen
import com.easyjsonwidgets.ui.theme.EasyJsonWidgetsTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            EasyJsonWidgetsTheme {
                val navController = rememberNavController()
                NavHost(navController, startDestination = HomeRoute) {
                    composable<HomeRoute> { entry ->
                        HomeScreen(
                            // Un double toucher ouvrirait deux éditeurs : on ne navigue
                            // que depuis un écran pleinement affiché.
                            onAddSource = { if (entry.isResumed) navController.navigate(SourceEditorRoute()) },
                            onTryExample = {
                                if (entry.isResumed) navController.navigate(SourceEditorRoute(initialUrl = EXAMPLE_SOURCE_URL))
                            },
                            onEditSource = { id -> if (entry.isResumed) navController.navigate(SourceEditorRoute(id)) },
                        )
                    }
                    composable<SourceEditorRoute> {
                        SourceEditorScreen(onClose = { navController.popBackStack(HomeRoute, inclusive = false) })
                    }
                }
            }
        }
    }
}

private val NavBackStackEntry.isResumed: Boolean
    get() = lifecycle.currentState == Lifecycle.State.RESUMED
