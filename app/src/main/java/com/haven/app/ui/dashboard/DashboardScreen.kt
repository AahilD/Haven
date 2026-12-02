package com.haven.app.ui.dashboard

import android.Manifest
import com.haven.app.ui.theme.ButtonShape
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.pointer.pointerInput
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
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.outlined.Person
import androidx.compose.ui.unit.em
import com.haven.app.ui.theme.CapsTitle
import com.haven.app.ui.theme.Stripes
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    // Layout editing is an explicit mode rather than gestures that are always live. Outside it a
    // vertical drag is unambiguously a scroll, which is both clearer to use and cheaper to render:
    // the reorder detector, render layer and z-sorting below only exist while editing.
    var editMode by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = editMode) { editMode = false }

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            floatingActionButton = {
                FloatingActionButton(
                    onClick = {
                        if (editMode) {
                            editMode = false
                        } else {
                            chatOpen = true
                            viewModel.setChatOpen(true)
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Icon(
                        imageVector = if (editMode) Icons.Default.Check else Icons.Default.ChatBubble,
                        contentDescription = if (editMode) "Done editing layout" else "Chat with Ghost",
                        tint = MaterialTheme.colorScheme.onPrimaryContainer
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
                    if (editMode) {
                        EditModeHeader(onDone = { editMode = false })
                    } else {
                        DashboardHeader(onProfileClick = onNavigateToSettings)
                    }
                }
                items(cardOrder, key = { it.name }) { type ->
                    val isDragging = editMode && reorderState.draggingKey == type.name
                    // The drag detector, render layer and z-sorting are attached ONLY in edit mode.
                    // Applied unconditionally they cost a layer per card on every frame and put a
                    // long-press detector on every item, competing with the list for scroll.
                    val interaction = if (editMode) {
                        Modifier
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
                    } else {
                        Modifier.pointerInput(Unit) {
                            detectTapGestures(onLongPress = { editMode = true })
                        }
                    }
                    Box(modifier = interaction) {
                        when (type) {
                            CardType.WEATHER -> WeatherCard(
                                state = weatherState,
                                size = weatherSize,
                                onResize = { viewModel.setCardSize(CardType.WEATHER, it) },
                                onRetry = { viewModel.loadWeather() },
                                editMode = editMode
                            )
                            CardType.NEWS -> NewsCard(
                                state = newsState,
                                size = newsSize,
                                onResize = { viewModel.setCardSize(CardType.NEWS, it) },
                                onRetry = { viewModel.loadNews() },
                                onArticleClick = { selectedArticle = it },
                                editMode = editMode
                            )
                            CardType.STOCKS -> StocksCard(
                                state = stocksState,
                                size = stocksSize,
                                onResize = { viewModel.setCardSize(CardType.STOCKS, it) },
                                editMode = editMode
                            )
                            CardType.CALENDAR -> CalendarCard(
                                state = calendarState,
                                size = calSize,
                                onResize = { viewModel.setCardSize(CardType.CALENDAR, it) },
                                onFetchMonth = { offset -> viewModel.getEventsForMonth(offset) },
                                onAddEvent = { viewModel.addEvent(it) },
                                onUpdateEvent = { viewModel.updateEvent(it) },
                                onDeleteEvent = { viewModel.deleteEvent(it) },
                                editMode = editMode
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
                                onDeleteTask = { viewModel.deleteTask(it) },
                                editMode = editMode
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
    // No statusBarsPadding here: this is an item inside the Scaffold's content, and the Scaffold's
    // innerPadding has already inset the system bars. Doing both left a second status bar's worth
    // of dead space above the greeting.
    Column(modifier = Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp)) {
        // The six-colour band that tops the website and StatGarden.
        Stripes(Modifier.clip(RoundedCornerShape(3.dp)))
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(Date()).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                CapsTitle(
                    text = greeting(),
                    style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 0.08.em),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surface)
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(8.dp))
                    .clickable { onProfileClick() },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = "Settings",
                    tint = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(22.dp)
                )
            }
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

/**
 * Replaces the greeting while the layout is being edited, so the mode is unmistakable and there's
 * an obvious way out that doesn't rely on knowing the FAB changed meaning.
 */
@Composable
private fun EditModeHeader(onDone: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // No statusBarsPadding here: this is an item inside the Scaffold's content, and the
            // Scaffold's innerPadding has already inset the system bars. Doing both left a second
            // status bar's worth of dead space above the greeting.
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            CapsTitle(
                text = "Edit layout",
                style = MaterialTheme.typography.headlineSmall.copy(letterSpacing = 0.08.em),
                color = MaterialTheme.colorScheme.onBackground
            )
            Text(
                text = "Drag to reorder",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        TextButton(shape = ButtonShape, onClick = onDone) { Text("Done") }
    }
}
