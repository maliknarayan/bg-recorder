package com.bgrecorder.app

import android.os.Bundle
import android.widget.MediaController
import android.widget.TextView
import android.widget.Toast
import android.widget.VideoView
import com.google.android.material.button.MaterialButton
import java.io.File

class PlayerActivity : SecureActivity() {

    companion object {
        const val EXTRA_PATH = "path"
    }

    private var video: VideoView? = null

    override fun onPause() {
        super.onPause()
        video?.pause()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (redirectedToLock) return
        setContentView(R.layout.activity_player)

        val path = intent.getStringExtra(EXTRA_PATH)
        if (path == null || !File(path).exists()) {
            finish()
            return
        }

        findViewById<TextView>(R.id.playerTitle).text = File(path).name
        findViewById<MaterialButton>(R.id.playerBack).setOnClickListener { finish() }

        val player = findViewById<VideoView>(R.id.video)
        video = player
        player.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, R.string.clip_unplayable, Toast.LENGTH_LONG).show()
            finish()
            true
        }
        player.setMediaController(MediaController(this).apply { setAnchorView(player) })
        player.setVideoPath(path)
        player.start()
    }
}
