package com.haven.app.data.local

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import javax.inject.Inject
import javax.inject.Singleton

enum class RefreshTarget { CALENDAR, TASKS, NEWS }

/** Lets tool handlers (which mutate data via chat) tell the dashboard cards to reload. */
@Singleton
class RefreshBus @Inject constructor() {
    private val _events = MutableSharedFlow<RefreshTarget>(extraBufferCapacity = 4)
    val events: SharedFlow<RefreshTarget> = _events

    fun notify(target: RefreshTarget) {
        _events.tryEmit(target)
    }
}
