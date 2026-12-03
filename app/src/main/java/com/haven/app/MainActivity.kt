package com.haven.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.haven.app.ui.dashboard.DashboardScreen
import com.haven.app.ui.navigation.Screen
import com.haven.app.ui.settings.SettingsScreen
import com.haven.app.ui.settings.SettingsViewModel
import com.haven.app.ui.theme.HavenTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        DemoMode.start(intent.getBooleanExtra("demo", false), intent.getStringExtra("demo_theme"))
        setContent {
            val theme by settingsViewModel.theme.collectAsStateWithLifecycle()

            HavenTheme(themeChoice = DemoMode.theme ?: theme) {
                val navController = rememberNavController()
                NavHost(
                    navController = navController,
                    startDestination = Screen.Dashboard.route
                ) {
                    composable(Screen.Dashboard.route) {
                        DashboardScreen(
                            viewModel = hiltViewModel(),
                            onNavigateToSettings = { navController.navigate(Screen.Settings.route) }
                        )
                    }
                    composable(Screen.Settings.route) {
                        SettingsScreen(
                            viewModel = settingsViewModel,
                            onBack = { navController.popBackStack() }
                        )
                    }
                }
            }
        }
    }
}
