package com.example.graphapp

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.navigation.NavBackStackEntry
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.example.graphapp.ui.HomeRoute
import com.example.graphapp.ui.SourceEditorRoute
import com.example.graphapp.ui.home.HomeScreen
import com.example.graphapp.ui.source.SourceEditorScreen
import com.example.graphapp.ui.theme.GraphAppTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            GraphAppTheme {
                val navController = rememberNavController()
                NavHost(navController, startDestination = HomeRoute) {
                    composable<HomeRoute> { entry ->
                        HomeScreen(
                            // Un double toucher ouvrirait deux éditeurs : on ne navigue
                            // que depuis un écran pleinement affiché.
                            onAddSource = { if (entry.isResumed) navController.navigate(SourceEditorRoute()) },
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
