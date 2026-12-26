package com.bgrecorder.app

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.appcompat.app.AppCompatActivity

// every screen in the app extends this: it blocks screenshots and fails closed when the app is locked
abstract class SecureActivity : AppCompatActivity() {

    // MainActivity owns the prompt, so it is the one screen allowed to render while locked
    protected open val requiresUnlock = true

    // subclasses must return from onCreate when this is true: finish() does not stop the rest of onCreate
    protected var redirectedToLock = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        bounceIfLocked()
    }

    // also checked on resume: a live activity does not re-run onCreate after the app re-locks in the background
    override fun onResume() {
        super.onResume()
        bounceIfLocked()
    }

    private fun bounceIfLocked() {
        if (!requiresUnlock || AppLock.unlocked || redirectedToLock) return
        redirectedToLock = true
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP))
        finish()
    }

    override fun onStart() {
        super.onStart()
        AppLock.enterForeground()
    }

    override fun onStop() {
        super.onStop()
        AppLock.leaveForeground()
    }
}
