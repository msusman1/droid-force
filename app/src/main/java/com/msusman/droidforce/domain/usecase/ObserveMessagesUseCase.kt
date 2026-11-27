package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.Message
import com.msusman.droidforce.domain.repository.MessageRepository
import kotlinx.coroutines.flow.Flow

class ObserveMessagesUseCase(
    private val messageRepository: MessageRepository
) {
    operator fun invoke(conversationId: String): Flow<List<Message>> {
        return messageRepository.getMessages(conversationId)
    }
}
