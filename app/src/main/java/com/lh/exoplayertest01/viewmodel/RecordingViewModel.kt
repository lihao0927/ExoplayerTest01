package com.lh.exoplayertest01.viewmodel

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import com.lh.exoplayertest01.recording.AudioCaptureService
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

class RecordingViewModel(private val applicationContext: Context) : ViewModel() {

    private val _isRecording = MutableStateFlow(false)
    val isRecording = _isRecording.asStateFlow()

    private val _recordingDuration = MutableStateFlow(0L)
    val recordingDuration = _recordingDuration.asStateFlow()

    private val _amplitude = MutableStateFlow(0)
    val amplitude = _amplitude.asStateFlow()

    private val _errorEvents = MutableSharedFlow<String>()
    val errorEvents = _errorEvents.asSharedFlow()

    private val recordingStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioCaptureService.ACTION_STATUS) {
                val isRecordingValue = intent.getBooleanExtra(AudioCaptureService.EXTRA_IS_RECORDING, false)
                _isRecording.value = isRecordingValue

                if (isRecordingValue) {
                    _recordingDuration.value = intent.getLongExtra(AudioCaptureService.EXTRA_DURATION_MS, 0L)
                    _amplitude.value = intent.getIntExtra(AudioCaptureService.EXTRA_AMPLITUDE, 0)
                } else {
                    _recordingDuration.value = 0L
                    _amplitude.value = 0
                }

                intent.getStringExtra(AudioCaptureService.EXTRA_ERROR_MESSAGE)?.let {
                    _errorEvents.tryEmit(it)
                }
            }
        }
    }

    init {
        val filter = IntentFilter(AudioCaptureService.ACTION_STATUS)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            applicationContext.registerReceiver(recordingStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            applicationContext.registerReceiver(recordingStateReceiver, filter)
        }
    }

    fun startRecording(projectionIntent: Intent?) {
        AudioCaptureService.start(applicationContext, projectionIntent)
    }

    fun stopRecording() {
        AudioCaptureService.stop(applicationContext)
    }

    override fun onCleared() {
        applicationContext.unregisterReceiver(recordingStateReceiver)
        super.onCleared()
    }
}

class RecordingViewModelFactory(private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(RecordingViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return RecordingViewModel(context.applicationContext) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}