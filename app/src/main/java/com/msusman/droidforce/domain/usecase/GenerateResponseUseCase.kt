package com.msusman.droidforce.domain.usecase

import com.msusman.droidforce.domain.model.MessageStatus
import com.msusman.droidforce.domain.model.Role
import com.msusman.droidforce.domain.repository.ConversationRepository
import com.msusman.droidforce.domain.repository.MessageRepository
import com.msusman.droidforce.domain.repository.ModelRepository
import com.msusman.droidforce.inference.LocalLlmEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext

class GenerateResponseUseCase(
    private val messageRepository: MessageRepository,
    private val conversationRepository: ConversationRepository,
    private val modelRepository: ModelRepository,
    private val localLlmEngine: LocalLlmEngine
) {
    operator fun invoke(conversationId: String, prompt: String, voiceResponse: Boolean = false): Flow<String> = flow {
        // 1. Create assistant placeholder message in GENERATING status
        val assistantMsg = messageRepository.sendMessage(
            conversationId = conversationId,
            role = Role.ASSISTANT,
            content = "",
            status = MessageStatus.GENERATING
        )
        if (voiceResponse) messageRepository.updateMessageVoice(assistantMsg.id, true)

        // 2. Ensure LLM engine is initialized
        if (!localLlmEngine.isInitialized()) {
            val modelPath = modelRepository.getInstalledModelPath()
            if (modelPath == null || !localLlmEngine.initialize(modelPath)) {
                val errorMsg = "Local LLM model is not installed or failed to initialize. Please download a model from settings."
                messageRepository.updateMessage(assistantMsg.id, errorMsg, MessageStatus.FAILED)
                conversationRepository.updateLastMessage(conversationId, errorMsg)
                emit(errorMsg)
                return@flow
            }
        }

        // 3. Fetch conversation history snapshot (excluding current empty assistant message)
        val fullHistory = messageRepository.getMessagesSnapshot(conversationId)
        val history = fullHistory.filter { it.id != assistantMsg.id }.let { messages ->
            // The runtime receives prior turns as initialMessages, then receives this prompt below.
            if (messages.lastOrNull()?.role == Role.USER && messages.last().content == prompt) messages.dropLast(1) else messages
        }

        // 4. Generate response and update state as tokens stream
        val accumulatedText = StringBuilder()

        try {
            localLlmEngine.generate(prompt, history).collect { tokenChunk ->
                accumulatedText.append(tokenChunk)
                // A runaway numeric token loop can consume the entire output budget and
                // persist a huge, unusable answer (as seen with repeated zeroes).
                if (ZERO_RUN.containsMatchIn(accumulatedText)) {
                    throw IllegalStateException("The model produced repetitive output. Please try again.")
                }
                val currentText = accumulatedText.toString()
                messageRepository.updateMessage(assistantMsg.id, currentText, MessageStatus.GENERATING)
                conversationRepository.updateLastMessage(conversationId, currentText.take(100))
                emit(tokenChunk)
            }

            val finalContent = accumulatedText.toString()
            if (finalContent.isBlank()) {
                val fallbackContent = "No response generated."
                messageRepository.updateMessage(assistantMsg.id, fallbackContent, MessageStatus.COMPLETE)
                conversationRepository.updateLastMessage(conversationId, fallbackContent)
            } else {
                messageRepository.updateMessage(assistantMsg.id, finalContent, MessageStatus.COMPLETE)
                conversationRepository.updateLastMessage(conversationId, finalContent.take(100))
            }
        } catch (e: CancellationException) {
            val partialContent = accumulatedText.toString()
            val cancelledText = partialContent
            withContext(NonCancellable) {
                messageRepository.updateMessage(assistantMsg.id, cancelledText, MessageStatus.CANCELLED)
                conversationRepository.updateLastMessage(conversationId, cancelledText.take(100))
                localLlmEngine.cancelGeneration()
            }
            throw e
        } catch (e: Exception) {
            val errorText = e.message ?: "Generation error"
            messageRepository.updateMessage(assistantMsg.id, "Error: $errorText", MessageStatus.FAILED)
            conversationRepository.updateLastMessage(conversationId, "Error: $errorText")
            emit("Error: $errorText")
        }
    }

    suspend fun cancelGeneration() {
        localLlmEngine.cancelGeneration()
    }

    private companion object {
        val ZERO_RUN = Regex("0{24,}")
    }
}
