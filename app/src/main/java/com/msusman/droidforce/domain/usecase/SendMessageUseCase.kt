package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.Message
import com.msusman.droidforce.domain.model.MessageStatus
import com.msusman.droidforce.domain.model.Role
import com.msusman.droidforce.domain.repository.ConversationRepository
import com.msusman.droidforce.domain.repository.MessageRepository

class SendMessageUseCase(
    private val messageRepository: MessageRepository,
    private val conversationRepository: ConversationRepository
) {
    suspend operator fun invoke(
        conversationId: String,
        content: String,
        role: Role = Role.USER
    ): Message {
        val message = messageRepository.sendMessage(conversationId, role, content, MessageStatus.COMPLETE)
        conversationRepository.updateLastMessage(conversationId, content.take(100))
        return message
    }
}
