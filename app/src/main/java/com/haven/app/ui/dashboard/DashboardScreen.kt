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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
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
import com.haven.app.data.model.NewsArticle
import com.haven.app.ui.news.ArticleWebViewOverlay
import java.util.Calendar

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToSettings: () -> Unit
) {
    val weatherLocationMode by viewModel.weatherLocationMode.collectAsStateWithLifecycle()
    val locationPermission = rememberPermissionState(Manifest.permission.ACCESS_COARSE_LOCATION)

    // Request location permission when in GPS mode, and reload weather whenever
    // units, location mode, city, or the granted permission changes.
    val weatherUnits by viewModel.weatherUnits.collectAsStateWithLifecycle()
    val weatherCity  by viewModel.weatherCity.collectAsStateWithLifecycle()
    LaunchedEffect(locationPermission.status, weatherLocationMode, weatherUnits, weatherCity) {
        if (weatherLocationMode == "gps" && !locationPermission.status.isGranted) {
            locationPermission.launchPermissionRequest()
        } else {
            viewModel.loadWeather()
        }
    }

    val weatherState  by viewModel.weatherState.collectAsStateWithLifecycle()
    val newsState     by viewModel.newsState.collectAsStateWithLifecycle()
    val calendarState by viewModel.calendarState.collectAsStateWithLifecycle()
    val tasksState    by viewModel.tasksState.collectAsStateWithLifecycle()
    val stocksState   by viewModel.stocksState.collectAsStateWithLifecycle()
    val weatherSize   by viewModel.weatherCardSize.collectAsStateWithLifecycle()
    val newsSize      by viewModel.newsCardSize.collectAsStateWithLifecycle()
    val calSize       by viewModel.calendarCardSize.collectAsStateWithLifecycle()
    val tasksSize     by viewModel.tasksCardSize.collectAsStateWithLifecycle()
    val stocksSize    by viewModel.stocksCardSize.collectAsStateWithLifecycle()
    val cardOrder     by viewModel.cardOrder.collectAsStateWithLifecycle()
    val taskLists     by viewModel.taskLists.collectAsStateWithLifecycle()
    val selectedTaskList by viewModel.selectedTaskList.collectAsStateWithLifecycle()

    // Persisted rather than remembered: the process is routinely killed while backgrounded (Haven
    // holds ~2.8GB with the Ghost model loaded), so plain `remember` — and even rememberSaveable,
    // which doesn't survive process death without saved instance state — would drop the user back
    // to the dashboard mid-conversation.
    val chatOpenPersisted by viewModel.chatOpen.collectAsStateWithLifecycle()
    var chatOpen by remember { mutableStateOf(false) }
    LaunchedEffect(chatOpenPersisted) { if (chatOpenPersisted) chatOpen = true }

    var selectedArticle by remember { mutableStateOf<NewsArticle?>(null) }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            floatingActionButton = {
                FloatingActionButton(
                    onClick = { chatOpen = true; viewModel.setChatOpen(true) },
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
            val listState = rememberLazyListState()
            val reorderState = rememberReorderState(
                listState = listState,
                // The header occupies index 0, so shift into card-order space.
                onMove = { from, to -> viewModel.moveCard(from - 1, to - 1) },
                onCommit = { viewModel.commitCardOrder() }
            )

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                state = listState,
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 8.dp,
                    bottom = 16.dp
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item(key = "header") {
                    DashboardHeader(onProfileClick = onNavigateToSettings)
                }
                items(cardOrder, key = { it.name }) { type ->
                    val isDragging = reorderState.draggingKey == type.name
                    Box(
                        modifier = Modifier
                            .zIndex(if (isDragging) 1f else 0f)
                            .graphicsLayer {
                                if (isDragging) {
                                    translationY = reorderState.dragOffset
                                    scaleX = 1.02f
                                    scaleY = 1.02f
                                    shadowElevation = 16f
                                }
                            }
                            .reorderable(reorderState, type.name)
                    ) {
                        when (type) {
                            CardType.WEATHER -> WeatherCard(
                                state = weatherState,
                                size = weatherSize,
                                onResize = { viewModel.setCardSize(CardType.WEATHER, it) },
                                onRetry = { viewModel.loadWeather() }
                            )
                            CardType.NEWS -> NewsCard(
                                state = newsState,
                                size = newsSize,
                                onResize = { viewModel.setCardSize(CardType.NEWS, it) },
                                onRetry = { viewModel.loadNews() },
                                onArticleClick = { selectedArticle = it }
                            )
                            CardType.STOCKS -> StocksCard(
                                state = stocksState,
                                size = stocksSize,
                                onResize = { viewModel.setCardSize(CardType.STOCKS, it) }
                            )
                            CardType.CALENDAR -> CalendarCard(
                                state = calendarState,
                                size = calSize,
                                onResize = { viewModel.setCardSize(CardType.CALENDAR, it) },
                                onFetchMonth = { offset -> viewModel.getEventsForMonth(offset) },
                                onAddEvent = { viewModel.addEvent(it) },
                                onUpdateEvent = { viewModel.updateEvent(it) },
                                onDeleteEvent = { viewModel.deleteEvent(it) }
                            )
                            CardType.TASKS -> TasksCard(
                                state = tasksState,
                                size = tasksSize,
                                onResize = { viewModel.setCardSize(CardType.TASKS, it) },
                                taskLists = taskLists,
                                selectedTaskList = selectedTaskList,
                                onSelectTaskList = { viewModel.selectTaskList(it) },
                                onToggleComplete = { task, done -> viewModel.setTaskCompleted(task, done) },
                                onAddTask = { title, notes, due -> viewModel.addTask(title, notes, due) },
                                onUpdateTask = { viewModel.updateTask(it) },
                                onDeleteTask = { viewModel.deleteTask(it) }
                            )
                        }
                    }
                }
            }
        }

        ChatOverlay(
            visible = chatOpen,
            onDismiss = { chatOpen = false; viewModel.setChatOpen(false) }
        )

        ArticleWebViewOverlay(
            article = selectedArticle,
            onDismiss = { selectedArticle = null }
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
