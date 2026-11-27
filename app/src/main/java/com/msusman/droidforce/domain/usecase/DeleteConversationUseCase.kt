package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.repository.ConversationRepository

class DeleteConversationUseCase(
    private val conversationRepository: ConversationRepository
) {
    suspend operator fun invoke(id: String) {
        conversationRepository.deleteConversation(id)
    }
}
