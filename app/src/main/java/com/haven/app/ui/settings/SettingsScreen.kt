package com.haven.app.ui.settings

import android.Manifest
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.haven.app.ui.theme.ThemeChoice
import com.haven.app.util.Keys

@OptIn(ExperimentalMaterial3Api::class, ExperimentalPermissionsApi::class)
@Composable
fun SettingsScreen(viewModel: SettingsViewModel, onBack: () -> Unit = {}) {
    val theme                by viewModel.theme.collectAsStateWithLifecycle()
    val llmProvider          by viewModel.llmProvider.collectAsStateWithLifecycle()
    val weatherUnits         by viewModel.weatherUnits.collectAsStateWithLifecycle()
    val weatherLocationMode  by viewModel.weatherLocationMode.collectAsStateWithLifecycle()
    val weatherCity          by viewModel.weatherCity.collectAsStateWithLifecycle()
    val newsTopics          by viewModel.newsTopics.collectAsStateWithLifecycle()
    val googleAccountEmail  by viewModel.googleAccountEmail.collectAsStateWithLifecycle()
    val signInError         by viewModel.signInError.collectAsStateWithLifecycle()
    val quickAccessEnabled  by viewModel.quickAccessEnabled.collectAsStateWithLifecycle()
    val ghostMemories       by viewModel.ghostMemories.collectAsStateWithLifecycle()

    val notificationPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        rememberPermissionState(Manifest.permission.POST_NOTIFICATIONS)
    } else null

    val contactsPermission = rememberPermissionState(Manifest.permission.READ_CONTACTS)
    val context = androidx.compose.ui.platform.LocalContext.current

    val googleSignInLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.handleSignInResult(result.data)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {

            // ── Appearance ────────────────────────────────────────────────────
            SectionHeader("Appearance")
            SectionCard {
                SettingLabel("Theme")
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeChoice.entries.forEach { choice ->
                        FilterChip(
                            selected = theme == choice,
                            onClick = { viewModel.setTheme(choice) },
                            label = {
                                Text(
                                    when (choice) {
                                        ThemeChoice.LIGHT        -> "Light"
                                        ThemeChoice.DARK         -> "Dark"
                                        ThemeChoice.SYSTEM       -> "System"
                                        ThemeChoice.MATERIAL_YOU -> "Material You"
                                    }
                                )
                            }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Weather ───────────────────────────────────────────────────────
            SectionHeader("Weather")
            SectionCard {
                SettingLabel("Units")
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = weatherUnits == "metric",
                        onClick = { viewModel.setWeatherUnits("metric") }
                    )
                    Text(
                        "Celsius (°C)",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(end = 16.dp)
                    )
                    RadioButton(
                        selected = weatherUnits == "imperial",
                        onClick = { viewModel.setWeatherUnits("imperial") }
                    )
                    Text("Fahrenheit (°F)", style = MaterialTheme.typography.bodyMedium)
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                SettingLabel("Location")
                Spacer(Modifier.height(4.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = weatherLocationMode == "gps",
                        onClick = { viewModel.setWeatherLocationMode("gps") }
                    )
                    Column {
                        Text("Use device location", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Requires location permission",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(
                        selected = weatherLocationMode == "manual",
                        onClick = { viewModel.setWeatherLocationMode("manual") }
                    )
                    Text("Enter city manually", style = MaterialTheme.typography.bodyMedium)
                }

                if (weatherLocationMode == "manual") {
                    Spacer(Modifier.height(8.dp))
                    var cityInput by remember { mutableStateOf(weatherCity) }
                    OutlinedTextField(
                        value = cityInput,
                        onValueChange = { cityInput = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("City") },
                        placeholder = { Text("e.g. London, Tokyo, New York") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            viewModel.setWeatherCity(cityInput)
                        })
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { viewModel.setWeatherCity(cityInput) },
                        enabled = cityInput.isNotBlank()
                    ) {
                        Text("Save City")
                    }
                    if (weatherCity.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Currently set to: $weatherCity",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── News ──────────────────────────────────────────────────────────
            SectionHeader("News")
            SectionCard {
                SettingLabel("Followed Topics")
                Spacer(Modifier.height(4.dp))
                Text(
                    "Haven fetches headlines for each topic from Google News RSS. You can also ask Ghost to follow or unfollow topics.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                // Existing topics as removable chips
                if (newsTopics.isNotEmpty()) {
                    TopicChips(
                        topics = newsTopics.map { it.label },
                        onRemove = { label ->
                            newsTopics.find { it.label == label }?.let { viewModel.removeNewsTopic(it) }
                        }
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    Text(
                        "No topics yet — showing default feeds (BBC, Reuters).",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                }

                // Add topic
                var topicInput by rememberSaveable { mutableStateOf("") }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = topicInput,
                        onValueChange = { topicInput = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Topic") },
                        placeholder = { Text("e.g. artificial intelligence") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            viewModel.addNewsTopic(topicInput, topicInput)
                            topicInput = ""
                        })
                    )
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        viewModel.addNewsTopic(topicInput, topicInput)
                        topicInput = ""
                    },
                    enabled = topicInput.isNotBlank()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Add Topic")
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Calendar & Tasks ──────────────────────────────────────────────
            SectionHeader("Calendar & Tasks")
            SectionCard {
                SettingLabel("Google Account")
                Spacer(Modifier.height(4.dp))
                Text(
                    "Connects both the Calendar and Tasks cards. Grants read/write access to your Google Calendar and Tasks.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))

                if (googleAccountEmail != null) {
                    SettingRow("Connected as", googleAccountEmail!!)
                    Spacer(Modifier.height(12.dp))
                    Button(
                        onClick = { viewModel.signOutGoogle() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Disconnect Account")
                    }
                } else {
                    Button(
                        onClick = { viewModel.dismissSignInError(); googleSignInLauncher.launch(viewModel.getSignInIntent()) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Connect Google Account")
                    }
                    if (signInError != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "Sign-in failed: $signInError",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Assistant ─────────────────────────────────────────────────────
            SectionHeader("Assistant")
            SectionCard {
                SettingLabel("LLM Provider")
                Spacer(Modifier.height(8.dp))

                listOf("Ghost", "Gemini", "Claude", "OpenAI").forEach { provider ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = llmProvider == provider,
                            onClick = { viewModel.setLlmProvider(provider) }
                        )
                        Column {
                            Text(
                                text = provider,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = when (provider) {
                                    "Ghost"  -> "On-device · No internet needed"
                                    "Gemini" -> "Google · gemini-2.0-flash"
                                    "Claude" -> "Anthropic · claude-haiku-4-5"
                                    "OpenAI" -> "OpenAI · gpt-4o-mini"
                                    else     -> ""
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(Modifier.height(12.dp))

                if (llmProvider == "Ghost") {
                    GhostModelSection(viewModel)
                } else {
                    val (keyName, placeholder) = when (llmProvider) {
                        "Gemini" -> Keys.GEMINI to "AIza..."
                        "Claude" -> Keys.CLAUDE to "sk-ant-..."
                        "OpenAI" -> Keys.OPENAI to "sk-..."
                        else     -> "" to ""
                    }

                    ApiKeyField(
                        label = "$llmProvider API Key",
                        placeholder = placeholder,
                        initialValue = viewModel.getApiKey(keyName),
                        onSave = { viewModel.saveApiKey(keyName, it) }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = when (llmProvider) {
                            "Gemini" -> "Get a key at aistudio.google.com"
                            "Claude" -> "Get a key at console.anthropic.com"
                            "OpenAI" -> "Get a key at platform.openai.com"
                            else     -> ""
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Ghost Memory ──────────────────────────────────────────────────
            SectionHeader("Ghost Memory")
            SectionCard {
                SettingLabel("What Ghost Remembers")
                Spacer(Modifier.height(4.dp))
                Text(
                    "Facts, preferences, and personality instructions Ghost carries into every conversation. " +
                        "Ghost can add these itself when you tell it something worth remembering, or you can add them here directly.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(10.dp))

                if (ghostMemories.isEmpty()) {
                    Text(
                        "Nothing remembered yet.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                } else {
                    ghostMemories.forEach { memory ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = memory.content,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(onClick = { viewModel.deleteGhostMemory(memory) }) {
                                Icon(Icons.Default.Close, contentDescription = "Forget: ${memory.content}", modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }

                var memoryInput by rememberSaveable { mutableStateOf("") }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = memoryInput,
                        onValueChange = { memoryInput = it },
                        modifier = Modifier.weight(1f),
                        label = { Text("Add a memory") },
                        placeholder = { Text("e.g. only respond in lowercase") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = {
                            viewModel.addGhostMemory(memoryInput)
                            memoryInput = ""
                        })
                    )
                }
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = {
                        viewModel.addGhostMemory(memoryInput)
                        memoryInput = ""
                    },
                    enabled = memoryInput.isNotBlank()
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text(" Add Memory")
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Quick Access ──────────────────────────────────────────────────
            SectionHeader("Quick Access")
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SettingLabel("Floating chat bubble")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Reach Ghost from anywhere as a floating bubble over other apps. The shade notification is hidden while the bubble is active — it only reappears if bubbles are turned off for Haven.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = quickAccessEnabled,
                        onCheckedChange = { checked ->
                            if (checked && notificationPermission != null && !notificationPermission.status.isGranted) {
                                notificationPermission.launchPermissionRequest()
                            }
                            viewModel.setQuickAccessEnabled(checked)
                        }
                    )
                }

                if (quickAccessEnabled) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Bubbles are off for Haven by default — Android requires you to allow them per app, and no app can grant that for you.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Button(
                        onClick = { context.startActivity(bubbleSettingsIntent(context)) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Allow bubbles for Haven")
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── Web Search ────────────────────────────────────────────────────
            SectionHeader("Web Search")
            SectionCard {
                SettingLabel("Google Custom Search")
                Spacer(Modifier.height(4.dp))
                Text(
                    "Lets Ghost search the web and read real results instead of just answering from what it already knows. " +
                        "Get a free API key at console.cloud.google.com and a Search Engine ID at programmablesearchengine.google.com " +
                        "(100 free searches/day).",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                ApiKeyField(
                    label = "Search API Key",
                    placeholder = "AIza...",
                    initialValue = viewModel.getApiKey(Keys.GOOGLE_SEARCH_API_KEY),
                    onSave = { viewModel.saveApiKey(Keys.GOOGLE_SEARCH_API_KEY, it) }
                )
                Spacer(Modifier.height(8.dp))
                ApiKeyField(
                    label = "Search Engine ID (cx)",
                    placeholder = "e.g. a1b2c3d4e5f6g7h8i",
                    initialValue = viewModel.getApiKey(Keys.GOOGLE_SEARCH_CX),
                    onSave = { viewModel.saveApiKey(Keys.GOOGLE_SEARCH_CX, it) }
                )
            }

            Spacer(Modifier.height(8.dp))

            // ── Device Control ───────────────────────────────────────────────
            SectionHeader("Device Control")
            SectionCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SettingLabel("Contacts access")
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Lets Ghost look up a saved contact's number when you ask it to call or text someone by name.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (contactsPermission.status.isGranted) {
                        Text(
                            "Granted",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        TextButton(onClick = { contactsPermission.launchPermissionRequest() }) {
                            Text("Grant")
                        }
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // ── About ─────────────────────────────────────────────────────────
            SectionHeader("About")
            SectionCard {
                SettingRow("App", "Haven")
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingRow("Version", "1.0.0")
                HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.outlineVariant)
                SettingRow("Local LLM", "Ghost (Gemma 4)")
            }

            Spacer(Modifier.height(16.dp))
        }
    }
}

// ── Chip rows ─────────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TopicChips(topics: List<String>, onRemove: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        topics.forEach { label ->
            InputChip(
                selected = false,
                onClick = {},
                label = { Text(label) },
                trailingIcon = {
                    IconButton(
                        onClick = { onRemove(label) },
                        modifier = Modifier.size(18.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Remove $label", modifier = Modifier.size(14.dp))
                    }
                }
            )
        }
    }
}

// ── Shared components ─────────────────────────────────────────────────────────

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun SectionCard(content: @Composable () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column(modifier = Modifier.padding(16.dp)) { content() }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface
    )
}

@Composable
private fun SettingRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun GhostModelSection(viewModel: SettingsViewModel) {
    val state by viewModel.ghostModelState.collectAsStateWithLifecycle()
    var showCellularWarning by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    fun requestDownload() {
        if (viewModel.isOnWifi()) viewModel.startGhostModelDownload()
        else showCellularWarning = true
    }

    when (val s = state) {
        is com.haven.app.llm.GhostModelState.NotDownloaded -> {
            Text(
                "Ghost's model (~2.6GB) isn't downloaded yet — needed to chat on-device.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { requestDownload() }, modifier = Modifier.fillMaxWidth()) {
                Text("Download Ghost model")
            }
        }
        is com.haven.app.llm.GhostModelState.Downloading -> {
            val progress = if (s.totalBytes > 0) s.downloadedBytes.toFloat() / s.totalBytes else 0f
            Text(
                "Downloading Ghost model… ${(progress * 100).toInt()}% (${s.downloadedBytes / 1_000_000}MB / ${s.totalBytes / 1_000_000}MB)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { viewModel.cancelGhostModelDownload() }) { Text("Cancel") }
        }
        is com.haven.app.llm.GhostModelState.Downloaded -> {
            SettingRow("Ghost model", "Downloaded (${s.sizeBytes / 1_000_000}MB)")
            Spacer(Modifier.height(8.dp))
            TextButton(onClick = { showDeleteConfirm = true }) { Text("Delete model") }
        }
        is com.haven.app.llm.GhostModelState.Failed -> {
            Text(
                "Download failed: ${s.message}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error
            )
            Spacer(Modifier.height(8.dp))
            Button(onClick = { requestDownload() }, modifier = Modifier.fillMaxWidth()) {
                Text("Retry download")
            }
        }
    }

    if (showCellularWarning) {
        AlertDialog(
            onDismissRequest = { showCellularWarning = false },
            title = { Text("Not on Wi-Fi") },
            text = { Text("Ghost's model is ~2.6GB. Downloading over cellular data may use a large portion of your data plan. Continue anyway?") },
            confirmButton = {
                TextButton(onClick = {
                    showCellularWarning = false
                    viewModel.startGhostModelDownload()
                }) { Text("Download anyway") }
            },
            dismissButton = {
                TextButton(onClick = { showCellularWarning = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Ghost model?") },
            text = { Text("This removes the ~2.6GB model from your device. You'll need to download it again to use Ghost.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    viewModel.deleteGhostModel()
                }) { Text("Delete") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun ApiKeyField(
    label: String,
    placeholder: String,
    initialValue: String,
    onSave: (String) -> Unit
) {
    var value by remember(initialValue) { mutableStateOf(initialValue) }
    var visible by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = value,
        onValueChange = { value = it; onSave(it) },
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label) },
        placeholder = { Text(placeholder, color = MaterialTheme.colorScheme.onSurfaceVariant) },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                    contentDescription = if (visible) "Hide key" else "Show key",
                    modifier = Modifier.size(20.dp)
                )
            }
        },
        singleLine = true
    )
}

/**
 * Deep-links to the per-app bubble setting. Bubbles are opt-in per app on Android 11+ and an app
 * can't grant that itself, so the best it can do is land the user on the exact screen instead of
 * telling them to hunt for it. Falls back to the app's notification settings if the OEM's Settings
 * app doesn't handle the bubble-specific action.
 */
private fun bubbleSettingsIntent(context: android.content.Context): android.content.Intent {
    val bubbleIntent = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_BUBBLE_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
    val resolves = context.packageManager.resolveActivity(bubbleIntent, 0) != null
    return if (resolves) bubbleIntent
    else android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
}
