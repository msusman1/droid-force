package com.msusman.droidforce.ui.chat

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.model.Message
import com.msusman.droidforce.domain.model.Role
import com.msusman.droidforce.domain.usecase.GenerateResponseUseCase
import com.msusman.droidforce.domain.usecase.GetConversationUseCase
import com.msusman.droidforce.domain.usecase.ObserveMessagesUseCase
import com.msusman.droidforce.domain.usecase.RenameConversationUseCase
import com.msusman.droidforce.domain.usecase.SendMessageUseCase
import com.msusman.droidforce.domain.repository.ConversationRepository
import com.msusman.droidforce.domain.repository.MessageRepository
import com.msusman.droidforce.domain.repository.VoiceModelRepository
import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.usecase.DownloadVoiceModelsUseCase
import com.msusman.droidforce.ui.conversationTitleFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

data class ChatUiState(
    val conversation: Conversation? = null,
    val messages: List<Message> = emptyList(),
    val generating: Boolean = false,
    val voiceDialog: Boolean = false,
    val voiceDownloadState: DownloadState = DownloadState.Idle,
    val voiceStartToken: Int = 0,
    val voiceModelsInstalled: Boolean = false,
    val error: String? = null
)

class ChatViewModel(
    private val conversationRepository: ConversationRepository,
    private val sendMessage: SendMessageUseCase,
    private val generateResponse: GenerateResponseUseCase,
    private val observeMessages: ObserveMessagesUseCase,
    private val renameConversation: RenameConversationUseCase,
    private val deleteConversation: com.msusman.droidforce.domain.usecase.DeleteConversationUseCase,
    private val voiceModelRepository: VoiceModelRepository,
    private val downloadVoiceModelsUseCase: DownloadVoiceModelsUseCase,
    private val messageRepository: MessageRepository
) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState())
    val state = _state.asStateFlow()
    private var generationJob: Job? = null
    private var voiceDownloadJob: Job? = null

    init { viewModelScope.launch { _state.update { it.copy(voiceModelsInstalled = voiceModelRepository.isInstalled()) } } }

    fun load(id: String) {
        viewModelScope.launch {
            launch { conversationRepository.observeConversation(id).collect { c -> _state.update { it.copy(conversation = c) } } }
            launch {
                observeMessages(id).collect { m ->
                    _state.update { it.copy(messages = m) }
                    val firstUserText = m.firstOrNull { it.role == Role.USER }?.content
                    if (firstUserText != null) {
                        val currentConversation = conversationRepository.getConversation(id)
                        if (currentConversation?.title == legacyConversationTitleFrom(firstUserText)) {
                            renameConversation(id, conversationTitleFrom(firstUserText))
                        }
                    }
                }
            }
        }
    }

    fun send(id: String, text: String) {
        sendInternal(id, text, null)
    }

    fun sendVoice(id: String, text: String, sourceAudio: File) {
        sendInternal(id, text, sourceAudio)
    }

    private fun sendInternal(id: String, text: String, sourceAudio: File?) {
        val prompt = text.trim()
        if (prompt.isEmpty() || generationJob?.isActive == true) return
        val isFirstUserMessage = state.value.messages.none { it.role == Role.USER }
        generationJob = viewModelScope.launch {
            _state.update { it.copy(generating = true, error = null) }
            try {
                val userMessage = sendMessage(id, prompt, Role.USER)
                if (sourceAudio != null) {
                    val audioDir = File(sourceAudio.parentFile?.parentFile ?: sourceAudio.parentFile, "chat-audio")
                    audioDir.mkdirs()
                    val savedAudio = File(audioDir, "${userMessage.id}.wav")
                    Files.copy(sourceAudio.toPath(), savedAudio.toPath(), REPLACE_EXISTING)
                    messageRepository.updateMessageVoice(userMessage.id, true, savedAudio.absolutePath)
                    sourceAudio.delete()
                }
                val conversation = conversationRepository.getConversation(id)
                if (isFirstUserMessage && conversation?.title == "New Chat") renameConversation(id, conversationTitleFrom(prompt))
                generateResponse(id, prompt, voiceResponse = sourceAudio != null).collect { }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                _state.update { it.copy(error = e.message ?: "Could not generate a response.") }
            } finally { _state.update { it.copy(generating = false) } }
        }
    }

    fun stop() {
        viewModelScope.launch {
            val job = generationJob
            // Stop native inference first, then cancel and wait for flow cleanup before
            // allowing the UI to submit another prompt.
            generateResponse.cancelGeneration()
            job?.cancelAndJoin()
        }
    }
    fun requestVoiceInput() {
        viewModelScope.launch {
            val installed = voiceModelRepository.isInstalled()
            _state.update {
                if (installed) it.copy(voiceModelsInstalled = true, voiceStartToken = it.voiceStartToken + 1)
                else it.copy(voiceModelsInstalled = false, voiceDialog = true, voiceDownloadState = DownloadState.Idle)
            }
        }
    }
    fun dismissVoiceDialog() {
        if (state.value.voiceDownloadState !is DownloadState.Downloading) _state.update { it.copy(voiceDialog = false) }
    }
    fun downloadVoiceModels() {
        if (voiceDownloadJob?.isActive == true) return
        voiceDownloadJob = viewModelScope.launch {
        _state.update { it.copy(voiceDownloadState = DownloadState.Downloading(0L, 145_746_937L, 0f)) }
        try {
            downloadVoiceModelsUseCase().collect { result ->
                _state.update { it.copy(voiceDownloadState = result) }
                if (result is DownloadState.Completed) {
                    _state.update { it.copy(voiceDialog = false, voiceModelsInstalled = true, voiceStartToken = it.voiceStartToken + 1) }
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(voiceDownloadState = DownloadState.Error(e.message ?: "Could not download voice models.")) }
        }
        }
    }
    fun cancelVoiceDownload() {
        voiceModelRepository.cancelDownload()
        _state.update { it.copy(voiceDialog = false, voiceDownloadState = DownloadState.Idle) }
    }
    fun rename(id: String, title: String) { viewModelScope.launch { renameConversation(id, title.trim()) } }
    fun delete(id: String) { viewModelScope.launch { deleteConversation(id) } }
    fun clearError() { _state.update { it.copy(error = null) } }

    private fun legacyConversationTitleFrom(message: String): String {
        val words = message.trim().replace(Regex("\\s+"), " ").split(' ')
            .map { it.trim { char -> !char.isLetterOrDigit() && char !in "'’-" } }
            .filter(String::isNotBlank).take(6)
        if (words.isEmpty()) return "New Chat"
        val title = words.joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } }
        return if (title.length <= 40) title else title.take(37).trimEnd() + "…"
    }
}
