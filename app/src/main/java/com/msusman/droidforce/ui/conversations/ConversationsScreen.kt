package com.msusman.droidforce.ui.conversations

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.SmartToy
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import org.koin.androidx.compose.koinViewModel
import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.model.DownloadState
import java.text.DateFormat
import java.util.Date

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun ConversationsScreen(onOpen: (String) -> Unit, viewModel: ConversationsViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsState()
    var renameTarget by remember { mutableStateOf<Conversation?>(null) }
    var deleteTarget by remember { mutableStateOf<Conversation?>(null) }
    LaunchedEffect(state.pendingOpenId) { state.pendingOpenId?.let { viewModel.consumeNavigation(); onOpen(it) } }

    Scaffold(
        topBar = { TopAppBar(title = { Text("DroidForce") }, actions = {
            Icon(Icons.Outlined.SmartToy, contentDescription = "Runs on your device", modifier = Modifier.padding(end = 20.dp))
        }) },
        floatingActionButton = { FloatingActionButton(onClick = viewModel::requestNewChat) { Icon(Icons.Outlined.Add, "New conversation") } }
    ) { padding ->
        if (state.conversations.isEmpty()) {
            Column(Modifier.fillMaxSize().padding(padding).padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Icon(Icons.Outlined.ChatBubbleOutline, null, Modifier.size(52.dp), tint = MaterialTheme.colorScheme.primary)
                Text("Start a conversation", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = 20.dp))
                Text("Your AI assistant runs entirely on your device. No internet required.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                TextButton(onClick = viewModel::requestNewChat, modifier = Modifier.padding(top = 12.dp)) { Text("Start chatting") }
            }
        } else {
            LazyColumn(Modifier.fillMaxSize().padding(padding)) {
                items(state.conversations, key = Conversation::id) { conversation ->
                    ConversationRow(conversation, onClick = { viewModel.requestOpen(conversation.id) }, onRename = { renameTarget = conversation }, onDelete = { deleteTarget = conversation })
                    HorizontalDivider(Modifier.padding(start = 20.dp))
                }
            }
        }
    }

    if (state.modelDialog) {
        val progress = state.downloadState
        val uriHandler = LocalUriHandler.current
        AlertDialog(
            onDismissRequest = { if (progress !is DownloadState.Downloading) viewModel.dismissModelDialog() },
            title = { Text("Download the on-device model") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Download Gemma 3 1B IT once to chat offline. The model stays in this app’s private storage and is never sent with your messages.")
                    state.manifest?.let { Text("Download size: about ${it.sizeBytes / 1_000_000} MB", style = MaterialTheme.typography.bodySmall) }
                    when (progress) {
                        is DownloadState.Downloading -> { LinearProgressIndicator(progress = { progress.progress / 100f }, Modifier.fillMaxWidth()); Text("Downloading ${progress.progress.toInt()}%") }
                        DownloadState.Verifying -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Text("  Verifying model…") }
                        is DownloadState.Error -> Text(progress.message, color = MaterialTheme.colorScheme.error)
                        else -> Unit
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::startDownload, enabled = progress !is DownloadState.Downloading && progress !is DownloadState.Verifying) {
                    Text(if (progress is DownloadState.Error) "Retry" else "Download")
                }
            },
            dismissButton = { TextButton(onClick = viewModel::dismissModelDialog, enabled = progress !is DownloadState.Downloading) { Text("Later") } }
        )
    }
    renameTarget?.let { target -> RenameDialog(target.title, onDismiss = { renameTarget = null }, onSave = { viewModel.rename(target.id, it); renameTarget = null }) }
    deleteTarget?.let { target -> AlertDialog(onDismissRequest = { deleteTarget = null }, title = { Text("Delete conversation?") }, text = { Text("“${target.title}” and its messages will be permanently deleted.") }, confirmButton = { TextButton(onClick = { viewModel.delete(target.id); deleteTarget = null }) { Text("Delete") } }, dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } }) }
}

@Composable
private fun ConversationRow(conversation: Conversation, onClick: () -> Unit, onRename: () -> Unit, onDelete: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 20.dp, end = 8.dp, top = 14.dp, bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Outlined.ChatBubbleOutline, null, tint = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(conversation.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(conversation.lastMessagePreview.ifBlank { "No messages yet" }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(conversation.updatedAt)), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
        }
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Outlined.MoreVert, "Conversation options")
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                DropdownMenuItem(text = { Text("Rename") }, onClick = { expanded = false; onRename() })
                DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) }, onClick = { expanded = false; onDelete() })
            }
        }
    }
}

@Composable
internal fun RenameDialog(current: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var title by remember(current) { mutableStateOf(current) }
    AlertDialog(onDismissRequest = onDismiss, title = { Text("Rename conversation") }, text = { OutlinedTextField(value = title, onValueChange = { title = it.take(80) }, singleLine = true, label = { Text("Title") }) }, confirmButton = { TextButton(onClick = { onSave(title) }, enabled = title.isNotBlank()) { Text("Save") } }, dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}
