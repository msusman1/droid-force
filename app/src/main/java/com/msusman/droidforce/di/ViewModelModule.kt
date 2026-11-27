package com.msusman.droidforce.di

import com.msusman.droidforce.ui.chat.ChatViewModel
import com.msusman.droidforce.ui.conversations.ConversationsViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val viewModelModule = module {
    viewModel { ConversationsViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { ChatViewModel(get(), get(), get(), get(), get(), get(), get(), get(), get()) }
}
