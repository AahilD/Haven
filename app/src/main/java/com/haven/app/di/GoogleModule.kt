package com.haven.app.di

import android.content.Context
import com.google.api.client.googleapis.extensions.android.gms.auth.GoogleAccountCredential
import com.google.api.client.http.javanet.NetHttpTransport
import com.google.api.client.json.gson.GsonFactory
import com.google.api.services.calendar.Calendar
import com.google.api.services.tasks.Tasks
import com.haven.app.util.GoogleAuthManager
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object GoogleModule {

    private val transport = NetHttpTransport()
    private val jsonFactory = GsonFactory.getDefaultInstance()

    @Provides
    @Singleton
    fun provideGoogleAccountCredential(
        @ApplicationContext context: Context
    ): GoogleAccountCredential =
        GoogleAccountCredential.usingOAuth2(context, GoogleAuthManager.SCOPES)

    @Provides
    @Singleton
    fun provideCalendarService(credential: GoogleAccountCredential): Calendar =
        Calendar.Builder(transport, jsonFactory, credential)
            .setApplicationName("Haven")
            .build()

    @Provides
    @Singleton
    fun provideTasksService(credential: GoogleAccountCredential): Tasks =
        Tasks.Builder(transport, jsonFactory, credential)
            .setApplicationName("Haven")
            .build()
}
