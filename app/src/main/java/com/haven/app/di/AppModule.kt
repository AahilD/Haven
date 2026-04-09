package com.haven.app.di

import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

// General app-level bindings.
// Database providers → DatabaseModule
// Network providers  → NetworkModule
// LLM providers      → LLMModule
@Module
@InstallIn(SingletonComponent::class)
object AppModule
