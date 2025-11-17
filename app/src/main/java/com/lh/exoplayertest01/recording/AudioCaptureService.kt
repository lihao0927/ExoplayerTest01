package com.lh.exoplayertest01.recording

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioPlaybackCaptureConfiguration
import android.media.AudioRecord
import android.media.MediaRecorder
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import com.lh.exoplayertest01.MainApplication
import com.lh.exoplayertest01.R
import com.lh.exoplayertest01.data.RecordingEntity
import com.lh.exoplayertest01.data.RecordingRepository
import com.lh.exoplayertest01.data.RecordingSettings
import com.lh.exoplayertest01.data.SettingsRepository
import com.lh.exoplayertest01.data.SourceType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.nio.ByteBuffer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@RequiresApi(Build.VERSION_CODES.Q)
class AudioCaptureService : Service() {

    private val serviceJob = Job()
    private val serviceScope = CoroutineScope(Dispatchers.IO + serviceJob)

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var recordingRepository: RecordingRepository

    private var mediaProjection: MediaProjection? = null
    private var audioRecord: AudioRecord? = null
    private var audioEncoder: AudioEncoder? = null
    private var recordingThread: Thread? = null
    @Volatile private var isRecording = false
    
    // Replaced startTime with a byte counter for more accurate duration calculation
    @Volatile private var totalBytesRecorded: Long = 0L
    private var currentSettings: RecordingSettings? = null

    @Volatile private var currentAmplitude = 0
    private var outputFile: File? = null

    override fun onCreate() {
        super.onCreate()
        settingsRepository = (application as MainApplication).settingsRepository
        recordingRepository = (application as MainApplication).recordingRepository
        createNotificationChannel()
    }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                Log.d(TAG, "ACTION_START")
                val projectionIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_INTENT)
                }
                startForeground(NOTIFICATION_ID, createNotification("Starting..."))
                serviceScope.launch {
                     startRecording(projectionIntent)
                }
            }
            ACTION_STOP -> {
                Log.d(TAG, "ACTION_STOP")
                stopRecording()
                stopSelf()
            }
        }
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private suspend fun startRecording(projectionIntent: Intent?) {
        if (isRecording) {
            Log.w(TAG, "Recording is already in progress. Ignoring start command.")
            return
        }
        Log.d(TAG, "Starting recording...")
        val settings = settingsRepository.settings.first()
        this.currentSettings = settings // Cache settings for duration calculation

        val sampleRate = settings.sampleRate
        val channelCount = settings.channelCount
        val channelMask = if (channelCount == 1) AudioFormat.CHANNEL_IN_MONO else AudioFormat.CHANNEL_IN_STEREO
        val bitRate = settings.bitrateKbps * 1024
        val bufferSize = AudioRecord.getMinBufferSize(sampleRate, channelMask, AudioFormat.ENCODING_PCM_16BIT)

        val audioFormat = AudioFormat.Builder()
            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
            .setSampleRate(sampleRate)
            .setChannelMask(channelMask)
            .build()
        
        val recorderBuilder = AudioRecord.Builder().setAudioFormat(audioFormat).setBufferSizeInBytes(bufferSize)

        if (settings.sourceType == SourceType.PlaybackCapture && projectionIntent != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val projectionManager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            mediaProjection = projectionManager.getMediaProjection(RESULT_OK, projectionIntent)
            val config = AudioPlaybackCaptureConfiguration.Builder(mediaProjection!!)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .build()
            recorderBuilder.setAudioPlaybackCaptureConfig(config)
            updateNotification("Capturing system audio...")
        } else {
            recorderBuilder.setAudioSource(MediaRecorder.AudioSource.MIC)
            updateNotification("Recording from microphone...")
        }

        try {
            audioRecord = recorderBuilder.build()
        } catch (e: UnsupportedOperationException) {
            Log.e(TAG, "Failed to build AudioRecord", e)
            broadcastError("Failed to initialize recorder: ${e.message}")
            stopRecording()
            return
        }

        val outputDir = getExternalFilesDir(null)
        val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
        val fileName = "Recording_${dateFormat.format(Date())}.m4a"
        outputFile = File(outputDir, fileName)
        
        try {
            audioEncoder = AudioEncoder(outputFile!!, sampleRate, channelCount, bitRate)
        } catch(e: Exception) {
            Log.e(TAG, "Failed to initialize encoder", e)
            broadcastError("Failed to initialize encoder: ${e.message}")
            stopRecording()
            return
        }

        totalBytesRecorded = 0L // Reset byte counter
        audioRecord?.startRecording()
        isRecording = true

        broadcastStatus()
        serviceScope.launch {
            while(isRecording) {
                delay(250) // Broadcast status more frequently for smoother UI
                broadcastStatus()
            }
        }

        recordingThread = Thread(RecordingTask(audioRecord!!, audioEncoder!!, bufferSize))
        recordingThread?.start()
        Log.d(TAG, "Recording started.")
    }

    private fun stopRecording() {
        if (!isRecording) return
        Log.d(TAG, "Stopping recording...")
        
        isRecording = false

        try {
            audioRecord?.stop()
        } catch (e: IllegalStateException) {
            Log.e(TAG, "AudioRecord.stop() failed", e)
        }

        try {
            recordingThread?.join(2000)
        } catch (e: InterruptedException) {
            Log.e(TAG, "Recording thread interruption", e)
        }
        recordingThread = null
        
        broadcastStatus()

        audioRecord?.release()
        audioRecord = null

        audioEncoder?.stop()
        audioEncoder = null

        mediaProjection?.stop()
        mediaProjection = null

        outputFile?.let {
            if (it.exists() && it.length() > 0) {
                serviceScope.launch {
                    val settings = settingsRepository.settings.first()
                    val bytesPerSample = 2 // For ENCODING_PCM_16BIT
                    val recordingDuration = if (settings.sampleRate > 0 && settings.channelCount > 0) {
                        (totalBytesRecorded * 1000) / (settings.sampleRate * settings.channelCount * bytesPerSample)
                    } else {
                        0L
                    }

                    val entity = RecordingEntity(
                        name = it.name,
                        path = it.absolutePath,
                        duration = recordingDuration,
                        createdAt = System.currentTimeMillis(),
                        waveformData = "[]"
                    )
                    recordingRepository.insert(entity)
                    Log.d(TAG, "Recording saved to database: ${it.name}. Duration: $recordingDuration ms")
                }
            } else {
                Log.w(TAG, "Recording file is empty or does not exist. Not saving to DB.")
            }
        }
        outputFile = null

        Log.d(TAG, "Recording stopped and resources released.")
    }

    private inner class RecordingTask(
        private val recorder: AudioRecord,
        private val encoder: AudioEncoder,
        private val bufferSize: Int
    ) : Runnable {
        override fun run() {
            val buffer = ByteBuffer.allocateDirect(bufferSize)
            while (isRecording) {
                val read = try {
                    recorder.read(buffer, bufferSize)
                } catch (e: Exception) {
                    Log.e(TAG, "AudioRecord read failed", e)
                    -1
                }

                if (read > 0) {
                    totalBytesRecorded += read // Accumulate total bytes recorded
                    currentAmplitude = calculateAmplitude(buffer, read)
                    buffer.position(read)
                    buffer.flip()
                    try {
                        encoder.encode(buffer, read, System.nanoTime() / 1000)
                    } catch (e: Exception) {
                        Log.e(TAG, "Encoding error", e)
                        serviceScope.launch { broadcastError("Encoding failed") }
                    }
                    buffer.clear()
                } else if (read < 0) {
                    Log.w(TAG, "Error reading from AudioRecord: $read. Stopping loop.")
                    break 
                }
            }
            Log.d(TAG, "RecordingTask finished.")
        }

        private fun calculateAmplitude(buffer: ByteBuffer, size: Int): Int {
            var max = 0
            val shortBuffer = buffer.asShortBuffer()
            for (i in 0 until size / 2) {
                val sample = shortBuffer.get(i)
                if (Math.abs(sample.toInt()) > max) {
                    max = Math.abs(sample.toInt())
                }
            }
            return max
        }
    }

    private fun createNotification(contentText: String) = NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
        .setContentTitle("Audio Capture Active")
        .setContentText(contentText)
        .setSmallIcon(R.drawable.ic_launcher_foreground)
        .setOngoing(true)
        .build()

    private fun updateNotification(contentText: String) {
        val notification = createNotification(contentText)
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID, notification)
    }

    private fun broadcastStatus() {
        val intent = Intent(ACTION_STATUS).apply {
            setPackage(packageName)
            putExtra(EXTRA_IS_RECORDING, isRecording)
            if(isRecording) {
                val durationMs = currentSettings?.let {
                    val bytesPerSample = 2 // For ENCODING_PCM_16BIT
                    if (it.sampleRate > 0 && it.channelCount > 0) {
                        (totalBytesRecorded * 1000) / (it.sampleRate * it.channelCount * bytesPerSample)
                    } else {
                        0L
                    }
                } ?: 0L
                putExtra(EXTRA_DURATION_MS, durationMs)
                putExtra(EXTRA_AMPLITUDE, currentAmplitude)
            }
        }
        sendBroadcast(intent)
    }

    private fun broadcastError(message: String) {
        val intent = Intent(ACTION_STATUS).apply {
            setPackage(packageName)
            putExtra(EXTRA_IS_RECORDING, false)
            putExtra(EXTRA_ERROR_MESSAGE, message)
        }
        sendBroadcast(intent)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val serviceChannel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID, "Audio Capture Channel",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(serviceChannel)
        }
    }

    override fun onDestroy() {
        stopRecording()
        serviceJob.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "AudioCaptureService"
        private const val NOTIFICATION_ID = 123
        private const val NOTIFICATION_CHANNEL_ID = "AudioCapture"
        private const val EXTRA_PROJECTION_INTENT = "projection_intent"
        const val ACTION_START = "com.lh.exoplayertest01.recording.ACTION_START"
        const val ACTION_STOP = "com.lh.exoplayertest01.recording.ACTION_STOP"
        const val RESULT_OK = -1

        const val ACTION_STATUS = "com.lh.exoplayertest01.recording.ACTION_STATUS"
        const val EXTRA_IS_RECORDING = "is_recording"
        const val EXTRA_DURATION_MS = "duration_ms"
        const val EXTRA_AMPLITUDE = "amplitude"
        const val EXTRA_ERROR_MESSAGE = "error_message"

        fun start(context: Context, projectionIntent: Intent?) {
            val intent = Intent(context, AudioCaptureService::class.java).apply {
                action = ACTION_START
                projectionIntent?.let { putExtra(EXTRA_PROJECTION_INTENT, it) }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AudioCaptureService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
