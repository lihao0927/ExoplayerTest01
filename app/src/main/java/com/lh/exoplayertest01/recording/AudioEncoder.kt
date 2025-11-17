package com.lh.exoplayertest01.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.media.MediaMuxer
import android.util.Log
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer

class AudioEncoder(
    outputFile: File,
    sampleRate: Int,
    channelCount: Int,
    bitRate: Int
) {

    private var mediaCodec: MediaCodec
    private var mediaMuxer: MediaMuxer
    private var trackIndex = -1
    private var isMuxerStarted = false

    init {
        val mediaFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        try {
            mediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            mediaCodec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)

            mediaMuxer = MediaMuxer(outputFile.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)

            mediaCodec.start()
        } catch (e: IOException) {
            Log.e(TAG, "Failed to initialize AudioEncoder", e)
            throw e
        }
    }

    fun encode(buffer: ByteBuffer, size: Int, presentationTimeUs: Long) {
        try {
            val index = mediaCodec.dequeueInputBuffer(TIMEOUT_US)
            if (index >= 0) {
                val inputBuffer = mediaCodec.getInputBuffer(index)
                inputBuffer?.clear()
                inputBuffer?.put(buffer)
                mediaCodec.queueInputBuffer(index, 0, size, presentationTimeUs, 0)
            }

            val bufferInfo = MediaCodec.BufferInfo()
            var outputBufferIndex = mediaCodec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)

            while (outputBufferIndex != MediaCodec.INFO_TRY_AGAIN_LATER) {
                when {
                    outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        if (!isMuxerStarted) {
                            val newFormat = mediaCodec.outputFormat
                            trackIndex = mediaMuxer.addTrack(newFormat)
                            mediaMuxer.start()
                            isMuxerStarted = true
                        }
                    }
                    outputBufferIndex >= 0 -> {
                        val encodedData = mediaCodec.getOutputBuffer(outputBufferIndex)

                        if (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) {
                            bufferInfo.size = 0
                        }

                        if (bufferInfo.size != 0 && isMuxerStarted) {
                            encodedData?.position(bufferInfo.offset)
                            encodedData?.limit(bufferInfo.offset + bufferInfo.size)
                            mediaMuxer.writeSampleData(trackIndex, encodedData!!, bufferInfo)
                        }
                        mediaCodec.releaseOutputBuffer(outputBufferIndex, false)
                    }
                }
                outputBufferIndex = mediaCodec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Encoding failed", e)
        }
    }

    fun stop() {
        try {
            mediaCodec.stop()
            mediaCodec.release()

            mediaMuxer.stop()
            mediaMuxer.release()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping encoder", e)
        }
    }

    companion object {
        private const val TAG = "AudioEncoder"
        private const val TIMEOUT_US = 10000L
    }
}
