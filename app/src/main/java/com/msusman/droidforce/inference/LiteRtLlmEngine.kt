package com.msusman.droidforce.inference

import android.content.Context
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.Conversation
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.Message as RuntimeMessage
import com.msusman.droidforce.domain.model.Message as DomainMessage
import com.msusman.droidforce.domain.model.MessageStatus
import com.msusman.droidforce.domain.model.Role
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors

/** One native engine, with a short-lived Conversation rebuilt from persisted history per turn. */
class LiteRtLlmEngine(context: Context) : LocalLlmEngine {
    private val dispatcher = Executors.newSingleThreadExecutor().asCoroutineDispatcher()
    private val cacheDir = context.cacheDir.absolutePath
    private var engine: Engine? = null
    private var conversation: Conversation? = null
    private var currentModelPath: String? = null
    @Volatile private var isBusy = false

    override fun isInitialized(): Boolean = engine?.isInitialized() == true

    override suspend fun initialize(modelPath: String): Boolean = withContext(dispatcher) {
        val file = File(modelPath)
        if (!file.isFile || file.length() == 0L) return@withContext false
        if (currentModelPath == modelPath && isInitialized()) return@withContext true
        releaseInternal()
        try {
            val newEngine = Engine(EngineConfig(modelPath = modelPath, backend = Backend.CPU(), cacheDir = cacheDir, maxNumTokens = MAX_CONTEXT_TOKENS))
            newEngine.initialize()
            engine = newEngine
            currentModelPath = modelPath
            true
        } catch (e: Exception) {
            Log.e(TAG, "LiteRT-LM initialization failed", e)
            engine?.close()
            engine = null
            currentModelPath = null
            false
        }
    }

    override fun generate(prompt: String, history: List<DomainMessage>): Flow<String> = flow {
        val activeConversation = withContext(dispatcher) {
            check(isInitialized()) { "The on-device model is not initialized." }
            check(!isBusy) { "A response is already being generated." }
            isBusy = true
            conversation?.closeQuietly()
            val contextMessages = selectContext(history)
            val initialMessages = contextMessages.map { message ->
                if (message.role == Role.USER) RuntimeMessage.user(message.content) else RuntimeMessage.model(message.content)
            }
            engine!!.createConversation(ConversationConfig(
                systemInstruction = Contents.of(SYSTEM_PROMPT),
                initialMessages = initialMessages
            )).also { conversation = it }
        }
        try {
            activeConversation.sendMessageAsync(prompt, maxOutputToken = MAX_GENERATION_TOKENS).collect { chunk ->
                val text = chunk.toString()
                if (text.isNotEmpty()) emit(text)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            Log.e(TAG, "Local generation failed", e)
            throw e
        } finally {
            withContext(NonCancellable + dispatcher) {
                // LiteRT-LM documents a cancelled Conversation as unsafe to reuse.
                if (conversation === activeConversation) {
                    activeConversation.closeQuietly()
                    conversation = null
                }
                isBusy = false
            }
        }
    }

    override suspend fun cancelGeneration() = withContext(dispatcher) {
        if (isBusy) try { conversation?.cancelProcess() } catch (e: Exception) { Log.w(TAG, "Could not stop inference", e) }
    }

    override suspend fun release() = withContext(dispatcher) { releaseInternal() }

    private fun selectContext(history: List<DomainMessage>): List<DomainMessage> {
        val completed = history.filter { it.status == MessageStatus.COMPLETE && it.content.isNotBlank() }
        var remaining = MAX_CONTEXT_CHARS
        val selected = ArrayDeque<DomainMessage>()
        for (message in completed.asReversed()) {
            val cost = message.content.length + 32
            if (cost > remaining) break
            selected.addFirst(message)
            remaining -= cost
        }
        return selected.toList()
    }

    private fun releaseInternal() {
        if (isBusy) try { conversation?.cancelProcess() } catch (_: Exception) { }
        conversation?.closeQuietly()
        conversation = null
        engine?.let { try { it.close() } catch (e: Exception) { Log.w(TAG, "Error closing engine", e) } }
        engine = null
        currentModelPath = null
        isBusy = false
    }

    private fun Conversation.closeQuietly() { try { close() } catch (_: Exception) { } }

    private companion object {
        const val TAG = "LiteRtLlmEngine"
        const val MAX_CONTEXT_TOKENS = 2048
        const val MAX_GENERATION_TOKENS = 384
        const val MAX_CONTEXT_CHARS = 7000
        const val SYSTEM_PROMPT = "You are a helpful, accurate, and friendly AI assistant. Answer clearly and directly. Be concise unless more detail is useful. If you do not know, say so rather than inventing information."
    }
}
