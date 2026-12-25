package com.bgrecorder.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var statusText: TextView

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
            startService(Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_START))
        } else {
            Toast.makeText(this, "Camera and microphone permission are required", Toast.LENGTH_LONG).show()
        }
        updateStatus()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // blocks screenshots and hides UI content from the recents thumbnail
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        setContentView(R.layout.activity_main)

        statusText = findViewById(R.id.statusText)
        findViewById<Button>(R.id.startButton).setOnClickListener { requestPermissionsThenStart() }
        findViewById<Button>(R.id.stopButton).setOnClickListener { stopRecorder() }

        lockScreenIfAvailable()
    }

    override fun onResume() {
        super.onResume()
        updateStatus()
    }

    private fun lockScreenIfAvailable() {
        val allowed = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(allowed) != BiometricManager.BIOMETRIC_SUCCESS) {
            return // device has no PIN/biometric configured, nothing to gate with
        }
        val prompt = BiometricPrompt(this, ContextCompat.getMainExecutor(this),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = finish()
            })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock Recorder")
            .setAllowedAuthenticators(allowed)
            .build())
    }

    private fun requestPermissionsThenStart() {
        val missing = requiredPermissions.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
            return
        }
        ContextCompat.startForegroundService(
            this, Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_START)
        )
        updateStatus()
    }

    private fun stopRecorder() {
        startService(Intent(this, RecorderService::class.java).setAction(RecorderService.ACTION_STOP))
        updateStatus()
    }

    private fun updateStatus() {
        statusText.text = if (RecorderService.isRecording) "Recording…" else "Stopped"
    }
}
