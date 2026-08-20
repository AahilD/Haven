package com.haven.app

import android.app.Activity
import android.app.Application
import android.content.ComponentCallbacks2
import android.os.Bundle
import com.haven.app.data.local.db.dao.MessageDao
import com.haven.app.data.local.prefs.HavenPreferences
import com.haven.app.llm.providers.GhostProvider
import com.haven.app.notification.GhostNotificationController
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

@HiltAndroidApp
class HavenApp : Application() {

    @Inject lateinit var prefs: HavenPreferences
    @Inject lateinit var ghostProvider: GhostProvider
    @Inject lateinit var notifications: GhostNotificationController
    @Inject lateinit var messageDao: MessageDao

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Deliberately no restore call here. onCreate and the first onActivityStarted both fire on
        // a cold start and raced, each posting a bubble — and GhostBubbleActivity launches
        // LAUNCH_MULTIPLE, so the second spawned a second bubble document. restoreBubbleOnForeground
        // covers cold start too, since a cold start always starts an activity.
        releaseGhostWhenProviderChanges()
        restoreBubbleOnForeground()
    }

    /**
     * Re-posts the bubble each time the app is foregrounded. [onCreate] alone only runs on process
     * start, so a bubble dismissed and then wanted back never returned while the process lived.
     * Dismissing is worth respecting in the moment; reopening the app says they want it back.
     */
    private fun restoreBubbleOnForeground() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            private var startedActivities = 0

            override fun onActivityStarted(activity: Activity) {
                // Only on the 0 -> 1 transition, i.e. actually entering the foreground, rather
                // than on every internal activity switch.
                if (startedActivities++ == 0) restoreQuickAccessNotification(forceNewPost = true)
            }

            override fun onActivityStopped(activity: Activity) {
                if (startedActivities > 0) startedActivities--
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /**
     * Re-posts the quick-access notification when the app is foregrounded, if enabled. Called only
     * from the Settings toggle and the reply receiver, it vanished for good after process death, a
     * reboot or a reinstall, curable only by toggling the setting off and on.
     */
    // Serialises restores so two callers can never interleave their check-then-post.
    private val restoreLock = Mutex()

    private fun restoreQuickAccessNotification(forceNewPost: Boolean = false) {
        appScope.launch {
            restoreLock.withLock {
                if (!prefs.quickAccessEnabledFlow.first()) return@withLock
                val conversationId = prefs.activeConversationIdFlow.first()
                val history = conversationId?.let { messageDao.getForConversation(it).first() }.orEmpty()
                notifications.show(history, forceNewPost = forceNewPost)
            }
        }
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
        // UI_HIDDEN fires every time the user chats in the bubble, so the engine was thrown away
        // between consecutive messages — which also made GhostProvider's KV-cache reuse dead code.
        val criticalPressure = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        if (criticalPressure) {
            appScope.launch { ghostProvider.releaseEngine() }
        }
    }
}
