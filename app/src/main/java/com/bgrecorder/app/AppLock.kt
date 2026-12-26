package com.bgrecorder.app

import java.util.concurrent.atomic.AtomicInteger

// in memory only, so process death re-locks; never persisted
object AppLock {

    @Volatile
    var unlocked = false

    // set while the credential screen is up, which stops the task itself and would otherwise re-lock mid-prompt
    @Volatile
    var authInProgress = false

    private val startedActivities = AtomicInteger(0)

    fun enterForeground() {
        startedActivities.incrementAndGet()
    }

    // onStart of the next activity runs before onStop of the previous one, so in-app navigation never hits zero
    fun leaveForeground() {
        if (startedActivities.decrementAndGet() <= 0) {
            startedActivities.set(0)
            if (!authInProgress) unlocked = false
        }
    }
}
