package com.msusman.droidforce.di

import com.msusman.droidforce.data.repository.ConversationRepositoryImpl
import com.msusman.droidforce.data.repository.MessageRepositoryImpl
import com.msusman.droidforce.data.repository.ModelRepositoryImpl
import com.msusman.droidforce.data.repository.VoiceModelRepositoryImpl
import com.msusman.droidforce.domain.repository.ConversationRepository
import com.msusman.droidforce.domain.repository.MessageRepository
import com.msusman.droidforce.domain.repository.ModelRepository
import com.msusman.droidforce.domain.repository.VoiceModelRepository
import com.msusman.droidforce.inference.LiteRtLlmEngine
import com.msusman.droidforce.inference.LocalLlmEngine
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val repositoryModule = module {
    single<ConversationRepository> { ConversationRepositoryImpl(get()) }
    single<MessageRepository> { MessageRepositoryImpl(get()) }
    single<ModelRepository> { ModelRepositoryImpl(androidContext()) }
    single<VoiceModelRepository> { VoiceModelRepositoryImpl(androidContext()) }
    single<LocalLlmEngine> { LiteRtLlmEngine(androidContext()) }
}
