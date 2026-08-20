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
        // a cold start, and both restores ran on appScope so they raced: the second checked whether
        // a bubble existed before the first had finished posting, saw none, and posted again.
        // GhostBubbleActivity launches LAUNCH_MULTIPLE (documentLaunchMode="always"), so the second
        // post spawned a second bubble document — hence two bubbles, one of them inert.
        // restoreBubbleOnForeground covers cold start too, since a cold start always starts an
        // activity, so one path is enough.
        releaseGhostWhenProviderChanges()
        restoreBubbleOnForeground()
    }

    /**
     * Re-posts the bubble/notification each time the app is brought to the foreground.
     *
     * [onCreate] alone wasn't enough: it only runs when the *process* starts, so if the user
     * dismissed the bubble and then reopened Haven while the process was still alive, nothing ever
     * re-posted it and the bubble stayed gone until the process died. Dismissing is a legitimate
     * user action to respect in the moment — deliberately reopening the app is a clear signal they
     * want it back.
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
     * Re-posts the quick-access notification when the app comes to the foreground, if enabled.
     *
     * `show()` used to be called only from the Settings toggle and the reply receiver, so the
     * notification vanished for good after anything that cleared it — process death (which this app
     * is especially prone to), a reboot, or a reinstall — and the only cure was toggling the setting
     * off and on. Driven from the foreground callback rather than [onCreate] because onCreate runs
     * only on process start, so a bubble dismissed and then wanted back never returned while the
     * process stayed alive.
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
     * The Ghost engine deliberately stays resident while Ghost is the active provider so replies
     * don't pay a model reload every time the app is backgrounded. That does make Haven a ~2.8GB
     * process and therefore the first thing the OS reclaims under pressure — so drop the engine
     * when the system says it's genuinely short on memory. That's strictly better than being
     * killed outright: the model reloads on the next message instead of the whole process dying
     * and taking the user's open chat with it.
     */
    // The RUNNING_* / COMPLETE constants are deprecated as of API 35 — the platform is moving to
    // delivering only TRIM_MEMORY_UI_HIDDEN — but they are still delivered on the devices this runs
    // on, and UI_HIDDEN is precisely the signal that must NOT free the engine (see below). Keeping
    // the deprecated levels means the ~2.4GB is still released under real pressure today; if a
    // future release stops delivering them the app simply stops early-releasing, which is safe.
    @Suppress("DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Only genuine system-wide pressure, never the visibility levels.
        //
        // The first attempt used `level >= TRIM_MEMORY_RUNNING_LOW`, which reads as "anything
        // worse than low" but actually catches UI_HIDDEN (20), BACKGROUND (40) and MODERATE (60)
        // too — and those describe the app's own visibility/LRU position, not memory scarcity.
        // UI_HIDDEN fires whenever the main UI is hidden, which includes every time the user
        // chats in the bubble, so the engine was being thrown away between consecutive messages
        // and each one paid a full model reload. Measured on-device: a new Engine was constructed
        // between two back-to-back questions in the same conversation, which also destroyed the
        // cached session and made the KV-cache reuse in GhostProvider dead code.
        //
        // RUNNING_CRITICAL means the system is about to start killing processes while we're still
        // foreground; COMPLETE means we're next. Those are the only two worth dropping 2.4GB for.
        val criticalPressure = level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL ||
            level == ComponentCallbacks2.TRIM_MEMORY_COMPLETE
        if (criticalPressure) {
            appScope.launch { ghostProvider.releaseEngine() }
        }
    }
}
