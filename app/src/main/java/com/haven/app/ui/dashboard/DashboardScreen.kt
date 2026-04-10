package com.haven.app.ui.dashboard

import android.Manifest
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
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

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun DashboardScreen(viewModel: DashboardViewModel) {
    val locationPermission = rememberPermissionState(Manifest.permission.ACCESS_COARSE_LOCATION)

    LaunchedEffect(locationPermission.status) {
        if (!locationPermission.status.isGranted) {
            locationPermission.launchPermissionRequest()
        } else {
            viewModel.loadWeather()
        }
    }

    val weatherState by viewModel.weatherState.collectAsStateWithLifecycle()
    val weatherSize  by viewModel.weatherCardSize.collectAsStateWithLifecycle()
    val stocksSize   by viewModel.stocksCardSize.collectAsStateWithLifecycle()
    val newsSize     by viewModel.newsCardSize.collectAsStateWithLifecycle()
    val calSize      by viewModel.calendarCardSize.collectAsStateWithLifecycle()
    val tasksSize    by viewModel.tasksCardSize.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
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
                stocks = emptyList(),
                size = stocksSize,
                onResize = { viewModel.setCardSize(CardType.STOCKS, it) }
            )
        }
        item {
            NewsCard(
                articles = emptyList(),
                size = newsSize,
                onResize = { viewModel.setCardSize(CardType.NEWS, it) }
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
