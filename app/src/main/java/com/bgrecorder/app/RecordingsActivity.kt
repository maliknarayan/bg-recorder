package com.bgrecorder.app

import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.format.Formatter
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.ListView
import android.widget.TextView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import androidx.core.view.isVisible
import com.google.android.material.button.MaterialButton
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

class RecordingsActivity : SecureActivity() {

    private lateinit var listView: ListView
    private lateinit var emptyText: TextView
    private lateinit var summaryText: TextView

    private val io = Executors.newSingleThreadExecutor()
    private val ui = Handler(Looper.getMainLooper())
    private val dateFormat = SimpleDateFormat("d MMM yyyy · HH:mm", Locale.getDefault())
    private var clips: List<Clip> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (redirectedToLock) return
        setContentView(R.layout.activity_recordings)

        listView = findViewById(R.id.clipList)
        emptyText = findViewById(R.id.emptyText)
        summaryText = findViewById(R.id.summaryText)

        findViewById<MaterialButton>(R.id.backButton).setOnClickListener { finish() }
        listView.setOnItemClickListener { _, _, position, _ -> open(clips[position]) }
        listView.setOnItemLongClickListener { _, _, position, _ ->
            confirmDelete(clips[position])
            true
        }
    }

    override fun onResume() {
        super.onResume()
        if (redirectedToLock) return
        load()
    }

    override fun onDestroy() {
        io.shutdownNow()
        super.onDestroy()
    }

    // duration comes from MediaMetadataRetriever per file, so it cannot run on the main thread
    private fun load() {
        io.execute {
            val loaded = Recordings.list(this)
            ui.post { if (!isFinishing && !isDestroyed) show(loaded) }
        }
    }

    private fun show(loaded: List<Clip>) {
        clips = loaded
        listView.adapter = ClipAdapter(loaded)
        emptyText.isVisible = loaded.isEmpty()
        listView.isVisible = loaded.isNotEmpty()
        summaryText.text = resources.getQuantityString(
            R.plurals.clip_summary,
            loaded.size,
            loaded.size,
            formatDuration(loaded.sumOf { it.durationMillis })
        )
    }

    private fun open(clip: Clip) {
        startActivity(
            Intent(this, PlayerActivity::class.java)
                .putExtra(PlayerActivity.EXTRA_PATH, clip.file.absolutePath)
        )
    }

    private fun confirmDelete(clip: Clip) {
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_title)
            .setMessage(getString(R.string.delete_message, dateFormat.format(Date(clip.recordedAt))))
            .setNegativeButton(android.R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                clip.file.delete()
                load()
            }
            .show()
    }

    private inner class ClipAdapter(items: List<Clip>) :
        ArrayAdapter<Clip>(this, R.layout.item_recording, items) {

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val view = convertView ?: layoutInflater.inflate(R.layout.item_recording, parent, false)
            val clip = getItem(position) ?: return view
            view.findViewById<TextView>(R.id.clipWhen).text = dateFormat.format(Date(clip.recordedAt))
            view.findViewById<TextView>(R.id.clipMeta).text = getString(
                R.string.clip_meta,
                formatDuration(clip.durationMillis),
                Formatter.formatShortFileSize(context, clip.sizeBytes)
            )
            view.findViewById<TextView>(R.id.clipWarn).isVisible = clip.durationMillis == 0L
            return view
        }
    }
}
