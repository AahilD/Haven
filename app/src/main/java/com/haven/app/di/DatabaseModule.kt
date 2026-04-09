package com.haven.app.di

import android.content.Context
import androidx.room.Room
import com.haven.app.data.local.db.HavenDatabase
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
        Room.databaseBuilder(context, HavenDatabase::class.java, "haven_db").build()

    @Provides
    fun provideStocksDao(db: HavenDatabase): StocksDao = db.stocksDao()

    @Provides
    fun provideNewsTopicsDao(db: HavenDatabase): NewsTopicsDao = db.newsTopicsDao()
}
