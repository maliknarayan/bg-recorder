package com.bgrecorder.app

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.StatFs
import android.util.Log
import android.widget.Toast
import androidx.camera.core.CameraSelector
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import java.io.File

class RecorderService : LifecycleService() {

    private var cameraProvider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null
    private val handler = Handler(Looper.getMainLooper())
    private var starting = false
    private var stopRequested = false
    private var finished = false

    private val rollSegment = Runnable { recording?.stop() }
    private val finalizeTimeout = Runnable {
        Log.w(TAG, "finalize timed out, releasing camera anyway")
        finish()
    }

    companion object {
        const val ACTION_START = "com.bgrecorder.app.action.START"
        const val ACTION_STOP = "com.bgrecorder.app.action.STOP"
        private const val TAG = "RecorderService"
        private const val CHANNEL_ID = "recorder_channel"
        private const val NOTIF_ID = 1
        // ponytail: fixed segment length, make configurable if a different chunk size is ever needed
        private const val SEGMENT_MILLIS = 10 * 60_000L
        // stop before the card fills: a segment cut off mid-write has no moov atom and will not play
        private const val MIN_FREE_BYTES = 400L * 1024 * 1024
        private const val FINALIZE_TIMEOUT_MILLIS = 5_000L
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        if (intent?.action == ACTION_STOP) requestStop() else start()
        // a background restart cannot call startForeground with a camera type on Android 12+
        return START_NOT_STICKY
    }

    private fun start() {
        if (starting || RecorderState.isRecording) return
        starting = true
        stopRequested = false
        finished = false
        startForeground(NOTIF_ID, buildNotification(0L))

        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            if (stopRequested) return@addListener
            val provider = runCatching { future.get() }.getOrNull()
            if (provider == null) {
                fail(getString(R.string.err_camera))
                return@addListener
            }
            cameraProvider = provider
            bindCamera(provider)
        }, ContextCompat.getMainExecutor(this))
    }

    // bound once per session; segments reuse this Recorder so rollover has no visible gap
    private fun bindCamera(provider: ProcessCameraProvider) {
        starting = false
        val capture = VideoCapture.withOutput(
            Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build()
        )
        val bound = runCatching {
            provider.unbindAll()
            provider.bindToLifecycle(this, CameraSelector.DEFAULT_BACK_CAMERA, capture)
        }
        if (bound.isFailure) {
            Log.e(TAG, "bind failed", bound.exceptionOrNull())
            fail(getString(R.string.err_camera))
            return
        }
        videoCapture = capture
        startSegment()
    }

    private fun startSegment() {
        if (stopRequested) return
        val capture = videoCapture ?: return

        val dir = Recordings.dir(this)
        if (freeBytes(dir) < MIN_FREE_BYTES) {
            fail(getString(R.string.err_storage))
            return
        }

        val file = File(dir, "rec_${System.currentTimeMillis()}.mp4")
        RecorderState.activePath = file.absolutePath
        var pending = capture.output.prepareRecording(this, FileOutputOptions.Builder(file).build())
        if (hasAudioPermission()) pending = pending.withAudioEnabled()

        recording = runCatching {
            pending.start(ContextCompat.getMainExecutor(this), ::onRecordEvent)
        }.getOrElse {
            Log.e(TAG, "could not start segment", it)
            fail(getString(R.string.err_start))
            return
        }

        handler.postDelayed(rollSegment, SEGMENT_MILLIS)
    }

    private fun onRecordEvent(event: VideoRecordEvent) {
        when (event) {
            is VideoRecordEvent.Start -> {
                RecorderState.begin()
                updateNotification()
            }
            is VideoRecordEvent.Finalize -> {
                recording = null
                RecorderState.activePath = null
                if (event.hasError()) Log.w(TAG, "segment error ${event.error}", event.cause)
                if (stopRequested) finish() else startSegment()
            }
            else -> Unit
        }
    }

    private fun requestStop() {
        if (finished) return
        if (stopRequested) return
        stopRequested = true
        handler.removeCallbacks(rollSegment)

        val active = recording
        if (active == null) {
            finish()
            return
        }
        // the camera must stay bound until CameraX writes the mp4 trailer; finish() runs from Finalize
        active.stop()
        handler.postDelayed(finalizeTimeout, FINALIZE_TIMEOUT_MILLIS)
    }

    private fun finish() {
        if (finished) return
        finished = true
        starting = false
        handler.removeCallbacksAndMessages(null)
        runCatching { cameraProvider?.unbindAll() }
        cameraProvider = null
        videoCapture = null
        RecorderState.clear()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun fail(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
        requestStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        recording?.stop()
        recording = null
        RecorderState.clear()
        super.onDestroy()
    }

    private fun hasAudioPermission() =
        ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED

    private fun freeBytes(dir: File): Long =
        runCatching { StatFs(dir.absolutePath).availableBytes }.getOrDefault(Long.MAX_VALUE)

    private fun buildNotification(elapsedMillis: Long): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE
        )
        val stop = PendingIntent.getService(
            this, 1,
            Intent(this, RecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(getString(R.string.notif_title))
            .setSmallIcon(R.drawable.ic_rec)
            .setOngoing(true)
            .setContentIntent(open)
            // platform ticks the elapsed time, no periodic notify needed
            .setUsesChronometer(true)
            .setWhen(System.currentTimeMillis() - elapsedMillis)
            .addAction(0, getString(R.string.stop), stop)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
    }

    private fun updateNotification() {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(RecorderState.elapsedMillis))
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "Recorder", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }
}
