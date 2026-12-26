package com.bgrecorder.app

import android.os.SystemClock

// shared between the service and the UI; the UI polls it instead of binding to the service
object RecorderState {

    @Volatile
    var isRecording = false
        private set

    @Volatile
    var segments = 0
        private set

    // the segment being written right now; it has no mp4 trailer yet, so the list screen hides it
    @Volatile
    var activePath: String? = null

    @Volatile
    private var startedAt = 0L

    // called on every segment start, so only the first one resets the session clock
    fun begin() {
        if (!isRecording) {
            startedAt = SystemClock.elapsedRealtime()
            segments = 0
        }
        isRecording = true
        segments++
    }

    fun clear() {
        isRecording = false
        segments = 0
        startedAt = 0L
        activePath = null
    }

    val elapsedMillis: Long
        get() = if (isRecording) SystemClock.elapsedRealtime() - startedAt else 0L
}
