package com.haven.app.ui.dashboard

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.haven.app.ui.cards.CalendarCard
import com.haven.app.ui.cards.CardType
import com.haven.app.ui.cards.NewsCard
import com.haven.app.ui.cards.StocksCard
import com.haven.app.ui.cards.TasksCard
import com.haven.app.ui.cards.WeatherCard
import com.haven.app.ui.chat.ChatOverlay
import java.util.Calendar

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToSettings: () -> Unit
) {
    val weatherLocationMode by viewModel.weatherLocationMode.collectAsStateWithLifecycle()
    val locationPermission = rememberPermissionState(Manifest.permission.ACCESS_COARSE_LOCATION)

    // Request location permission only when in GPS mode
    LaunchedEffect(locationPermission.status, weatherLocationMode) {
        if (weatherLocationMode == "gps") {
            if (!locationPermission.status.isGranted) {
                locationPermission.launchPermissionRequest()
            } else {
                viewModel.loadWeather()
            }
        } else {
            // Manual mode — no permission needed
            viewModel.loadWeather()
        }
    }

    // Reload weather whenever units, location mode, or city changes
    val weatherUnits by viewModel.weatherUnits.collectAsStateWithLifecycle()
    val weatherCity  by viewModel.weatherCity.collectAsStateWithLifecycle()
    LaunchedEffect(weatherUnits, weatherLocationMode, weatherCity) {
        viewModel.loadWeather()
    }

    val weatherState  by viewModel.weatherState.collectAsStateWithLifecycle()
    val newsState     by viewModel.newsState.collectAsStateWithLifecycle()
    val stockEntities by viewModel.stocks.collectAsStateWithLifecycle()
    val weatherSize   by viewModel.weatherCardSize.collectAsStateWithLifecycle()
    val stocksSize    by viewModel.stocksCardSize.collectAsStateWithLifecycle()
    val newsSize      by viewModel.newsCardSize.collectAsStateWithLifecycle()
    val calSize       by viewModel.calendarCardSize.collectAsStateWithLifecycle()
    val tasksSize     by viewModel.tasksCardSize.collectAsStateWithLifecycle()

    var chatOpen by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { chatOpen = true },
                    containerColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(
                        imageVector = Icons.Default.ChatBubble,
                        contentDescription = "Chat with Ghost",
                        tint = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }
        ) { innerPadding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    DashboardHeader(onProfileClick = onNavigateToSettings)
                }
                item {
                    WeatherCard(
                        state = weatherState,
                        size = weatherSize,
                        onResize = { viewModel.setCardSize(CardType.WEATHER, it) },
                        onRetry = { viewModel.loadWeather() }
                    )
                }
                item {
                    StocksCard(
                        stocks = stockEntities.map { entity ->
                            com.haven.app.data.model.Stock(
                                ticker        = entity.ticker,
                                name          = entity.name,
                                price         = null,
                                change        = null,
                                changePercent = null
                            )
                        },
                        size = stocksSize,
                        onResize = { viewModel.setCardSize(CardType.STOCKS, it) }
                    )
                }
                item {
                    NewsCard(
                        state = newsState,
                        size = newsSize,
                        onResize = { viewModel.setCardSize(CardType.NEWS, it) },
                        onRetry = { viewModel.loadNews() }
                    )
                }
                item {
                    CalendarCard(
                        events = emptyList(),
                        size = calSize,
                        onResize = { viewModel.setCardSize(CardType.CALENDAR, it) }
                    )
                }
                item {
                    TasksCard(
                        tasks = emptyList(),
                        size = tasksSize,
                        onResize = { viewModel.setCardSize(CardType.TASKS, it) }
                    )
                }
            }
        }

        ChatOverlay(
            visible = chatOpen,
            onDismiss = { chatOpen = false }
        )
    }
}

@Composable
private fun DashboardHeader(onProfileClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = greeting(),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer)
                .clickable { onProfileClick() },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Default.Person,
                contentDescription = "Settings",
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

private fun greeting(): String {
    return when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
        in 5..11  -> "Good morning"
        in 12..16 -> "Good afternoon"
        in 17..20 -> "Good evening"
        else      -> "Good night"
    }
}
