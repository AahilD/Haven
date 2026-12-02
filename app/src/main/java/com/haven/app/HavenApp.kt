package com.haven.app

import android.app.Application
import android.app.NotificationManager
import android.content.ComponentCallbacks2
import androidx.core.content.pm.ShortcutManagerCompat
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.providers.GhostProvider
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class HavenApp : Application() {

    @Inject lateinit var prefs: HavenPreferences
    @Inject lateinit var ghostProvider: GhostProvider

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        releaseGhostWhenProviderChanges()
        removeRetiredQuickAccess()
    }

    /**
     * The floating bubble / quick-reply notification was removed (2026-12-01). An update doesn't
     * take down what an older build posted, so clear its notification, channels and conversation
     * shortcut once, or the bubble would linger with nothing behind it.
     */
    private fun removeRetiredQuickAccess() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.cancelAll()
        manager.deleteNotificationChannel("ghost_quick_access")
        manager.deleteNotificationChannel("ghost_quick_access_v2")
        ShortcutManagerCompat.removeAllDynamicShortcuts(this)
    }

    /**
     * Frees the ~2.4GB Ghost engine as soon as the user switches to a cloud provider — there's no
     * reason to keep the on-device model resident when nothing is going to call it.
     */
    private fun releaseGhostWhenProviderChanges() {
        appScope.launch {
            prefs.llmProviderFlow.distinctUntilChanged().collect { provider ->
                if (provider != "Ghost") ghostProvider.releaseEngine()
            }
        }
    }

    /**
     * The engine stays resident while Ghost is active so replies don't pay a model reload every
     * time the app is backgrounded. That makes Haven a ~2.8GB process and the first thing the OS
     * reclaims, so drop the engine under genuine pressure — better than being killed outright,
     * which would take the user's open chat with it.
     */
    // RUNNING_* / COMPLETE are deprecated as of API 35 but still delivered here, and UI_HIDDEN is
    // exactly the signal that must NOT free the engine (below). If a future release stops
    // delivering them the app simply stops early-releasing, which is safe.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Only genuine system-wide pressure, never the visibility levels. `level >=
        // TRIM_MEMORY_RUNNING_LOW` reads as "anything worse than low" but also catches UI_HIDDEN
        // (20), BACKGROUND (40) and MODERATE (60), which describe visibility, not scarcity.
        // UI_HIDDEN fires every time the app leaves the screen, so freeing on it threw the engine
        // away between messages — which also made GhostProvider's KV-cache reuse dead code.
        val criticalPressure = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        if (criticalPressure) {
            appScope.launch { ghostProvider.releaseEngine() }
        }
    }
}
