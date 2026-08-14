package com.haven.app.ui.chat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haven.app.ui.settings.SettingsViewModel
import com.haven.app.ui.theme.HavenTheme
import dagger.hilt.android.AndroidEntryPoint

/**
 * Lightweight, chrome-free host for the bubble's expanded window and for the notification's
 * "open Haven" tap target — reuses [ChatConversationBody] rather than the full [ChatOverlay]
 * (no header/history sheet needed in a small bubble window).
 */
@AndroidEntryPoint
class GhostBubbleActivity : ComponentActivity() {

    private val viewModel: ChatViewModel by viewModels()
    private val settingsViewModel: SettingsViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val theme by settingsViewModel.theme.collectAsStateWithLifecycle()
            HavenTheme(themeChoice = theme) {
                LaunchedEffect(Unit) { viewModel.openQuickAccessConversation() }
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .statusBarsPadding()
                            .imePadding()
                    ) {
                        GhostIdentityHeader(subtitle = "Quick access")
                        ChatConversationBody(
                            viewModel = viewModel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}
