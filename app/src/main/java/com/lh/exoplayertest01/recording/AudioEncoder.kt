package com.lh.exoplayertest01.recording

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import android.util.Log
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer

class AudioEncoder(
    outputFile: File,
    private val sampleRate: Int,
    private val channelCount: Int,
    bitRate: Int
) {

    private lateinit var mediaCodec: MediaCodec
    private lateinit var outputStream: FileOutputStream

    init {
        val mediaFormat = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, sampleRate, channelCount).apply {
            setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
            setInteger(MediaFormat.KEY_BIT_RATE, bitRate)
            setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16384)
        }

        try {
            mediaCodec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
            mediaCodec.configure(mediaFormat, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
            outputStream = FileOutputStream(outputFile)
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
                    outputBufferIndex >= 0 -> {
                        val encodedData = mediaCodec.getOutputBuffer(outputBufferIndex)
                        if (encodedData != null && bufferInfo.size > 0 && (bufferInfo.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG) == 0) {
                            val packetLen = bufferInfo.size + 7
                            val adtsHeader = ByteArray(7)
                            addAdtsHeader(adtsHeader, packetLen)

                            encodedData.position(bufferInfo.offset)
                            encodedData.limit(bufferInfo.offset + bufferInfo.size)

                            try {
                                outputStream.write(adtsHeader)
                                val data = ByteArray(bufferInfo.size)
                                encodedData.get(data)
                                outputStream.write(data)
                            } catch (e: IOException) {
                                Log.e(TAG, "Failed to write to output stream", e)
                            }
                        }
                        mediaCodec.releaseOutputBuffer(outputBufferIndex, false)
                    }
                    outputBufferIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        // Not using muxer, so we can ignore this.
                    }
                }
                outputBufferIndex = mediaCodec.dequeueOutputBuffer(bufferInfo, TIMEOUT_US)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Encoding failed", e)
        }
    }

    private fun addAdtsHeader(packet: ByteArray, packetLen: Int) {
        val profile = 2 // AAC LC
        val freqIdx = getSampleRateIndex(sampleRate)
        val chanCfg = channelCount

        // fill in ADTS data
        packet[0] = 0xFF.toByte()
        packet[1] = 0xF9.toByte()
        packet[2] = (((profile - 1) shl 6) + (freqIdx shl 2) + (chanCfg shr 2)).toByte()
        packet[3] = (((chanCfg and 3) shl 6) + (packetLen shr 11)).toByte()
        packet[4] = ((packetLen and 0x7FF) shr 3).toByte()
        packet[5] = (((packetLen and 7) shl 5) + 0x1F).toByte()
        packet[6] = 0xFC.toByte()
    }

    private fun getSampleRateIndex(sampleRate: Int): Int {
        return when (sampleRate) {
            96000 -> 0
            88200 -> 1
            64000 -> 2
            48000 -> 3
            44100 -> 4
            32000 -> 5
            24000 -> 6
            22050 -> 7
            16000 -> 8
            12000 -> 9
            11025 -> 10
            8000 -> 11
            7350 -> 12
            else -> 4 // Default to 44100 Hz
        }
    }

    fun stop() {
        try {
            mediaCodec.stop()
            mediaCodec.release()

            outputStream.flush()
            outputStream.close()
        } catch (e: Exception) {
            Log.e(TAG, "Error stopping encoder", e)
        }
    }

    companion object {
        private const val TAG = "AudioEncoder"
        private const val TIMEOUT_US = 10000L
    }
}
