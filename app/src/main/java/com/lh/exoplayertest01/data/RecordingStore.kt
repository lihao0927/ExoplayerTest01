package com.lh.exoplayertest01.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.os.Environment
import java.io.File

class RecordingStore(private val context: Context) {
    fun list(): List<RecordingItem> {
        val dir = context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: context.filesDir
        val files = dir.listFiles { f -> f.isFile && f.extension.lowercase() == "m4a" }?.toList() ?: emptyList()
        return files.sortedByDescending { it.lastModified() }.map { f ->
            val retriever = MediaMetadataRetriever()
            var durationMs = 0L
            try {
                retriever.setDataSource(f.absolutePath)
                durationMs = (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L)
            } catch (_: Exception) {
            } finally {
                try { retriever.release() } catch (_: Exception) {}
            }
            RecordingItem(
                name = f.name,
                path = f.absolutePath,
                durationMs = durationMs,
                sizeBytes = f.length(),
                createdAt = f.lastModified()
            )
        }
    }

    fun delete(path: String): Boolean {
        return try { File(path).delete() } catch (_: Exception) { false }
    }
}