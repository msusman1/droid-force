package com.msusman.droidforce.di

import androidx.room.Room
import androidx.room.RoomDatabase
import com.msusman.droidforce.data.local.db.AppDatabase
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module

val databaseModule = module {
    single {
        Room.databaseBuilder(
            androidContext(),
            AppDatabase::class.java,
            "droidforce.db"
        ).addMigrations(AppDatabase.MIGRATION_1_2).addCallback(object : RoomDatabase.Callback() {
            override fun onOpen(db: androidx.sqlite.db.SupportSQLiteDatabase) {
                super.onOpen(db)
                // A process death must not leave an assistant response permanently spinning.
                db.execSQL("UPDATE messages SET status = 'CANCELLED' WHERE status = 'GENERATING'")
            }
        }).fallbackToDestructiveMigration().build()
    }

    single { get<AppDatabase>().conversationDao() }
    single { get<AppDatabase>().messageDao() }
}
