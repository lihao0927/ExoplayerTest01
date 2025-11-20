package com.lh.exoplayertest01.viewmodel

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.google.android.exoplayer2.C
import com.google.android.exoplayer2.ExoPlayer
import com.google.android.exoplayer2.MediaItem
import com.google.android.exoplayer2.Player
import com.google.android.exoplayer2.SimpleExoPlayer
import com.lh.exoplayertest01.data.RecordingRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class PlayerViewModel(private val recordingRepository: RecordingRepository, private val context: Context) : ViewModel() {

    private val _recordedDuration = MutableStateFlow(0L)
    val recordedDuration = _recordedDuration.asStateFlow()

    private val _exoPlayerDuration = MutableStateFlow(0L)
    val exoPlayerDuration = _exoPlayerDuration.asStateFlow()

    private var exoPlayer: ExoPlayer? = null

    fun loadRecording(path: String) {
        viewModelScope.launch {
            val recording = recordingRepository.findByPath(path)
            if (recording != null) {
                _recordedDuration.value = recording.duration
                initializePlayer(path)
            } else {
                // Handle error - recording not found
            }
        }
    }

    private fun initializePlayer(path: String) {
        exoPlayer = SimpleExoPlayer.Builder(context).build().apply {
            setMediaItem(MediaItem.fromUri(path))
            prepare()
            addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        val newDuration = duration
                        if (newDuration != C.TIME_UNSET) {
                            _exoPlayerDuration.value = newDuration
                        } else {
                            _exoPlayerDuration.value = 0L // Or some other default value
                        }
                    }
                }
            })
        }
    }

    override fun onCleared() {
        exoPlayer?.release()
        super.onCleared()
    }
}

class PlayerViewModelFactory(private val repository: RecordingRepository, private val context: Context) : ViewModelProvider.Factory {
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        if (modelClass.isAssignableFrom(PlayerViewModel::class.java)) {
            @Suppress("UNCHECKED_CAST")
            return PlayerViewModel(repository, context) as T
        }
        throw IllegalArgumentException("Unknown ViewModel class")
    }
}