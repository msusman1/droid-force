package com.msusman.droidforce.domain.repository

import com.msusman.droidforce.domain.model.Message
import com.msusman.droidforce.domain.model.MessageStatus
import com.msusman.droidforce.domain.model.Role
import kotlinx.coroutines.flow.Flow

interface MessageRepository {
    fun getMessages(conversationId: String): Flow<List<Message>>
    suspend fun getMessagesSnapshot(conversationId: String): List<Message>
    suspend fun sendMessage(conversationId: String, role: Role, content: String, status: MessageStatus = MessageStatus.COMPLETE): Message
    suspend fun updateMessage(id: String, content: String, status: MessageStatus)
    suspend fun updateMessageVoice(id: String, isVoice: Boolean, audioPath: String? = null)
}
