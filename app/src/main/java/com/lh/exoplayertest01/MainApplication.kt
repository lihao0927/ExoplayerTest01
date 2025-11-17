package com.lh.exoplayertest01

import android.app.Application
import com.lh.exoplayertest01.data.AppDatabase
import com.lh.exoplayertest01.data.RecordingRepository
import com.lh.exoplayertest01.data.SettingsRepository

class MainApplication : Application() {

    // Using by lazy to initialize them when first accessed
    val database by lazy { AppDatabase.getDatabase(this) }
    val recordingRepository by lazy { RecordingRepository(database.recordingDao()) }
    val settingsRepository by lazy { SettingsRepository(this) }

    override fun onCreate() {
        super.onCreate()
        // Initialization is handled by lazy delegates
    }
}