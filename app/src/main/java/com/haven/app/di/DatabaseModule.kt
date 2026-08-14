package com.haven.app.di

import android.content.Context
import androidx.room.Room
import com.haven.app.data.local.db.HavenDatabase
import com.haven.app.data.local.db.dao.ConversationDao
import com.haven.app.data.local.db.dao.GhostMemoryDao
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.db.dao.NewsTopicsDao
import com.haven.app.data.local.db.dao.StocksDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): HavenDatabase =
        Room.databaseBuilder(context, HavenDatabase::class.java, "haven_db")
            .fallbackToDestructiveMigration(true) // pre-release app, no user data to preserve across schema changes yet
            .build()

    @Provides
    fun provideStocksDao(db: HavenDatabase): StocksDao = db.stocksDao()

    @Provides
    fun provideNewsTopicsDao(db: HavenDatabase): NewsTopicsDao = db.newsTopicsDao()

    @Provides
    fun provideConversationDao(db: HavenDatabase): ConversationDao = db.conversationDao()

    @Provides
    fun provideMessageDao(db: HavenDatabase): MessageDao = db.messageDao()

    @Provides
    fun provideGhostMemoryDao(db: HavenDatabase): GhostMemoryDao = db.ghostMemoryDao()
}
