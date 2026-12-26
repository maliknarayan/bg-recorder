package com.bgrecorder.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton

class MainActivity : SecureActivity() {

    // this is the screen that shows the prompt, so it must render while the app is locked
    override val requiresUnlock = false

    private lateinit var timerText: TextView
    private lateinit var statusText: TextView
    private lateinit var recordButton: MaterialButton

    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            render()
            ticker.postDelayed(this, 500)
        }
    }

    private val requiredPermissions: Array<String>
        get() = buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.all { it }) {
            startRecorder()
        } else {
            Toast.makeText(this, R.string.err_permission, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        timerText = findViewById(R.id.timerText)
        statusText = findViewById(R.id.statusText)
        recordButton = findViewById(R.id.recordButton)

        recordButton.setOnClickListener { toggle() }
        findViewById<MaterialButton>(R.id.recordingsButton).setOnClickListener {
            if (AppLock.unlocked) startActivity(Intent(this, RecordingsActivity::class.java))
        }

        if (!AppLock.unlocked) lockScreenIfAvailable()
    }

    override fun onResume() {
        super.onResume()
        // the app re-locks whenever the task leaves the foreground, so re-prompt on the way back in
        if (!AppLock.unlocked && !AppLock.authInProgress) lockScreenIfAvailable()
        ticker.post(tick)
    }

    override fun onPause() {
        super.onPause()
        ticker.removeCallbacks(tick)
    }

    private fun lockScreenIfAvailable() {
        val allowed = BiometricManager.Authenticators.BIOMETRIC_WEAK or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            // device has no PIN/biometric configured, so there is nothing to gate with
            AppLock.unlocked = true
            return
        }
        AppLock.authInProgress = true
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    AppLock.authInProgress = false
                    AppLock.unlocked = true
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    AppLock.authInProgress = false
                    finish()
                }
            })
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.unlock_title))
                .setAllowedAuthenticators(allowed)
                .build()
        )
    }

    private fun toggle() {
        if (!AppLock.unlocked) return
        if (RecorderState.isRecording) {
            startService(Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_STOP))
            return
        }
        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
            return
        }
        startRecorder()
    }

    private fun startRecorder() {
        ContextCompat.startForegroundService(
            this, Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_START)
        )
    }

    private fun render() {
        val on = RecorderState.isRecording
        timerText.text = formatDuration(RecorderState.elapsedMillis)
        statusText.text = if (on) {
            getString(R.string.status_recording, RecorderState.segments)
        } else {
            getString(R.string.status_ready)
        }
        recordButton.setIconResource(if (on) R.drawable.ic_stop else R.drawable.ic_rec)
        recordButton.contentDescription = getString(if (on) R.string.stop else R.string.record)
    }
}
