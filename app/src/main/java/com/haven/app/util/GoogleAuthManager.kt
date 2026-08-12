package com.haven.app.util

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.Scope
import com.google.api.services.calendar.CalendarScopes
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class GoogleAuthManager @Inject constructor(
    @ApplicationContext private val context: Context
) {
    companion object {
        val SCOPES = listOf(
            CalendarScopes.CALENDAR_READONLY,
            CalendarScopes.CALENDAR_EVENTS,
            "https://www.googleapis.com/auth/tasks"
        )
    }

    private val gso = GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
        .requestEmail()
        .requestScopes(
            Scope(CalendarScopes.CALENDAR_READONLY),
            Scope(CalendarScopes.CALENDAR_EVENTS),
            Scope("https://www.googleapis.com/auth/tasks")
        )
        .build()

    val client: GoogleSignInClient = GoogleSignIn.getClient(context, gso)

    fun getSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)

    fun isSignedIn(): Boolean = getSignedInAccount() != null

    fun getSignInIntent(): Intent = client.signInIntent

    fun handleSignInResult(data: Intent?): GoogleSignInAccount? {
        if (data == null) return null
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            task.result
        } catch (e: Exception) {
            null
        }
    }

    suspend fun signOut(): Unit = suspendCancellableCoroutine { cont ->
        client.signOut().addOnCompleteListener { cont.resume(Unit) }
    }
}
