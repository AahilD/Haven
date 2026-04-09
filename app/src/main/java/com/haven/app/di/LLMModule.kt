package com.haven.app.di

import com.haven.app.llm.LLMProvider
import com.haven.app.llm.providers.GhostProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object LLMModule {

    @Provides
    @Singleton
    fun provideDefaultLLMProvider(): LLMProvider = GhostProvider()
    // Swap at runtime based on HavenPreferences.llmProviderFlow
}
