package com.lh.exoplayertest01.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.io.File

class RecordingRepository(private val recordingDao: RecordingDao) {

    val allRecordings: Flow<List<RecordingEntity>> = recordingDao.getAll()

    suspend fun findByPath(path: String): RecordingEntity? {
        return recordingDao.findByPath(path)
    }

    suspend fun insert(recording: RecordingEntity) {
        recordingDao.insert(recording)
    }

    suspend fun delete(recording: RecordingEntity) {
        try {
            val file = File(recording.path)
            if (file.exists()) {
                file.delete()
            }
        } finally {
            recordingDao.delete(recording)
        }
    }

    suspend fun rename(recording: RecordingEntity, newName: String): Boolean {
        val oldFile = File(recording.path)
        val newFile = File(oldFile.parent, newName)
        if (newFile.exists()) return false

        return if (oldFile.renameTo(newFile)) {
            val updatedRecording = recording.copy(name = newName, path = newFile.absolutePath)
            recordingDao.update(updatedRecording)
            true
        } else {
            false
        }
    }

    suspend fun deleteAll() {
        val recordings = allRecordings.first()
        recordings.forEach { recording ->
            try {
                val file = File(recording.path)
                if (file.exists()) {
                    file.delete()
                }
            } catch (e: Exception) {
                // Log error or handle as needed
            }
        }
        recordingDao.deleteAll()
    }
}