package com.lh.exoplayertest01.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val name: String,
    val path: String,
    val duration: Long,
    val createdAt: Long,
    @ColumnInfo(name = "waveform_data", defaultValue = "[]")
    val waveformData: String
)