package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.repository.ConversationRepository

class GetConversationUseCase(
    private val conversationRepository: ConversationRepository
) {
    suspend operator fun invoke(id: String): Conversation? {
        return conversationRepository.getConversation(id)
    }
}
