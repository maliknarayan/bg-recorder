package com.bgrecorder.app

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import java.io.File
import java.util.Locale

data class Clip(val file: File, val durationMillis: Long) {
    val sizeBytes: Long get() = file.length()
    val recordedAt: Long get() = file.lastModified()
}

object Recordings {

    fun dir(context: Context): File =
        File(context.getExternalFilesDir(Environment.DIRECTORY_MOVIES), "Recordings").apply { mkdirs() }

    // reads duration off every file, so call it off the main thread
    fun list(context: Context): List<Clip> {
        val inProgress = RecorderState.activePath
        return dir(context)
            .listFiles { f ->
                f.isFile && f.name.endsWith(".mp4") && f.length() > 0L &&
                    f.absolutePath != inProgress
            }
            ?.sortedByDescending { it.lastModified() }
            ?.map { Clip(it, durationOf(it)) }
            ?: emptyList()
    }

    private fun durationOf(file: File): Long {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        } catch (e: Exception) {
            0L // no moov atom: the segment was cut off mid-write and will not play
        } finally {
            runCatching { retriever.release() }
        }
    }
}

fun formatDuration(millis: Long): String {
    val total = millis / 1000
    return String.format(Locale.US, "%02d:%02d:%02d", total / 3600, (total % 3600) / 60, total % 60)
}
