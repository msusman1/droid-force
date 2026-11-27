package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.repository.ConversationRepository

class CreateConversationUseCase(
    private val conversationRepository: ConversationRepository
) {
    suspend operator fun invoke(title: String = "New Chat"): Conversation {
        return conversationRepository.createConversation(title)
    }
}
