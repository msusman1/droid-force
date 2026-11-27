package com.msusman.droidforce.di

import org.koin.dsl.module

val appModule = module {
    includes(databaseModule, repositoryModule, useCaseModule, viewModelModule)
}
