package com.msusman.droidforce.ui.conversations

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.model.DownloadState
import com.msusman.droidforce.domain.model.ModelManifest
import com.msusman.droidforce.domain.usecase.CheckModelInstallationUseCase
import com.msusman.droidforce.domain.usecase.CreateConversationUseCase
import com.msusman.droidforce.domain.usecase.DeleteConversationUseCase
import com.msusman.droidforce.domain.usecase.DownloadModelUseCase
import com.msusman.droidforce.domain.usecase.GetConversationsUseCase
import com.msusman.droidforce.domain.usecase.RenameConversationUseCase
import com.msusman.droidforce.domain.repository.ModelRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ConversationsUiState(
    val conversations: List<Conversation> = emptyList(),
    val modelDialog: Boolean = false,
    val manifest: ModelManifest? = null,
    val downloadState: DownloadState = DownloadState.Idle,
    val pendingOpenId: String? = null,
    val hasDownloadAuthConfigured: Boolean = false,
    val error: String? = null
)

class ConversationsViewModel(
    getConversations: GetConversationsUseCase,
    private val createConversation: CreateConversationUseCase,
    private val renameConversation: RenameConversationUseCase,
    private val deleteConversation: DeleteConversationUseCase,
    private val checkModel: CheckModelInstallationUseCase,
    private val modelRepository: ModelRepository,
    private val downloadModel: DownloadModelUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(ConversationsUiState())
    val state = _state.asStateFlow()

    init { viewModelScope.launch { getConversations().collect { list -> _state.update { it.copy(conversations = list) } } } }

    fun requestNewChat() = viewModelScope.launch {
        if (checkModel()) createConversationAndOpen() else showModelDialog(null)
    }

    fun requestOpen(id: String) = viewModelScope.launch {
        if (checkModel()) _state.update { it.copy(pendingOpenId = id) } else showModelDialog(id)
    }

    private suspend fun showModelDialog(pending: String?) {
        val manifest = modelRepository.getAvailableModels().firstOrNull { it.isDefault }
        val authConfigured = modelRepository.isDownloadAuthConfigured()
        _state.update { it.copy(modelDialog = true, manifest = manifest, pendingOpenId = pending, downloadState = DownloadState.Idle, hasDownloadAuthConfigured = authConfigured) }
    }

    fun dismissModelDialog() { _state.update { it.copy(modelDialog = false, pendingOpenId = null) } }

    fun startDownload() = viewModelScope.launch {
        val manifest = state.value.manifest ?: return@launch
        try {
            if (!modelRepository.isDownloadAuthConfigured()) {
                _state.update { it.copy(downloadState = DownloadState.Error("Set HF_ACCESS_TOKEN in your local.properties file, then rebuild the app.")) }
                return@launch
            }
            downloadModel(manifest).collect { download ->
                _state.update { it.copy(downloadState = download) }
                if (download is DownloadState.Completed) {
                    val pending = state.value.pendingOpenId
                    _state.update { it.copy(modelDialog = false, pendingOpenId = null) }
                    if (pending == null) createConversationAndOpen() else _state.update { it.copy(pendingOpenId = pending) }
                }
            }
        } catch (e: Exception) {
            _state.update { it.copy(downloadState = DownloadState.Error(e.message ?: "Could not start the model download.")) }
        }
    }

    private suspend fun createConversationAndOpen() {
        val conversation = createConversation()
        _state.update { it.copy(pendingOpenId = conversation.id) }
    }

    fun consumeNavigation() { _state.update { it.copy(pendingOpenId = null) } }
    fun rename(id: String, title: String) = viewModelScope.launch { renameConversation(id, title.trim()) }
    fun delete(id: String) = viewModelScope.launch { deleteConversation(id) }
    fun clearError() { _state.update { it.copy(error = null) } }
}
