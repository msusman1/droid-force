package com.msusman.droidforce.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.media.MediaPlayer
import android.text.method.LinkMovementMethod
import android.widget.TextView
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.unit.dp
import androidx.core.text.HtmlCompat
import androidx.core.content.ContextCompat
import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import org.koin.androidx.compose.koinViewModel
import com.msusman.droidforce.domain.model.Message
import com.msusman.droidforce.domain.model.MessageStatus
import com.msusman.droidforce.domain.model.Role
import com.msusman.droidforce.ui.conversations.RenameDialog
import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.inference.OfflineVoiceEngine
import com.msusman.droidforce.inference.VoiceInputRecorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    conversationId: String,
    onBack: () -> Unit,
    onDeleted: () -> Unit,
    viewModel: ChatViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsState()
    var input by rememberSaveable { mutableStateOf("") }
    var menuExpanded by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var transcribing by remember { mutableStateOf(false) }
    var recordSeconds by remember { mutableIntStateOf(0) }
    var voiceError by remember { mutableStateOf<String?>(null) }
    var lastVoiceStartToken by rememberSaveable { mutableIntStateOf(0) }
    var audioLoadingId by remember { mutableStateOf<String?>(null) }
    var playingAudioId by remember { mutableStateOf<String?>(null) }
    var audioPaused by remember { mutableStateOf(false) }
    var audioProgress by remember { mutableStateOf(0f) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val voiceEngine = remember(context) { OfflineVoiceEngine(context) }
    val recorder = remember(context) { VoiceInputRecorder(File(context.cacheDir, "voice-input.wav")) }
    val player = remember { MediaPlayer() }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) runCatching { recorder.start(); recording = true; recordSeconds = 0 }
            .onFailure { voiceError = it.message ?: "Could not start microphone recording." }
        else voiceError = "Microphone permission is required for voice input."
    }
    val listState = rememberLazyListState()

    LaunchedEffect(conversationId) { viewModel.load(conversationId) }
    LaunchedEffect(state.voiceStartToken) {
        if (state.voiceStartToken > lastVoiceStartToken) {
            lastVoiceStartToken = state.voiceStartToken
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                runCatching { recorder.start(); recording = true; recordSeconds = 0 }
                    .onFailure { voiceError = it.message ?: "Could not start microphone recording." }
            } else micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }
    LaunchedEffect(recording) { while (recording) { delay(1000); recordSeconds += 1 } }
    LaunchedEffect(playingAudioId, audioPaused) {
        while (playingAudioId != null && !audioPaused) {
            audioProgress = if (player.duration > 0) player.currentPosition.toFloat() / player.duration else 0f
            delay(200)
        }
        if (playingAudioId == null) audioProgress = 0f
    }
    DisposableEffect(player) { onDispose { recorder.cancel(); player.release() } }
    LaunchedEffect(state.messages.size, state.messages.lastOrNull()?.content) {
        if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.lastIndex)
    }

    fun sendMessage(text: String) {
        if (text.isNotBlank() && !state.generating) {
            viewModel.send(conversationId, text)
            input = ""
        }
    }

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(state.conversation?.title ?: "Conversation", maxLines = 1)
                        Text("Private · runs on your device", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") }
                },
                actions = {
                    IconButton(onClick = { menuExpanded = true }) { Icon(Icons.Outlined.MoreVert, "Conversation options") }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(text = { Text("Rename") }, onClick = { menuExpanded = false; rename = true })
                        DropdownMenuItem(text = { Text("Delete") }, leadingIcon = { Icon(Icons.Outlined.DeleteOutline, null) }, onClick = { menuExpanded = false; confirmDelete = true })
                    }
                }
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        OutlinedTextField(
                            value = input,
                            onValueChange = { input = it },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("Ask anything…") },
                            shape = RoundedCornerShape(26.dp),
                            maxLines = 5,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                            keyboardActions = KeyboardActions(onSend = { sendMessage(input) })
                        )
                        if (!recording) {
                            IconButton(onClick = { voiceError = null; viewModel.requestVoiceInput() }, enabled = !state.generating && !transcribing) {
                                Icon(Icons.Default.Mic, contentDescription = "Voice input", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Spacer(Modifier.width(10.dp))
                        Surface(
                            modifier = Modifier.padding(bottom = 4.dp).size(48.dp).clickable(enabled = state.generating || input.isNotBlank()) {
                                if (state.generating) viewModel.stop() else sendMessage(input)
                            },
                            shape = CircleShape,
                            color = if (state.generating || input.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (state.generating || input.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        ) {
                            Icon(
                                if (state.generating) Icons.Default.Stop else Icons.AutoMirrored.Filled.Send,
                                contentDescription = if (state.generating) "Stop generating" else "Send message",
                                modifier = Modifier.padding(13.dp)
                            )
                        }
                    }
                    if (recording) {
                        Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("●", color = MaterialTheme.colorScheme.error)
                            Text("Recording ${String.format(Locale.ROOT, "%02d:%02d", recordSeconds / 60, recordSeconds % 60)}", style = MaterialTheme.typography.labelMedium)
                            LinearProgressIndicator(Modifier.weight(1f))
                            IconButton(onClick = { recorder.cancel(); recording = false }) { Icon(Icons.Default.Close, "Cancel recording") }
                            IconButton(onClick = {
                                recording = false
                                transcribing = true
                                voiceError = null
                                scope.launch {
                                    try {
                                        val wav = withContext(Dispatchers.IO) { recorder.stop() }
                                        val transcript = voiceEngine.transcribe(wav)
                                        if (transcript.isBlank()) voiceError = "No speech was recognized. Try again."
                                        else if (!state.generating) {
                                            viewModel.sendVoice(conversationId, transcript, wav)
                                        }
                                    } catch (e: Exception) {
                                        voiceError = e.message ?: "Could not transcribe the recording."
                                    } finally { transcribing = false }
                                }
                            }) { Icon(Icons.Default.Stop, "Finish recording") }
                        }
                    } else if (transcribing) {
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                            Text("Transcribing on this device…", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Text(
                        if (state.generating) "Generating · tap stop to cancel" else "Your messages stay on this device",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 6.dp)
                    )
                }
            }
        }
    ) { padding ->
        if (state.messages.isEmpty()) {
            EmptyChat(onPromptSelected = ::sendMessage, modifier = Modifier.fillMaxSize().padding(padding))
        } else {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(state.messages, key = Message::id) { message ->
                    MessageBubble(message, onPlayAudio = {
                        if (playingAudioId == message.id) {
                            if (player.isPlaying) { player.pause(); audioPaused = true }
                            else { player.start(); audioPaused = false }
                        } else scope.launch {
                            audioLoadingId = message.id
                            voiceError = null
                            try {
                                val audioFile = message.audioPath?.let(::File)
                                    ?: File(context.filesDir, "chat-audio/speech-${message.id}.wav")
                                if (!audioFile.isFile) voiceEngine.synthesize(message.content, audioFile)
                                player.reset()
                                player.setDataSource(audioFile.absolutePath)
                                player.setOnCompletionListener { playingAudioId = null; audioPaused = false }
                                player.prepare()
                                player.start()
                                playingAudioId = message.id
                                audioPaused = false
                            } catch (e: Exception) { voiceError = "${e.message ?: "Could not play this response."}\nTry downloading the voice models again if this keeps happening." }
                            finally { audioLoadingId = null }
                        }
                    }, isLoadingAudio = audioLoadingId == message.id, isPlayingAudio = playingAudioId == message.id && !audioPaused, audioProgress = if (playingAudioId == message.id) audioProgress else 0f, audioEnabled = state.voiceModelsInstalled || (message.isVoice && message.audioPath != null))
                }
            }
        }
    }

    state.error?.let {
        AlertDialog(onDismissRequest = viewModel::clearError, title = { Text("Could not generate a response") }, text = { Text(it) }, confirmButton = { TextButton(onClick = viewModel::clearError) { Text("OK") } })
    }
    voiceError?.let { error ->
        AlertDialog(onDismissRequest = { voiceError = null }, title = { Text("Voice playback failed") }, text = { Text(error) }, confirmButton = { TextButton(onClick = { voiceError = null }) { Text("OK") } })
    }
    if (state.voiceDialog) {
        val download = state.voiceDownloadState
        AlertDialog(
            onDismissRequest = viewModel::dismissVoiceDialog,
            title = { Text("Download offline voice models?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Voice input and spoken replies download about 146 MB of Urdu and English speech models. Allow about 230 MB of free storage for the downloaded and extracted files. After setup, speech runs on this device. Text chat works without these files.")
                    when (download) {
                        is DownloadState.Downloading -> {
                            LinearProgressIndicator(progress = { download.progress / 100f }, modifier = Modifier.fillMaxWidth())
                            Text("Downloading ${download.progress.toInt()}% · ${download.bytesDownloaded / 1_000_000} / ${download.totalBytes / 1_000_000} MB")
                        }
                        DownloadState.Verifying -> Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp); Text("  Verifying voice model files…") }
                        is DownloadState.Error -> Text(download.message, color = MaterialTheme.colorScheme.error)
                        else -> Text("Files are stored in this app’s private storage.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            },
            confirmButton = { TextButton(onClick = viewModel::downloadVoiceModels, enabled = download !is DownloadState.Downloading) { Text(if (download is DownloadState.Error) "Retry" else "Download") } },
            dismissButton = { TextButton(onClick = if (download is DownloadState.Downloading) viewModel::cancelVoiceDownload else viewModel::dismissVoiceDialog) { Text(if (download is DownloadState.Downloading) "Cancel download" else "Not now") } }
        )
    }
    if (rename) RenameDialog(state.conversation?.title.orEmpty(), onDismiss = { rename = false }, onSave = { viewModel.rename(conversationId, it); rename = false })
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text("Delete conversation?") },
        text = { Text("This conversation and its messages will be permanently deleted.") },
        confirmButton = { TextButton(onClick = { viewModel.delete(conversationId); confirmDelete = false; onDeleted() }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancel") } }
    )
}

@Composable
private fun EmptyChat(onPromptSelected: (String) -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(64.dp)) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(18.dp))
        }
        Spacer(Modifier.size(20.dp))
        Text("What can I help with?", style = MaterialTheme.typography.headlineSmall)
        Text("Ask a question or choose a suggestion to get started.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 22.dp))
        listOf("Explain a concept simply", "Help me brainstorm ideas", "Summarize a topic").forEach { prompt ->
            Surface(
                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onPromptSelected(prompt) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
            ) {
                Text(prompt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 13.dp))
            }
        }
    }
}

@Composable
private fun MessageBubble(message: Message, onPlayAudio: () -> Unit, isLoadingAudio: Boolean, isPlayingAudio: Boolean, audioProgress: Float, audioEnabled: Boolean) {
    val isUser = message.role == Role.USER
    val textColor = if (isUser) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val textStyle = MaterialTheme.typography.bodyLarge
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start) {
        Card(
            modifier = Modifier.fillMaxWidth(if (isUser) 0.84f else 0.94f),
            shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (isUser) 20.dp else 6.dp, bottomEnd = if (isUser) 6.dp else 20.dp),
            colors = CardDefaults.cardColors(containerColor = if (isUser) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                if (message.content.isNotEmpty() && !message.isVoice) {
                    if (isUser) {
                        Text(message.content, color = textColor, style = textStyle)
                    } else {
                        MarkdownText(message.content, textColor, textStyle.fontSize.value)
                    }
                }
                if (message.status == MessageStatus.GENERATING && message.content.isEmpty()) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                }
                if (message.status == MessageStatus.CANCELLED) Text("Stopped", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, modifier = Modifier.padding(top = 4.dp))
                if (message.status == MessageStatus.FAILED) Text("Response failed", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 4.dp))
                if (audioEnabled && message.isVoice && message.status == MessageStatus.COMPLETE) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        IconButton(onClick = onPlayAudio, enabled = !isLoadingAudio) {
                            if (isLoadingAudio) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            else Icon(if (isPlayingAudio) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = if (isPlayingAudio) "Pause voice message" else "Play voice message", tint = MaterialTheme.colorScheme.primary)
                        }
                        LinearProgressIndicator(progress = { audioProgress.coerceIn(0f, 1f) }, modifier = Modifier.weight(1f))
                        Text("Voice message", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else if (audioEnabled && !isUser && message.content.isNotBlank() && message.status == MessageStatus.COMPLETE) {
                    TextButton(onClick = onPlayAudio, enabled = !isLoadingAudio, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 0.dp)) {
                        if (isLoadingAudio) CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                        else Icon(if (isPlayingAudio) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (isPlayingAudio) " Pause" else " Play", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownText(content: String, color: androidx.compose.ui.graphics.Color, fontSizeSp: Float) {
    val parser = remember { Parser.builder().build() }
    val renderer = remember { HtmlRenderer.builder().escapeHtml(true).sanitizeUrls(true).build() }
    val renderedHtml = remember(content, parser, renderer) {
        renderer.render(parser.parse(content))
    }
    AndroidView(
        factory = { context ->
            TextView(context).apply {
                includeFontPadding = false
                textSize = fontSizeSp
                movementMethod = LinkMovementMethod.getInstance()
            }
        },
        update = { view ->
            view.setTextColor(color.toArgb())
            view.textSize = fontSizeSp
            view.text = HtmlCompat.fromHtml(renderedHtml, HtmlCompat.FROM_HTML_MODE_COMPACT)
        }
    )
}
