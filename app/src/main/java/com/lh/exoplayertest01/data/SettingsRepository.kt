package com.lh.exoplayertest01.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class SettingsRepository(private val context: Context) {

    private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "settings")

    // Renamed to 'settings' to match UI-level calls
    val settings: Flow<RecordingSettings> = context.dataStore.data.map {
        preferences ->
            val sampleRate = preferences[KEY_SAMPLE_RATE] ?: 44100
            val channelCount = preferences[KEY_CHANNEL_COUNT] ?: 2
            // Correctly named 'bitrateKbps' to match the data class
            val bitrateKbps = preferences[KEY_BITRATE] ?: 128
            val sourceOrdinal = preferences[KEY_SOURCE_TYPE] ?: SourceType.PlaybackCapture.ordinal
            // Using 'SourceType' which is the correct enum
            val sourceType = SourceType.values()[sourceOrdinal]

            RecordingSettings(sampleRate, channelCount, bitrateKbps, sourceType)
    }

    suspend fun updateSampleRate(sampleRate: Int) {
        context.dataStore.edit {
            it[KEY_SAMPLE_RATE] = sampleRate
        }
    }

    suspend fun updateChannelCount(channelCount: Int) {
        context.dataStore.edit {
            it[KEY_CHANNEL_COUNT] = channelCount
        }
    }

    // Renamed to 'updateBitrateKbps' to match UI-level calls
    suspend fun updateBitrateKbps(bitrate: Int) {
        context.dataStore.edit {
            it[KEY_BITRATE] = bitrate
        }
    }

    // Renamed to 'updateSourceType' to match UI-level calls
    suspend fun updateSourceType(sourceType: SourceType) {
        context.dataStore.edit {
            it[KEY_SOURCE_TYPE] = sourceType.ordinal
        }
    }

    companion object {
        private val KEY_SAMPLE_RATE = intPreferencesKey("sample_rate")
        private val KEY_CHANNEL_COUNT = intPreferencesKey("channel_count")
        private val KEY_BITRATE = intPreferencesKey("bitrate")
        // Using 'source_type' to match the updated logic
        private val KEY_SOURCE_TYPE = intPreferencesKey("source_type")
    }
}