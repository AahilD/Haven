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
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import android.content.ClipData
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import com.haven.app.util.LatexSanitizer
import kotlinx.coroutines.launch
import com.mikepenz.markdown.m3.Markdown
import com.mikepenz.markdown.m3.markdownColor
import com.mikepenz.markdown.m3.markdownTypography
import com.mikepenz.markdown.model.markdownPadding
import java.text.SimpleDateFormat
import java.util.Locale
import androidx.compose.runtime.derivedStateOf
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.animation.scaleOut
import androidx.compose.animation.scaleIn
import kotlinx.coroutines.isActive
import androidx.compose.foundation.interaction.DragInteraction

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
                // Fully opaque. At 90% the dashboard showed straight through the conversation —
                // "Good night", the week strip and the task list were legible behind the reply
                // text, which is a readability problem, not a depth effect.
                .background(MaterialTheme.colorScheme.background)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    // safeDrawing, not statusBarsPadding: the chat only ever inset its top, so with
                    // edge-to-edge the input bar sat underneath the gesture bar at the bottom. This
                    // covers status bar, navigation bar, display cutout and the IME in one — and
                    // because insets union by max rather than sum, it replaces the separate
                    // imePadding() below instead of stacking with it.
                    .windowInsetsPadding(WindowInsets.safeDrawing)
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
                    modifier = Modifier.weight(1f)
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
fun ChatConversationBody(viewModel: ChatViewModel, modifier: Modifier = Modifier) {
    val messages by viewModel.messages.collectAsStateWithLifecycle()
    val isLoading by viewModel.isLoading.collectAsStateWithLifecycle()
    val streamingText by viewModel.streamingText.collectAsStateWithLifecycle()

    Column(modifier = modifier.fillMaxWidth()) {
        val listState = rememberLazyListState()
        val visibleMessages = messages.filter { it.role == "user" || (it.role == "assistant" && it.content.isNotBlank()) }

        // Whether the newest content is actually on screen. Everything below keys off this rather
        // than scrolling unconditionally: being dragged back down mid-answer makes it impossible to
        // read the start of a long reply while the rest is still being written.
        val isAtBottom by remember {
            derivedStateOf {
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull() ?: return@derivedStateOf true
                last.index == info.totalItemsCount - 1 &&
                    last.offset + last.size <= info.viewportEndOffset + AT_BOTTOM_SLACK_PX
            }
        }

        // A new message jumps to the bottom only if the user was already there — except their own
        // message, which always does, since they just pressed send and expect to see it.
        var openedOnce by remember { mutableStateOf(false) }
        LaunchedEffect(visibleMessages.size) {
            if (visibleMessages.isEmpty()) return@LaunchedEffect
            if (isAtBottom || visibleMessages.last().role == "user") {
                // The first pass positions the view on an already-full conversation, so it jumps;
                // later ones follow a message the user just watched arrive, so they animate.
                listState.scrollToBottom(animate = openedOnce)
            }
            openedOnce = true
        }

        // Opening the keyboard shrinks the viewport out from under the conversation, which would
        // otherwise leave the newest message hidden behind it.
        val imeVisible = WindowInsets.isImeVisible
        LaunchedEffect(imeVisible) {
            if (imeVisible) listState.scrollToBottom(animate = false)
        }

        // Following disengages only when the *user* drags, never merely because the text outran
        // the scroll. Gating on "is the view at the bottom" instead was a latch: with the reveal
        // updating ~30x/sec the follow effect was restarted and cancelled mid-scroll, fell a little
        // behind, and having fallen behind concluded the user had scrolled away and stopped
        // following for the rest of the answer.
        var userScrolledAway by remember { mutableStateOf(false) }
        LaunchedEffect(listState) {
            listState.interactionSource.interactions.collect { interaction ->
                if (interaction is DragInteraction.Start) userScrolledAway = true
            }
        }
        // Getting back to the bottom under your own steam re-engages it.
        LaunchedEffect(isAtBottom) { if (isAtBottom) userScrolledAway = false }

        // Follow the answer as it grows, once per frame for as long as it is streaming.
        //
        // Keyed on *whether* a stream is running rather than on its text: keying on the text
        // restarted this effect on every reveal tick, so it spent its life being cancelled before
        // it could scroll. Scrolling by the overshoot moves only the pixels the content actually
        // grew — scrollToItem(lastIndex) would pin the message's top to the viewport top, which for
        // a reply taller than the screen shows its beginning and pushes new text off the bottom.
        val isStreaming = streamingText != null
        LaunchedEffect(isStreaming) {
            if (!isStreaming) return@LaunchedEffect
            while (isActive) {
                withFrameNanos { }
                if (userScrolledAway) continue
                val info = listState.layoutInfo
                val last = info.visibleItemsInfo.lastOrNull() ?: continue
                if (last.index < info.totalItemsCount - 1) continue
                val overshoot = last.offset + last.size - info.viewportEndOffset
                if (overshoot > 0) listState.scrollBy(overshoot.toFloat())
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
                    GhostBubble(
                        "Hi Aahil! I'm Ghost. Ask me anything or tell me what to do.\n\n" +
                            "Start a message with a command to pick the tool yourself — " +
                            "**/search**, **/wiki**, **/task**, **/calendar**, **/news**, " +
                            "**/device**, **/remember**, or **/model** to answer with no tools " +
                            "(the fastest)."
                    )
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
                        if (partial.isNullOrBlank()) TypingIndicator() else GhostBubble(text = partial, streaming = true)
                    }
                }
            }
        }

        // Only while there is something new to jump back to — scrolling up through finished
        // history shouldn't put a button on screen.
        AnimatedVisibility(
            visible = userScrolledAway && isLoading,
            enter = fadeIn() + scaleIn(initialScale = 0.85f),
            exit = fadeOut() + scaleOut(targetScale = 0.85f)
        ) {
            val scope = rememberCoroutineScope()
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    tonalElevation = 3.dp,
                    onClick = { scope.launch { listState.scrollToBottom() } }
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.KeyboardArrowDown,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "Jump to latest",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        ChatInputBar(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            isGenerating = isLoading,
            onSend = { viewModel.sendMessage(it) },
            onStop = { viewModel.cancelTurn() }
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
    /** Mid-stream: use the cheap in-place renderer instead of rebuilding the markdown tree. */
    streaming: Boolean = false,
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
            } else if (streaming || !needsFullMarkdown(LatexSanitizer.sanitize(text))) {
                // Also handles finished replies whose formatting the streaming renderer covers, so
                // the common answer is drawn by one renderer from first token to last and never
                // re-flows. See needsFullMarkdown.
                StreamingText(text = LatexSanitizer.sanitize(text))
            } else {
                Markdown(
                    content = LatexSanitizer.sanitize(text),
                    // Spacing pinned to the same values StreamingText uses. Left at defaults, the
                    // markdown renderer put a full blank line between list items while the
                    // streaming renderer packed them tightly — so a bulleted answer visibly
                    // *expanded* the moment it finished. Matching both ends makes the handover
                    // invisible, and the tighter spacing fits more answer on a phone screen.
                    padding = markdownPadding(
                        block = ChatSpacing.BLOCK,
                        list = ChatSpacing.LIST,
                        listItemTop = ChatSpacing.LIST_ITEM,
                        listItemBottom = ChatSpacing.LIST_ITEM
                    ),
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
                // provider · where the answer came from · how long it took, with a copy action
                val meta = listOfNotNull(
                    providerName,
                    source?.takeIf { it.isNotBlank() },
                    durationMs?.let { "%.1fs".format(it / 1000f) }
                ).joinToString(" · ")
                val clipboard = LocalClipboard.current
                val clipboardScope = rememberCoroutineScope()
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(6.dp))
                    IconButton(
                        onClick = {
                            clipboardScope.launch {
                                clipboard.setClipEntry(ClipEntry(ClipData.newPlainText("Ghost reply", text)))
                            }
                        },
                        modifier = Modifier.size(22.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy reply",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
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
    isGenerating: Boolean = false,
    onSend: (String) -> Unit,
    onStop: () -> Unit = {}
) {
    var text by remember { mutableStateOf("") }
    val canSend = !isGenerating && text.isNotBlank()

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
            // Becomes a stop control while generating. A local reply can run 45s+, and having no
            // way out of a wrong question — short of waiting it out — is worse the slower the
            // model is.
            val active = canSend || isGenerating
            IconButton(
                onClick = {
                    if (isGenerating) onStop()
                    else if (canSend) { onSend(text); text = "" }
                },
                enabled = active,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(
                        if (active) MaterialTheme.colorScheme.primary
                        else MaterialTheme.colorScheme.surfaceVariant
                    )
            ) {
                Icon(
                    imageVector = if (isGenerating) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                    contentDescription = if (isGenerating) "Stop generating" else "Send",
                    tint = if (active) MaterialTheme.colorScheme.onPrimary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** How close to the end still counts as "at the bottom", in pixels. */
private const val AT_BOTTOM_SLACK_PX = 24

/**
 * Scrolls so the very end of the content is visible.
 *
 * Not the same as `scrollToItem(lastIndex)`, which aligns that item's *top* with the top of the
 * viewport — for a reply taller than the screen that shows its beginning, not its end. The second
 * pass covers the remainder once the target item has actually been measured.
 */
private suspend fun LazyListState.scrollToBottom(animate: Boolean = true) {
    val lastIndex = layoutInfo.totalItemsCount - 1
    if (lastIndex < 0) return
    // Animating covers the whole distance, which forces the LazyColumn to compose and measure every
    // message it passes over. Opening onto a long conversation therefore animated through the lot
    // in one frame — 120+ dropped frames on chat open. Jumping straight there skips the ones in
    // between, and on first layout there is nothing for the user to follow anyway.
    if (animate) animateScrollToItem(lastIndex) else scrollToItem(lastIndex)
    withFrameNanos { }
    val info = layoutInfo
    val last = info.visibleItemsInfo.lastOrNull() ?: return
    val overshoot = last.offset + last.size - info.viewportEndOffset
    if (overshoot > 0) {
        if (animate) animateScrollBy(overshoot.toFloat()) else scrollBy(overshoot.toFloat())
    }
}
