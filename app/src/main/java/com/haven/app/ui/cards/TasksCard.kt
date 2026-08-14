package com.haven.app.ui.cards

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.haven.app.data.remote.google.TaskListInfo
import java.util.Date
import com.haven.app.data.model.Task
import com.haven.app.ui.dashboard.TasksUiState
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

@Composable
fun TasksCard(
    state: TasksUiState,
    size: CardSize,
    onResize: (CardSize) -> Unit,
    taskLists: List<TaskListInfo> = emptyList(),
    selectedTaskList: String = "@default",
    onSelectTaskList: (String) -> Unit = {},
    onToggleComplete: (Task, Boolean) -> Unit = { _, _ -> },
    onAddTask: (String, String?, Date?) -> Unit = { _, _, _ -> },
    onUpdateTask: (Task) -> Unit = {},
    onDeleteTask: (Task) -> Unit = {}
) {
    var editing by remember { mutableStateOf<Task?>(null) }
    var adding by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(animationSpec = tween(300)),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp
    ) {
        Column {
            when (state) {
                is TasksUiState.NotConnected -> TasksNotConnected()
                is TasksUiState.Loading      -> TasksSmall(emptyList())
                is TasksUiState.Error        -> TasksSmall(emptyList())
                is TasksUiState.Success      -> when (size) {
                    CardSize.SMALL  -> TasksSmall(state.tasks)
                    CardSize.MEDIUM -> TasksMedium(state.tasks, onToggleComplete, { editing = it }, { adding = true })
                    CardSize.LARGE  -> TasksLarge(
                        tasks = state.tasks,
                        taskLists = taskLists,
                        selectedTaskList = selectedTaskList,
                        onSelectTaskList = onSelectTaskList,
                        onToggleComplete = onToggleComplete,
                        onEdit = { editing = it },
                        onAdd = { adding = true }
                    )
                }
            }
            if (state !is TasksUiState.NotConnected) {
                ResizeHandle(currentSize = size, onResize = onResize)
            }
        }
    }

    if (adding) {
        TaskEditorDialog(
            task = null,
            onDismiss = { adding = false },
            onSave = { title, notes, due -> onAddTask(title, notes, due); adding = false },
            onDelete = null
        )
    }
    editing?.let { task ->
        TaskEditorDialog(
            task = task,
            onDismiss = { editing = null },
            onSave = { title, notes, due ->
                onUpdateTask(task.copy(title = title, notes = notes, due = due))
                editing = null
            },
            onDelete = { onDeleteTask(task); editing = null }
        )
    }
}

@Composable
private fun TasksNotConnected() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "Tasks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Connect Google in Settings",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

// ── SMALL: count + next task ──────────────────────────────────────────────────

@Composable
private fun TasksSmall(tasks: List<Task>) {
    val pending = tasks.filter { !it.completed }
    val next = pending.minByOrNull { it.due ?: java.util.Date(Long.MAX_VALUE) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column {
            Text(
                text = "${pending.size}",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "task${if (pending.size != 1) "s" else ""} pending",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (next != null) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "Up next",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = next.title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

// ── MEDIUM: full pending list ─────────────────────────────────────────────────

@Composable
private fun TasksMedium(
    tasks: List<Task>,
    onToggleComplete: (Task, Boolean) -> Unit,
    onEdit: (Task) -> Unit,
    onAdd: () -> Unit
) {
    val pending = tasks.filter { !it.completed }

    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tasks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${pending.size} pending",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.height(10.dp))
        if (pending.isEmpty()) {
            Text(
                text = "All done!",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            pending.forEach { task ->
                TaskRow(task, onToggleComplete, onEdit)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
        }
        AddTaskButton(onAdd)
    }
}

// ── LARGE: pending + completed today ─────────────────────────────────────────

@Composable
private fun TasksLarge(
    tasks: List<Task>,
    taskLists: List<TaskListInfo>,
    selectedTaskList: String,
    onSelectTaskList: (String) -> Unit,
    onToggleComplete: (Task, Boolean) -> Unit,
    onEdit: (Task) -> Unit,
    onAdd: () -> Unit
) {
    val pending = tasks.filter { !it.completed }
    val completed = tasks.filter { it.completed }

    Column(modifier = Modifier.padding(16.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Tasks",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "${pending.size} pending · ${completed.size} done",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (taskLists.size > 1) {
            Spacer(Modifier.height(8.dp))
            TaskListSelector(taskLists, selectedTaskList, onSelectTaskList)
        }
        Spacer(Modifier.height(10.dp))

        if (pending.isEmpty() && completed.isEmpty()) {
            Text(
                text = "No tasks. Ask Ghost to add some.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else {
            pending.forEach { task ->
                TaskRow(task, onToggleComplete, onEdit)
                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 6.dp),
                    color = MaterialTheme.colorScheme.outlineVariant
                )
            }
            if (completed.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Completed",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(6.dp))
                completed.forEach { task ->
                    TaskRow(task, onToggleComplete, onEdit)
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 6.dp),
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }
        AddTaskButton(onAdd)
    }
}

// ── Shared ────────────────────────────────────────────────────────────────────

@Composable
private fun TaskRow(
    task: Task,
    onToggleComplete: (Task, Boolean) -> Unit,
    onEdit: (Task) -> Unit
) {
    // UTC, not the device zone — Google Tasks due dates are date-only stored as midnight UTC, so
    // formatting locally showed every due date a day early west of UTC. See TaskTools.dateFormat.
    val dueFmt = remember {
        SimpleDateFormat("MMM d", Locale.getDefault()).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onEdit(task) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Its own click target so tapping the circle toggles without opening the editor.
        IconButton(
            onClick = { onToggleComplete(task, !task.completed) },
            modifier = Modifier.size(28.dp)
        ) {
            Icon(
                imageVector = if (task.completed) Icons.Default.CheckCircle
                              else Icons.Default.RadioButtonUnchecked,
                contentDescription = if (task.completed) "Mark as not done" else "Mark as done",
                modifier = Modifier.size(20.dp),
                tint = if (task.completed) MaterialTheme.colorScheme.primary
                       else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.title,
                style = MaterialTheme.typography.bodyMedium,
                color = if (task.completed) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.onSurface,
                textDecoration = if (task.completed) TextDecoration.LineThrough else null,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (!task.notes.isNullOrBlank()) {
                Text(
                    text = task.notes,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (task.due != null && !task.completed) {
            Text(
                text = dueFmt.format(task.due),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun AddTaskButton(onAdd: () -> Unit) {
    Spacer(Modifier.height(4.dp))
    TextButton(onClick = onAdd) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(4.dp))
        Text("Add task")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaskListSelector(
    lists: List<TaskListInfo>,
    selected: String,
    onSelect: (String) -> Unit
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        lists.forEach { list ->
            FilterChip(
                selected = list.id == selected,
                onClick = { onSelect(list.id) },
                label = { Text(list.title, style = MaterialTheme.typography.labelSmall) }
            )
        }
    }
}

/** Add/edit sheet for a task. `task == null` means create. */
@Composable
private fun TaskEditorDialog(
    task: Task?,
    onDismiss: () -> Unit,
    onSave: (title: String, notes: String?, due: Date?) -> Unit,
    onDelete: (() -> Unit)?
) {
    // Due dates are date-only at midnight UTC (see TaskRow), so the text field parses in UTC too —
    // parsing locally here would shift the date a day when it round-trips back from Google.
    val dueFmt = remember {
        SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { timeZone = TimeZone.getTimeZone("UTC") }
    }

    var title by remember { mutableStateOf(task?.title.orEmpty()) }
    var notes by remember { mutableStateOf(task?.notes.orEmpty()) }
    var dueText by remember { mutableStateOf(task?.due?.let { dueFmt.format(it) }.orEmpty()) }

    val dueParsed = dueText.ifBlank { null }?.let { runCatching { dueFmt.parse(it) }.getOrNull() }
    val dueInvalid = dueText.isNotBlank() && dueParsed == null

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (task == null) "New task" else "Edit task") },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = dueText,
                    onValueChange = { dueText = it },
                    label = { Text("Due date") },
                    placeholder = { Text("yyyy-MM-dd") },
                    singleLine = true,
                    isError = dueInvalid,
                    supportingText = if (dueInvalid) {
                        { Text("Use yyyy-MM-dd, e.g. 2026-08-17") }
                    } else null,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(title.trim(), notes.trim().ifBlank { null }, dueParsed) },
                enabled = title.isNotBlank() && !dueInvalid
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
