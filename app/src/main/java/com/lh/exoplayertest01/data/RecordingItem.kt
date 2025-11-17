package com.lh.exoplayertest01.data

data class RecordingItem(
    val name: String,
    val path: String,
    val durationMs: Long,
    val sizeBytes: Long,
    val createdAt: Long
)