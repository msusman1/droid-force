package com.msusman.droidforce.domain.model

data class Message(
    val id: String,
    val conversationId: String,
    val role: Role,
    val content: String,
    val createdAt: Long,
    val status: MessageStatus = MessageStatus.COMPLETE,
    val isVoice: Boolean = false,
    val audioPath: String? = null
)
