package com.msusman.droidforce.data.repository

import com.msusman.droidforce.data.local.db.MessageDao
import com.msusman.droidforce.data.local.db.MessageEntity
import com.msusman.droidforce.domain.model.Message
import com.msusman.droidforce.domain.model.MessageStatus
import com.msusman.droidforce.domain.model.Role
import com.msusman.droidforce.domain.repository.MessageRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class MessageRepositoryImpl(
    private val messageDao: MessageDao
) : MessageRepository {

    override fun getMessages(conversationId: String): Flow<List<Message>> {
        return messageDao.getMessagesForConversation(conversationId).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getMessagesSnapshot(conversationId: String): List<Message> {
        return messageDao.getMessagesSnapshotForConversation(conversationId).map { it.toDomain() }
    }

    override suspend fun sendMessage(
        conversationId: String,
        role: Role,
        content: String,
        status: MessageStatus
    ): Message {
        val message = Message(
            id = UUID.randomUUID().toString(),
            conversationId = conversationId,
            role = role,
            content = content,
            createdAt = System.currentTimeMillis(),
            status = status
        )
        messageDao.insertMessage(message.toEntity())
        return message
    }

    override suspend fun updateMessage(id: String, content: String, status: MessageStatus) {
        messageDao.updateMessageContentAndStatus(id, content, status.name)
    }

    override suspend fun updateMessageVoice(id: String, isVoice: Boolean, audioPath: String?) {
        messageDao.updateMessageVoice(id, isVoice, audioPath)
    }

    private fun MessageEntity.toDomain() = Message(
        id = id,
        conversationId = conversationId,
        role = Role.valueOf(role),
        content = content,
        createdAt = createdAt,
        status = MessageStatus.valueOf(status),
        isVoice = isVoice,
        audioPath = audioPath
    )

    private fun Message.toEntity() = MessageEntity(
        id = id,
        conversationId = conversationId,
        role = role.name,
        content = content,
        createdAt = createdAt,
        status = status.name,
        isVoice = isVoice,
        audioPath = audioPath
    )
}
