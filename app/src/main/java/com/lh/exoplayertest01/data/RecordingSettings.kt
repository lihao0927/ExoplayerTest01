package com.lh.exoplayertest01.data

data class RecordingSettings(
    val sampleRate: Int,
    val channelCount: Int,
    val bitrateKbps: Int,
    val sourceType: SourceType
)

enum class SourceType { PlaybackCapture, Microphone }

object RecordingSettingsDefaults {
    val default = RecordingSettings(
        sampleRate = 44100,
        channelCount = 2,
        bitrateKbps = 128,
        sourceType = SourceType.PlaybackCapture
    )
}