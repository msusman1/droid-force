package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow

class GetConversationsUseCase(
    private val conversationRepository: ConversationRepository
) {
    operator fun invoke(): Flow<List<Conversation>> {
        return conversationRepository.getConversations()
    }
}
