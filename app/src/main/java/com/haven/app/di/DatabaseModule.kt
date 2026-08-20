package com.haven.app.di

import android.content.Context
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE messages ADD COLUMN citations TEXT")
    }
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): HavenDatabase =
        Room.databaseBuilder(context, HavenDatabase::class.java, "haven_db")
            // Real migrations from here on. Adding a nullable column is a one-line ALTER, and
            // relying on destructive fallback has already thrown away chat history and saved
            // memories more than once.
            .addMigrations(MIGRATION_5_6)
            // No fallbackToDestructiveMigration: this DB holds conversation history and everything
            // Ghost has been asked to remember, so a schema bump without a migration must fail
            // loudly at startup rather than wipe it. Schemas are exported to app/schemas, so
            // writing the migration is mechanical.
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
