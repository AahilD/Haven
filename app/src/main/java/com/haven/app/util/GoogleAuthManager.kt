package com.haven.app.util

import android.content.Context
import android.content.Intent
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInAccount
import com.google.android.gms.auth.api.signin.GoogleSignInClient
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.auth.api.signin.GoogleSignInStatusCodes
import com.google.android.gms.common.api.ApiException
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

    // Lazy, not eager. This is a @Singleton pulled in by SettingsViewModel, which MainActivity
    // constructs during onCreate just to read the theme — so building a Play Services client here
    // put that work on the main thread of every cold start, for a client most launches never use.
    private val gso by lazy {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(
                Scope(CalendarScopes.CALENDAR_READONLY),
                Scope(CalendarScopes.CALENDAR_EVENTS),
                Scope("https://www.googleapis.com/auth/tasks")
            )
            .build()
    }

    val client: GoogleSignInClient by lazy { GoogleSignIn.getClient(context, gso) }

    fun getSignedInAccount(): GoogleSignInAccount? =
        GoogleSignIn.getLastSignedInAccount(context)

    fun isSignedIn(): Boolean = getSignedInAccount() != null

    fun getSignInIntent(): Intent = client.signInIntent

    fun handleSignInResult(data: Intent?): Result<GoogleSignInAccount> {
        if (data == null) return Result.failure(IllegalStateException("Sign-in was cancelled"))
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            Result.success(task.getResult(ApiException::class.java))
        } catch (e: ApiException) {
            Result.failure(IllegalStateException(GoogleSignInStatusCodes.getStatusCodeString(e.statusCode)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun signOut(): Unit = suspendCancellableCoroutine { cont ->
        client.signOut().addOnCompleteListener { cont.resume(Unit) }
    }
}
