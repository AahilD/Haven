package com.haven.app.ui.chat

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddComment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.haven.app.R
import com.haven.app.data.local.db.entity.ConversationEntity
import com.haven.app.ui.theme.Motion
import com.haven.app.llm.Citation
import com.haven.app.util.LatexSanitizer
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import java.text.SimpleDateFormat
import java.util.Locale

@Composable
fun ChatOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    viewModel: ChatViewModel = hiltViewModel()
) {
    BackHandler(enabled = visible) { onDismiss() }
    val conversations by viewModel.conversations.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    var historyOpen by remember { mutableStateOf(false) }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }, animationSpec = Motion.overlayEnter) +
            fadeIn(animationSpec = Motion.fadeIn),
        exit = slideOutVertically(targetOffsetY = { it }, animationSpec = Motion.overlayExit) +
            fadeOut(animationSpec = Motion.fadeOut)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.90f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
            ) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    GhostIdentityHeader(subtitle = "Your AI assistant", padded = false)
                    Row {
                        IconButton(onClick = { viewModel.newConversation() }) {
                            Icon(
                                imageVector = Icons.Default.AddComment,
                                contentDescription = "New chat",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { historyOpen = true }) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = "Chat history",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                ChatConversationBody(
                    viewModel = viewModel,
                    modifier = Modifier
                        .weight(1f)
                        .imePadding()
                )
            }

            if (historyOpen) {
                ChatHistorySheet(
                    conversations = conversations,
                    activeConversationId = activeConversationId,
                    onSelect = { viewModel.switchConversation(it); historyOpen = false },
                    onDelete = { viewModel.deleteConversation(it) },
                    onRename = { id, title -> viewModel.renameConversation(id, title) },
                    onNewChat = { viewModel.newConversation(); historyOpen = false },
                    onDismiss = { historyOpen = false }
                )
            }
        }
    }
}

/** The message list + input bar, with no header chrome — reused by [ChatOverlay] and the bubble/quick-access UI. */
@Composable
fun ChatConversationBody(viewModel: ChatViewModel, modifier: Modifier = Modifier) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxWidth()) {
        val listState = rememberLazyListState()
        val visibleMessages = messages.filter { it.role == "user" || (it.role == "assistant" && it.content.isNotBlank()) }
        // Also keyed on the streaming text so the view follows the answer as it grows, but
        // scrolled without animation during streaming — animating every token fights the user and
        // never settles.
        LaunchedEffect(visibleMessages.size, isLoading) {
            val target = visibleMessages.size - 1 + if (isLoading) 1 else 0
            if (target >= 0) listState.animateScrollToItem(target)
        }
        // Follow the answer only when the user is already at the bottom, and without animation.
        // Animating a scroll per token never settles, and force-scrolling steals the view from
        // someone who has deliberately scrolled up to re-read something.
        LaunchedEffect(streamingText) {
            if (streamingText == null) return@LaunchedEffect
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: return@LaunchedEffect
            if (lastVisible >= info.totalItemsCount - 2) {
                listState.scrollToItem((info.totalItemsCount - 1).coerceAtLeast(0))
            }
        }
        SelectionContainer(modifier = Modifier.weight(1f)) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                state = listState,
                verticalArrangement = Arrangement.spacedBy(20.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(vertical = 12.dp)
            ) {
                item {
                    GhostBubble("Hi Aahil! I'm Ghost. Ask me anything or tell me what to do.")
                }
                // Keyed so appending a message doesn't rebuild the rows above it.
                itemsIndexed(
                    items = visibleMessages,
                    key = { index, msg -> "$index-${msg.role}-${msg.content.hashCode()}" }
                ) { index, msg ->
                    if (msg.role == "user") UserBubble(msg.content)
                    else GhostBubble(
                        text = msg.content,
                        providerName = msg.providerName,
                        source = msg.source,
                        citations = msg.citations,
                        durationMs = msg.durationMs,
                        isError = msg.isError,
                        onRetry = if (msg.isError && index == visibleMessages.lastIndex) {
                            { viewModel.retryLastMessage() }
                        } else null
                    )
                }
                if (isLoading) {
                    item(key = "in-progress") {
                        // Show the answer as it arrives; fall back to the dots until the first
                        // token lands (prefill still has to finish before anything can stream).
                        val partial = streamingText
                        if (partial.isNullOrBlank()) TypingIndicator() else GhostBubble(text = partial)
                    }
                }
            }
        }

        ChatInputBar(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            enabled = !isLoading,
            onSend = { viewModel.sendMessage(it) }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChatHistorySheet(
    conversations: List<ConversationEntity>,
    activeConversationId: Long?,
    onSelect: (Long) -> Unit,
    onDelete: (Long) -> Unit,
    onRename: (Long, String) -> Unit,
    onNewChat: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState()
    val dateFmt = remember { SimpleDateFormat("MMM d, h:mm a", Locale.getDefault()) }
    var renamingConversation by remember { mutableStateOf<ConversationEntity?>(null) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Chat history",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                IconButton(onClick = onNewChat) {
                    Icon(imageVector = Icons.Default.AddComment, contentDescription = "New chat")
                }
            }

            if (conversations.isEmpty()) {
                Text(
                    text = "No past conversations yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 24.dp)
                )
            } else {
                Column(modifier = Modifier.padding(bottom = 24.dp)) {
                    conversations.forEach { conversation ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(
                                        if (conversation.id == activeConversationId)
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                                        else MaterialTheme.colorScheme.background
                                    )
                                    .padding(8.dp)
                            ) {
                                Text(
                                    text = conversation.title,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = dateFmt.format(java.util.Date(conversation.updatedAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row {
                                IconButton(onClick = { renamingConversation = conversation }) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = "Rename",
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onSelect(conversation.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = "Open",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                                IconButton(onClick = { onDelete(conversation.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete",
                                        tint = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renamingConversation?.let { conversation ->
        RenameDialog(
            initialTitle = conversation.title,
            onConfirm = { newTitle -> onRename(conversation.id, newTitle); renamingConversation = null },
            onDismiss = { renamingConversation = null }
        )
    }
}

@Composable
private fun RenameDialog(initialTitle: String, onConfirm: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initialTitle) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename conversation") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = { if (text.isNotBlank()) onConfirm(text) }) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * Assistant replies render as plain flowing markdown (headers, lists, code blocks) with no chat-bubble
 * box around them — matching Gemini/Claude's style, where only the user's own messages get a bubble.
 */
@Composable
private fun GhostBubble(
    text: String,
    providerName: String? = null,
    source: String? = null,
    citations: List<Citation> = emptyList(),
    durationMs: Long? = null,
    isError: Boolean = false,
    onRetry: (() -> Unit)? = null
) {
    Row(
        verticalAlignment = Alignment.Top
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (isError) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer
                ) {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            } else {
                Markdown(
                    content = LatexSanitizer.sanitize(text),
                    // Body style pinned to the same one the streaming path uses, so the answer
                    // doesn't visibly re-set when formatting is applied at the end of a stream.
                    typography = markdownTypography(
                        text = MaterialTheme.typography.bodyMedium,
                        paragraph = MaterialTheme.typography.bodyMedium
                    ),
                    colors = markdownColor(
                        text = MaterialTheme.colorScheme.onSurface,
                        codeBackground = MaterialTheme.colorScheme.surfaceVariant,
                        inlineCodeBackground = MaterialTheme.colorScheme.surfaceVariant,
                        dividerColor = MaterialTheme.colorScheme.outlineVariant
                    )
                )
            }
            if (citations.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                SourceCards(citations)
            }
            if (!providerName.isNullOrBlank()) {
                // provider · where the answer came from · how long it took
                val meta = listOfNotNull(
                    providerName,
                    source?.takeIf { it.isNotBlank() },
                    durationMs?.let { "%.1fs".format(it / 1000f) }
                ).joinToString(" · ")
                Text(
                    text = meta,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 2.dp)
                )
            }
            if (onRetry != null) {
                TextButton(onClick = onRetry, modifier = Modifier.padding(top = 2.dp)) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(Modifier.width(4.dp))
                    Text("Retry", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun UserBubble(text: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp, 4.dp, 18.dp, 18.dp),
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.widthIn(max = 280.dp)
        ) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
            )
        }
    }
}

/**
 * Ghost's name badge, shared by the in-app overlay and the bubble window.
 *
 * The bubble previously had no header at all, so the two surfaces didn't read as the same product.
 * Sharing one composable means they can't drift apart as either changes.
 */
@Composable
fun GhostIdentityHeader(subtitle: String, padded: Boolean = true) {
    Row(
        modifier = if (padded) Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)
                   else Modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_ghost_notification),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = "Ghost",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * The sources Ghost actually read, shown as a horizontal strip under the answer.
 *
 * Without this a searched answer is indistinguishable from a recalled one — the user gets prose
 * with no way to check it or read further. The provenance label ("Search"/"Wiki") says *that* a
 * source was used; this says *which*, and makes it tappable.
 */
@Composable
private fun SourceCards(citations: List<Citation>) {
    val uriHandler = LocalUriHandler.current
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(citations, key = { it.url ?: it.title }) { citation ->
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .width(190.dp)
                    .clickable(enabled = citation.url != null) {
                        citation.url?.let { runCatching { uriHandler.openUri(it) } }
                    }
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = if (citation.kind == Citation.Kind.WIKI) Icons.AutoMirrored.Filled.MenuBook
                                          else Icons.Default.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (citation.kind == Citation.Kind.WIKI) "Wikipedia" else domainOf(citation.url),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = citation.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** Host only — a full URL in a 190dp card is unreadable and tells the reader nothing useful. */
private fun domainOf(url: String?): String =
    url?.removePrefix("https://")?.removePrefix("http://")?.removePrefix("www.")
        ?.substringBefore('/')
        ?.takeIf { it.isNotBlank() } ?: "Web"

/** Three-dot pulsing indicator shown while Ghost is generating a reply, in place of a placeholder text bubble. */
@Composable
private fun TypingIndicator() {
    val transition = rememberInfiniteTransition(label = "typing")
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        repeat(3) { index ->
            val alpha by transition.animateFloat(
                initialValue = 0.25f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(
                    animation = tween(600, delayMillis = index * 150),
                    repeatMode = RepeatMode.Reverse
                ),
                label = "dot$index"
            )
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha))
            )
        }
    }
}

/** Gemini-style pill input: flat, tonal background, grows with content up to a cap, then scrolls internally. */
@Composable
private fun ChatInputBar(
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onSend: (String) -> Unit
) {
    var text by remember { mutableStateOf("") }
    val canSend = enabled && text.isNotBlank()

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier.padding(start = 18.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            BasicTextField(
                value = text,
                onValueChange = { text = it },
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp, max = 140.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 8.dp),
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Default),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (text.isEmpty()) {
                            Text(
                                "Ask Ghost...",
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        innerTextField()
                    }
                }
            )
            IconButton(
                onClick = { if (canSend) { onSend(text); text = "" } },
                enabled = canSend,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (canSend) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Send,
                    contentDescription = "Send",
                    tint = if (canSend) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
