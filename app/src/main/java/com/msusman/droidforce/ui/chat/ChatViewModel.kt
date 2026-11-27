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
import com.msusman.droidforce.ui.conversationTitleFrom
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ChatUiState(
    val conversation: Conversation? = null,
    val messages: List<Message> = emptyList(),
    val generating: Boolean = false,
    val error: String? = null
)

class ChatViewModel(
    private val conversationRepository: ConversationRepository,
    private val sendMessage: SendMessageUseCase,
    private val generateResponse: GenerateResponseUseCase,
    private val observeMessages: ObserveMessagesUseCase,
    private val renameConversation: RenameConversationUseCase,
    private val deleteConversation: com.msusman.droidforce.domain.usecase.DeleteConversationUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(ChatUiState())
    val state = _state.asStateFlow()
    private var generationJob: Job? = null

    fun load(id: String) {
        viewModelScope.launch {
            launch { conversationRepository.observeConversation(id).collect { c -> _state.update { it.copy(conversation = c) } } }
            launch { observeMessages(id).collect { m -> _state.update { it.copy(messages = m) } } }
        }
    }

    fun send(id: String, text: String) {
        val prompt = text.trim()
        if (prompt.isEmpty() || generationJob?.isActive == true) return
        val isFirstUserMessage = state.value.messages.none { it.role == Role.USER }
        generationJob = viewModelScope.launch {
            _state.update { it.copy(generating = true, error = null) }
            try {
                sendMessage(id, prompt, Role.USER)
                val conversation = conversationRepository.getConversation(id)
                if (isFirstUserMessage && conversation?.title == "New Chat") renameConversation(id, conversationTitleFrom(prompt))
                generateResponse(id, prompt).collect { }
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
    fun rename(id: String, title: String) { viewModelScope.launch { renameConversation(id, title.trim()) } }
    fun delete(id: String) { viewModelScope.launch { deleteConversation(id) } }
    fun clearError() { _state.update { it.copy(error = null) } }
}
