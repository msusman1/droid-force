package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.repository.ConversationRepository

class RenameConversationUseCase(
    private val conversationRepository: ConversationRepository
) {
    suspend operator fun invoke(id: String, newTitle: String) {
        conversationRepository.renameConversation(id, newTitle)
    }
}
