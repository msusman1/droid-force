package com.msusman.droidforce.domain.repository

import com.msusman.droidforce.domain.model.Conversation
import kotlinx.coroutines.flow.Flow

interface ConversationRepository {
    fun getConversations(): Flow<List<Conversation>>
    suspend fun getConversation(id: String): Conversation?
    fun observeConversation(id: String): Flow<Conversation?>
    suspend fun createConversation(title: String): Conversation
    suspend fun renameConversation(id: String, newTitle: String)
    suspend fun updateLastMessage(id: String, preview: String)
    suspend fun deleteConversation(id: String)
}
