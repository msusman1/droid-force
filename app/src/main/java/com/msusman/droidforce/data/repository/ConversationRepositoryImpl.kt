package com.msusman.droidforce.data.repository

import com.msusman.droidforce.data.local.db.ConversationDao
import com.msusman.droidforce.data.local.db.ConversationEntity
import com.msusman.droidforce.domain.model.Conversation
import com.msusman.droidforce.domain.repository.ConversationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class ConversationRepositoryImpl(
    private val conversationDao: ConversationDao
) : ConversationRepository {

    override fun getConversations(): Flow<List<Conversation>> {
        return conversationDao.getAllConversations().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override suspend fun getConversation(id: String): Conversation? {
        return conversationDao.getConversationById(id)?.toDomain()
    }

    override fun observeConversation(id: String): Flow<Conversation?> {
        return conversationDao.observeConversationById(id).map { it?.toDomain() }
    }

    override suspend fun createConversation(title: String): Conversation {
        val now = System.currentTimeMillis()
        val conversation = Conversation(
            id = UUID.randomUUID().toString(),
            title = title.ifBlank { "New Chat" },
            createdAt = now,
            updatedAt = now,
            lastMessagePreview = ""
        )
        conversationDao.insertConversation(conversation.toEntity())
        return conversation
    }

    override suspend fun renameConversation(id: String, newTitle: String) {
        val now = System.currentTimeMillis()
        conversationDao.renameConversation(id, newTitle, now)
    }

    override suspend fun updateLastMessage(id: String, preview: String) {
        val now = System.currentTimeMillis()
        conversationDao.updateLastMessage(id, preview, now)
    }

    override suspend fun deleteConversation(id: String) {
        conversationDao.deleteConversationById(id)
    }

    private fun ConversationEntity.toDomain() = Conversation(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastMessagePreview = lastMessagePreview
    )

    private fun Conversation.toEntity() = ConversationEntity(
        id = id,
        title = title,
        createdAt = createdAt,
        updatedAt = updatedAt,
        lastMessagePreview = lastMessagePreview
    )
}
