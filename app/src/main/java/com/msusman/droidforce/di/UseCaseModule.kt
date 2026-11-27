package com.msusman.droidforce.di

import com.msusman.droidforce.domain.usecase.CheckModelInstallationUseCase
import com.msusman.droidforce.domain.usecase.CreateConversationUseCase
import com.msusman.droidforce.domain.usecase.DeleteConversationUseCase
import com.msusman.droidforce.domain.usecase.DownloadModelUseCase
import com.msusman.droidforce.domain.usecase.DownloadVoiceModelsUseCase
import com.msusman.droidforce.domain.usecase.GenerateResponseUseCase
import com.msusman.droidforce.domain.usecase.GetConversationUseCase
import com.msusman.droidforce.domain.usecase.GetConversationsUseCase
import com.msusman.droidforce.domain.usecase.ObserveMessagesUseCase
import com.msusman.droidforce.domain.usecase.RenameConversationUseCase
import com.msusman.droidforce.domain.usecase.SendMessageUseCase
import org.koin.dsl.module

val useCaseModule = module {
    factory { GetConversationsUseCase(get()) }
    factory { GetConversationUseCase(get()) }
    factory { CreateConversationUseCase(get()) }
    factory { RenameConversationUseCase(get()) }
    factory { DeleteConversationUseCase(get()) }
    factory { SendMessageUseCase(get(), get()) }
    factory { ObserveMessagesUseCase(get()) }
    factory { GenerateResponseUseCase(get(), get(), get(), get()) }
    factory { CheckModelInstallationUseCase(get()) }
    factory { DownloadModelUseCase(get()) }
    factory { DownloadVoiceModelsUseCase(get()) }
}
