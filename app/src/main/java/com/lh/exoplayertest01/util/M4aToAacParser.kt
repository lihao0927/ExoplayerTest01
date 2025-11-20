package com.lh.exoplayertest01.util

import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.*

object M4aToAacParser {

    /**
     * Parses an AAC file with ADTS headers and generates a simplified frame-by-frame report.
     * @param inputPath Path to the AAC file.
     * @return Path to the generated text file report.
     */
    fun parseAacFile(inputPath: String): String {
        val inputFile = File(inputPath)
        if (!inputFile.exists()) {
            throw IllegalArgumentException("Input file does not exist: $inputPath")
        }

        val parentDir = inputFile.parentFile ?: File(".")
        val baseName = inputFile.nameWithoutExtension
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val reportFile = File(parentDir, "${baseName}_adts_frames_$timestamp.txt")

        reportFile.bufferedWriter().use { writer ->
            writer.appendLine("ADTS AAC Frame Report for ${inputFile.name}")
            writer.appendLine("=" .repeat(80))

            var frameCount = 0

            try {
                FileInputStream(inputFile).buffered().use { fis ->
                    while (true) {
                        val header = ByteArray(7)
                        
                        var firstByte = fis.read()
                        var secondByte = fis.read()
                        
                        while(firstByte != 0xFF || (secondByte and 0xF0) != 0xF0) {
                            firstByte = secondByte
                            secondByte = fis.read()
                            if (secondByte == -1) break
                        }

                        if (secondByte == -1) break
                        
                        header[0] = firstByte.toByte()
                        header[1] = secondByte.toByte()
                        
                        val bytesRead = fis.read(header, 2, 5)
                        if (bytesRead < 5) break
                        
                        frameCount++

                        val protectionAbsent = header[1].toInt() and 0x01
                        val frameLength = (((header[3].toInt() and 0x03) shl 11) or
                                ((header[4].toInt() and 0xFF) shl 3) or
                                ((header[5].toInt() and 0xE0) shr 5))
                        
                        val dataLength = frameLength - if (protectionAbsent == 1) 7 else 9

                        if (dataLength < 0) {
                             writer.appendLine("$frameCount: Error: Invalid frame length ($frameLength).")
                             break
                        }
                        
                        val data = ByteArray(dataLength)
                        val dataBytesRead = fis.read(data)

                        if (dataBytesRead < dataLength) {
                            writer.appendLine("$frameCount: Error: Incomplete frame data. Expected $dataLength, got $dataBytesRead.")
                            break
                        }
                        
                        writer.appendLine("$frameCount: ${header.toHexString()} == ${data.toHexString()}")
                    }
                }
            } catch (e: IOException) {
                writer.appendLine("\nError while reading file: ${e.message}")
            }

            writer.appendLine("=" .repeat(80))
            writer.appendLine("Parsing Complete. Found ${frameCount} frames.")
            writer.appendLine("=" .repeat(80))
        }

        return reportFile.absolutePath
    }

    private fun ByteArray.toHexString(): String {
        if (isEmpty()) return "<empty>"
        return joinToString(" ") { "%02X".format(it) }
    }
}
